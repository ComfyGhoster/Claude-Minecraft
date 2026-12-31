package com.comfyghoster.comfysvegetation;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfysvegetation-common.toml)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue PASSABLE_LEAVES = BUILDER
            .comment("Leaves have no collision: you (and mobs) walk through them. Only the top face is solid, and only where it is",
                    "uncovered, so you can stand on top of trees. Crouching on top lets you sink through")
            .define("passableLeaves", true);

    public static final ModConfigSpec.DoubleValue CLIMB_SPEED = BUILDER
            .comment("How fast you climb inside leaves holding jump (blocks per tick; a ladder is about 0.15)")
            .defineInRange("leafClimbSpeed", 0.365, 0.05, 0.6);

    public static final ModConfigSpec.DoubleValue SLOWDOWN = BUILDER
            .comment("Horizontal speed inside leaves compared to normal (1 = no slowdown)")
            .defineInRange("leafSlowdown", 0.431, 0.2, 1.0);

    public static final ModConfigSpec.DoubleValue SINK_FALL_DISTANCE = BUILDER
            .comment("Falling at least this many blocks onto leaves: you do not stop on top, you sink through them on your own",
                    "until the ground (no fall damage on leaves at any height)")
            .defineInRange("sinkFallDistance", 4.0, 1.0, 64.0);

    public static final ModConfigSpec.BooleanValue CLEAR_CAMERA = BUILDER
            .comment("When the camera is inside leaves, the leaves around it are hidden on your screen (only on your screen) so you can",
                    "see through the foliage instead of seeing leaf faces stuck to the camera")
            .define("clearCamera", true);

    // ---- Hoja planeadora y flor lanzadora (2026-11-24)

    public static final ModConfigSpec.BooleanValue GLIDING = BUILDER
            .comment("Great Leaf gliding: in the air, press the Glide key (G) to open the leaf over your head and glide")
            .define("leafGliding", true);

    public static final ModConfigSpec.DoubleValue GLIDE_FALL_SPEED = BUILDER
            .comment("How fast you sink while gliding (blocks per tick)")
            .defineInRange("glideFallSpeed", 0.075, 0.02, 0.3);

    public static final ModConfigSpec.DoubleValue GLIDE_SPEED = BUILDER
            .comment("Forward gliding speed (blocks per tick)")
            .defineInRange("glideSpeed", 0.32, 0.1, 0.8);

    public static final ModConfigSpec.BooleanValue UPDRAFTS = BUILDER
            .comment("Hot air from fires and campfires below lifts you while gliding (for a few seconds at most)")
            .define("updrafts", true);

    public static final ModConfigSpec.BooleanValue LEAF_WEAR = BUILDER
            .comment("The leaf wears out a little while gliding (1 durability every second)")
            .define("leafWear", true);

    public static final ModConfigSpec.BooleanValue LAUNCH_BLOSSOMS = BUILDER
            .comment("Launch Blossoms: crouch inside one to charge it and release to be launched upwards, then float down with its petals")
            .define("launchBlossoms", true);

    public static final ModConfigSpec.DoubleValue LAUNCH_POWER = BUILDER
            .comment("How strong the blossom launch is (1.0 = about 15 blocks up)")
            .defineInRange("launchPower", 1.0, 0.3, 2.0);


    // Los FRUTOS: lo raro que es que una manzana colgante se caiga en cada "tick aleatorio" (más alto = se caen menos)
    public static final ModConfigSpec.IntValue APPLE_FALL_RARITY = BUILDER
            .comment("Hanging apples: 1 in N random ticks makes an apple fall to the ground (higher = they fall less often)")
            .defineInRange("appleFallRarity", 40, 1, 1000);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
