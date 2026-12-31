package com.comfyghoster.comfysatmosphere.sky;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

// EVENTOS LUNARES: noches especiales que tienen que ver con la luna. Van aparte de los eventos del cielo (SkyEvents: lluvias de meteoros,
// auroras intensas...) porque más adelante otros mods Comfy's podrán reaccionar a ellos (más monstruos, otra música...).
//
// Cada noche se decide con el número de la noche (día del mundo), no al azar: así, en multijugador, todos ven lo mismo sin mandar nada
// por la red. Para añadir otro evento: un valor más en Event y su regla en pick().
//
// LUNA DE SANGRE (la primera): alguna noche (~1 de cada 11, más probable con luna llena, nunca dos seguidas). Al anochecer el cielo y la
// niebla se van tiñendo de rojo oscuro, la luna se ve roja con un halo rojo grande, las estrellas más tenues y rojizas y no hay auroras.
// Al amanecer se va. Con lluvia el rojo sigue, pero más apagado. Por ahora solo se ve (cliente)
//
// LUNA ZOMBIE (2026-12-26): NO se decide aquí. Es un evento de JUEGO (más zombis, hordas...) y lo decide Comfy's Scary Monsters en el
// servidor, con la semilla del mundo; aquí solo se pregunta (ScaryMonstersBridge, opcional) y se DIBUJA: luna verde grande con halo
// verde, cielo y niebla de un verde grisáceo apagado, estrellas tenues y sin auroras. Sin Scary Monsters no sale nunca. Scary Monsters
// copia la regla de la luna de sangre (MoonRules) para que no caigan las dos la misma noche: si se cambia bloodRaw o pick, hay que
// cambiarlo también allí
@EventBusSubscriber(modid = com.comfyghoster.comfysatmosphere.ComfysAtmosphere.MODID, value = Dist.CLIENT)
public final class LunarEvents {
    // Cada evento define el COLOR de la luna (r, g, b: se multiplica por su gris) y el de su HALO (r, g, b y fuerza, 0 = sin halo). Los
    // que aún no salen (azul, cosecha, verde) quedan preparados para cuando tengan su regla en pick()
    public enum Event {
        NONE(1.0f, 1.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f),
        BLOOD_MOON(1.0f, 0.22f, 0.16f, 0.95f, 0.08f, 0.04f, 1.0f, 1.7f),
        BLUE_MOON(0.6f, 0.78f, 1.0f, 0.3f, 0.55f, 1.0f, 0.6f, 1.4f),
        HARVEST_MOON(1.0f, 0.78f, 0.38f, 1.0f, 0.6f, 0.15f, 0.6f, 1.5f),
        GREEN_MOON(0.6f, 1.0f, 0.6f, 0.25f, 0.9f, 0.35f, 0.6f, 1.4f),
        // Verde enfermizo (algo amarillento), con un halo verde grande y apagado
        ZOMBIE_MOON(0.62f, 1.0f, 0.45f, 0.38f, 0.85f, 0.22f, 0.9f, 1.6f);

        final float moonR;
        final float moonG;
        final float moonB;
        final float haloR;
        final float haloG;
        final float haloB;
        final float halo;
        // Lo grande que se ve la luna (1 = normal)
        final float size;

        Event(float moonR, float moonG, float moonB, float haloR, float haloG, float haloB, float halo, float size) {
            this.size = size;
            this.moonR = moonR;
            this.moonG = moonG;
            this.moonB = moonB;
            this.haloR = haloR;
            this.haloG = haloG;
            this.haloB = haloB;
            this.halo = halo;
        }
    }

    // API: el color de la luna esta noche (r, g, b), la fuerza de su halo y su tamaño (1 = normal) (la luna de sangre, según su opción de fuerza)
    public static float[] moonColor(Level level) {
        Event e = current(level);
        float s = e == Event.BLOOD_MOON ? Config.BLOOD_MOON_STRENGTH.get().floatValue()
                : e == Event.ZOMBIE_MOON ? Config.ZOMBIE_MOON_STRENGTH.get().floatValue() : 1.0f;
        return new float[] { 1.0f + (e.moonR - 1.0f) * s, 1.0f + (e.moonG - 1.0f) * s, 1.0f + (e.moonB - 1.0f) * s, e.halo * s,
                1.0f + (e.size - 1.0f) * s };
    }

    // API: el color del halo de la luna esta noche
    public static float[] moonHalo(Level level) {
        Event e = current(level);
        return new float[] { e.haloR, e.haloG, e.haloB };
    }

    // Para las pruebas: fuerza un evento (null = lo normal)
    public static Event forced;

    private LunarEvents() {
    }

    // El número de la noche: cambia a mediodía, así toda la noche (de 12000 a 24000 y de 0 a 6000 del día siguiente) es la misma
    static long nightIndex(Level level) {
        return Math.floorDiv(level.getDayTime() - 6000L, 24000L);
    }

    static double hash(long n, long salt) {
        long h = n * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    private static boolean bloodRaw(long night, int moonPhase) {
        // Luna llena (fase 0): 1 de cada 5; las demás: 1 de cada 14
        double chance = moonPhase == 0 ? 0.2 : 0.07;
        return night > 0 && hash(night, 0x5A9E) < chance;
    }

    private static Event pick(Level level) {
        // La luna zombie la decide Scary Monsters (y ya evita las noches de luna de sangre)
        if (Config.ZOMBIE_MOON_VISUALS.get() && ScaryMonstersBridge.isZombieMoon(level)) {
            return Event.ZOMBIE_MOON;
        }
        long night = nightIndex(level);
        // (la fase de la luna de esa noche y de la anterior)
        int phase = (int) Math.floorMod(night, 8L);
        int previousPhase = (int) Math.floorMod(night - 1, 8L);
        if (Config.BLOOD_MOON.get() && bloodRaw(night, phase) && !bloodRaw(night - 1, previousPhase)) {
            return Event.BLOOD_MOON;
        }
        return Event.NONE;
    }

    // API: el evento lunar de esta noche (aunque aún sea de día: lo que tocará al anochecer)
    public static Event current(Level level) {
        if (level == null || level.dimensionType().hasFixedTime()) {
            return Event.NONE;
        }
        if (forced != null) {
            return forced;
        }
        return pick(level);
    }

    public static boolean isBloodMoon(Level level) {
        return current(level) == Event.BLOOD_MOON;
    }

    // Lo de noche que es (0 de día, 1 de noche cerrada), suave al anochecer y al amanecer
    public static float nightAmount(Level level, float partial) {
        float angle = level.getTimeOfDay(partial);
        float sun = (float) Math.cos(angle * Math.PI * 2.0);
        return clamp01((0.15f - sun) / 0.4f);
    }

    // API: cuánto se nota ahora la luna de sangre (0 a 1), con su entrada y salida suave
    public static float bloodMoonAmount(Level level, float partial) {
        if (!isBloodMoon(level)) {
            return 0.0f;
        }
        return nightAmount(level, partial) * Config.BLOOD_MOON_STRENGTH.get().floatValue();
    }

    // API: cuánto se nota ahora la luna zombie (0 a 1), con su entrada y salida suave
    public static float zombieMoonAmount(Level level, float partial) {
        if (current(level) != Event.ZOMBIE_MOON) {
            return 0.0f;
        }
        return nightAmount(level, partial) * Config.ZOMBIE_MOON_STRENGTH.get().floatValue();
    }

    // API: cuánto apaga el evento lunar las estrellas y las auroras (la luna de sangre o la zombie: la que haya)
    public static float eventAmount(Level level, float partial) {
        return Math.max(bloodMoonAmount(level, partial), zombieMoonAmount(level, partial));
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    // El cielo (lo llama ClientLevelMixin después del tinte del bioma): hacia un rojo oscuro
    public static Vec3 tintSky(Level level, Vec3 sky) {
        // (con un shaderpack de Iris, como la niebla: el color lo pone él)
        if (com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse()) {
            return sky;
        }
        float z = zombieMoonAmount(level, partial());
        if (z > 0.001f) {
            // Luna zombie: un verde grisáceo apagado, como de niebla de pantano
            float rain = level.getRainLevel(partial());
            z *= 0.8f * (1.0f - 0.35f * rain);
            return new Vec3(sky.x + (0.11 - sky.x) * z, sky.y + (0.16 - sky.y) * z, sky.z + (0.1 - sky.z) * z);
        }
        float k = bloodMoonAmount(level, partial());
        if (k <= 0.001f) {
            return sky;
        }
        float rain = level.getRainLevel(partial());
        k *= 1.0f - 0.4f * rain;
        double r = 0.34 - 0.12 * rain;
        double g = 0.035;
        double b = 0.03;
        return new Vec3(sky.x + (r - sky.x) * k * 0.85, sky.y + (g - sky.y) * k * 0.85, sky.z + (b - sky.z) * k * 0.85);
    }

    // La niebla: también roja (después de los tintes de bioma de AtmosphereFog)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onFogColor(ViewportEvent.ComputeFogColor event) {
        Level level = Minecraft.getInstance().level;
        if (level == null || com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse()) {
            return;
        }
        float z = zombieMoonAmount(level, partial());
        if (z > 0.001f) {
            // Luna zombie: niebla verde grisácea y apagada
            z *= 0.8f * (1.0f - 0.35f * level.getRainLevel(partial()));
            event.setRed(event.getRed() + (0.12f - event.getRed()) * z);
            event.setGreen(event.getGreen() + (0.17f - event.getGreen()) * z);
            event.setBlue(event.getBlue() + (0.11f - event.getBlue()) * z);
            return;
        }
        float k = bloodMoonAmount(level, partial());
        if (k <= 0.001f) {
            return;
        }
        float rain = level.getRainLevel(partial());
        k *= 0.85f * (1.0f - 0.4f * rain);
        float r = 0.3f - 0.1f * rain;
        event.setRed(event.getRed() + (r - event.getRed()) * k);
        event.setGreen(event.getGreen() + (0.04f - event.getGreen()) * k);
        event.setBlue(event.getBlue() + (0.035f - event.getBlue()) * k);
    }
}
