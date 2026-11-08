package com.comfyghoster.comfysmovements;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod. Hay dos archivos:
// - config/comfysmovements-common.toml: cómo se mueve el jugador (cooldowns, fuerza de cada impulso)
// - config/comfysmovements-client.toml: lo que ve cada jugador (los círculos de cooldown)
// También se editan dentro del juego: menú Mods > Comfy's Movements > Config
//
// Las velocidades están en bloques por tick (20 ticks = 1 segundo). Como referencia, un salto normal de Minecraft sube con 0,42
public class Config {
    private static final ModConfigSpec.Builder COMMON_BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue DASH_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Seconds before the dash (Q) can be used again")
            .defineInRange("dashCooldownSeconds", 2.0, 0.2, 30.0);

    public static final ModConfigSpec.DoubleValue SIDE_DASH_SPEED = COMMON_BUILDER
            .comment("Push of the short dash on the ground (sideways with a 360 spin, forward or backward). About 3-4 blocks with the default")
            .defineInRange("sideDashSpeed", 0.75, 0.1, 3.0);

    public static final ModConfigSpec.DoubleValue SIDE_DASH_HOP = COMMON_BUILDER
            .comment("Small hop of the short dash, so the ground friction does not stop it at once")
            .defineInRange("sideDashHop", 0.22, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue BACK_HANDSPRING = COMMON_BUILDER
            .comment("Dashing backward on the ground does a back handspring (hands on the floor, then a push) instead of the short dash")
            .define("backHandspring", true);

    public static final ModConfigSpec.DoubleValue HANDSPRING_SPEED = COMMON_BUILDER
            .comment("Backward slide while the character flips back, until the hands touch the floor")
            .defineInRange("handspringSpeed", 0.3, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue HANDSPRING_PUSH = COMMON_BUILDER
            .comment("Backward push when the hands touch the floor (it fades over a few ticks). About 4-5 blocks in total with the defaults")
            .defineInRange("handspringPush", 0.75, 0.0, 3.0);

    public static final ModConfigSpec.DoubleValue LONG_JUMP_SPEED = COMMON_BUILDER
            .comment("Forward push of the long jump (dash while sprinting on the ground, like Mario 64)")
            .defineInRange("longJumpSpeed", 0.85, 0.1, 3.0);

    public static final ModConfigSpec.DoubleValue LONG_JUMP_LIFT = COMMON_BUILDER
            .comment("Upward push of the long jump (a normal jump is 0.42)")
            .defineInRange("longJumpLift", 0.45, 0.0, 1.5);

    public static final ModConfigSpec.DoubleValue AIR_DIVE_SPEED = COMMON_BUILDER
            .comment("Forward push of the dive (dash in the air, also the cliff dive). About 5 blocks with the default")
            .defineInRange("airDiveSpeed", 0.6, 0.1, 3.0);

    public static final ModConfigSpec.IntValue AIR_DIVE_MIN_HEIGHT = COMMON_BUILDER
            .comment("The dive (dash forward in the air) only happens when there is nothing solid in this many blocks below your",
                    "feet. Lower than that, the dash does the same long jump as running + dash on the ground")
            .defineInRange("airDiveMinHeight", 4, 1, 64);

    public static final ModConfigSpec.DoubleValue AIR_DIVE_LIFT = COMMON_BUILDER
            .comment("Small upward push at the start of the dive")
            .defineInRange("airDiveLift", 0.3, 0.0, 1.5);

    public static final ModConfigSpec.IntValue CLIFF_DIVE_HEIGHT = COMMON_BUILDER
            .comment("If you dive in the air and there are at least this many blocks of empty space (or water) ahead and below, "
                    + "the character does a head-first cliff dive instead")
            .defineInRange("cliffDiveHeight", 6, 2, 64);

    public static final ModConfigSpec.BooleanValue DOUBLE_JUMP = COMMON_BUILDER
            .comment("Press jump again in the air to jump once more (with a front flip). It also resets the fall distance")
            .define("doubleJump", true);

    public static final ModConfigSpec.DoubleValue DOUBLE_JUMP_POWER = COMMON_BUILDER
            .comment("Upward push of the double jump (a normal jump is 0.42)")
            .defineInRange("doubleJumpPower", 0.5, 0.1, 1.5);

    public static final ModConfigSpec.DoubleValue DODGE_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Seconds before the dodge (E) can be used again. The landing roll uses the same cooldown")
            .defineInRange("dodgeCooldownSeconds", 2.5, 0.2, 30.0);

    public static final ModConfigSpec.DoubleValue DODGE_SPEED = COMMON_BUILDER
            .comment("Push of the dodge (it fades over half a second). About 3.5 blocks with the default")
            .defineInRange("dodgeSpeed", 0.6, 0.1, 3.0);

    public static final ModConfigSpec.BooleanValue AIR_DODGE = COMMON_BUILDER
            .comment("Allow dodging in the air too (once per jump). Falling with the ground right below, the key does the landing roll instead")
            .define("airDodge", true);

    public static final ModConfigSpec.IntValue DODGE_INVULNERABLE_TICKS = COMMON_BUILDER
            .comment("Ticks (20 = 1 second) at the start of the dodge in which hits and projectiles do not touch you. "
                    + "Explosions, falls, fire, lava, potions and the void still hurt")
            .defineInRange("dodgeInvulnerableTicks", 7, 0, 20);

    public static final ModConfigSpec.IntValue PERFECT_DODGE_TICKS = COMMON_BUILDER
            .comment("If a hit arrives in the first ticks of the dodge, it is a perfect dodge: the slow motion zone appears")
            .defineInRange("perfectDodgeTicks", 3, 0, 20);

    public static final ModConfigSpec.DoubleValue SLOW_ZONE_RADIUS = COMMON_BUILDER
            .comment("Radius in blocks of the slow motion zone of a perfect dodge")
            .defineInRange("slowZoneRadius", 10.0, 1.0, 32.0);

    public static final ModConfigSpec.DoubleValue SLOW_ZONE_SECONDS = COMMON_BUILDER
            .comment("How long everything in the zone stays slowed (bosses: half of it)")
            .defineInRange("slowZoneSeconds", 1.5, 0.1, 10.0);

    public static final ModConfigSpec.IntValue SLOW_ZONE_TICK_RATE = COMMON_BUILDER
            .comment("Slowed mobs and projectiles only move 1 tick out of this many (4 = a quarter of their speed)")
            .defineInRange("slowZoneTickRate", 4, 2, 20);

    public static final ModConfigSpec.DoubleValue SLOW_ZONE_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Minimum seconds between two slow motion zones of the same player")
            .defineInRange("slowZoneCooldownSeconds", 2.5, 0.0, 60.0);

    public static final ModConfigSpec.DoubleValue SLOW_ZONE_COOLDOWN_WITH_PLAYERS_SECONDS = COMMON_BUILDER
            .comment("The same, but used when another player is near (see slowZonePlayerDistance), so the fight is not slowed all the time")
            .defineInRange("slowZoneCooldownWithPlayersSeconds", 4.0, 0.0, 60.0);

    public static final ModConfigSpec.DoubleValue SLOW_ZONE_PLAYER_DISTANCE = COMMON_BUILDER
            .comment("Another player closer than this many blocks makes the longer cooldown apply")
            .defineInRange("slowZonePlayerDistance", 32.0, 0.0, 256.0);

    public static final ModConfigSpec.DoubleValue SLOW_IMMUNITY_SECONDS = COMMON_BUILDER
            .comment("After being slowed, a mob or player cannot be slowed again for this many seconds (stops chains of perfect dodges)")
            .defineInRange("slowImmunitySeconds", 4.0, 0.0, 60.0);

    public static final ModConfigSpec.BooleanValue SLOW_OTHER_PLAYERS = COMMON_BUILDER
            .comment("The zone also slows down the other players inside it")
            .define("slowOtherPlayers", true);

    public static final ModConfigSpec.DoubleValue SLOWED_PLAYER_SPEED_REDUCTION = COMMON_BUILDER
            .comment("How much a slowed player loses of their walking speed (0.7 = they keep 30 %). Attack speed loses half of this and jumps a bit less")
            .defineInRange("slowedPlayerSpeedReduction", 0.7, 0.0, 0.95);

    public static final ModConfigSpec.BooleanValue BREAKFALL = COMMON_BUILDER
            .comment("Press dodge just before landing from a fall to roll and take less fall damage")
            .define("breakfall", true);

    public static final ModConfigSpec.DoubleValue BREAKFALL_REDUCTION = COMMON_BUILDER
            .comment("Part of the fall damage removed by the landing roll (0.75 = 75 % less)")
            .defineInRange("breakfallReduction", 0.75, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue SLIDE = COMMON_BUILDER
            .comment("Crouch while sprinting on the ground to slide")
            .define("slide", true);

    public static final ModConfigSpec.DoubleValue SLIDE_SPEED = COMMON_BUILDER
            .comment("Speed at the start of the slide (sprinting is about 0.28). It slows down little by little")
            .defineInRange("slideSpeed", 0.55, 0.1, 2.0);

    public static final ModConfigSpec.DoubleValue SLIDE_MAX_SECONDS = COMMON_BUILDER
            .comment("Longest slide, in seconds. It also ends when you release the key, hit a wall or lose the speed")
            .defineInRange("slideMaxSeconds", 1.0, 0.2, 5.0);

    public static final ModConfigSpec.DoubleValue SLIDE_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Seconds after a slide before you can slide again")
            .defineInRange("slideCooldownSeconds", 0.6, 0.0, 10.0);

    public static final ModConfigSpec.BooleanValue WALL_RUN = COMMON_BUILDER
            .comment("Jump next to a wall while sprinting (holding the sprint key and forward) to run along it")
            .define("wallRun", true);

    public static final ModConfigSpec.DoubleValue WALL_RUN_SECONDS = COMMON_BUILDER
            .comment("Longest run along a wall, in seconds. At first you barely fall; near the end you slide down little by little")
            .defineInRange("wallRunSeconds", 1.5, 0.3, 5.0);

    public static final ModConfigSpec.DoubleValue WALL_RUN_SPEED = COMMON_BUILDER
            .comment("Speed along the wall (sprinting is about 0.28). About 9 blocks in 1.5 seconds with the default")
            .defineInRange("wallRunSpeed", 0.32, 0.1, 1.5);

    public static final ModConfigSpec.BooleanValue VERTICAL_WALL_RUN = COMMON_BUILDER
            .comment("Jump facing a wall while sprinting (holding the sprint key and forward) to run up it, once per jump")
            .define("verticalWallRun", true);

    public static final ModConfigSpec.DoubleValue VERTICAL_WALL_RUN_BLOCKS = COMMON_BUILDER
            .comment("How many blocks you run up a wall (it takes about 0.8 seconds with the default)")
            .defineInRange("verticalWallRunBlocks", 3.0, 1.0, 10.0);

    public static final ModConfigSpec.IntValue WALL_JUMPS = COMMON_BUILDER
            .comment("Jumps off walls per flight (touching the ground resets it). Turn away from the wall and press jump to kick off"
                    + " it in the direction you look; after each one you can grab or run a wall again, the same one included")
            .defineInRange("wallJumpsPerAir", 3, 1, 10);

    public static final ModConfigSpec.BooleanValue CLIMB = COMMON_BUILDER
            .comment("While running up a wall (or just after), right click to grab it and climb, Assassin's Creed style")
            .define("climb", true);

    public static final ModConfigSpec.DoubleValue CLIMB_GRIP_SECONDS = COMMON_BUILDER
            .comment("Seconds you can keep moving while hanging on a wall before you fall. The grip only drains while moving "
                    + "(and a bit with each climb jump)")
            .defineInRange("climbGripSeconds", 6.0, 1.0, 60.0);

    public static final ModConfigSpec.DoubleValue CLIMB_GRIP_REGEN_SECONDS = COMMON_BUILDER
            .comment("Seconds it takes to recover the full grip while hanging still")
            .defineInRange("climbGripRegenSeconds", 10.0, 1.0, 120.0);

    public static final ModConfigSpec.DoubleValue CLIMB_SHIMMY_SPEED = COMMON_BUILDER
            .comment("Speed when moving sideways (or down) while hanging on a wall")
            .defineInRange("climbShimmySpeed", 0.07, 0.01, 0.5);

    public static final ModConfigSpec.DoubleValue CLIMB_JUMP_POWER = COMMON_BUILDER
            .comment("Upward push of each climb jump (0.5 = about 1.7 blocks)")
            .defineInRange("climbJumpPower", 0.5, 0.2, 1.5);

    public static final ModConfigSpec.DoubleValue CLIMB_BAR_SECONDS = COMMON_BUILDER
            .comment("Seconds the cursor of the climbing minigame takes to cross the bar")
            .defineInRange("climbBarSeconds", 1.2, 0.3, 5.0);

    public static final ModConfigSpec.DoubleValue CLIMB_ZONE_START = COMMON_BUILDER
            .comment("Width of the good zone of the minigame on the first jump (part of the bar, 0.3 = 30 %)")
            .defineInRange("climbZoneStart", 0.3, 0.05, 0.6);

    public static final ModConfigSpec.DoubleValue CLIMB_ZONE_SHRINK = COMMON_BUILDER
            .comment("After each good jump the zone keeps this part of its width (0.8 = 20 % narrower)")
            .defineInRange("climbZoneShrink", 0.8, 0.3, 1.0);

    public static final ModConfigSpec.DoubleValue CLIMB_ZONE_MIN = COMMON_BUILDER
            .comment("The zone never gets narrower than this (part of the bar)")
            .defineInRange("climbZoneMin", 0.08, 0.02, 0.6);

    public static final ModConfigSpec.BooleanValue WALL_SLIDE = COMMON_BUILDER
            .comment("Hold the sneak key in the air facing a wall to slide down it with your hands (no fall damage while sliding)")
            .define("wallSlide", true);

    public static final ModConfigSpec.DoubleValue WALL_SLIDE_SPEED = COMMON_BUILDER
            .comment("Highest speed (blocks per tick) when sliding down a wall. Falling freely reaches about 3.9")
            .defineInRange("wallSlideSpeed", 0.12, 0.02, 1.0);

    public static final ModConfigSpec.BooleanValue HARD_LANDING = COMMON_BUILDER
            .comment("After a very high fall the character lands crouched and stays stunned for a moment, like in Ocarina of Time. "
                    + "The landing roll avoids it")
            .define("hardLanding", true);

    public static final ModConfigSpec.DoubleValue HARD_LANDING_BLOCKS = COMMON_BUILDER
            .comment("Falls of at least this many blocks are hard landings")
            .defineInRange("hardLandingBlocks", 12.0, 4.0, 256.0);

    public static final ModConfigSpec.DoubleValue HARD_LANDING_SECONDS = COMMON_BUILDER
            .comment("Seconds the character stays stunned after a hard landing (cannot walk, jump, dash or dodge; can look around)")
            .defineInRange("hardLandingSeconds", 1.2, 0.1, 5.0);

    public static final ModConfigSpec.BooleanValue CRAWL = COMMON_BUILDER
            .comment("Press the crawl key (V) to lie down and crawl, fitting through 1-block gaps")
            .define("crawl", true);

    public static final ModConfigSpec.BooleanValue CLIMBABLE_BLOCKS = COMMON_BUILDER
            .comment("Players can climb fences, bamboo, chains, iron bars... like a ladder (walk into them or jump; sneak to hold on).",
                    "Only players: animals and monsters do not. The blocks are in the block tag comfysmovements:player_climbable,",
                    "which a datapack can change")
            .define("climbableBlocks", true);

    public static final ModConfigSpec.BooleanValue SHOW_COOLDOWN_HUD = CLIENT_BUILDER
            .comment("Show the grey cooldown circles next to the crosshair")
            .define("showCooldownHud", true);

    public static final ModConfigSpec.DoubleValue HUD_RADIUS = CLIENT_BUILDER
            .comment("Distance (in GUI pixels) from the center of the screen to the cooldown circles")
            .defineInRange("hudRadius", 11.0, 6.0, 60.0);

    public static final ModConfigSpec.DoubleValue HUD_OPACITY = CLIENT_BUILDER
            .comment("Opacity of the cooldown circles (0 = invisible, 1 = solid)")
            .defineInRange("hudOpacity", 0.85, 0.1, 1.0);

    public static final ModConfigSpec.DoubleValue SLOW_MOTION_SCREEN_EFFECT = CLIENT_BUILDER
            .comment("Strength of the blue tint and dark vignette during the slow motion (0 = off, 1 = normal)")
            .defineInRange("slowMotionScreenEffect", 1.0, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue SHOW_DODGED_TEXT = CLIENT_BUILDER
            .comment("Show the floating 'Dodged!' text over the head of whoever does a perfect dodge")
            .define("showDodgedText", true);

    public static final ModConfigSpec.BooleanValue CAMERA_EFFECTS = CLIENT_BUILDER
            .comment("Let the mod move the camera: tilt it while running along walls, dip it on hard landings and turn your view to "
                    + "face the wall when you grab it. Off by default so it does not fight with camera mods (Punchy Moves, Shoulder Surfing...)")
            .define("cameraEffects", false);

    public static final ModConfigSpec.BooleanValue DIVE_ROLL_CAMERA = CLIENT_BUILDER
            .comment("In first person, the camera does a full vertical 360 with the landing rolls (the one at the end of a dive and "
                    + "the landing roll of the dodge key). This one is separate from cameraEffects and is on by default")
            .define("diveRollCamera", true);

    public static final ModConfigSpec.DoubleValue WALL_RUN_CAMERA_TILT = CLIENT_BUILDER
            .comment("Degrees the camera tilts away from the wall while running along it, in first person (0 = no tilt)")
            .defineInRange("wallRunCameraTilt", 8.0, 0.0, 20.0);

    public static final ModConfigSpec.BooleanValue CRAWL_TOGGLE = CLIENT_BUILDER
            .comment("The crawl key switches crawling on and off (false = crawl only while holding the key)")
            .define("crawlToggle", true);

    public static final ModConfigSpec COMMON_SPEC = COMMON_BUILDER.build();
    public static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    // Segundos de config pasados a ticks de juego
    public static int dashCooldownTicks() {
        return toTicks(DASH_COOLDOWN_SECONDS.get());
    }

    public static int dodgeCooldownTicks() {
        return toTicks(DODGE_COOLDOWN_SECONDS.get());
    }

    public static int toTicks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }
}
