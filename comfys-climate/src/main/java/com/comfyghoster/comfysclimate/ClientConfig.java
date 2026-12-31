package com.comfyghoster.comfysclimate;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones de Comfy's Climate que solo cambian lo que ves tú (los efectos en pantalla)
public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue FROST_OVERLAY = BUILDER
            .comment("Frost on the edges of the screen when you are cold")
            .define("frostOverlay", true);

    public static final ModConfigSpec.BooleanValue HEAT_OVERLAY = BUILDER
            .comment("Warm glow and sweat drops on the screen when you are hot")
            .define("heatOverlay", true);

    public static final ModConfigSpec.BooleanValue BREATH = BUILDER
            .comment("Breath vapor in cold places (yours in third person, and other players')")
            .define("breath", true);

    public static final ModConfigSpec.BooleanValue SHIVER = BUILDER
            .comment("The camera shivers a little when you are very cold")
            .define("shiver", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }
}
