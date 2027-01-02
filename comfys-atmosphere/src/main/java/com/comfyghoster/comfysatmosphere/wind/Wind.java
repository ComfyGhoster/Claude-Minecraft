package com.comfyghoster.comfysatmosphere.wind;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// EL VIENTO de Comfy's Atmosphere: un único estado de viento para todo el mundo (dirección, fuerza, ráfagas y eventos) que usan las
// plantas que se mecen (WindShader) y los efectos (WindEffects: hojas, pétalos, polvo y el sonido).
//
// Es DETERMINISTA: todo sale del tiempo del mundo (gameTime, que el servidor ya manda a cada jugador) y de la dimensión, con funciones de
// ruido. Así en multijugador todos ven exactamente el mismo viento SIN mandar nada por la red. No guarda estado: se puede preguntar desde
// cualquier sitio y cualquier hilo
public final class Wind {
    // Los eventos de viento (ver event)
    public enum Event {
        NONE, GALE, WARM_BREEZE
    }

    // Un remolino: dónde está (x, z en el mundo), su radio en bloques y su fuerza ahora mismo (0 a 1)
    public record Whirlwind(double x, double z, float radius, float strength) {
    }

    // Cada cuánto puede cambiar el evento (ticks: 1 minuto) y cuánto tardan en entrar y salir
    private static final int EVENT_SLOT = 1200;
    private static final int EVENT_FADE = 200;
    // Los remolinos: una casilla de 96 bloques puede tener uno durante 30 s
    private static final int WHIRL_CELL = 96;
    private static final int WHIRL_SLOT = 600;

    private Wind() {
    }

    // El tiempo en segundos (gameTime da la vuelta cada ~33 horas de juego para no perder precisión en los float)
    static double seconds(Level level, float partial) {
        return ((level.getGameTime() % 2_400_000L) + partial) / 20.0;
    }

    // La opción windEvents (en un servidor, donde no hay config de cliente, siempre activa)
    private static boolean eventsOn() {
        try {
            return Config.WIND_EVENTS.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static int seed(Level level) {
        return level.dimension().location().hashCode();
    }

    // ---- Ruido determinista ----

    static double hash(long a, long b, long c) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    // Ruido suave en 1D (0 a 1)
    static double noise(double x, int seed) {
        long i = (long) Math.floor(x);
        double f = x - i;
        f = f * f * (3.0 - 2.0 * f);
        return Mth.lerp(f, hash(i, seed, 11), hash(i + 1, seed, 11));
    }

    // Ruido suave en 2D (0 a 1)
    static double noise2(double x, double y, int seed) {
        long ix = (long) Math.floor(x);
        long iy = (long) Math.floor(y);
        double fx = x - ix;
        double fy = y - iy;
        fx = fx * fx * (3.0 - 2.0 * fx);
        fy = fy * fy * (3.0 - 2.0 * fy);
        double a = hash(ix, iy, seed);
        double b = hash(ix + 1, iy, seed);
        double c = hash(ix, iy + 1, seed);
        double d = hash(ix + 1, iy + 1, seed);
        return Mth.lerp(fy, Mth.lerp(fx, a, b), Mth.lerp(fx, c, d));
    }

    // ---- La dirección y la fuerza de fondo ----

    // Hacia dónde sopla (ángulo en radianes en el plano x-z): gira muy despacio (minutos), con algún cambio más rápido
    static double angle(Level level, float partial) {
        if (!Double.isNaN(forcedAngle)) {
            return forcedAngle;
        }
        double t = seconds(level, partial);
        int s = seed(level);
        return (s & 0xFFFF) * 0.0001 + noise(t / 900.0, s) * Math.PI * 3.0 + Math.sin(t / 2100.0) * 0.8;
    }

    public static Vec3 direction(Level level, float partial) {
        double a = angle(level, partial);
        return new Vec3(Math.cos(a), 0.0, Math.sin(a));
    }

    // La fuerza de fondo (sin ráfagas ni altura): brisa suave casi siempre, más con lluvia y tormenta, y según el evento
    public static float baseStrength(Level level, float partial) {
        if (!Float.isNaN(forcedStrength)) {
            return forcedStrength;
        }
        double t = seconds(level, partial);
        int s = seed(level);
        double calm = 0.18 + 0.3 * noise(t / 420.0, s + 7) + 0.08 * noise(t / 37.0, s + 9);
        calm += level.getRainLevel(partial) * 0.3 + level.getThunderLevel(partial) * 0.4;
        Event event = event(level);
        float amount = eventAmount(level, partial);
        if (event == Event.GALE) {
            calm = Mth.lerp(amount, calm, Math.max(calm, 1.0) + 0.25);
        } else if (event == Event.WARM_BREEZE) {
            calm = Mth.lerp(amount, calm, 0.3);
        }
        return (float) Mth.clamp(calm, 0.0, 1.5);
    }

    // Las ráfagas en un sitio (0 a 1): manchas de ruido que AVANZAN en la dirección del viento (se ven pasar por la hierba como olas)
    public static float gustAt(Level level, double x, double z, float partial) {
        double a = angle(level, partial);
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        double along = x * cos + z * sin;
        double across = -x * sin + z * cos;
        double t = seconds(level, partial);
        float base = baseStrength(level, partial);
        double n = noise2(across / 20.0, along / 12.0 - t * (0.6 + base), seed(level) + 3);
        return (float) n;
    }

    // La fuerza en un punto: la de fondo, las ráfagas y la altura (más arriba, más viento: hasta +60 % a 120 bloques sobre el mar)
    public static float strength(Level level, Vec3 pos, float partial) {
        float base = baseStrength(level, partial);
        float gust = gustAt(level, pos.x, pos.z, partial);
        float height = 1.0f + Mth.clamp((float) (pos.y - level.getSeaLevel()) / 200.0f, 0.0f, 0.6f);
        return Mth.clamp(base * (0.6f + 0.8f * gust) * height, 0.0f, 1.6f);
    }

    // ---- Eventos ----

    // El evento de este minuto: se decide con la casilla de tiempo, la dimensión y el clima (todos lo ven igual)
    // Solo para las pruebas (DevTests): fuerza un evento y un remolino
    public static Event forced;
    public static Vec3 forcedWhirl;
    public static double forcedAngle = Double.NaN;
    public static float forcedStrength = Float.NaN;

    public static Event event(Level level) {
        if (forced != null) {
            return forced;
        }
        if (!eventsOn() || level.dimensionType().hasCeiling()) {
            return Event.NONE;
        }
        long slot = level.getGameTime() / EVENT_SLOT;
        // Los eventos duran varias casillas seguidas: se decide por bloques de 3 minutos
        long block = slot / 3;
        double r = hash(block, seed(level), 101);
        boolean rain = level.isRaining();
        double gale = rain ? 0.22 : 0.07;
        if (r < gale) {
            return Event.GALE;
        }
        long day = level.getDayTime() % 24000L;
        if (!rain && day < 12000L && r < gale + 0.12) {
            return Event.WARM_BREEZE;
        }
        return Event.NONE;
    }

    // Lo metido que está el evento (0 a 1): entra y sale suave en los bordes de su bloque de 3 minutos
    public static float eventAmount(Level level, float partial) {
        if (forced != null) {
            return forced == Event.NONE ? 0.0f : 1.0f;
        }
        if (event(level) == Event.NONE) {
            return 0.0f;
        }
        double inBlock = (level.getGameTime() % (EVENT_SLOT * 3L)) + partial;
        double edge = Math.min(inBlock, EVENT_SLOT * 3.0 - inBlock);
        return (float) Mth.clamp(edge / EVENT_FADE, 0.0, 1.0);
    }

    // Los remolinos cerca de (x, z), dentro de range bloques. Solo con tiempo seco y algo de viento; se desplazan con el viento
    public static List<Whirlwind> whirlwinds(Level level, double x, double z, double range, float partial) {
        List<Whirlwind> out = new ArrayList<>();
        if (forcedWhirl != null) {
            out.add(new Whirlwind(forcedWhirl.x, forcedWhirl.z, 4.0f, 1.0f));
        }
        // (ni bajo techo ni donde no hay cielo: Nether y End)
        if (!eventsOn() || level.isRaining() || level.dimensionType().hasCeiling() || !level.dimensionType().hasSkyLight()) {
            return out;
        }
        long slot = level.getGameTime() / WHIRL_SLOT;
        double inSlot = (level.getGameTime() % WHIRL_SLOT) + partial;
        float fade = (float) Mth.clamp(Math.min(inSlot, WHIRL_SLOT - inSlot) / 80.0, 0.0, 1.0);
        Vec3 dir = direction(level, partial);
        int s = seed(level);
        int cx0 = Mth.floor((x - range) / WHIRL_CELL);
        int cx1 = Mth.floor((x + range) / WHIRL_CELL);
        int cz0 = Mth.floor((z - range) / WHIRL_CELL);
        int cz1 = Mth.floor((z + range) / WHIRL_CELL);
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
                if (hash(key, slot, s + 55) > 0.12) {
                    continue;
                }
                double wx = (cx + 0.2 + 0.6 * hash(key, slot, s + 56)) * WHIRL_CELL + dir.x * inSlot * 0.08;
                double wz = (cz + 0.2 + 0.6 * hash(key, slot, s + 57)) * WHIRL_CELL + dir.z * inSlot * 0.08;
                if ((wx - x) * (wx - x) + (wz - z) * (wz - z) > range * range) {
                    continue;
                }
                float radius = (float) (2.5 + 2.5 * hash(key, slot, s + 58));
                out.add(new Whirlwind(wx, wz, radius, fade));
            }
        }
        return out;
    }
}
