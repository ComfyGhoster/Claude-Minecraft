package com.comfyghoster.comfysatmosphere;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.electronwill.nightconfig.toml.TomlFormat;

import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

// MIGRACIÓN DE LA CONFIGURACIÓN (2026-12-22): las opciones se reordenaron en grupos con sentido (ver la cabecera de Config) y dos claves
// cambiaron de nombre (clouds.voxelClouds -> clouds.customClouds, smoothing.aaSharpen -> smoothing.sharpen). Para no perder lo que el
// jugador tenía puesto, la PRIMERA vez que arranca esta versión se lee el archivo viejo y se escribe en el formato nuevo, valor a valor.
//
// Tiene que ir ANTES de que NeoForge lea el archivo: al cargarlo, NeoForge "corrige" lo que no reconoce (borra las claves que ya no
// existen y pone las nuevas por defecto) y se perderían los valores. Por eso se llama desde el constructor del mod: NeoForge carga los
// archivos de configuración del cliente justo DESPUÉS de construir todos los mods.
//
// Cómo:
// 1) Si el archivo no existe, o ya está en el formato nuevo (no tiene ninguna clave vieja), no se hace nada.
// 2) Se guarda una copia intacta del viejo al lado (comfysatmosphere-client.toml.old-format.bak): nunca se borra.
// 3) Cada valor se copia a su sitio nuevo (MOVED); los que no se movieron se quedan en el mismo sitio.
// 4) Lo que hacía antes el estilo "Natural" con los presets Alto y Máximo (usaba en secreto el Turquesa) se deja escrito: Turquesa.
// 5) Las opciones que controla el preset y no estaban en el archivo (venía de una versión aún más vieja) reciben el valor de SU preset.
// 6) NeoForge completa el resto (comentarios y opciones nuevas por defecto) y se escribe el archivo.
public final class ConfigMigration {
    private static final String FILE = ComfysAtmosphere.MODID + "-client.toml";
    private static final String BACKUP = FILE + ".old-format.bak";

    // Ruta vieja -> ruta nueva (las que no salen aquí no cambian de sitio)
    private static final Map<String, String> MOVED = new LinkedHashMap<>();

    private static void move(String oldGroup, String newGroup, String... keys) {
        for (String key : keys) {
            MOVED.put(oldGroup + "." + key, newGroup + "." + key);
        }
    }

    static {
        move("presets", "color", "visualStyle", "colorTemperature", "saturation", "contrast", "brightness");
        move("cinematic", "color", "cinematicColor", "cinematicColorStrength", "vignette", "autoExposure", "autoExposureStrength");
        move("cinematic", "light", "sunRays", "sunRaysStrength", "volumetricLight", "volumetricLightStrength", "volumetricSteps", "bloom",
                "bloomStrength", "lightGlow", "lightGlowStrength", "lightGlowDistance", "coloredLight", "coloredLightStrength", "rimLight",
                "rimLightStrength");
        move("blur", "camera", "motionBlur", "motionBlurStrength");
        move("depth", "camera", "depthOfField", "depthOfFieldStrength", "depthOfFieldBlur", "depthOfFieldAuto", "depthOfFieldAdapt");
        move("depth", "shadow", "ambientOcclusion", "ambientOcclusionStrength", "colorBounce", "contactShadows", "contactShadowsStrength");
        move("depth", "outline", "outlines", "outlineStyle", "outlineLightColor", "outlineLightStrength", "outlineStrength",
                "outlineThickness", "outlineColor", "outlineSilhouettesOnly", "outlineDistance", "blockOutline", "blockOutlineColor",
                "blockOutlineAlpha", "blockOutlinePulse");
        MOVED.put("clouds.voxelClouds", "clouds.customClouds");
        MOVED.put("smoothing.aaSharpen", "smoothing.sharpen");
    }

    private ConfigMigration() {
    }

    // Desde el constructor del mod (antes de que NeoForge cargue el archivo)
    static void run() {
        try {
            migrate(FMLPaths.CONFIGDIR.get().resolve(FILE));
        } catch (IOException | RuntimeException e) {
            // (si algo sale mal, el archivo se queda como estaba y NeoForge hará lo de siempre)
            ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: could not migrate {} to the new format", FILE, e);
        }
    }

    // Migra el archivo "path" si está en el formato viejo. Devuelve los cambios hechos (vacío si no había nada que hacer). Es pública
    // para poder probarla con una COPIA del archivo de un jugador
    public static List<String> migrate(Path path) throws IOException {
        List<String> report = new ArrayList<>();
        if (!Files.isRegularFile(path)) {
            return report;
        }
        CommentedConfig old;
        try (Reader reader = Files.newBufferedReader(path)) {
            old = TomlFormat.instance().createParser().parse(reader);
        }
        Map<String, Object> values = new LinkedHashMap<>();
        flatten(old, "", values);
        if (!isOldFormat(values)) {
            return report;
        }
        Files.copy(path, path.resolveSibling(BACKUP), StandardCopyOption.REPLACE_EXISTING);

        CommentedConfig fresh = TomlFormat.newConfig(LinkedHashMap::new);
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String to = MOVED.getOrDefault(entry.getKey(), entry.getKey());
            fresh.set(to, entry.getValue());
            if (!to.equals(entry.getKey())) {
                report.add(entry.getKey() + " -> " + to + " = " + entry.getValue());
            }
        }
        String preset = String.valueOf(fresh.<Object>get("presets.graphicsPreset"));
        Config.GraphicsPreset graphics = parse(Config.GraphicsPreset.class, preset);
        // 4) Antes, "Natural" con Alto o Máximo se veía Turquesa: se escribe tal cual se veía
        if ("NATURAL".equals(String.valueOf(fresh.<Object>get("color.visualStyle")))
                && (graphics == Config.GraphicsPreset.HIGH || graphics == Config.GraphicsPreset.MAXIMUM)) {
            fresh.set("color.visualStyle", Config.VisualStyle.TURQUOISE.name());
            report.add("color.visualStyle: NATURAL -> TURQUOISE (what the " + graphics + " preset showed before)");
        }
        // 5) Las opciones del preset que no estaban en el archivo: el valor de su preset (no el por defecto, que es el de Medio)
        if (graphics != null) {
            forEachValue(Config.SPEC.getValues(), value -> {
                String key = String.join(".", value.getPath());
                Object want = GraphicsPresets.presetValue(value, graphics);
                if (want != null && !fresh.contains(key)) {
                    Object stored = want instanceof Enum<?> e ? e.name() : want;
                    fresh.set(key, stored);
                    report.add(key + " (missing) = " + stored + " (from the " + graphics + " preset)");
                }
            });
        }
        // 6) Comentarios, opciones nuevas por defecto y fuera lo que ya no existe
        Config.SPEC.correct(fresh, (action, pathParts, before, after) -> {
            if (!(after instanceof UnmodifiableConfig) && !(before instanceof UnmodifiableConfig)) {
                report.add(action + " " + String.join(".", pathParts) + ": " + before + " -> " + after);
            }
        });
        TomlFormat.instance().createWriter().write(fresh, path, WritingMode.REPLACE);
        ComfysAtmosphere.LOGGER.info("Comfy's Atmosphere: {} migrated to the new format ({} changes; the old file is kept as {})", FILE,
                report.size(), BACKUP);
        for (String line : report) {
            ComfysAtmosphere.LOGGER.debug("Comfy's Atmosphere: migration: {}", line);
        }
        return report;
    }

    // ¿Tiene alguna clave que solo existía en el formato viejo?
    private static boolean isOldFormat(Map<String, Object> values) {
        for (String key : values.keySet()) {
            if (MOVED.containsKey(key) || key.startsWith("cinematic.") || key.startsWith("blur.") || key.startsWith("depth.")) {
                return true;
            }
        }
        return false;
    }

    // Todas las opciones del archivo como "grupo.clave" -> valor
    private static void flatten(UnmodifiableConfig config, String prefix, Map<String, Object> out) {
        for (UnmodifiableConfig.Entry entry : config.entrySet()) {
            Object value = entry.getValue();
            String key = prefix + entry.getKey();
            if (value instanceof UnmodifiableConfig sub) {
                flatten(sub, key + ".", out);
            } else {
                out.put(key, value);
            }
        }
    }

    private static void forEachValue(UnmodifiableConfig values, java.util.function.Consumer<ModConfigSpec.ConfigValue<?>> action) {
        for (Object value : values.valueMap().values()) {
            if (value instanceof ModConfigSpec.ConfigValue<?> configValue) {
                action.accept(configValue);
            } else if (value instanceof UnmodifiableConfig sub) {
                forEachValue(sub, action);
            }
        }
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String name) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
