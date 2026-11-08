package com.comfyghoster.comfyspanorama;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfyspanorama-client.toml). También se editan dentro del juego:
// menú Mods > Comfy's Panorama > Config. Los textos de esa pantalla están en lang/ (comfyspanorama.configuration.*)
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue BARS_ENABLED = BUILDER
            .comment("Show the black bars at the top and bottom of the screen. Turn it off to get only the wider field of view")
            .define("barsEnabled", true);

    public static final ModConfigSpec.IntValue BAR_HEIGHT_PERCENT = BUILDER
            .comment("Height of EACH black bar, as a percentage of the screen height (4 = thin, 12 = very cinematic)")
            .defineInRange("barHeightPercent", 4, 0, 15);

    public static final ModConfigSpec.IntValue BAR_OPACITY_PERCENT = BUILDER
            .comment("Opacity of the bars (100 = pure black, perfect for AMOLED screens; lower = see-through)")
            .defineInRange("barOpacityPercent", 100, 0, 100);

    public static final ModConfigSpec.IntValue EXTRA_FOV = BUILDER
            .comment("Degrees added to your field of view while the panorama mode is on (it stacks with your normal FOV setting)")
            .defineInRange("extraFov", 15, 0, 60);

    public static final ModConfigSpec.DoubleValue TRANSITION_SECONDS = BUILDER
            .comment("Seconds the transition takes when entering or leaving the mode (0 = instant)")
            .defineInRange("transitionSeconds", 0.4, 0.0, 2.0);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
