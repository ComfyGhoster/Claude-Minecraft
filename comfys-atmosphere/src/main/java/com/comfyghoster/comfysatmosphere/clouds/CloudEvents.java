package com.comfyghoster.comfysatmosphere.clouds;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LOS EVENTOS DE NUBES (2026-12-25): de vez en cuando el cielo hace algo especial, y también se pueden llamar con el comando
// /atmosphere clouds event (ver CloudEventCommands):
// - CÍRCULO DESPEJADO (clear_circle): se abre un hueco redondo ENORME de cielo limpio (unos 320 bloques de radio, borde irregular)
//   centrado donde estabas al empezar, fijo en el mundo. Las nubes de dentro se APARTAN hacia fuera y se amontonan en el borde (un
//   "muro" de nubes más denso alrededor del hueco).
// - DESPEJADO COMPLETO (clear_sky): las nubes se encogen y se deshacen; solo quedan unas pocas, pequeñas y lejos.
// - CAMINO DESPEJADO (clear_path): una franja recta muy ancha (unos 160 bloques) de este a oeste, el recorrido del sol y de la luna,
//   pasando por encima de ti hasta el horizonte; las nubes se apartan a los dos lados y se apilan en sus orillas.
// Cada evento entra poco a poco (30 s: se ve cómo las nubes se abren), dura unos minutos y luego las nubes vuelven a rellenar el hueco.
// NO ES TRANSPARENCIA: se hace en el propio campo de las nubes (CloudField.column, de donde salen los cubitos, el mapa del pixel art y
// del realista y las sombras): ahí se deforma el sitio de donde sale cada nube (empujadas hacia fuera) y se sube la cobertura del borde.
// Es SOLO VISUAL y de cada jugador (los comandos son del cliente).
public final class CloudEvents {
    public enum Type {
        CLEAR_CIRCLE("clear_circle"),
        CLEAR_SKY("clear_sky"),
        CLEAR_PATH("clear_path");

        public final String id;

        Type(String id) {
            this.id = id;
        }
    }

    // La entrada y la salida (ticks): 30 segundos
    private static final int FADE = 600;
    static final float RADIUS = 320.0f;
    static final float HALF_WIDTH = 80.0f;

    private static volatile Type type;
    private static volatile double centerX;
    private static volatile double centerZ;
    // En ticks del juego (getGameTime): se para con la pausa, como las nubes
    private static long start;
    private static long length;
    private static boolean random;
    private static long lastRandomDay = Long.MIN_VALUE;
    // La fuerza de este momento (0 a 1), calculada una vez por fotograma
    private static volatile float strength;

    private CloudEvents() {
    }

    public static Type active() {
        return strength > 0.0f || type != null && length > 0 ? type : null;
    }

    public static float strength() {
        return strength;
    }

    // Segundos que le quedan (contando la salida), o 0
    public static int secondsLeft(ClientLevel level) {
        if (type == null) {
            return 0;
        }
        return (int) Math.max(0L, (start + length - level.getGameTime()) / 20L);
    }

    public static boolean isRandom() {
        return random;
    }

    // Empieza un evento en (x, z) que dura esos segundos (contando la entrada y la salida)
    public static void start(ClientLevel level, Type t, double x, double z, int seconds, boolean byChance) {
        type = t;
        centerX = x;
        centerZ = z;
        start = level.getGameTime();
        length = Math.max(2L * FADE + 20L, seconds * 20L);
        random = byChance;
    }

    // Lo termina (se va suave desde donde esté: si aún entraba, sale desde ese punto)
    public static boolean stop(ClientLevel level) {
        if (type == null) {
            return false;
        }
        long now = level.getGameTime();
        float s = envelope(now);
        // (la salida empieza ya, desde la fuerza que tenga ahora: entrada ya completa y le queda s * FADE de salida)
        start = now - FADE;
        length = FADE + Math.max(1L, (long) (s * FADE));
        return true;
    }

    public static void clear() {
        type = null;
        strength = 0.0f;
        length = 0;
    }

    private static float envelope(long now) {
        long e = now - start;
        if (type == null || e < 0 || e >= length) {
            return 0.0f;
        }
        float in = Mth.clamp(e / (float) FADE, 0.0f, 1.0f);
        float out = Mth.clamp((length - e) / (float) FADE, 0.0f, 1.0f);
        float s = Math.min(in, out);
        return s * s * (3.0f - 2.0f * s);
    }

    // Una vez por tick: la fuerza, el final y los eventos al azar
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        long now = level.getGameTime();
        if (type != null && now - start >= length) {
            clear();
        }
        maybeRandom(mc, level);
    }

    // Una vez por fotograma (antes de dibujar las nubes)
    static void frame(ClientLevel level, float partialTick) {
        float s = envelope(level.getGameTime());
        if (type != null) {
            long e = level.getGameTime() - start;
            // (entre ticks, suave)
            float next = envelope(level.getGameTime() + 1);
            s = Mth.lerp(partialTick, s, next);
            if (e < 0) {
                s = 0.0f;
            }
        }
        strength = s;
    }

    // AL AZAR: cada día del juego hay una pequeña probabilidad (opción cloudEventChance) de que en algún momento, con buen tiempo, ocurra
    // uno. El día y el momento se deciden con el número del día (todos los jugadores del mundo lo ven el mismo día); el centro es donde estás
    private static void maybeRandom(Minecraft mc, ClientLevel level) {
        if (!Config.CLOUD_EVENTS.get() || type != null || mc.player == null) {
            return;
        }
        long dayTime = level.getDayTime();
        long day = Math.floorDiv(dayTime, 24000L);
        if (day == lastRandomDay) {
            return;
        }
        long h = mix(day * 0x9E3779B97F4A7C15L + 0x51ED_C10DL);
        float roll = (h >>> 40) / (float) (1L << 24);
        if (roll >= Config.CLOUD_EVENT_CHANCE.get().floatValue()) {
            lastRandomDay = day;
            return;
        }
        // A qué hora del día empieza (entre la mañana y la noche) y cuál toca
        long h2 = mix(h);
        long at = 1000L + (h2 >>> 33) % 17000L;
        if (Math.floorMod(dayTime, 24000L) < at) {
            return;
        }
        lastRandomDay = day;
        // Nunca con lluvia ni tormenta
        if (level.getRainLevel(1.0f) > 0.05f || level.getThunderLevel(1.0f) > 0.05f) {
            return;
        }
        Type[] all = Type.values();
        Type t = all[(int) ((h2 >>> 17) % all.length)];
        int seconds = 180 + (int) ((h2 >>> 5) % 181L);
        start(level, t, mc.player.getX(), mc.player.getZ(), seconds, true);
    }

    private static long mix(long h) {
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 32;
        return h;
    }

    // Los uniforms de los shaders de nubes: ClearEvent (centro respecto a la cámara, fuerza, tipo) y ClearInfo (radio, medio ancho)
    static void upload(ShaderInstance shader, Vec3 cam) {
        Type t = type;
        float s = strength;
        if (t == null || s <= 0.0f) {
            shader.safeGetUniform("ClearEvent").set(0.0f, 0.0f, 0.0f, 0.0f);
            return;
        }
        shader.safeGetUniform("ClearEvent").set((float) (centerX - cam.x), (float) (centerZ - cam.z), s, t.ordinal() + 1.0f);
        shader.safeGetUniform("ClearInfo").set(RADIUS, HALF_WIDTH, 0.0f, 0.0f);
    }

    // Una foto del evento para el hilo que construye las nubes, en coordenadas del CAMPO (mundo + viento: con el viento de ahora, así el
    // hueco sigue fijo en el mundo aunque el campo se mueva): {tipo + 1 (0 = ninguno), centro x, centro z, fuerza}, o null
    static double[] fieldSnapshot(double wind) {
        Type t = type;
        float s = strength;
        if (t == null || s <= 0.0f) {
            return null;
        }
        return new double[] { t.ordinal() + 1.0, centerX + wind, centerZ, s };
    }
}
