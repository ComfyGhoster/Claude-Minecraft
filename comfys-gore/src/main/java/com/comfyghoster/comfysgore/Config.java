package com.comfyghoster.comfysgore;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Gore (config/comfysgore-client.toml). Se pueden cambiar en el juego: Mods > Comfy's Gore > Configuración
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue INTENSITY = BUILDER
            .comment("How much blood overall (0 = none, 1 = normal, 2 = double)")
            .defineInRange("intensity", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue HIT_BLOOD = BUILDER
            .comment("Blood splashes when something is hit (in the direction of the hit, more with more damage)")
            .define("hitBlood", true);

    public static final ModConfigSpec.BooleanValue DEATH_BURST = BUILDER
            .comment("Creatures burst into blood when they die (bigger creatures, bigger burst)")
            .define("deathBurst", true);

    public static final ModConfigSpec.BooleanValue HIDE_CORPSE = BUILDER
            .comment("After the burst the body disappears inside the blood cloud (players never disappear)")
            .define("hideCorpse", true);

    public static final ModConfigSpec.BooleanValue BLEEDING = BUILDER
            .comment("Badly hurt creatures leave a trail of drops")
            .define("bleeding", true);

    public static final ModConfigSpec.BooleanValue GROUND_STAINS = BUILDER
            .comment("Drops that land leave stains on the ground")
            .define("groundStains", true);

    public static final ModConfigSpec.BooleanValue WALL_STAINS = BUILDER
            .comment("Drops that hit a wall leave stains on it")
            .define("wallStains", true);

    public static final ModConfigSpec.IntValue STAIN_SECONDS = BUILDER
            .comment("How long the stains last before they fade away (seconds)")
            .defineInRange("stainSeconds", 45, 5, 300);

    public static final ModConfigSpec.IntValue MAX_STAINS = BUILDER
            .comment("The most stains at the same time (the oldest fade first). Lower it if the game slows down")
            .defineInRange("maxStains", 300, 16, 1500);

    public static final ModConfigSpec.IntValue MAX_DROPS = BUILDER
            .comment("The most flying drops at the same time. Lower it if the game slows down")
            .defineInRange("maxDrops", 3000, 200, 8000);

    public static final ModConfigSpec.BooleanValue SCREEN_BLOOD = BUILDER
            .comment("Blood on the edges of your screen when you get hurt (stronger when your health is low)")
            .define("screenBlood", true);

    public static final ModConfigSpec.BooleanValue COLOR_BY_CREATURE = BUILDER
            .comment("Each creature bleeds its own colour (green spiders and creepers, purple endermen, bone dust for skeletons...). Off = always red")
            .define("colorByCreature", true);

    public static final ModConfigSpec.BooleanValue SOUNDS = BUILDER
            .comment("Wet splash sounds when something bursts or bleeds a lot")
            .define("sounds", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
