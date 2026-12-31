package com.comfyghoster.comfyszoom;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Zoom (config/comfyszoom-client.toml)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue DEFAULT_ZOOM = BUILDER
            .comment("How much it zooms when you press the key (x times). Change it while zooming with the mouse wheel")
            .defineInRange("defaultZoom", 3.0, 1.5, 10.0);

    public static final ModConfigSpec.DoubleValue MAX_ZOOM = BUILDER
            .comment("The most it can zoom with the mouse wheel (x times)")
            .defineInRange("maxZoom", 6.0, 2.0, 10.0);

    public static final ModConfigSpec.DoubleValue SMOOTHNESS = BUILDER
            .comment("How smooth the zoom is (higher = slower and softer; 0 = instant)")
            .defineInRange("smoothness", 0.5, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue REDUCE_SENSITIVITY = BUILDER
            .comment("While zooming, the mouse turns slower (the more zoom, the slower), so aiming far away is easy")
            .define("reduceSensitivity", true);

    public static final ModConfigSpec.BooleanValue ALMOND_VIGNETTE = BUILDER
            .comment("Squinting: the edges of the screen close in an almond shape (opens more the more you zoom)")
            .define("almondVignette", true);

    public static final ModConfigSpec.BooleanValue EYELASHES = BUILDER
            .comment("Thin eyelashes on the edge of the almond")
            .define("eyelashes", true);

    public static final ModConfigSpec.BooleanValue BLINK = BUILDER
            .comment("A little blink when you start zooming")
            .define("blink", true);

    public static final ModConfigSpec.BooleanValue ENTER_HEAD = BUILDER
            .comment("In third person the camera first glides into the character's head, and then zooms (as if looking through its eyes)")
            .define("enterHead", true);

    public static final ModConfigSpec.DoubleValue ENTER_TIME = BUILDER
            .comment("How long the camera takes to get into the head (seconds)")
            .defineInRange("enterTime", 0.25, 0.05, 1.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
