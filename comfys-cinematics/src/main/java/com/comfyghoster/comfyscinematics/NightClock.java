package com.comfyghoster.comfyscinematics;

import java.lang.reflect.Field;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.util.Mth;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

// El reloj de la noche acelerada (solo en TU pantalla). El servidor ya ha saltado al amanecer; aquí la hora del cielo recorre ese salto en
// unos segundos, arrancando y frenando despacio, y acaba justo en la hora de verdad. Como todo el cielo sale de esa hora (sol, luna,
// estrellas, colores, luz del mundo, y las nubes y sombras de Comfy's Atmosphere), todo se mueve junto. Las nubes de Minecraft van aparte:
// las lleva el contador del dibujante del mundo. Lo usan los que duermen (SleepShot) y los que están despiertos
final class NightClock {
    // Un salto menor que esto (ticks del día) no se nota: no se hace nada
    static final long MIN_SKIP = 200L;
    // Más de un día y medio (otro mod): se ve solo la última parte
    private static final long MAX_SHOWN = 36000L;
    // Qué parte del recorrido se pasa acelerando y qué parte frenando (la frenada, larga: es cuando sale el sol)
    private static final double SPEED_UP = 0.28;
    private static final double SLOW_DOWN = 0.46;
    private static final int STEPS = 256;
    // El recorrido, ya sumado: qué parte de la noche ha pasado en cada momento
    private static final double[] CURVE = curve();

    private static ClientLevel level;
    private static long from;
    // La hora de verdad (la última que se sabe del servidor) y los ticks que han pasado desde entonces
    private static long real;
    private static long realTicks;
    private static long written;
    private static double ticks;
    private static double length;
    private static boolean held;
    // Lo que ya se han adelantado las nubes, en ticks del día
    private static double drifted;
    private static double driftRest;
    private static Field rendererTicks;
    private static boolean rendererResolved;

    private NightClock() {
    }

    private static double[] curve() {
        double[] sum = new double[STEPS + 1];
        for (int i = 1; i <= STEPS; i++) {
            double s = (i - 0.5) / STEPS;
            sum[i] = sum[i - 1] + HordeShot.smooth(s / SPEED_UP) * HordeShot.smooth((1.0 - s) / SLOW_DOWN);
        }
        for (int i = 1; i <= STEPS; i++) {
            sum[i] /= sum[STEPS];
        }
        return sum;
    }

    // Cuánto dura (ticks): una noche entera, unos 6 segundos; una siesta de tormenta (día y noche), algo más
    static int lengthFor(long skipped) {
        return (int) Mth.clamp(84.0 + skipped / 11500.0 * 36.0, 96.0, 140.0);
    }

    static boolean active() {
        return level != null;
    }

    // held = quieto en la hora de salida hasta release() (mientras la cámara va a su sitio, en negro)
    static void start(ClientLevel in, long fromTime, long toTime, int lengthTicks, boolean hold) {
        level = in;
        from = Math.max(fromTime, toTime - MAX_SHOWN);
        real = toTime;
        realTicks = 0L;
        ticks = 0.0;
        length = lengthTicks;
        held = hold;
        drifted = 0.0;
        written = from;
        in.setDayTime(from);
    }

    static void release() {
        held = false;
    }

    // Cada tick del juego (en pausa no cuenta)
    static void tick() {
        if (level == null) {
            return;
        }
        realTicks++;
        if (!held) {
            ticks++;
        }
    }

    // Cada fotograma, antes de dibujar
    static void frame(Minecraft mc, float partial) {
        if (level == null) {
            return;
        }
        if (mc.level != level) {
            level = null;
            return;
        }
        // ¿Llegó la hora del servidor? (Minecraft le suma 1 por tick a la que pusimos: cualquier otra cosa es un aviso suyo)
        long now = level.getDayTime();
        if (Math.abs(now - written) > 4L) {
            real = now;
            realTicks = 0L;
        }
        double t = held ? 0.0 : ticks + partial;
        if (t >= length) {
            finish();
            return;
        }
        double at = t / length * STEPS;
        int i = Math.min((int) at, STEPS - 1);
        double passed = (real + realTicks - from) * Mth.lerp(at - i, CURVE[i], CURVE[i + 1]);
        written = from + Math.round(passed);
        level.setDayTime(written);
        drift(mc, passed - drifted);
        drifted = passed;
        // (la luz del mundo se calcula una vez por tick: al amanecer iría a escalones)
        mc.gameRenderer.lightTexture().tick();
    }

    // Se acaba (o se corta): la hora de verdad
    static void finish() {
        if (level != null) {
            level.setDayTime(real + realTicks);
            level = null;
        }
    }

    // Las nubes corren lo que habrían corrido en ese tiempo. Con lluvia no: el mismo contador mueve las gotas y parecerían ruido
    private static void drift(Minecraft mc, double dayTicks) {
        if (AtmosphereCompat.driftClouds(dayTicks)) {
            return;
        }
        driftRest += dayTicks * (1.0 - level.getRainLevel(1.0f));
        int whole = (int) driftRest;
        if (whole <= 0) {
            return;
        }
        driftRest -= whole;
        if (!rendererResolved) {
            rendererResolved = true;
            try {
                rendererTicks = ObfuscationReflectionHelper.findField(LevelRenderer.class, "ticks");
            } catch (RuntimeException e) {
                ComfysCinematics.LOGGER.warn("Could not reach the cloud counter: clouds will not speed up while sleeping", e);
            }
        }
        if (rendererTicks != null) {
            try {
                rendererTicks.setInt(mc.levelRenderer, rendererTicks.getInt(mc.levelRenderer) + whole);
            } catch (IllegalAccessException e) {
                rendererTicks = null;
            }
        }
    }
}
