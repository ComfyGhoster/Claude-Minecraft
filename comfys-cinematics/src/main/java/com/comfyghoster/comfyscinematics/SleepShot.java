package com.comfyghoster.comfyscinematics;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// La cinemática de DORMIR (con franjas, unos 7 segundos). Cierras los ojos (negro) -> una toma del cielo hacia el este (SleepSpot) en la que
// la noche pasa deprisa: sube la luna, giran las estrellas, corren las nubes y sale el sol (la hora la lleva NightClock) -> un parpadeo -> te
// levantas de la cama en la vista que tenías.
// En el servidor ya es de día y tu personaje ya está de pie junto a la cama: aquí, en TU pantalla, se le vuelve a acostar hasta que acabe.
// El juego NO se pausa (las hojas, los animales y la lluvia que escampa siguen vivos), así que si algo te hace daño se corta al momento
final class SleepShot {
    private static final double FADE_IN = 16.0;
    private static final double FADE_OUT = 10.0;
    // La salida cuando la omites
    private static final double CUT_OUT = 5.0;
    // Tras el parpadeo: el negro se va y la cámara se levanta
    // (en tercera persona, tu personaje además se estira)
    private static final double RISE_EYES = 26.0;
    private static final double RISE_OUTSIDE = 34.0;
    private static final double OPEN_EYES = 12.0;
    private static final double BARS_OUT = 12.0;
    // En negro, hasta que esté dibujado lo que se va a ver (ticks): lo menos y lo más que se espera
    private static final int WAIT_MIN = 5;
    private static final int WAIT_MAX = 60;

    private final SleepSpot spot;
    private final double nightTicks;
    private double end;
    private double fadeOut = FADE_OUT;
    private double blackAtCut;
    private boolean cut;
    // La cama y dónde está de verdad tu personaje (de pie, a su lado)
    private final BlockPos bed;
    private Vec3 stand;
    // Dónde se le tiene durante la toma
    private final Vec3 hold;
    private final boolean hidden;
    private boolean lying;
    private boolean moved;
    private boolean ready;
    private int waited;
    private int drawnStreak;
    private final CameraType type;
    // Lo que estabas escribiendo en el chat de la cama: se devuelve al acabar
    private ChatScreen chat;

    // bed = la cama en la que dormías (null si no se sabe)
    SleepShot(Minecraft mc, BlockPos bed, long skipped) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        this.bed = bed != null && level.getBlockState(bed).isBed(level, bed, player) ? bed : null;
        Vec3 pillow = this.bed == null ? player.position() : new Vec3(bed.getX() + 0.5, bed.getY() + 0.6875, bed.getZ() + 0.5);
        stand = player.position();
        type = mc.options.getCameraType();
        spot = SleepSpot.find(level, pillow);
        nightTicks = NightClock.lengthFor(skipped);
        end = nightTicks;
        // Si duermes bajo tierra, tu personaje no sale en la toma, y Minecraft oscurece el cielo (y Comfy's Atmosphere pone niebla de cueva) según
        // dónde esté él: se le sube con la cámara, sin dibujarlo
        hidden = !spot.nearBed() && (pillow.y < level.getLevelData().getHorizonHeight(level) + 2.0
                || level.getBrightness(net.minecraft.world.level.LightLayer.SKY, BlockPos.containing(pillow.add(0.0, 0.5, 0.0))) == 0);
        hold = hidden ? spot.from() : this.bed != null ? pillow : stand;
        if (mc.screen instanceof InBedChatScreen inBed) {
            // (lo mismo que hace Minecraft al despertar: si había algo escrito, sigue en un chat normal)
            inBed.onPlayerWokeUp();
            chat = mc.screen instanceof ChatScreen open && !(open instanceof InBedChatScreen) ? open : null;
            mc.setScreen(null);
        }
    }

    // Se acuesta (en tu pantalla). Después de poner nuestra cámara
    void lieDown(LocalPlayer player) {
        lying = true;
        if (bed != null) {
            player.setPose(Pose.SLEEPING);
            player.setSleepingPos(bed);
        }
        keep(player);
    }

    private void keep(LocalPlayer player) {
        player.setPos(hold);
        player.setOldPosAndRot();
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    // De pie, donde está de verdad. Pasa siempre, acabe como acabe
    // (true = se acaba de levantar ahora)
    boolean standUp(LocalPlayer player) {
        if (!lying) {
            return false;
        }
        lying = false;
        if (bed != null) {
            player.clearSleepingPos();
            player.setPose(Pose.STANDING);
        }
        player.setPos(stand);
        player.setOldPosAndRot();
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        return true;
    }

    // ¿La vives desde tus ojos?
    boolean eyes() {
        return type.isFirstPerson();
    }

    private double riseTicks() {
        return eyes() ? RISE_EYES : RISE_OUTSIDE;
    }

    // El chat que dejaste a medias (una sola vez)
    ChatScreen takeChat() {
        ChatScreen c = chat;
        chat = null;
        return c;
    }

    // El servidor va a moverlo: primero, a su sitio de verdad
    void moved(LocalPlayer player) {
        if (lying) {
            standUp(player);
            moved = true;
        }
    }

    // Cada tick. false = se acaba ya (algo movió al jugador: un teletransporte)
    boolean hold(LocalPlayer player) {
        if (!lying) {
            return !moved;
        }
        if (player.position().distanceToSqr(hold) > 1.0) {
            stand = player.position();
            return false;
        }
        keep(player);
        return true;
    }

    // En negro hasta que esté dibujado lo que se va a ver. true = ya se puede empezar
    boolean waitTerrain(Minecraft mc) {
        if (ready) {
            return true;
        }
        waited++;
        drawnStreak = mc.levelRenderer.hasRenderedAllSections() ? drawnStreak + 1 : 0;
        ready = waited >= WAIT_MIN && drawnStreak >= 3 || waited >= WAIT_MAX;
        return ready;
    }

    boolean waiting() {
        return !ready;
    }

    boolean hidesPlayer(double t) {
        return hidden && t < end || t >= end && type.isFirstPerson();
    }

    // Omitirla: los ojos se cierran deprisa y te levantas
    void cut(double t) {
        if (cut || t >= end - CUT_OUT) {
            return;
        }
        cut = true;
        blackAtCut = black(t);
        fadeOut = CUT_OUT;
        end = t + CUT_OUT;
    }

    // Cuándo se hace el cambio (todo negro): amanece de verdad y te levantas
    double nightEnd() {
        return end;
    }

    double lengthTicks() {
        return end + riseTicks();
    }

    // Cuánto negro hay (1 = todo)
    double black(double t) {
        if (t >= end) {
            return 1.0 - HordeShot.smooth((t - end - 1.0) / OPEN_EYES);
        }
        double in = 1.0 - HordeShot.smooth((t - 1.0) / FADE_IN);
        double out = HordeShot.smooth((t - (end - fadeOut)) / (fadeOut - 1.0));
        return cut ? Mth.lerp(out, blackAtCut, 1.0) : Math.max(in, out);
    }

    double bars(double t) {
        return 1.0 - HordeShot.smooth((t - (lengthTicks() - BARS_OUT)) / BARS_OUT);
    }

    HordeShot.View view(LocalPlayer player, double t, float partial) {
        return t < end ? sky(t) : rise(player, t, partial);
    }

    // La toma del cielo: la cámara avanza despacio, levanta la vista siguiendo la luna y la baja al horizonte para el amanecer
    private HordeShot.View sky(double t) {
        double s = Mth.clamp(t / nightTicks, 0.0, 1.0);
        double look = s < 0.45 ? HordeShot.smooth(s / 0.45) : 1.0 - HordeShot.smooth((s - 0.45) / 0.43);
        return new HordeShot.View(spot.from().lerp(spot.to(), s), spot.yaw() + (float) Mth.lerp(s, 3.0, -3.0),
                Mth.lerp((float) look, spot.low(), spot.high()), Mth.lerp(look, 1.0, 1.06));
    }

    // Te levantas. En primera persona, la vista sube de la almohada a tus ojos. En tercera, un paso atrás hasta donde queda la cámara
    // (con Comfy's Camera, ella sigue desde ahí hasta el hombro)
    private HordeShot.View rise(LocalPlayer player, double t, float partial) {
        double e = HordeShot.smooth((t - end) / riseTicks());
        Vec3 eye = player.getEyePosition(partial);
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        if (type.isFirstPerson()) {
            Vec3 pillow = bed == null ? eye.add(0.0, -0.9, 0.0) : new Vec3(bed.getX() + 0.5, bed.getY() + 1.05, bed.getZ() + 0.5);
            // (te incorporas con un balanceo: primero sentado, mirando abajo, y luego de pie)
            double sway = Math.sin(Math.PI * e);
            double side = yaw * Mth.DEG_TO_RAD;
            return new HordeShot.View(pillow.lerp(eye, e).add(-Math.cos(side) * 0.14 * sway, 0.0, -Math.sin(side) * 0.14 * sway), yaw - (float) sway * 7.0f,
                    Mth.lerp((float) e, pitch - 38.0f, pitch) + (float) (sway * sway) * 30.0f, 1.0);
        }
        boolean front = type == CameraType.THIRD_PERSON_FRONT;
        Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(front ? 1.0 : -1.0);
        double far = CameraCompat.available() && !front ? 2.4 : 4.0;
        double reach = Mth.lerp(e, Math.min(2.0, far), far);
        // (como la de Minecraft: si hay una pared, se queda antes)
        HitResult hit = player.level().clip(new ClipContext(eye, eye.add(back.scale(far + 0.2)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.MISS) {
            reach = Math.min(reach, Math.max(0.0, hit.getLocation().distanceTo(eye) - 0.2));
        }
        return new HordeShot.View(eye.add(back.scale(reach)), front ? yaw + 180.0f : yaw, front ? -pitch : pitch, 1.0);
    }
}
