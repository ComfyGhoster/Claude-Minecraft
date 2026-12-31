package com.comfyghoster.comfysconnected;

import java.util.List;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

// Los ajustes (salen en la pantalla de Comfy's HUD). Los cambios se aplican al recargar los recursos (F3 + T) o al reiniciar
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Connect the textures of neighbouring blocks of the same kind (glass, bookshelves, smooth stone...), automatically for",
                    "any full block whose texture has a border. Changes apply after reloading resources (F3 + T)")
            .define("connectedTextures", true);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> ALWAYS = BUILDER
            .comment("Blocks that always connect if their texture has a border, even if they match the excluded list (part of the id is",
                    "enough: \"glass\" = every glass block)")
            .defineListAllowEmpty("alwaysConnect", List.of("glass", "minecraft:bookshelf", "smooth_stone", "quartz_block"), () -> "",
                    o -> o instanceof String);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXCLUDED = BUILDER
            .comment("Blocks that never connect (part of the id is enough: \"ore\" = every ore). Natural blocks and machines look wrong connected.",
                    "Only blocks whose texture has a border on its 4 sides can connect anyway, so this list is short (works for any mod)")
            .defineListAllowEmpty("neverConnectV2", List.of("ore", "dirt", "grass", "sand", "gravel", "mud", "podzol", "mycelium",
                    "farmland", "snow", "powder", "_log", "_wood", "stem", "hyphae", "leaves", "piston", "dispenser", "dropper", "observer",
                    "furnace", "smoker", "crafting", "barrel", "tnt", "note_block", "loom", "_table", "jukebox", "beehive", "target", "command",
                    "structure", "jigsaw", "spawner", "pumpkin", "melon", "hay", "cactus", "shulker", "crafter", "vault", "trial", "jack_o",
                    "spawn_box"),
                    () -> "", o -> o instanceof String);

    // Lo fácil que es reconocer el marco de una textura: más alto = también marcos suaves (más bloques de mods se conectan, con más riesgo de
    // conectar texturas que no eran de marco)
    public static final ModConfigSpec.DoubleValue FRAME_SENSITIVITY = BUILDER
            .comment("How easily a texture border is recognised. Higher = subtle borders count too (more modded blocks connect, with more risk",
                    "of connecting textures that only looked framed). Reload resources (F3 + T) after changing it")
            .defineInRange("frameSensitivity", 1.0, 0.5, 2.0);

    // ---- Las transiciones del terreno (ver Terrain y TerrainModel)
    public static final ModConfigSpec.BooleanValue BETTER_GRASS = BUILDER
            .comment("Grassy slopes: the side of grass, mycelium and podzol is covered with its top texture when the slope continues (the block",
                    "diagonally below is the same), so hills look continuous")
            .define("grassySlopes", true);

    public static final ModConfigSpec.BooleanValue GRASS_EDGES = BUILDER
            .comment("Grass creeps a little onto the top of the dirt, stone, sand, gravel... next to it, with an irregular pixel edge (biome color)")
            .define("grassEdges", true);

    public static final ModConfigSpec.BooleanValue SAND_EDGES = BUILDER
            .comment("Sand and red sand creep a little onto the top of the dirt, stone, gravel... next to them")
            .define("sandEdges", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }

    // (si los ajustes aún no se han leído del archivo, los valores por defecto)
    public static boolean enabled() {
        return !SPEC.isLoaded() || ENABLED.get();
    }

    public static float sensitivity() {
        return SPEC.isLoaded() ? FRAME_SENSITIVITY.get().floatValue() : 1.0f;
    }

    // ¿Puede conectar este bloque?
    public static boolean allows(ResourceLocation block) {
        String id = block.toString();
        List<? extends String> always = SPEC.isLoaded() ? ALWAYS.get() : ALWAYS.getDefault();
        for (String part : always) {
            if (!part.isEmpty() && id.contains(part)) {
                return true;
            }
        }
        List<? extends String> excluded = SPEC.isLoaded() ? EXCLUDED.get() : EXCLUDED.getDefault();
        for (String part : excluded) {
            if (!part.isEmpty() && id.contains(part)) {
                return false;
            }
        }
        return true;
    }
}
