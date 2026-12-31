package com.comfyghoster.comfysspawn;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Spawn (config/comfysspawn-common.toml). Se ven también en el menú de Mods > Comfy's Spawn > Configuración
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue GENERATE_SPAWN_ZONE = BUILDER
            .comment("Build the starting dome (with the gift chest and the giant door) when a NEW world is created. Existing worlds are never touched")
            .define("generateSpawnZone", true);

    public static final ModConfigSpec.BooleanValue CAMERA_SHAKE = BUILDER
            .comment("The camera shakes a little for players near the giant door while it moves")
            .define("cameraShake", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
