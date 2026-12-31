package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// La toma de la HORDA (con franjas, 1,2 s): UNA sola toma, un golpe de vista. La cámara gira desde TU vista (primera o tercera persona,
// la que tengas) hacia los zombis y se acerca un poco, se queda QUIETA un instante y vuelve a tu vista.
// No es un camino fijo como las demás (Cinematics): en cada fotograma se mezcla tu vista DE AHORA con la toma ("cuánto de cada una"
// = weight). Así nunca hay un salto: si te empujan (o algo te gira) mientras se ve, la vuelta acaba justo donde estás mirando, y si se
// corta a medias (daño, tecla) vuelve desde donde vaya, solo que más deprisa. Los tiempos son ticks (20 = 1 segundo)
final class HordeShot {
    // Ida, pausa y vuelta: 0,35 s + 0,5 s + 0,35 s
    private static final double IN_TICKS = 7.0;
    private static final double OUT_START = 17.0;
    private static final double OUT_TICKS = 7.0;
    // La vuelta cuando se corta a medias (0,15 s: menos de lo que se tarda en reaccionar)
    private static final double CUT_TICKS = 3.0;
    // Las franjas entran en 0,25 s y salen en 0,3 s
    private static final double BARS_IN_TICKS = 5.0;
    private static final double BARS_OUT_TICKS = 6.0;
    // Lo que avanza y sube la cámara (bloques) y cuánto se cierra la vista: el acercamiento lo hace sobre todo el "zoom", no el viaje
    private static final double FORWARD = 1.2;
    private static final double UP = 0.3;
    private static final double FOV = 0.66;
    // Aire que se deja entre la cámara y una pared (bloques)
    private static final double WALL_GAP = 0.3;

    // La toma: quieta en el mundo desde que se calcula, al empezar
    private final Vec3 shotPos;
    private final float shotYaw;
    private final float shotPitch;
    // Tu vista al empezar, respecto a tus ojos (0 en primera persona; en tercera, donde estuviera la cámara), y su giro respecto al tuyo
    private final boolean firstPerson;
    private final Vec3 viewOffset;
    private final float viewYaw;
    private final float viewPitch;
    private final float playerYawAtStart;
    // Cuánto hay que girar de tu vista a la toma (se recuerda para seguir siempre por el mismo lado)
    private float turn = Float.NaN;
    private double outStart = OUT_START;
    private double outTicks = OUT_TICKS;
    private double barsOutTicks = BARS_OUT_TICKS;
    // Cuánto había de toma y de franjas cuando empezó la vuelta (menos de 1 si se cortó antes de llegar)
    private double weightAtOut = 1.0;
    private double barsAtOut = 1.0;
    private boolean cut;

    // Dónde poner la cámara en un fotograma
    record View(Vec3 pos, float yaw, float pitch, double fov) {
    }

    // center = el centro de la horda, a la altura del pecho. La cámara de Minecraft tiene que seguir siendo la del jugador: se lee
    // dónde está para salir justo de ahí
    HordeShot(Minecraft mc, Vec3 center) {
        LocalPlayer player = mc.player;
        Vec3 eye = player.getEyePosition();
        var now = mc.gameRenderer.getMainCamera();
        firstPerson = mc.options.getCameraType().isFirstPerson();
        playerYawAtStart = player.getYRot();
        viewOffset = firstPerson ? Vec3.ZERO : now.getPosition().subtract(eye);
        viewYaw = firstPerson ? 0.0f : Mth.wrapDegrees(now.getYRot() - player.getYRot());
        viewPitch = firstPerson ? 0.0f : now.getXRot() - player.getXRot();
        Vec3 home = eye.add(viewOffset);
        Vec3 flat = new Vec3(center.x - home.x, 0.0, center.z - home.z);
        Vec3 ahead = flat.lengthSqr() < 0.01 ? Vec3.ZERO : flat.normalize().scale(Math.min(FORWARD, flat.length() * 0.2));
        shotPos = clear(mc, player, home, home.add(ahead).add(0.0, UP, 0.0));
        Vec3 look = center.subtract(shotPos);
        shotYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        shotPitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
    }

    // De "from" a "to" sin atravesar bloques: si hay una pared en medio, la cámara se queda antes de ella
    private static Vec3 clear(Minecraft mc, LocalPlayer player, Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        Vec3 step = way.normalize();
        HitResult hit = mc.level.clip(new ClipContext(from, to.add(step.scale(WALL_GAP)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return to;
        }
        return from.add(step.scale(Mth.clamp(hit.getLocation().distanceTo(from) - WALL_GAP, 0.0, way.length())));
    }

    // En primera persona la cámara sale de dentro de tu cabeza: tu propio cuerpo no se dibuja (se vería la cabeza por dentro)
    boolean hidesPlayer() {
        return firstPerson;
    }

    double lengthTicks() {
        return outStart + outTicks;
    }

    // Se corta: la vuelta empieza ya, deprisa, desde lo que haya en este momento
    void cut(double t) {
        if (cut) {
            return;
        }
        cut = true;
        if (lengthTicks() - t <= CUT_TICKS) {
            return;
        }
        double weight = weight(t);
        barsAtOut = bars(t);
        weightAtOut = weight;
        outStart = t;
        outTicks = CUT_TICKS;
        barsOutTicks = CUT_TICKS;
    }

    // Cuánto asoman las franjas (0 = fuera, 1 = del todo): al entrar arrancan rápidas y frenan suave
    double bars(double t) {
        if (t < outStart) {
            double s = 1.0 - Mth.clamp(t / BARS_IN_TICKS, 0.0, 1.0);
            return 1.0 - s * s * s;
        }
        return barsAtOut * (1.0 - smooth((t - outStart) / barsOutTicks));
    }

    // Cuánto manda la toma (0 = tu vista, 1 = la toma)
    private double weight(double t) {
        if (t < outStart) {
            return smooth(t / IN_TICKS);
        }
        return weightAtOut * (1.0 - smooth((t - outStart) / outTicks));
    }

    // De 0 a 1 arrancando y frenando despacio, sin pasarse
    static double smooth(double s) {
        double c = Mth.clamp(s, 0.0, 1.0);
        return c * c * (3.0 - 2.0 * c);
    }

    // La cámara en el momento t. partial = la fracción de tick con la que el juego está dibujando a tu personaje
    View view(LocalPlayer player, double t, float partial) {
        double w = weight(t);
        // Tu vista de ahora (si has girado, la cámara de tercera persona gira contigo alrededor de tus ojos)
        float turned = player.getYRot() - playerYawAtStart;
        Vec3 homePos = player.getEyePosition(partial).add(viewOffset.yRot(-turned * Mth.DEG_TO_RAD));
        float homeYaw = player.getYRot() + viewYaw;
        float homePitch = Mth.clamp(player.getXRot() + viewPitch, -90.0f, 90.0f);
        // El giro, por el lado corto (y siempre por el mismo, aunque algo te gire a media toma)
        float wanted = Mth.wrapDegrees(shotYaw - homeYaw);
        turn = Float.isNaN(turn) ? wanted : turn + Mth.wrapDegrees(wanted - turn);
        return new View(homePos.lerp(shotPos, w), homeYaw + turn * (float) w, Mth.lerp((float) w, homePitch, shotPitch), Mth.lerp(w, 1.0, FOV));
    }
}
