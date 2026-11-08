package com.comfyghoster.comfyscaptions;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones (config/comfyscaptions-client.toml). También desde el juego: Mods > Comfy's Captions > Config.
// Los textos de esa pantalla están en lang/ (comfyscaptions.configuration.*)
public class Config {
    // Qué subtítulos se muestran. El "namespace" es la parte antes de los dos puntos del sonido:
    // minecraft:entity.zombie.ambient -> "minecraft", comfysvoice:jump -> "comfysvoice"
    public enum Filter {
        ALL,        // todos (Minecraft + mods)
        MODS_ONLY,  // todo menos los de Minecraft
        COMFY_ONLY  // solo los de tus mods Comfy's (namespace que empieza por "comfys")
    }

    public enum Side {
        LEFT,
        RIGHT
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Show the Comfy's Captions subtitles. They work even if the vanilla \"Subtitles\" option is off")
            .define("enabled", true);

    public static final ModConfigSpec.BooleanValue HIDE_VANILLA = BUILDER
            .comment("Hide the vanilla subtitle box so they don't appear twice")
            .define("hideVanillaSubtitles", true);

    public static final ModConfigSpec.EnumValue<Filter> FILTER = BUILDER
            .comment("Which subtitles to show: ALL, MODS_ONLY (no vanilla sounds) or COMFY_ONLY (only Comfy's mods)")
            .defineEnum("filter", Filter.ALL);

    public static final ModConfigSpec.BooleanValue CATEGORY_COLORS = BUILDER
            .comment("Colored bar on the left depending on the sound type (red = monsters, green = animals,",
                    "blue = players, amber = blocks, light blue = weather, pink = voice, purple = music, grey = ambient)")
            .define("categoryColors", true);

    public static final ModConfigSpec.BooleanValue SHOW_REPEAT_COUNT = BUILDER
            .comment("Show a small \"x3\" counter when the same sound repeats")
            .define("showRepeatCount", true);

    public static final ModConfigSpec.IntValue BACKGROUND_OPACITY = BUILDER
            .comment("Opacity of the card background (0 = no background, 100 = solid)")
            .defineInRange("backgroundOpacity", 70, 0, 100);

    public static final ModConfigSpec.IntValue SCALE_PERCENT = BUILDER
            .comment("Size of the subtitle cards, in percent (100 = the original size)")
            .defineInRange("scalePercent", 85, 50, 150);

    public static final ModConfigSpec.EnumValue<Side> SIDE = BUILDER
            .comment("Side of the screen where the subtitles appear: LEFT or RIGHT")
            .defineEnum("side", Side.LEFT);

    public static final ModConfigSpec.IntValue OFFSET_X = BUILDER
            .comment("Distance from the side edge of the screen (GUI pixels)")
            .defineInRange("offsetX", 6, 0, 500);

    public static final ModConfigSpec.IntValue VERTICAL_PERCENT = BUILDER
            .comment("Height of the LOWEST subtitle, as a percentage of the screen (50 = middle, 100 = bottom edge).",
                    "Newer subtitles stack upwards from there")
            .defineInRange("verticalPercent", 70, 10, 100);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
