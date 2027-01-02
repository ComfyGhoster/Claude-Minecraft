package com.comfyghoster.comfyscinematics;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// El efecto del TELETRANSPORTE en tu pantalla: viento, hojas y luz. Lo dispara el servidor (TeleportWatcher) con un TeleportPayload.
// - Si eres TÚ y el salto es corto (casi todas las perlas de ender, la fruta coral): un DESTELLO. Los bordes de la pantalla se
//   llenan de luz, cruzan rayas de viento y hojas, la vista da un pequeño tirón y a tu alrededor las hojas llegan en remolino y
//   estallan. No pierdes el control ni un momento.
// - Si eres tú y el salto es largo: un VELO de luz tapa la pantalla (la cámara se queda en tus ojos) mientras llega el terreno del
//   sitio nuevo, sin prisas. Cuando está listo, si allí hay cielo abierto, empieza el VUELO: el velo se abre y la cámara llega
//   desde lo alto en espiral, arrastrada por dos ráfagas de viento, entre hojas y luces, y se mete en tu cabeza. Si no hay cielo
//   abierto (una cueva, una casa, el Nether), el velo se abre en tu propia vista.
// - Si es OTRO jugador cerca: donde estaba, el viento se lo lleva en un remolino de hojas que sube; donde aparece, las hojas llegan
//   girando y estallan. Más pequeño que el tuyo.
// Nunca se pisa otra cinemática: si ya hay una (entrar al mundo, la muerte, la caída...), solo salen las hojas.
public final class TeleportFx {
    // Cuánto dura el destello de los saltos cortos y cuánto tarda en abrirse el velo (ticks)
    private static final int FLASH_TICKS = 18;
    private static final int OPEN_TICKS = 16;
    // Lo menos que se queda el velo aunque el terreno ya esté listo (para que no se vea el salto)
    private static final int VEIL_MIN_TICKS = 6;
    // El terreno que tiene que estar cargado y dibujado alrededor antes del vuelo (en chunks)
    private static final int READY_RADIUS = 3;
    private static final RandomSource RANDOM = RandomSource.create();

    // El aviso de TU teletransporte, esperando a que se cierre la pantalla de "Cargando terreno" (si cambiaste de dimensión)
    private static TeleportPayload waiting;
    private static int waitingTicks;
    // Reloj para animar las rayas y las hojas de la pantalla
    private static long clock;
    // Las fases: ticks desde que empezaron (-1 = no hay)
    private static int veilTicks = -1;
    private static int openTicks = -1;
    private static int flashTicks = -1;
    private static int readyStreak;
    private static boolean flying;
    private static int lastFlightTick = -1;
    // Donde llegaste: mientras duran el velo y el vuelo, tu personaje se queda quieto aquí (ver hold)
    private static Vec3 holdPos;
    // Hacia dónde sopla el viento en la pantalla (1 = hacia la derecha) y la intensidad de este efecto (0..1)
    private static int windDirection = 1;
    private static float strength = 1.0f;
    private static WindLoop wind;
    // Cosas que tienen que pasar dentro de unos ticks (el estallido de las hojas cuando acaban de llegar girando)
    private static final List<Later> LATER = new ArrayList<>();

    private TeleportFx() {
    }

    // ---- El aviso del servidor (TeleportWatcher)
    static void onPayload(TeleportPayload payload) {
        lastPayload = payload;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !Config.TELEPORT_EFFECT.get()) {
            return;
        }
        float power = intensity();
        if (power <= 0.0f) {
            return;
        }
        if (payload.has(TeleportPayload.SELF)) {
            // (si el salto fue corto, también ves cómo el viento se lleva las hojas de donde estabas)
            if (payload.has(TeleportPayload.DEPARTURE) && payload.from().distanceTo(payload.to()) < 96.0) {
                departure(mc, payload.from(), power * 0.8f);
            }
            // Empieza en el próximo tick: así, si cambiaste de dimensión, espera a que se cierre "Cargando terreno"
            waiting = payload;
            waitingTicks = 0;
            return;
        }
        if (!Config.TELEPORT_OTHERS.get()) {
            return;
        }
        float small = power * 0.7f;
        if (payload.has(TeleportPayload.DEPARTURE)) {
            departure(mc, payload.from(), small);
        }
        if (payload.has(TeleportPayload.ARRIVAL)) {
            arrival(mc, payload.to(), small);
        }
    }

    private static float intensity() {
        return Config.TELEPORT_INTENSITY.get() / 100.0f;
    }

    // La vista que tenías, ya en el sitio nuevo. La cámara puede seguir en el sitio de antes (y entonces se lleva lo mismo que el salto) o haberse
    // movido ya contigo. null si no está cerca de ti de ninguna de las dos formas
    private static HordeShot.View arrivedView(Minecraft mc, TeleportPayload payload) {
        HordeShot.View now = CinematicDirector.viewNow(mc);
        Vec3 eye = mc.player.getEyePosition();
        Vec3 moved = now.pos().add(payload.to().subtract(payload.from()));
        Vec3 at = now.pos().distanceToSqr(eye) < moved.distanceToSqr(eye) ? now.pos() : moved;
        return at.distanceToSqr(eye) > 8.0 * 8.0 ? null : new HordeShot.View(at, now.yaw(), now.pitch(), 1.0);
    }

    // Empieza tu efecto: el velo (y luego el vuelo) si el salto es largo; si no, el destello
    private static void begin(Minecraft mc, TeleportPayload payload) {
        LocalPlayer player = mc.player;
        strength = intensity();
        windDirection = windSide(player, payload);
        Vec3 feet = player.position();
        boolean ours = Cinematics.isTeleport(CinematicDirector.current());
        if (CinematicDirector.blocking() && !ours) {
            // Ya hay otra cinemática (o la pantalla de carga): no se le quita la cámara ni se le pinta luz encima; solo las hojas
            arrival(mc, feet, strength * 0.7f);
            return;
        }
        double distance = payload.has(TeleportPayload.OTHER_WORLD) ? Double.MAX_VALUE : payload.from().distanceTo(payload.to());
        boolean longJump = distance >= Config.TELEPORT_CINEMATIC_DISTANCE.get();
        if (longJump && Config.TELEPORT_CINEMATIC.get() && mc.screen == null && !player.isSpectator()) {
            // (en tercera persona, la vista que tenías, pero ya en el sitio nuevo)
            HordeShot.View seen = arrivedView(mc, payload);
            Cinematic veil = CinematicDirector.seesFirst(mc, null) ? Cinematics.teleportVeil(feet, player.getYRot(), player.getXRot())
                    : Scenes.teleportVeilOutside(feet, player.getYRot(), player.getXRot(), ours ? null : seen);
            // (si ya estabas en mitad de otro vuelo, se vuelve a empezar desde el velo, en el sitio nuevo)
            boolean started = ours ? CinematicDirector.switchTo(veil) : CinematicDirector.play(veil);
            if (started) {
                holdPos = feet;
                flying = false;
                veilTicks = 0;
                openTicks = -1;
                flashTicks = -1;
                readyStreak = 0;
                ui(SoundEvents.WIND_CHARGE_BURST.value(), 1.25f, 0.4f * strength);
                ui(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 0.8f * strength);
                startWind(mc, 0.3f * strength);
                return;
            }
        }
        if (ours) {
            // (otro salto, corto, en mitad del vuelo: se acaba el vuelo y se ve el destello)
            flying = false;
            veilTicks = -1;
            openTicks = -1;
            CinematicDirector.finish();
        }
        flashTicks = 0;
        ui(SoundEvents.WIND_CHARGE_BURST.value(), 1.4f, 0.3f * strength);
        arrival(mc, feet, strength);
    }

    // ---- Cada tick
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        clock++;
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (waiting != null) {
            if (!(mc.screen instanceof ReceivingLevelScreen)) {
                TeleportPayload payload = waiting;
                waiting = null;
                begin(mc, payload);
            } else if (++waitingTicks > 600) {
                waiting = null;
            }
        }
        if (holdPos != null) {
            if (Cinematics.isTeleport(CinematicDirector.current())) {
                hold(mc.player);
            } else {
                holdPos = null;
            }
        }
        if (flashTicks >= 0 && ++flashTicks > FLASH_TICKS) {
            flashTicks = -1;
        }
        if (veilTicks >= 0 && openTicks < 0) {
            tickVeil(mc);
        } else if (openTicks >= 0 && ++openTicks > OPEN_TICKS) {
            openTicks = -1;
            veilTicks = -1;
        }
        tickFlight(mc);
        // lo que tocaba hacer dentro de unos ticks
        List<Later> due = new ArrayList<>();
        for (Iterator<Later> it = LATER.iterator(); it.hasNext();) {
            Later later = it.next();
            if (--later.ticks <= 0) {
                it.remove();
                due.add(later);
            }
        }
        for (Later later : due) {
            later.action.run();
        }
    }

    // Con la cámara fuera de tu personaje, tu ordenador no le manda su posición al servidor, pero Minecraft le sigue aplicando la
    // gravedad: si llegaste en el aire (o al agua), caería sin que el servidor lo supiera y la cámara del vuelo miraría a un sitio
    // vacío. Por eso se le deja quieto donde llegó hasta que acaba (como en las demás cinemáticas, que no se mueva)
    private static void hold(LocalPlayer player) {
        player.setPos(holdPos.x, holdPos.y, holdPos.z);
        player.xo = player.xOld = holdPos.x;
        player.yo = player.yOld = holdPos.y;
        player.zo = player.zOld = holdPos.z;
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    // El velo: se espera (tapado por la luz) a que el terreno de alrededor esté cargado y dibujado. Lo que tarde, tarda (hasta
    // TELEPORT_VEIL_TICKS: entonces la propia cinemática del velo se acaba y se abre igual)
    private static void tickVeil(Minecraft mc) {
        veilTicks++;
        Cinematic current = CinematicDirector.current();
        if (current == null || !current.id().equals(Cinematics.TELEPORT_VEIL)) {
            if (CinematicDirector.blocking() && !Cinematics.isTeleport(current)) {
                // le quitó el sitio otra cinemática (p. ej. la de la muerte): el velo desaparece sin más
                veilTicks = -1;
                fadeWind();
            } else {
                // la omitieron (Esc), te hicieron daño o se acabó el tiempo: el velo se abre en tu vista
                open(mc, false);
            }
            return;
        }
        if (veilTicks >= VEIL_MIN_TICKS && terrainReady(mc)) {
            LocalPlayer player = mc.player;
            Vec3 feet = holdPos != null ? holdPos : player.position();
            float yaw = player.getYRot();
            if (canFly(mc, feet, yaw) && CinematicDirector.switchTo(CinematicDirector.seesFirst(mc, null)
                    ? Cinematics.teleportFlight(feet, yaw, player.getXRot())
                    : Scenes.teleportFlightOutside(feet, yaw, player.getXRot(), CameraCompat.available()))) {
                open(mc, true);
            } else {
                CinematicDirector.finish();
                open(mc, false);
            }
        }
    }

    // Se abre el velo: con vuelo (la cámara ya está arriba) o en tu propia vista (llegan las hojas a tu alrededor)
    private static void open(Minecraft mc, boolean flight) {
        openTicks = 0;
        if (flight) {
            flying = true;
            lastFlightTick = -1;
            ui(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.8f, 0.35f * strength);
            startWind(mc, 0.32f * strength);
        } else {
            flying = false;
            arrival(mc, mc.player.position(), strength);
            fadeWind();
        }
    }

    // ¿Está listo el terreno? Todos los chunks de alrededor cargados y lo cargado ya dibujado, varios ticks seguidos
    private static boolean terrainReady(Minecraft mc) {
        LocalPlayer player = mc.player;
        int cx = player.getBlockX() >> 4;
        int cz = player.getBlockZ() >> 4;
        int radius = Math.min(READY_RADIUS, mc.options.getEffectiveRenderDistance());
        boolean loaded = true;
        for (int dx = -radius; dx <= radius && loaded; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!mc.level.getChunkSource().hasChunk(cx + dx, cz + dz)) {
                    loaded = false;
                    break;
                }
            }
        }
        readyStreak = loaded && mc.levelRenderer.hasRenderedAllSections() ? readyStreak + 1 : 0;
        return readyStreak >= 3;
    }

    // ¿Se puede bajar desde el cielo? Tiene que haber cielo abierto encima de ti y en todo el camino de la cámara (si no, atravesaría
    // árboles, casas o roca). Abajo del todo, las hojas de los árboles no estorban (pasar entre hojas queda bien); troncos y paredes sí
    private static boolean canFly(Minecraft mc, Vec3 feet, float yaw) {
        ClientLevel level = mc.level;
        if (level.dimensionType().hasCeiling() || !openSky(level, feet.x, feet.z, feet.y + 0.5, false)) {
            return false;
        }
        for (int t = 0; t <= Cinematics.TELEPORT_DESCENT_TICKS; t += 3) {
            Vec3 camera = cameraAt(feet, yaw, t);
            boolean low = camera.y - feet.y < 10.0;
            if (!openSky(level, camera.x, camera.z, camera.y - 0.6, low)) {
                return false;
            }
        }
        return true;
    }

    private static boolean openSky(ClientLevel level, double x, double z, double y, boolean ignoreLeaves) {
        Heightmap.Types type = ignoreLeaves ? Heightmap.Types.MOTION_BLOCKING_NO_LEAVES : Heightmap.Types.MOTION_BLOCKING;
        return level.getHeight(type, Mth.floor(x), Mth.floor(z)) <= y;
    }

    // Dónde está (más o menos) la cámara del vuelo en el tick t, en el mundo
    private static Vec3 cameraAt(Vec3 feet, float yaw, double t) {
        double[] c = Cinematics.teleportCamera(t);
        float yawRad = yaw * Mth.DEG_TO_RAD;
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double rx = -Math.cos(yawRad);
        double rz = -Math.sin(yawRad);
        return new Vec3(feet.x + fx * c[0] + rx * c[1], feet.y + c[2], feet.z + fz * c[0] + rz * c[1]);
    }

    // Durante el vuelo: el remolino alrededor de ti, las hojas de cada ráfaga y, al acabar, el estallido final
    private static void tickFlight(Minecraft mc) {
        if (!flying) {
            return;
        }
        Cinematic current = CinematicDirector.current();
        if (current == null || !current.id().equals(Cinematics.TELEPORT_FLIGHT)) {
            flying = false;
            fadeWind();
            // terminó (o la omitieron): las hojas que te rodeaban estallan. Si le quitó el sitio otra cinemática, nada
            if (!CinematicDirector.blocking()) {
                burst(mc, mc.player.position(), strength);
            }
            return;
        }
        int t = (int) CinematicDirector.time(0.0f);
        if (t == lastFlightTick) {
            return;
        }
        lastFlightTick = t;
        Vec3 feet = current.origin();
        whirl(mc, feet, t);
        boolean gusting = false;
        for (int[] gust : Cinematics.TELEPORT_GUSTS) {
            if (t == gust[0]) {
                gust(mc, feet, current.yaw(), t);
            }
            gusting |= t >= gust[0] && t <= gust[1];
        }
        if (wind != null) {
            wind.target = (gusting ? 0.5f : 0.28f) * strength;
        }
        if (t == Cinematics.TELEPORT_DESCENT_TICKS + 2) {
            // el tirón final hacia tu cabeza
            ui(SoundEvents.WIND_CHARGE_THROW, 1.3f, 0.45f * strength);
        }
    }

    // El remolino de hojas y luces a tu alrededor. Mientras la cámara está alta, uno ANCHO y con hojas grandes (para que se vea
    // desde arriba, como un anillo de viento que se cierra sobre ti); ya cerca, uno estrecho que sube por tu cuerpo
    private static void whirl(Minecraft mc, Vec3 feet, int t) {
        ClientLevel level = mc.level;
        boolean high = t < 34;
        int leaves = count(mc, (high ? 4.0 : 2.2) * strength);
        for (int i = 0; i < leaves; i++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2.0;
            float[] c = leafColor(level, feet);
            TeleportParticle leaf;
            if (high) {
                leaf = TeleportParticle.swirl(level, true, feet, 6.0 + RANDOM.nextDouble() * 3.0, 1.0 + RANDOM.nextDouble(),
                        3.0 + RANDOM.nextDouble() * 4.0, 0.3 + RANDOM.nextDouble() * 0.6, angle, 0.11 + RANDOM.nextDouble() * 0.05,
                        34 + RANDOM.nextInt(12)).size(3.6f);
            } else {
                leaf = TeleportParticle.swirl(level, true, feet, 2.4 + RANDOM.nextDouble() * 0.6, 0.6 + RANDOM.nextDouble() * 0.4,
                        RANDOM.nextDouble() * 0.4, 2.6 + RANDOM.nextDouble() * 1.2, angle, 0.2 + RANDOM.nextDouble() * 0.06,
                        30 + RANDOM.nextInt(12));
            }
            add(mc, leaf.tint(c[0], c[1], c[2], 1.0f));
        }
        int lights = count(mc, (high ? 3.0 : 1.1) * strength);
        for (int i = 0; i < lights; i++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2.0;
            float[] c = lightColor();
            TeleportParticle light = high
                    ? TeleportParticle.swirl(level, false, feet, 5.0 + RANDOM.nextDouble() * 2.0, 0.6, 5.0 + RANDOM.nextDouble() * 2.0, 1.0,
                            angle, 0.1, 30 + RANDOM.nextInt(10)).size(4.5f)
                    : TeleportParticle.swirl(level, false, feet, 1.1 + RANDOM.nextDouble() * 0.4, 0.3, 0.2, 3.6 + RANDOM.nextDouble(), angle,
                            0.16, 32 + RANDOM.nextInt(10));
            add(mc, light.tint(c[0], c[1], c[2], 0.95f));
        }
    }

    // Una ráfaga: el silbido del viento y un puñado de hojas justo por donde va a pasar la cámara (las atraviesa al bajar: pasan
    // rozando el objetivo, que es lo que da la sensación de velocidad)
    private static void gust(Minecraft mc, Vec3 feet, float yaw, int t) {
        ui(SoundEvents.WIND_CHARGE_THROW, 0.75f + RANDOM.nextFloat() * 0.1f, 0.5f * strength);
        ui(SoundEvents.AZALEA_LEAVES_FALL, 1.1f, 0.7f * strength);
        ClientLevel level = mc.level;
        int leaves = count(mc, 34 * strength);
        for (int i = 0; i < leaves; i++) {
            Vec3 camera = cameraAt(feet, yaw, t + 3.0 + RANDOM.nextDouble() * 9.0);
            Vec3 offset = new Vec3(RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5).normalize()
                    .scale(1.1 + RANDOM.nextDouble() * 2.4);
            Vec3 velocity = new Vec3((RANDOM.nextDouble() - 0.5) * 0.12, 0.12 + RANDOM.nextDouble() * 0.22, (RANDOM.nextDouble() - 0.5) * 0.12);
            float[] c = leafColor(level, feet);
            add(mc, TeleportParticle.free(level, true, camera.add(offset), velocity, 0.0f, 18 + RANDOM.nextInt(10))
                    .tint(c[0], c[1], c[2], 1.0f));
        }
    }

    // ---- Las hojas y la luz en el mundo

    // Donde estaba: el viento se lo lleva. Las hojas suben girando y abriéndose, suben las luces y suena un remolino
    private static void departure(Minecraft mc, Vec3 pos, float power) {
        ClientLevel level = mc.level;
        double turn = RANDOM.nextBoolean() ? 0.3 : -0.3;
        int leaves = count(mc, 26 * power);
        for (int i = 0; i < leaves; i++) {
            float[] c = leafColor(level, pos);
            add(mc, TeleportParticle.swirl(level, true, pos, 0.3 + RANDOM.nextDouble() * 0.3, 2.0 + RANDOM.nextDouble() * 1.5,
                    RANDOM.nextDouble() * 1.6, 3.4 + RANDOM.nextDouble() * 2.2, RANDOM.nextDouble() * Math.PI * 2.0,
                    turn * (0.8 + RANDOM.nextDouble() * 0.4), 22 + RANDOM.nextInt(14)).tint(c[0], c[1], c[2], 1.0f));
        }
        int lights = count(mc, 16 * power);
        for (int i = 0; i < lights; i++) {
            float[] c = lightColor();
            add(mc, TeleportParticle.swirl(level, false, pos, 0.2 + RANDOM.nextDouble() * 0.3, 0.6 + RANDOM.nextDouble() * 0.6,
                    0.3 + RANDOM.nextDouble() * 1.4, 4.0 + RANDOM.nextDouble() * 1.5, RANDOM.nextDouble() * Math.PI * 2.0, turn * 0.7,
                    20 + RANDOM.nextInt(14)).tint(c[0], c[1], c[2], 0.95f));
        }
        if (power > 0.2f) {
            level.addParticle(ParticleTypes.SMALL_GUST, pos.x, pos.y + 1.0, pos.z, 0.0, 0.0, 0.0);
        }
        at(mc, pos.add(0.0, 1.0, 0.0), SoundEvents.BREEZE_WHIRL, 0.6f * power, 1.3f);
        at(mc, pos.add(0.0, 1.0, 0.0), SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f * power, 0.9f);
    }

    // Donde aparece: las hojas llegan girando desde arriba, se juntan en el sitio y, un instante después, estallan hacia fuera
    private static void arrival(Minecraft mc, Vec3 pos, float power) {
        ClientLevel level = mc.level;
        double turn = RANDOM.nextBoolean() ? 0.32 : -0.32;
        int leaves = count(mc, 22 * power);
        for (int i = 0; i < leaves; i++) {
            float[] c = leafColor(level, pos);
            add(mc, TeleportParticle.swirl(level, true, pos, 2.2 + RANDOM.nextDouble() * 0.8, 0.25, 2.8 + RANDOM.nextDouble() * 1.5,
                    0.2 + RANDOM.nextDouble() * 0.6, RANDOM.nextDouble() * Math.PI * 2.0, turn * (0.8 + RANDOM.nextDouble() * 0.4),
                    12 + RANDOM.nextInt(6)).tint(c[0], c[1], c[2], 1.0f));
        }
        int lights = count(mc, 12 * power);
        for (int i = 0; i < lights; i++) {
            float[] c = lightColor();
            add(mc, TeleportParticle.swirl(level, false, pos, 1.4 + RANDOM.nextDouble() * 0.5, 0.15, 2.4 + RANDOM.nextDouble(),
                    0.6 + RANDOM.nextDouble() * 0.8, RANDOM.nextDouble() * Math.PI * 2.0, turn, 14 + RANDOM.nextInt(6))
                    .tint(c[0], c[1], c[2], 0.95f));
        }
        at(mc, pos.add(0.0, 1.0, 0.0), SoundEvents.AZALEA_LEAVES_FALL, 0.9f * power, 1.0f);
        later(12, () -> burst(mc, pos, power));
    }

    // El estallido: un anillo de hojas y luces que sale disparado hacia fuera, un soplo de aire y unas campanillas
    private static void burst(Minecraft mc, Vec3 pos, float power) {
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        int leaves = count(mc, 26 * power);
        for (int i = 0; i < leaves; i++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2.0;
            double speed = 0.2 + RANDOM.nextDouble() * 0.24;
            Vec3 velocity = new Vec3(Math.cos(angle) * speed, 0.04 + RANDOM.nextDouble() * 0.12, Math.sin(angle) * speed);
            float[] c = leafColor(level, pos);
            add(mc, TeleportParticle.free(level, true, pos.add(0.0, 0.4 + RANDOM.nextDouble() * 0.8, 0.0), velocity, 0.004f,
                    26 + RANDOM.nextInt(16)).tint(c[0], c[1], c[2], 1.0f));
        }
        int lights = count(mc, 14 * power);
        for (int i = 0; i < lights; i++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2.0;
            double speed = 0.08 + RANDOM.nextDouble() * 0.14;
            Vec3 velocity = new Vec3(Math.cos(angle) * speed, 0.05 + RANDOM.nextDouble() * 0.1, Math.sin(angle) * speed);
            float[] c = lightColor();
            add(mc, TeleportParticle.free(level, false, pos.add(0.0, 0.5 + RANDOM.nextDouble(), 0.0), velocity, -0.002f,
                    20 + RANDOM.nextInt(12)).tint(c[0], c[1], c[2], 0.95f));
        }
        if (power > 0.2f) {
            for (int i = 0; i < 3; i++) {
                double angle = i * Math.PI * 2.0 / 3.0 + RANDOM.nextDouble();
                level.addParticle(ParticleTypes.SMALL_GUST, pos.x + Math.cos(angle) * 0.8, pos.y + 0.5, pos.z + Math.sin(angle) * 0.8,
                        0.0, 0.0, 0.0);
            }
        }
        at(mc, pos.add(0.0, 1.0, 0.0), SoundEvents.WIND_CHARGE_BURST.value(), 0.3f * power, 1.35f);
        at(mc, pos.add(0.0, 1.0, 0.0), SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f * power, 1.25f);
        at(mc, pos.add(0.0, 1.0, 0.0), SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f * power, 1.7f);
    }

    // El color de una hoja: casi todas del verde de las hojas de ese bioma, algunas verde claro y alguna dorada (lo mágico)
    private static float[] leafColor(ClientLevel level, Vec3 pos) {
        float pick = RANDOM.nextFloat();
        int rgb;
        if (pick < 0.16f) {
            rgb = 0xE2BE52;
        } else if (pick < 0.30f) {
            rgb = 0xA6D46A;
        } else {
            rgb = BiomeColors.getAverageFoliageColor(level, BlockPos.containing(pos));
        }
        float shade = 0.85f + RANDOM.nextFloat() * 0.3f;
        return new float[] { Math.min(1.0f, (rgb >> 16 & 255) / 255.0f * shade), Math.min(1.0f, (rgb >> 8 & 255) / 255.0f * shade),
                Math.min(1.0f, (rgb & 255) / 255.0f * shade) };
    }

    // Las luces: de blanco cálido a dorado
    private static float[] lightColor() {
        float gold = RANDOM.nextFloat();
        return new float[] { 1.0f, 0.88f + 0.12f * (1.0f - gold), 0.55f + 0.4f * (1.0f - gold) };
    }

    // Cuántas partículas: lo pedido, menos si en las opciones de vídeo están reducidas o al mínimo
    private static int count(Minecraft mc, double wanted) {
        double factor = switch (mc.options.particles().get()) {
            case ALL -> 1.0;
            case DECREASED -> 0.5;
            case MINIMAL -> 0.2;
        };
        return (int) Math.round(wanted * factor);
    }

    private static void add(Minecraft mc, TeleportParticle particle) {
        mc.particleEngine.add(particle);
    }

    // Hacia dónde sopla el viento en la pantalla: si el salto te llevó hacia tu derecha, el mundo "pasa" hacia la izquierda
    private static int windSide(LocalPlayer player, TeleportPayload payload) {
        if (payload.has(TeleportPayload.OTHER_WORLD)) {
            return 1;
        }
        Vec3 move = payload.to().subtract(payload.from());
        float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
        double right = move.x * -Math.cos(yawRad) + move.z * -Math.sin(yawRad);
        return right > 0.5 ? -1 : 1;
    }

    // ---- Sonidos (todos del propio Minecraft)
    private static void ui(SoundEvent sound, float pitch, float volume) {
        if (volume > 0.01f) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
        }
    }

    private static void at(Minecraft mc, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        if (volume > 0.01f) {
            mc.level.playLocalSound(pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch, false);
        }
    }

    private static void startWind(Minecraft mc, float volume) {
        if (wind == null || wind.isStopped()) {
            wind = new WindLoop();
            mc.getSoundManager().play(wind);
        }
        wind.target = volume;
    }

    private static void fadeWind() {
        if (wind != null) {
            wind.target = 0.0f;
        }
    }

    // El viento de fondo mientras dura el velo y el vuelo: el silbido de volar con élitros, más grave, que sube y baja suave
    private static final class WindLoop extends AbstractTickableSoundInstance {
        float target;

        WindLoop() {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0.0f;
            pitch = 0.75f;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume += (target - volume) * 0.1f;
            if (target <= 0.0f && volume < 0.005f) {
                stop();
            }
        }
    }

    private static final class Later {
        int ticks;
        final Runnable action;

        Later(int ticks, Runnable action) {
            this.ticks = ticks;
            this.action = action;
        }
    }

    private static void later(int ticks, Runnable action) {
        LATER.add(new Later(ticks, action));
    }

    // ---- La pantalla: el velo, el destello, las rayas de viento y las hojas
    @SubscribeEvent
    static void onGui(RenderGuiEvent.Post event) {
        if (veilTicks < 0 && flashTicks < 0) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double wash = 0.0;
        double edges = 0.0;
        double windAmount = 0.0;
        if (veilTicks >= 0) {
            // entra de golpe (tapa el salto) y se queda; al abrirse, el centro se aclara antes que los bordes
            double cover = 1.0;
            if (openTicks >= 0) {
                double s = Mth.clamp((openTicks + partial) / OPEN_TICKS, 0.0, 1.0);
                wash = cover * Math.pow(1.0 - s, 1.7);
                edges = cover * Math.pow(1.0 - s, 0.6) * 0.9;
                windAmount = cover * (1.0 - s);
            } else {
                wash = cover;
                edges = cover * 0.6;
                windAmount = cover;
            }
            // (el velo tiene que tapar aunque la intensidad sea baja: solo se hace algo más transparente)
            wash *= 0.97 * (0.6 + 0.4 * strength);
        }
        if (flashTicks >= 0) {
            double t = flashTicks + partial;
            double envelope = t < 2.0 ? t / 2.0 : Math.pow(1.0 - Mth.clamp((t - 2.0) / (FLASH_TICKS - 2.0), 0.0, 1.0), 2.0);
            edges = Math.max(edges, envelope * 0.85);
            wash = Math.max(wash, envelope * envelope * 0.25 * strength);
            windAmount = Math.max(windAmount, envelope * 0.9);
        }
        TeleportVeil.draw(event.getGuiGraphics(), wash, edges * strength, windAmount * strength, clock + partial, windDirection);
    }

    // El tirón de la vista en el destello (se abre un poco y vuelve) y al abrirse el velo en tu propia vista
    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        if (CinematicDirector.blocking()) {
            return;
        }
        double kick = 0.0;
        if (flashTicks >= 0) {
            double t = flashTicks + event.getPartialTick();
            kick = t < 3.0 ? t / 3.0 : Math.exp(-(t - 3.0) / 4.0);
        } else if (openTicks >= 0 && !flying) {
            kick = 1.0 - Mth.clamp((openTicks + event.getPartialTick()) / OPEN_TICKS, 0.0, 1.0);
        }
        if (kick > 0.0) {
            event.setFOV(event.getFOV() * (1.0 + 0.09 * strength * kick));
        }
    }

    // Al salir del mundo se olvida todo
    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        waiting = null;
        veilTicks = -1;
        openTicks = -1;
        flashTicks = -1;
        flying = false;
        holdPos = null;
        LATER.clear();
        fadeWind();
        wind = null;
    }

    // ---- Para la prueba de desarrollo (DevTeleportTest): el último aviso que llegó y en qué fase está el efecto
    static TeleportPayload lastPayload;

    static String phase() {
        if (flying) {
            return "VUELO";
        }
        if (veilTicks >= 0 && openTicks < 0) {
            return "VELO";
        }
        if (openTicks >= 0) {
            return "ABRIENDO";
        }
        if (flashTicks >= 0) {
            return "DESTELLO";
        }
        return waiting != null ? "ESPERANDO" : "NADA";
    }
}
