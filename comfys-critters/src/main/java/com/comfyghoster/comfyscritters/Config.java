package com.comfyghoster.comfyscritters;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfyscritters-common.toml). También se editan dentro del juego:
// menú Mods > Comfy's Critters > Config. Los textos de esa pantalla están en lang/ (comfyscritters.configuration.*)
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<List<? extends String>> ANIMALS = BUILDER
            .comment("Entity ids of the animals that get the behaviors. Only mobs that use the classic goal AI work",
                    "(cows, sheep, pigs, chickens, horses, cats, wolves, foxes...). Brain-based mobs like goats or frogs are ignored")
            .defineListAllowEmpty("animals",
                    List.of("minecraft:cow", "minecraft:mooshroom", "minecraft:sheep", "minecraft:pig",
                            "minecraft:chicken", "minecraft:rabbit"),
                    () -> "minecraft:cow", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue HOP_ENABLED = BUILDER
            .comment("Happy hops: now and then an animal jumps several times in a row while walking")
            .define("hopEnabled", true);

    public static final ModConfigSpec.IntValue HOP_AVERAGE_SECONDS = BUILDER
            .comment("On average, how many seconds pass between happy hops of the same animal (lower = more often)")
            .defineInRange("hopAverageSeconds", 60, 5, 3600);

    public static final ModConfigSpec.BooleanValue ZOOMIES_ENABLED = BUILDER
            .comment("Zoomies: now and then an animal sprints around in random directions for a few seconds")
            .define("zoomiesEnabled", true);

    public static final ModConfigSpec.IntValue ZOOMIES_AVERAGE_SECONDS = BUILDER
            .comment("On average, how many seconds pass between zoomies of the same animal")
            .defineInRange("zoomiesAverageSeconds", 120, 5, 3600);

    public static final ModConfigSpec.BooleanValue HUDDLE_ENABLED = BUILDER
            .comment("Night huddle: at night, animals of the same kind gather and rest together with their heads down")
            .define("huddleEnabled", true);

    public static final ModConfigSpec.IntValue HUDDLE_AVERAGE_SECONDS = BUILDER
            .comment("On average, how many seconds pass (at night) before an animal goes to huddle with its friends")
            .defineInRange("huddleAverageSeconds", 30, 5, 3600);

    public static final ModConfigSpec.BooleanValue CURIOSITY_ENABLED = BUILDER
            .comment("Curiosity: sometimes an animal walks up to a nearby player and looks at them for a while")
            .define("curiosityEnabled", true);

    public static final ModConfigSpec.IntValue CURIOSITY_AVERAGE_SECONDS = BUILDER
            .comment("On average, how many seconds pass before a nearby animal gets curious about the player")
            .defineInRange("curiosityAverageSeconds", 30, 5, 3600);

    public static final ModConfigSpec.IntValue CURIOSITY_RADIUS = BUILDER
            .comment("Distance in blocks at which an animal can notice the player")
            .defineInRange("curiosityRadius", 10, 3, 32);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
