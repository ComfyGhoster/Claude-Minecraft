package com.comfyghoster.comfysatlas;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones comunes (las usa el servidor): config/comfysatlas-common.toml
public final class CommonConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue EXAMPLE_QUESTS = BUILDER
            .comment("Include the example quests of Comfy's Atlas (so the quest section is not empty until there are NPCs).",
                    "Off: they don't exist and are not given")
            .define("exampleQuests", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private CommonConfig() {
    }
}
