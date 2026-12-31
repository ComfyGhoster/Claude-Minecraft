package com.comfyghoster.comfyscompanions;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod. Hay dos archivos:
// - config/comfyscompanions-common.toml: reglas del juego (cuándo se considera "peligro")
// - config/comfyscompanions-client.toml: lo que ve cada jugador (subtítulos)
// También se editan dentro del juego: menú Mods > Comfy's Companions > Config
public class Config {
    private static final ModConfigSpec.Builder COMMON_BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue DANGER_HEALTH_POINTS = COMMON_BUILDER
            .comment("With this much health or less (in half hearts, 6 = three hearts) the character shouts the URGENT lines "
                    + "and the companion runs instead of walking")
            .defineInRange("dangerHealthPoints", 6.0, 1.0, 19.0);

    public static final ModConfigSpec.BooleanValue ASHA_PICKS_UP_ITEMS = COMMON_BUILDER
            .comment("Asha picks up useful items from the ground (diamonds, meat, ores...) and keeps them in her bag. "
                    + "The list can be changed with a datapack: data/comfyscompanions/tags/item/asha_pickups.json")
            .define("ashaPicksUpItems", true);

    public static final ModConfigSpec.BooleanValue ASHA_HUNTS_ANIMALS = COMMON_BUILDER
            .comment("Now and then Asha hunts a nearby pig, cow, sheep, chicken or rabbit and collects the drops. "
                    + "She never hunts babies, named animals or leashed ones")
            .define("ashaHuntsAnimals", true);

    public static final ModConfigSpec.IntValue ASHA_HUNT_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Minimum seconds between two hunts (a random extra of up to 50 % is added)")
            .defineInRange("ashaHuntCooldownSeconds", 180, 30, 3600);

    public static final ModConfigSpec.IntValue ASHA_STRAY_MINUTES = COMMON_BUILDER
            .comment("On average, Asha wanders off on purpose once every this many minutes (so you have to call her with G). 0 = never")
            .defineInRange("ashaStrayMinutes", 12, 0, 120);

    public static final ModConfigSpec.IntValue ASHA_LOST_MIN_BLOCKS = COMMON_BUILDER
            .comment("When Asha dies she comes back 'lost' somewhere around you: minimum distance in blocks")
            .defineInRange("ashaLostMinBlocks", 50, 10, 2000);

    public static final ModConfigSpec.IntValue ASHA_LOST_MAX_BLOCKS = COMMON_BUILDER
            .comment("Maximum distance in blocks at which Asha comes back 'lost' after dying")
            .defineInRange("ashaLostMaxBlocks", 120, 10, 2000);

    public static final ModConfigSpec.IntValue ASHA_LOST_SENSE_BLOCKS = COMMON_BUILDER
            .comment("Lost Asha: closer than this (blocks) you 'feel that Asha is near' and your G (Come on) reaches her: she answers. "
                    + "To make her stand up and follow you again, say Come on within 3 blocks of her")
            .defineInRange("ashaLostSenseBlocks", 40, 8, 128);

    public static final ModConfigSpec.BooleanValue ASHA_LOST_SIGNAL_FIRE = COMMON_BUILDER
            .comment("While lost, Asha lights a signal campfire (on a hay bale, so the smoke rises high) next to her. "
                    + "It is removed and the ground restored when you find her")
            .define("ashaLostSignalFire", true);

    public static final ModConfigSpec.BooleanValue ASHA_LOST_GLOW = COMMON_BUILDER
            .comment("While lost, Asha glows through walls for a few seconds when you are less than 48 blocks away")
            .define("ashaLostGlow", true);

    public static final ModConfigSpec.BooleanValue ASHA_CHOPS_WOOD = COMMON_BUILDER
            .comment("Now and then Asha chops a NATURAL tree near you (it needs natural leaves, so log pillars of buildings are left alone) "
                    + "and collects the logs: 80 % of the time she throws them to you, 20 % she keeps them in her bag. "
                    + "It does nothing if the 'mobGriefing' game rule is off")
            .define("ashaChopsWood", true);

    public static final ModConfigSpec.IntValue ASHA_CHOP_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Minimum seconds between two wood-chopping trips (a random extra of up to 50 % is added)")
            .defineInRange("ashaChopCooldownSeconds", 420, 60, 7200);

    public static final ModConfigSpec.BooleanValue ASHA_CUTS_HAY = COMMON_BUILDER
            .comment("Asha helps you cut hay bales: she prioritizes the ones YOU are cutting and, now and then, cuts a big stack "
                    + "(4+ bales together) near her. It does nothing if the 'mobGriefing' game rule is off")
            .define("ashaCutsHay", true);

    public static final ModConfigSpec.BooleanValue ASHA_MINES_ORES = COMMON_BUILDER
            .comment("If she carries a pickaxe (in her hand or her bag) that can harvest an ore she has just pointed out, Asha mines "
                    + "it herself. Without a pickaxe she just stays looking at the ore. It does nothing if 'mobGriefing' is off")
            .define("ashaMinesOres", true);

    public static final ModConfigSpec.IntValue ASHA_CALL_BLOCK_MINUTES = COMMON_BUILDER
            .comment("After you call her with G ('Come on'), minutes before Asha goes back to her passive tasks "
                    + "(hunting, chopping wood, cutting hay). While it lasts she prefers following you over fighting, "
                    + "unless you keep attacking")
            .defineInRange("ashaCallBlockMinutes", 3, 0, 30);

    public static final ModConfigSpec.IntValue ASHA_WEAK_HEALTH_PERCENT = COMMON_BUILDER
            .comment("Survival sense: at or below this percentage of her health Asha avoids fights, hunts a nearby animal for "
                    + "food or asks you for some (with her lines). She goes back to normal when she recovers 20 % more")
            .defineInRange("ashaWeakHealthPercent", 40, 10, 90);

    public static final ModConfigSpec.IntValue ASHA_CRITICAL_HEALTH_PERCENT = COMMON_BUILDER
            .comment("Survival sense: at or below this percentage of her health Asha does not fight until she finds food. She stays "
                    + "close to you and only defends you from enemies right next to you")
            .defineInRange("ashaCriticalHealthPercent", 20, 5, 60);

    public static final ModConfigSpec.BooleanValue ASHA_SITS_TO_REST = COMMON_BUILDER
            .comment("When she is tired and you stand still next to her, Asha sits down to rest for a while")
            .define("ashaSitsToRest", true);

    public static final ModConfigSpec.IntValue ASHA_REST_AFTER_ACTIVE_SECONDS = COMMON_BUILDER
            .comment("Asha only gets tired (and wants to sit) after being active this many seconds: walking, running, "
                    + "fighting or working. It restarts at 0 every time she rests, and when a world is loaded")
            .defineInRange("ashaRestAfterActiveSeconds", 240, 30, 3600);

    public static final ModConfigSpec.IntValue ASHA_REST_HEAL_SECONDS = COMMON_BUILDER
            .comment("When Asha is weak, asked for food and got none, she sits down to rest and recovers 1 health point "
                    + "(half a heart) every this many seconds, until she is no longer weak")
            .defineInRange("ashaRestHealSeconds", 4, 1, 60);

    public static final ModConfigSpec.DoubleValue ASHA_SNEAK_SIT_CHANCE = COMMON_BUILDER
            .comment("When you crouch (sneak) several times in a row standing still and Asha starts imitating you, this is the "
                    + "chance (0 to 1) that she sits down instead of crouching. 0 = she always crouches")
            .defineInRange("ashaSneakSitChance", 0.3, 0.0, 1.0);

    // Canciones para descansar de Comfy's Melodies (invitesRest, como "Tales Beneath the Stars"): si te quedas quieto escuchándola,
    // Asha puede sentarse a tu lado e invitarte a descansar. Se sortea UNA vez por canción
    public static final ModConfigSpec.DoubleValue ASHA_MUSIC_REST_CHANCE = COMMON_BUILDER
            .comment("While a resting song of Comfy's Melodies plays (invitesRest) and you stand still listening, the chance (0 to 1) "
                    + "that Asha sits down next to you and invites you to rest. Rolled once per song. 0 = never")
            .defineInRange("ashaMusicRestChance", 0.6, 0.0, 1.0);

    public static final ModConfigSpec.IntValue ASHA_MUSIC_REST_STILL_SECONDS = COMMON_BUILDER
            .comment("Seconds you must stand still while a resting song plays before Asha may sit down with you")
            .defineInRange("ashaMusicRestStillSeconds", 8, 1, 120);

    public static final ModConfigSpec.BooleanValue ASHA_PARKOUR = COMMON_BUILDER
            .comment("Asha jumps over obstacles in her way when she is following you (one-block steps, and fences, walls and "
                    + "gates if the 'Jump Over Fences' mod is installed)")
            .define("ashaParkour", true);

    public static final ModConfigSpec.BooleanValue ASHA_FIGHTS_LIKE_YOU = COMMON_BUILDER
            .comment("With Comfy's Combat installed, Asha fights like you: the same punch, kick and sword combos (with their animations, "
                    + "trails, knockback and hit pause), flying kicks, jump stabs, sweeps, the air smash, and she raises her guard. "
                    + "Off = her simple swing")
            .define("ashaFightsLikeYou", true);

    public static final ModConfigSpec.BooleanValue ASHA_MOVES_LIKE_YOU = COMMON_BUILDER
            .comment("With Comfy's Movements installed, Asha moves like you: she dashes, dodges hits and arrows, slides, and uses the "
                    + "jump, fall and landing animations")
            .define("ashaMovesLikeYou", true);

    public static final ModConfigSpec.IntValue ASHA_COMBAT_EAT_PERCENT = COMMON_BUILDER
            .comment("In the middle of a fight, when Asha's health falls to this percentage or below, she backs away from the "
                    + "enemies and eats food from her bag to heal, then goes back to fighting. 0 = she never eats while fighting")
            .defineInRange("ashaCombatEatPercent", 55, 0, 100);

    public static final ModConfigSpec.BooleanValue ASHA_CLIMBS_WITH_BLOCKS = COMMON_BUILDER
            .comment("When you are somewhere high that Asha cannot walk up to (a cliff, a tower), she builds a pillar with blocks "
                    + "to reach you, like a player. If she has no blocks she breaks some dirt or stone nearby first "
                    + "(stone only if she carries a pickaxe)")
            .define("ashaClimbsWithBlocks", true);

    public static final ModConfigSpec.IntValue ASHA_CLIMB_MAX_BLOCKS = COMMON_BUILDER
            .comment("The highest pillar (in blocks) Asha will build to reach you")
            .defineInRange("ashaClimbMaxBlocks", 16, 2, 40);

    public static final ModConfigSpec.BooleanValue ASHA_COLLECTS_BLOCKS = COMMON_BUILDER
            .comment("Asha picks up building blocks lying on the ground (dirt, cobblestone, stone... see the item tag "
                    + "comfyscompanions:asha_scaffold) and keeps up to 32 in her bag to climb with")
            .define("ashaCollectsBlocks", true);

    public static final ModConfigSpec.BooleanValue ASHA_SPOTS_ORES = COMMON_BUILDER
            .comment("Asha warns you when she SEES an ore (no x-ray: blocks in the way hide it)")
            .define("ashaSpotsOres", true);

    public static final ModConfigSpec.IntValue ASHA_ORE_SIGHT_BLOCKS = COMMON_BUILDER
            .comment("How far (in blocks) Asha can spot ores")
            .defineInRange("ashaOreSightBlocks", 18, 6, 32);

    public static final ModConfigSpec.BooleanValue SHOW_SUBTITLES = CLIENT_BUILDER
            .comment("Show the line you shout as text on screen, translated to the language of the game")
            .define("showSubtitles", true);

    public static final ModConfigSpec.IntValue SUBTITLE_OFFSET_X = CLIENT_BUILDER
            .comment("Move the subtitle of what you shout: pixels to the right (negative = left)")
            .defineInRange("subtitleOffsetX", 0, -800, 800);

    public static final ModConfigSpec.IntValue SUBTITLE_OFFSET_Y = CLIENT_BUILDER
            .comment("Move the subtitle of what you shout: pixels down (negative = up)")
            .defineInRange("subtitleOffsetY", 0, -800, 800);

    public static final ModConfigSpec.BooleanValue GESTURE_ANIMATIONS = CLIENT_BUILDER
            .comment("Your character waves its arm when you call or send away your companion ('Come on' / 'Go away'). Off = no arm "
                    + "animation (the call itself still works)")
            .define("gestureAnimations", true);

    public static final ModConfigSpec.BooleanValue GESTURE_USE_PAL = CLIENT_BUILDER
            .comment("If the mods Player Animation Library and Player Animation Library More Rotation are installed, play the gestures "
                    + "with them (real elbow bend). Turn it off to use the built-in gestures instead")
            .define("gestureUsePal", false);

    public static final ModConfigSpec.BooleanValue ASHA_SHOW_SUBTITLES = CLIENT_BUILDER
            .comment("Show what Asha says as text at the top of the screen")
            .define("ashaShowSubtitles", true);

    public static final ModConfigSpec.IntValue ASHA_SUBTITLE_OFFSET_X = CLIENT_BUILDER
            .comment("Move Asha's subtitle: pixels to the right (negative = left)")
            .defineInRange("ashaSubtitleOffsetX", 0, -800, 800);

    public static final ModConfigSpec.IntValue ASHA_SUBTITLE_OFFSET_Y = CLIENT_BUILDER
            .comment("Move Asha's subtitle: pixels down (negative = up). By default it sits at about 11 % of the screen height")
            .defineInRange("ashaSubtitleOffsetY", 0, -800, 800);

    public static final ModConfigSpec.IntValue ASHA_SUBTITLE_OPACITY_PERCENT = CLIENT_BUILDER
            .comment("Opacity of Asha's subtitle (your own subtitle is always 100 %)")
            .defineInRange("ashaSubtitleOpacityPercent", 70, 10, 100);

    public static final ModConfigSpec.IntValue ASHA_SUBTITLE_SCALE_PERCENT = CLIENT_BUILDER
            .comment("Size of Asha's subtitle text (100 = same as yours)")
            .defineInRange("ashaSubtitleScalePercent", 85, 50, 150);

    static final ModConfigSpec COMMON_SPEC = COMMON_BUILDER.build();
    static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    private Config() {
    }
}
