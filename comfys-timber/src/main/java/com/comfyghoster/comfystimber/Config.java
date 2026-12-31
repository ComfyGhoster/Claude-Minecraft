package com.comfyghoster.comfystimber;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Timber (config/comfystimber-common.toml: el servidor y el cliente deben coincidir)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Realistic tree felling: chop the trunk notch by notch with an axe until the whole tree falls")
            .define("enabled", true);

    public static final ModConfigSpec.IntValue BASE_HITS = BUILDER
            .comment("Axe hits to fell a small oak with an iron axe. Harder wood, bigger trees and weaker axes need more")
            .defineInRange("baseHits", 6, 1, 60);

    public static final ModConfigSpec.DoubleValue SIZE_MULTIPLIER = BUILDER
            .comment("How much the size of the tree adds to the hits (0 = size does not matter)")
            .defineInRange("sizeMultiplier", 1.0, 0.0, 5.0);

    public static final ModConfigSpec.BooleanValue ONLY_WITH_AXE = BUILDER
            .comment("Only an axe fells trees. Without one, logs are mined one by one as usual")
            .define("onlyWithAxe", true);

    public static final ModConfigSpec.BooleanValue SNEAK_BREAKS_NORMALLY = BUILDER
            .comment("Sneaking while mining a log breaks just that block, the vanilla way")
            .define("sneakBreaksNormally", true);

    public static final ModConfigSpec.IntValue MAX_BLOCKS = BUILDER
            .comment("Most blocks (logs + leaves) a tree can have to fall animated. Bigger trees are felled at once without animation")
            .defineInRange("maxAnimatedBlocks", 900, 16, 5000);

    public static final ModConfigSpec.IntValue MAX_LOGS = BUILDER
            .comment("Most logs a single tree can have (search limit)")
            .defineInRange("maxLogs", 400, 8, 3000);

    public static final ModConfigSpec.BooleanValue FALL_ANIMATION = BUILDER
            .comment("The tree falls over as one piece (off = it is felled at once, dropping everything)")
            .define("fallAnimation", true);

    public static final ModConfigSpec.DoubleValue FALL_DAMAGE = BUILDER
            .comment("Damage a falling tree does to creatures it lands on (0 = none)")
            .defineInRange("fallDamage", 8.0, 0.0, 100.0);

    public static final ModConfigSpec.BooleanValue STUMPS = BUILDER
            .comment("A stump is left where the tree was cut")
            .define("stumps", true);

    public static final ModConfigSpec.BooleanValue YIELD = BUILDER
            .comment("If another tree felling mod is installed (Timberfall, Immersive Tree Chop, FallingTree...), Comfy's Timber turns itself off")
            .define("yieldToOtherTimberMods", false);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
