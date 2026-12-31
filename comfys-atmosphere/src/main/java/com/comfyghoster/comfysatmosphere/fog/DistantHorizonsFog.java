package com.comfyghoster.comfysatmosphere.fog;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// DISTANT HORIZONS (por reflexión: no es obligatorio). Con él, más allá de tu distancia de renderizado se dibuja el terreno lejano en baja
// resolución (los LOD). Antes la niebla de Atmosphere acababa en el borde de tus chunks (para tapar el corte del mundo), y detrás los LOD
// salían con la niebla de Distant Horizons, con otras distancias: se veía una pared de bruma a media distancia y el paisaje lejano limpio.
// Ahora, con Distant Horizons dibujando, la niebla se mide sobre SU distancia (los LOD ya tapan el borde de los chunks) y se le pasan a él
// los mismos inicio y final, en línea recta y con el color de la niebla del mundo: las dos nieblas son una sola
public final class DistantHorizonsFog {
    private static boolean tried;
    private static Object graphics;
    private static Object farFog;
    private static Object fog;
    private static Object rendering;
    private static Object distance;
    private static Method getValue;
    private static Method setValue;
    private static float lastStart = -1.0f;
    private static float lastEnd = -1.0f;
    private static boolean configured;

    private DistantHorizonsFog() {
    }

    private static void load() {
        if (tried) {
            return;
        }
        if (!ModList.get().isLoaded("distanthorizons")) {
            tried = true;
            return;
        }
        try {
            Class<?> delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
            Object configs = delayed.getField("configs").get(null);
            if (configs == null) {
                // (Distant Horizons aún no ha arrancado su API: se vuelve a mirar en el siguiente fotograma)
                return;
            }
            tried = true;
            graphics = configs.getClass().getMethod("graphics").invoke(configs);
            fog = graphics.getClass().getMethod("fog").invoke(graphics);
            farFog = fog.getClass().getMethod("farFog").invoke(fog);
            Class<?> value = Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue");
            getValue = value.getMethod("getValue");
            setValue = value.getMethod("setValue", Object.class);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            tried = true;
            graphics = null;
        }
    }

    private static Object entry(Object group, String name) throws ReflectiveOperationException {
        Method m = group.getClass().getMethod(name);
        m.setAccessible(true);
        return m.invoke(group);
    }

    // La distancia en bloques hasta donde dibuja Distant Horizons, o 0 si no está o no dibuja
    public static float lodDistance() {
        load();
        if (graphics == null) {
            return 0.0f;
        }
        try {
            // (dónde está cada opción se busca una vez; su valor se lee en cada fotograma)
            if (rendering == null) {
                rendering = entry(graphics, "renderingEnabled");
                distance = entry(graphics, "chunkRenderDistance");
            }
            if (!Boolean.TRUE.equals(getValue.invoke(rendering))) {
                return 0.0f;
            }
            Object chunks = getValue.invoke(distance);
            return chunks instanceof Integer n ? n * 16.0f : 0.0f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            graphics = null;
            return 0.0f;
        }
    }

    // Pasa a Distant Horizons el inicio y el final de la niebla (en bloques), si han cambiado
    public static void apply(float start, float end, float lod) {
        if (graphics == null || lod <= 0.0f) {
            return;
        }
        float s = Math.max(0.0f, start / lod);
        float e = Math.max(s + 0.01f, end / lod);
        if (configured && Math.abs(s - lastStart) < 0.005f && Math.abs(e - lastEnd) < 0.005f) {
            return;
        }
        try {
            if (!configured) {
                Class<?> falloff = Class.forName("com.seibel.distanthorizons.api.enums.rendering.EDhApiFogFalloff");
                Class<?> color = Class.forName("com.seibel.distanthorizons.api.enums.rendering.EDhApiFogColorMode");
                setValue.invoke(entry(farFog, "farFogFalloff"), enumValue(falloff, "LINEAR"));
                setValue.invoke(entry(farFog, "farFogMinThickness"), 0.0f);
                setValue.invoke(entry(farFog, "farFogMaxThickness"), 1.0f);
                setValue.invoke(entry(fog, "color"), enumValue(color, "USE_WORLD_FOG_COLOR"));
                setValue.invoke(entry(fog, "enableDhFog"), true);
                // (la niebla del terreno cercano la pone Atmosphere: que Distant Horizons no la quite)
                setValue.invoke(entry(fog, "enableVanillaFog"), true);
                configured = true;
            }
            setValue.invoke(entry(farFog, "farFogStartDistance"), s);
            setValue.invoke(entry(farFog, "farFogEndDistance"), e);
            lastStart = s;
            lastEnd = e;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            graphics = null;
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Object enumValue(Class<?> type, String name) {
        return Enum.valueOf((Class) type, name);
    }
}
