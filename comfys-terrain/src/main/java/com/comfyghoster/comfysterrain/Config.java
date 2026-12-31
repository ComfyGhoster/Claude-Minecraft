package com.comfyghoster.comfysterrain;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfysterrain-common.toml de la instancia)
public final class Config {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue LAVA_POOLS_EVERYWHERE;
    public static final ModConfigSpec.BooleanValue PRESELECT_WORLD_TYPE;
    public static final ModConfigSpec.BooleanValue PALMS_EVERYWHERE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        LAVA_POOLS_EVERYWHERE = b.comment("Charcos de lava también en mundos que NO son Comfy's Terrain (mundos normales, otros generadores).",
                "Lava pools also in worlds that are not Comfy's Terrain.").define("lavaPoolsEverywhere", false);
        PRESELECT_WORLD_TYPE = b.comment("Al crear un mundo nuevo, elegir Comfy's Terrain como tipo de mundo de partida (se puede cambiar).",
                "Preselect Comfy's Terrain as the world type when creating a new world.").define("preselectWorldType", true);
        PALMS_EVERYWHERE = b.comment("Palmeras en las playas cálidas también en mundos que NO son Comfy's Terrain.",
                "Palm trees on warm beaches also in worlds that are not Comfy's Terrain.").define("palmsEverywhere", true);
        SPEC = b.build();
    }

    private Config() {
    }
}
