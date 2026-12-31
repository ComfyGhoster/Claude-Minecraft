package com.comfyghoster.comfysatmosphere;

import java.util.List;
import java.util.Objects;

import com.comfyghoster.comfysatmosphere.Config.GraphicsPreset;

import net.neoforged.neoforge.common.ModConfigSpec;

// PRESETS DE GRÁFICOS: cada preset fija las opciones que más cuestan al ordenador. Funciona así (se mira cada pocos ticks):
// - Si eliges otro preset (en la pantalla de ajustes o en el archivo), se ponen sus valores en esas opciones (y se ven en los ajustes).
// - Si después cambias a mano una de esas opciones, el preset pasa solo a "Personalizado" (CUSTOM): tus cambios se respetan.
// Los presets son SOLO de rendimiento: las fuerzas (de las sombras, del bloom, de los colores...) y los estilos (visual, del agua, de las
// nubes) no los tocan, son de gusto. Los valores por defecto de Config son los del preset MEDIO: un jugador nuevo empieza en Medio
public final class GraphicsPresets {
    // Una opción y su valor en cada preset (rendimiento, medio, alto, máximo). MEDIO = el valor por defecto de Config
    private record Setting<T>(ModConfigSpec.ConfigValue<T> value, T performance, T medium, T high, T maximum) {
        // Sin valor propio para "Máximo": igual que "Alto"
        Setting(ModConfigSpec.ConfigValue<T> value, T performance, T medium, T high) {
            this(value, performance, medium, high, high);
        }

        T valueFor(GraphicsPreset preset) {
            return switch (preset) {
                case PERFORMANCE -> performance;
                case HIGH -> high;
                case MAXIMUM -> maximum;
                default -> medium;
            };
        }

        boolean matches(GraphicsPreset preset) {
            Object now = value.get();
            Object want = valueFor(preset);
            if (now instanceof Number a && want instanceof Number b) {
                return Math.abs(a.doubleValue() - b.doubleValue()) < 1.0e-6;
            }
            return Objects.equals(now, want);
        }

        void apply(GraphicsPreset preset) {
            value.set(valueFor(preset));
        }
    }

    private static final List<Setting<?>> SETTINGS = List.of(
            // Sombras y oclusión
            new Setting<>(Config.SHADOWS, true, true, true),
            new Setting<>(Config.SHADOW_DISTANCE, 48, 64, 96, 160),
            new Setting<>(Config.SHADOW_RESOLUTION, 1024, 2048, 3072, 4096),
            new Setting<>(Config.ENTITY_SHADOWS, false, true, true),
            new Setting<>(Config.ENTITY_SHADOW_COUNT, 16, 32, 48, 96),
            new Setting<>(Config.MOON_SHADOWS, false, true, true),
            new Setting<>(Config.AMBIENT_OCCLUSION, false, true, true),
            new Setting<>(Config.CONTACT_SHADOWS, false, false, true),
            // Luces
            new Setting<>(Config.SUN_RAYS, false, true, true),
            new Setting<>(Config.VOLUMETRIC_LIGHT, false, false, true, true),
            new Setting<>(Config.VOLUMETRIC_STEPS, 8, 8, 12, 24),
            new Setting<>(Config.BLOOM, false, true, true),
            new Setting<>(Config.LIGHT_GLOW, false, true, true),
            new Setting<>(Config.LIGHT_GLOW_DISTANCE, 24, 48, 64, 96),
            new Setting<>(Config.RIM_LIGHT, false, true, true),
            // Cámara y suavizado
            new Setting<>(Config.MOTION_BLUR, false, true, true),
            // (desde 2026-12-25 tampoco en Maximo: desenfocaba lo lejano y "en maximo lo lejano se ve borroso". Se puede encender a mano)
            new Setting<>(Config.DEPTH_OF_FIELD, false, false, false, false),
            new Setting<>(Config.ANTIALIASING, Config.AntiAliasing.OFF, Config.AntiAliasing.FXAA, Config.AntiAliasing.SMAA,
                    Config.AntiAliasing.SMAA),
            // Agua
            new Setting<>(Config.SHORE_FOAM, true, true, true),
            new Setting<>(Config.SHORE_WAVES, false, true, true),
            new Setting<>(Config.SHORE_WAVES_DISTANCE, 20, 24, 28, 32),
            new Setting<>(Config.SHORE_WAVE_PIXELS, 300, 800, 1600, 3000),
            new Setting<>(Config.SHALLOW_WATER, true, true, true),
            new Setting<>(Config.CAUSTICS, false, true, true),
            new Setting<>(Config.SURFACE_WAVES, true, true, true),
            new Setting<>(Config.WATER_SWELL, false, true, true),
            new Setting<>(Config.WATER_REFLECTIONS, false, true, true),
            new Setting<>(Config.WATER_REFLECTION_STEPS, 8, 12, 16, 24),
            new Setting<>(Config.UNDERWATER_WAVES, false, true, true),
            new Setting<>(Config.UNDERWATER_RAYS, false, false, true),
            // Fuego
            new Setting<>(Config.BURN_MARKS, true, true, true),
            new Setting<>(Config.GLOWING_EMBERS, true, true, true),
            new Setting<>(Config.FIRE_SMOKE, true, true, true),
            new Setting<>(Config.FIRE_SMOKE_AMOUNT, 0.5, 1.0, 1.5, 2.0),
            // Nubes (los pasos solo pesan con el estilo REALISTIC: Medio, Alto y Máximo dejan los de siempre)
            new Setting<>(Config.CLOUD_DISTANCE, 768, 1280, 2048, 3072),
            new Setting<>(Config.CLOUD_SHADOWS, false, true, true),
            new Setting<>(Config.CLOUD_SHADOWS_ENTITIES, false, true, true),
            new Setting<>(Config.CLOUD_SHADOW_DETAIL, false, false, true),
            new Setting<>(Config.CLOUD_FINE_DETAIL, false, false, true),
            new Setting<>(Config.CLOUD_REALISTIC_STEPS, 20, 32, 32, 32),
            // Cielo y viento
            new Setting<>(Config.NIGHT_SKY_STARS, 3500, 7000, 7000, 7000),
            new Setting<>(Config.FANTASY_SKY, false, true, true),
            new Setting<>(Config.WIND_SWAY, false, true, true),
            new Setting<>(Config.PLANT_INTERACTION, false, true, true),
            // Estelas de viento y polvo: siempre encendidos (cuestan muy poco), con más cantidad en los preajustes altos
            new Setting<>(Config.WIND_STREAKS_AMOUNT, 0.5, 1.0, 1.5, 2.0),
            new Setting<>(Config.WIND_DUST_AMOUNT, 0.5, 1.0, 1.5, 2.0));

    // El último preset que se aplicó (o que se vio). null = todavía no se ha mirado
    private static GraphicsPreset applied;
    private static int ticks;

    private GraphicsPresets() {
    }

    // Cada tick del cliente (también con la pantalla de ajustes abierta)
    public static void tick() {
        if (++ticks % 5 != 0 || !Config.SPEC.isLoaded()) {
            return;
        }
        GraphicsPreset preset = Config.GRAPHICS_PRESET.get();
        if (applied == null) {
            // Al empezar: si el archivo dice un preset pero las opciones no son las suyas (las cambiaste a mano con el juego cerrado), es
            // que es personalizado. (A las opciones que faltaban en un archivo de una versión vieja ya les dio su valor ConfigMigration)
            applied = preset;
            if (preset != GraphicsPreset.CUSTOM && !matches(preset)) {
                if (onlyChangedByUpdate(preset)) {
                    // Lo unico distinto son opciones cuyo valor en el preset cambio con una actualizacion: se ponen las nuevas
                    for (Setting<?> setting : SETTINGS) {
                        setting.apply(preset);
                    }
                    save();
                } else {
                    setPreset(GraphicsPreset.CUSTOM);
                }
            }
            return;
        }
        if (preset != applied) {
            // Has elegido otro preset: se ponen sus valores
            applied = preset;
            if (preset != GraphicsPreset.CUSTOM) {
                for (Setting<?> setting : SETTINGS) {
                    setting.apply(preset);
                }
                save();
                ComfysAtmosphere.LOGGER.info("Comfy's Atmosphere: graphics preset {}", preset);
            }
            return;
        }
        if (preset != GraphicsPreset.CUSTOM && !matches(preset)) {
            // Has cambiado a mano alguna opción del preset
            setPreset(GraphicsPreset.CUSTOM);
        }
    }

    // El valor que pone ese preset a esa opción, o null si el preset no la toca (o es CUSTOM). Lo usa ConfigMigration: a las opciones
    // que faltaban en un archivo viejo se les da el valor de su preset, como si siempre hubieran estado
    static Object presetValue(ModConfigSpec.ConfigValue<?> value, GraphicsPreset preset) {
        if (preset == GraphicsPreset.CUSTOM) {
            return null;
        }
        for (Setting<?> setting : SETTINGS) {
            if (setting.value() == value) {
                return setting.valueFor(preset);
            }
        }
        return null;
    }

    // Opciones cuyo valor en algun preset cambio en una actualizacion (2026-12-25: la profundidad de campo ya no va en Maximo; las sombras
    // de nubes en personajes son nuevas). Si al arrancar SOLO esas no coinciden, el jugador no las cambio a mano: venian del preset viejo
    private static final List<ModConfigSpec.ConfigValue<?>> CHANGED_BY_UPDATE = List.of(Config.DEPTH_OF_FIELD, Config.CLOUD_SHADOWS_ENTITIES);

    private static boolean onlyChangedByUpdate(GraphicsPreset preset) {
        for (Setting<?> setting : SETTINGS) {
            if (!setting.matches(preset) && !CHANGED_BY_UPDATE.contains(setting.value())) {
                return false;
            }
        }
        return true;
    }

    private static boolean matches(GraphicsPreset preset) {
        for (Setting<?> setting : SETTINGS) {
            if (!setting.matches(preset)) {
                return false;
            }
        }
        return true;
    }

    private static void setPreset(GraphicsPreset preset) {
        Config.GRAPHICS_PRESET.set(preset);
        applied = preset;
        save();
    }

    private static void save() {
        try {
            Config.SPEC.save();
        } catch (RuntimeException e) {
            ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: could not save the graphics preset", e);
        }
    }
}
