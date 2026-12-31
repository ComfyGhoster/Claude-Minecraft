package com.comfyghoster.comfyscinematics;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones (archivo config/comfyscinematics-client.toml)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue JOIN_CINEMATIC = BUILDER
            .comment("Play the cinematic when you enter a world (with the loading screen before it)")
            .define("joinCinematic", true);

    public static final ModConfigSpec.BooleanValue DEATH_CINEMATIC = BUILDER
            .comment("When you die, play a cinematic and respawn on your own, with a second cinematic, instead of showing the",
                    "Respawn / Title Screen window. (Hardcore worlds keep the normal death screen)")
            .define("deathCinematic", true);

    public static final ModConfigSpec.BooleanValue SLEEP_CINEMATIC = BUILDER
            .comment("When you sleep through the night, watch it go by: the moon, the stars and the clouds race across the sky until the sun",
                    "rises. If you are awake while others sleep, only the sky speeds up")
            .define("sleepCinematic", true);

    public static final ModConfigSpec.BooleanValue HORDE_CINEMATIC = BUILDER
            .comment("A quick look at the zombies (1.2 seconds, with black bars) when a horde is near and in sight")
            .define("hordeCinematic", true);

    public static final ModConfigSpec.IntValue HORDE_SIZE = BUILDER
            .comment("How many zombies close to you count as a horde")
            .defineInRange("hordeSize", 6, 3, 40);

    public static final ModConfigSpec.IntValue HORDE_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds before another horde cinematic can play")
            .defineInRange("hordeCooldownSeconds", 240, 10, 3600);

    public static final ModConfigSpec.IntValue BAR_PERCENT = BUILDER
            .comment("Height of each black bar in the cinematics that have them, as a percentage of the screen")
            .defineInRange("barPercent", 12, 0, 30);

    public static final ModConfigSpec.IntValue MIN_LOADING_TICKS = BUILDER
            .comment("Least time (ticks, 20 = 1 second) the loading screen stays before the cinematic, so the world and its chunks",
                    "are fully drawn and nothing stutters")
            .defineInRange("minLoadingTicks", 60, 0, 600);

    public static final ModConfigSpec.IntValue TERRAIN_READY_PERCENT = BUILDER
            .comment("The cinematics wait (in black, with Loading..) until this percentage of the chunks around you is loaded and drawn,",
                    "so they never stutter. It does not matter if it takes a while")
            .defineInRange("terrainReadyPercent", 75, 10, 100);

    public static final ModConfigSpec.IntValue LOADING_TIMEOUT_SECONDS = BUILDER
            .comment("Longest the loading screen waits for the terrain (seconds), in case it never gets there")
            .defineInRange("loadingTimeoutSeconds", 40, 5, 300);

    // ---- El teletransporte (TeleportFx): viento, hojas y luz al teletransportarte
    public static final ModConfigSpec.BooleanValue TELEPORT_EFFECT = BUILDER
            .comment("A magical gust of wind, leaves and light when you teleport (commands, ender pearls, chorus fruit and other mods)")
            .define("teleportEffect", true);

    public static final ModConfigSpec.BooleanValue TELEPORT_CINEMATIC = BUILDER
            .comment("On long teleports to a place under open sky, the camera arrives from the sky carried by the wind and goes back",
                    "into your head (Esc or Space skips it). Off = only the light effect, and you never lose control")
            .define("teleportCinematic", true);

    public static final ModConfigSpec.IntValue TELEPORT_CINEMATIC_DISTANCE = BUILDER
            .comment("Least distance (blocks) for the teleport cinematic. Shorter teleports (most ender pearls) only get the light",
                    "effect, so you keep control in a fight")
            .defineInRange("teleportCinematicDistance", 48, 8, 100000);

    public static final ModConfigSpec.IntValue TELEPORT_INTENSITY = BUILDER
            .comment("How strong the teleport effect is (light, wind, leaves and sound), as a percentage")
            .defineInRange("teleportIntensity", 100, 0, 100);

    public static final ModConfigSpec.BooleanValue TELEPORT_OTHERS = BUILDER
            .comment("See a smaller effect (leaves and light where they leave and where they appear) when OTHER players teleport near you")
            .define("teleportOthers", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    // Del servidor (o del mundo de un jugador): lo decide quien lo aloja
    private static final ModConfigSpec.Builder COMMON_BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue FIRST_FALL = COMMON_BUILDER
            .comment("Whoever enters a world (or server) for the FIRST time is lifted above the clouds and falls from the sky, in a cinematic",
                    "the other players can see in real time")
            .define("firstFall", true);

    public static final ModConfigSpec.BooleanValue TELEPORT_DETECTION = COMMON_BUILDER
            .comment("The world (or server) tells the players when someone teleports, so they can see the teleport effect.",
                    "Off = no teleport effect for anyone here")
            .define("teleportDetection", true);

    static final ModConfigSpec COMMON_SPEC = COMMON_BUILDER.build();

    private Config() {
    }
}