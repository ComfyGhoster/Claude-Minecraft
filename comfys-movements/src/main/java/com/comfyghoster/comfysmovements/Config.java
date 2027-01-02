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

    public static final ModConfigSpec.BooleanValue DASH_HOP = COMMON_BUILDER
            .comment("If there is a low fence, wall or fence gate ahead (up to 1 block high), the dash on the ground hops over it. Vanilla fences are 1.5 high: install Comfy's Behaviours, which makes them 1 high for players, to use it")
            .define("dashHop", true);

    public static final ModConfigSpec.BooleanValue FENCE_VAULT = COMMON_BUILDER
            .comment("Sprinting into a low fence, wall or closed fence gate (up to ~1.25 high) jumps it automatically with a parkour vault: a hand on top",
                    "and the legs over to the side, keeping your speed. Vanilla fences are 1.5 high: install Comfy's Behaviours, which makes them 1 high for players, to use it")
            .define("fenceVault", true);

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
            .comment("Forward push of the long jump (dash while sprinting on the ground)")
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
            .comment("Press jump again in the air to jump once more. It also resets the fall distance")
            .define("doubleJump", true);

    public static final ModConfigSpec.DoubleValue DOUBLE_JUMP_POWER = COMMON_BUILDER
            .comment("Upward push of the double jump (a normal jump is 0.42)")
            .defineInRange("doubleJumpPower", 0.5, 0.1, 1.5);

    public static final ModConfigSpec.DoubleValue DODGE_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Seconds before the dodge (E) can be used again. The landing roll uses the same cooldown")
            .defineInRange("dodgeCooldown", 1.6, 0.2, 30.0);

    public static final ModConfigSpec.DoubleValue DODGE_SPEED = COMMON_BUILDER
            .comment("Push of the dodge (it fades over half a second). About 3.5 blocks with the default")
            .defineInRange("dodgeSpeed", 0.6, 0.1, 3.0);

    public static final ModConfigSpec.BooleanValue AIR_DODGE = COMMON_BUILDER
            .comment("Allow dodging in the air too (once per jump). Falling with the ground right below, the key does the landing roll instead")
            .define("airDodge", true);

    public static final ModConfigSpec.BooleanValue DODGE_BALL = COMMON_BUILDER
            .comment("Press jump during a dodge to turn it into a spinning ball jump: it keeps the speed of the dodge, you can steer it a little and",
                    "it rolls on for a moment when it lands. It does not use up the double jump")
            .define("dodgeBall", true);

    public static final ModConfigSpec.DoubleValue DODGE_BALL_LIFT = COMMON_BUILDER
            .comment("Upward push of the ball jump (a normal jump is 0.42)")
            .defineInRange("dodgeBallHeight", 0.34, 0.1, 1.5);

    public static final ModConfigSpec.BooleanValue GROUND_POUND = COMMON_BUILDER
            .comment("Press crouch in the air to stop, flip and drop straight down on your backside. It hurts and throws back the monsters around")
            .define("groundPound", true);

    public static final ModConfigSpec.DoubleValue GROUND_POUND_MIN_HEIGHT = COMMON_BUILDER
            .comment("The ground pound needs at least this many free blocks below your feet (a normal jump reaches 1.25), so that crouching just",
                    "before landing does not trigger it")
            .defineInRange("groundPoundMinHeight", 0.9, 0.0, 16.0);

    public static final ModConfigSpec.DoubleValue GROUND_POUND_SPEED = COMMON_BUILDER
            .comment("Falling speed of the ground pound (blocks per tick)")
            .defineInRange("groundPoundSpeed", 1.3, 0.4, 3.5);

    public static final ModConfigSpec.DoubleValue GROUND_POUND_DAMAGE = COMMON_BUILDER
            .comment("Damage of the ground pound (2 = one heart), right below you; at the edge of the area, half of it")
            .defineInRange("groundPoundDamage", 4.0, 0.0, 100.0);

    public static final ModConfigSpec.DoubleValue GROUND_POUND_DAMAGE_PER_BLOCK = COMMON_BUILDER
            .comment("Extra damage for each block fallen during the ground pound")
            .defineInRange("groundPoundDamagePerBlock", 0.6, 0.0, 20.0);

    public static final ModConfigSpec.DoubleValue GROUND_POUND_MAX_DAMAGE = COMMON_BUILDER
            .comment("The ground pound never does more damage than this")
            .defineInRange("groundPoundMaxDamage", 12.0, 0.0, 200.0);

    public static final ModConfigSpec.DoubleValue GROUND_POUND_RADIUS = COMMON_BUILDER
            .comment("How far (blocks) the ground pound reaches around you")
            .defineInRange("groundPoundRadius", 3.0, 0.5, 10.0);

    public static final ModConfigSpec.IntValue DODGE_INVULNERABLE_TICKS = COMMON_BUILDER
            .comment("Ticks (20 = 1 second) at the start of the dodge in which hits and projectiles do not touch you. "
                    + "Explosions, falls, fire, lava, potions and the void still hurt")
            .defineInRange("dodgeInvulnerability", 11, 0, 20);

    // (estas tres opciones cambiaron de nombre al hacer el esquive más fácil: así los valores nuevos llegan también a quien ya
    // tenía el archivo de configuración. Antes: dodgeCooldownSeconds 2,5, dodgeInvulnerableTicks 7, perfectDodgeTicks 3)
    public static final ModConfigSpec.IntValue PERFECT_DODGE_TICKS = COMMON_BUILDER
            .comment("If a hit arrives in the first ticks of the dodge (you pressed the key just before it), it is a perfect dodge: the slow motion zone appears and the dodge cooldown resets, so you can dodge endlessly")
            .defineInRange("perfectDodgeTime", 9, 0, 20);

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
            .comment("Speed at the start of the slide on flat ground (sprinting is about 0.28). It slows down quickly on flat ground; going downhill it gains speed")
            .defineInRange("slideFlatLaunchSpeed", 0.5, 0.1, 2.0);

    public static final ModConfigSpec.DoubleValue SLIDE_JUMP_BOOST = COMMON_BUILDER
            .comment("Small forward push when jumping out of a slide (blocks per tick added to the speed). 0 = none")
            .defineInRange("slideJumpBoost", 0.18, 0.0, 0.6);

    public static final ModConfigSpec.DoubleValue SLIDE_MAX_SECONDS = COMMON_BUILDER
            .comment("Longest slide on flat ground, in seconds (downhill it lasts while you keep going down). Releasing the key does not stop it: it ends when you jump, hit a wall or lose the speed")
            .defineInRange("slideFlatDuration", 0.7, 0.2, 5.0);

    public static final ModConfigSpec.DoubleValue SLIDE_BRAKE_SECONDS = COMMON_BUILDER
            .comment("At the end of a slide you keep sliding a bit more while losing speed, and then stand up. Seconds of that braking. 0 = stand up at once")
            .defineInRange("slideBrakeSeconds", 0.5, 0.0, 2.0);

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

    // Saltos entre paredes por vuelo. 0 = SIN LÍMITE (por defecto desde nov. 2026: se puede ir de pared en pared sin fin)
    public static final ModConfigSpec.IntValue WALL_JUMP_LIMIT = COMMON_BUILDER
            .comment("Jumps off walls per flight (0 = unlimited). Turn away from the wall and press jump to kick off it in the direction you"
                    + " look; after each one you can grab or run a wall again, the same one included")
            .defineInRange("wallJumpLimit", 0, 0, 50);

    // CORRER POR LA PARED solo con la cámara ESTABLE: hay que mirar a lo largo de la pared (como mucho este ángulo de desvío) durante
    // este tiempo antes de que empiece a correr; mirando hacia fuera, Espacio salta en esa dirección en vez de correr
    public static final ModConfigSpec.DoubleValue WALL_RUN_STEADY_SECONDS = COMMON_BUILDER
            .comment("Seconds you must keep the camera looking along the wall before a wall run starts (so you do not start running by accident)")
            .defineInRange("wallRunSteadySeconds", 0.25, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue WALL_RUN_STEADY_ANGLE = COMMON_BUILDER
            .comment("How far (degrees) the camera may point away from the wall direction and still count as steady for a wall run")
            .defineInRange("wallRunSteadyAngle", 28.0, 5.0, 60.0);

    public static final ModConfigSpec.BooleanValue WALL_BACKFLIP = COMMON_BUILDER
            .comment("Double jumping while holding back (S) does a backflip that throws you backwards (also right after jumping off "
                    + "a wall), instead of the normal double jump. In first person the camera flips with it")
            .define("wallBackflip", true);

    public static final ModConfigSpec.BooleanValue CLIMB = COMMON_BUILDER
            .comment("Hang on walls: while sliding down a wall (right click), left click to cling to it; move sideways with A/D and jump in any direction")
            .define("climb", true);

    public static final ModConfigSpec.DoubleValue CLIMB_SHIMMY_SPEED = COMMON_BUILDER
            .comment("Speed when moving sideways (or down) while hanging on a wall")
            .defineInRange("climbShimmySpeed", 0.07, 0.01, 0.5);

    public static final ModConfigSpec.DoubleValue CLIMB_JUMP_POWER = COMMON_BUILDER
            .comment("Upward push of each climb jump (0.5 = about 1.7 blocks)")
            .defineInRange("climbJumpPower", 0.5, 0.2, 1.5);

    public static final ModConfigSpec.BooleanValue WALL_SLIDE = COMMON_BUILDER
            .comment("Right click in the air next to a wall to slide down it with one hand on the wall (no fall damage). Left click while sliding to cling")
            .define("wallSlide", true);

    public static final ModConfigSpec.DoubleValue WALL_SLIDE_SPEED = COMMON_BUILDER
            .comment("Highest speed (blocks per tick) when sliding down a wall. Falling freely reaches about 3.9")
            .defineInRange("wallSlideSpeed", 0.12, 0.02, 1.0);

    public static final ModConfigSpec.DoubleValue SAFE_FALL_EXTRA = COMMON_BUILDER
            .comment("Extra blocks you can fall without damage (vanilla: damage from 4 blocks; with 1.0, from 5). Movements makes it easier "
                    + "to fall from high places, so falls hurt a little less")
            .defineInRange("safeFallExtraBlocks", 1.0, 0.0, 10.0);

    public static final ModConfigSpec.BooleanValue HARD_LANDING = COMMON_BUILDER
            .comment("After a very high fall the character lands crouched and stays stunned for a moment. "
                    + "The landing roll avoids it")
            .define("hardLanding", true);

    public static final ModConfigSpec.DoubleValue HARD_LANDING_BLOCKS = COMMON_BUILDER
            .comment("Falls of at least this many blocks are hard landings")
            .defineInRange("hardLandingBlocks", 12.0, 4.0, 256.0);

    public static final ModConfigSpec.DoubleValue HARD_LANDING_SECONDS = COMMON_BUILDER
            .comment("Seconds the character stays stunned after a hard landing (cannot walk, jump, dash or dodge; can look around)")
            .defineInRange("hardLandingSeconds", 1.2, 0.1, 5.0);

    public static final ModConfigSpec.BooleanValue LANDING_SLOWDOWN = COMMON_BUILDER
            .comment("After landing from some height (3+ blocks) the character absorbs the fall and is slower for a moment (more from 6+ blocks)")
            .define("landingSlowdown", true);

    public static final ModConfigSpec.BooleanValue CANNONBALL = COMMON_BUILDER
            .comment("Falling from high places (8+ blocks) you curl into a cannonball on your own and, into water, make a big splash. In smaller falls, "
                    + "press jump (with the double jump already used) to do it; that one also falls a bit faster")
            .define("cannonball", true);

    public static final ModConfigSpec.BooleanValue HAY_LANDING = COMMON_BUILDER
            .comment("Falling from 3+ blocks onto a hay bale: you flop on your back, bounce and get up (you can't move for a moment) "
                    + "and take no fall damage")
            .define("hayLanding", true);

    public static final ModConfigSpec.BooleanValue CRAWL = COMMON_BUILDER
            .comment("Press the crawl key (V) to lie down and crawl, fitting through 1-block gaps")
            .define("crawl", true);

    public static final ModConfigSpec.BooleanValue DOOR_BASH = COMMON_BUILDER
            .comment("Running (sprinting) into a closed wooden door bashes it open with the shoulder. Glass blocks and panes in the way are smashed too (and drop themselves). Not in adventure mode or protected areas")
            .define("doorBash", true);

    // Correr con hambre (client/HungrySprint)
    public static final ModConfigSpec.BooleanValue HUNGRY_SPRINT = COMMON_BUILDER
            .comment("You can keep sprinting with 3 drumsticks of food or less (vanilla does not let you), but slower, limping and with a small",
                    "chance of tripping")
            .define("hungrySprint", true);

    public static final ModConfigSpec.DoubleValue HUNGRY_SPRINT_MULTIPLIER = COMMON_BUILDER
            .comment("Sprint speed while hungry compared to normal sprinting (0.87 = 13 % slower; walking is about 0.77)")
            .defineInRange("hungrySprintMultiplier", 0.87, 0.5, 1.0);

    public static final ModConfigSpec.DoubleValue HUNGRY_TRIP_CHANCE = COMMON_BUILDER
            .comment("Chance of tripping for each second sprinted while hungry (0.01 = 1 %: about once every minute and a half). 0 = never")
            .defineInRange("hungryTripChance", 0.01, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue DRAW_SPRINT = COMMON_BUILDER
            .comment("Sprint (and fast sprint) while drawing a bow or loading a crossbow. Vanilla slows you to 20 % and does not let you sprint.",
                    "Walking without sprinting is still slowed down, as in vanilla")
            .define("drawSprint", true);

    public static final ModConfigSpec.BooleanValue FAST_SPRINT = COMMON_BUILDER
            .comment("Fast sprint: while already sprinting, release the sprint key and then HOLD it again to run faster (cartoon-style arms).",
                    "Releasing it goes back to normal sprinting")
            .define("fastSprint", true);

    public static final ModConfigSpec.DoubleValue FAST_SPRINT_MULTIPLIER = COMMON_BUILDER
            .comment("Fast sprint speed compared to normal sprinting (1.25 = 25 % faster)")
            .defineInRange("fastSprintMultiplier", 1.25, 1.0, 2.5);

    public static final ModConfigSpec.DoubleValue FAST_SPRINT_DASH_MULTIPLIER = COMMON_BUILDER
            .comment("Boosted dash: using the dash (Q) while fast sprinting pushes you this much further than a normal dash "
                    + "(1.45 = 45 % more speed). 1 = no boost")
            .defineInRange("fastSprintDashMultiplier", 1.45, 1.0, 3.0);

    public static final ModConfigSpec.DoubleValue FAST_SPRINT_EXHAUSTION = COMMON_BUILDER
            .comment("Extra hunger (exhaustion) per block run while fast sprinting, on top of normal sprinting (vanilla sprinting costs 0.1 per "
                    + "block: 0.05 = 50 % more). 0 = no extra cost")
            .defineInRange("fastSprintExhaustion", 0.05, 0.0, 0.5);

    public static final ModConfigSpec.BooleanValue FLIGHT_MOVES = COMMON_BUILDER
            .comment("Creative flight: fast sprint, dash (Q) and dodge (E) while flying, sprinting straight up and down, and flying straight up",
                    "when looking up. Elytra are not affected")
            .define("flightMoves", true);

    public static final ModConfigSpec.BooleanValue FLIGHT_FOLLOWS_LOOK = COMMON_BUILDER
            .comment("Flying forward in creative goes where you look: look down to fly down, look up to fly up (off: always level, like Minecraft)")
            .define("flightFollowsLook", true);

    public static final ModConfigSpec.DoubleValue FLIGHT_FAST_MULTIPLIER = COMMON_BUILDER
            .comment("Fast sprint while flying in creative, compared to sprinting in flight (1.6 = 60 % faster)")
            .defineInRange("flightFastMultiplier", 1.6, 1.0, 4.0);

    public static final ModConfigSpec.DoubleValue FLIGHT_DASH_SPEED = COMMON_BUILDER
            .comment("Speed of the dash while flying in creative, in blocks per tick (2.4 = about 14 blocks)")
            .defineInRange("flightDashSpeed", 2.4, 0.5, 6.0);

    public static final ModConfigSpec.BooleanValue FAST_ROW = COMMON_BUILDER
            .comment("Fast rowing: in a boat, hold the sprint key while rowing forward to row faster (the oars move faster too). "
                    + "Costs some hunger, and needs more than 3 hunger shanks, like sprinting")
            .define("fastRow", true);

    public static final ModConfigSpec.DoubleValue FAST_ROW_MULTIPLIER = COMMON_BUILDER
            .comment("Fast rowing speed compared to normal rowing, on water (1.3 = 30 % faster). The oars move this much faster too")
            .defineInRange("fastRowMultiplier", 1.3, 1.0, 2.0);

    public static final ModConfigSpec.DoubleValue FAST_ROW_EXHAUSTION = COMMON_BUILDER
            .comment("Hunger (exhaustion) per block travelled while fast rowing (normal rowing costs nothing; swimming costs 0.01 and "
                    + "sprinting 0.1 per block). 0 = free")
            .defineInRange("fastRowExhaustion", 0.02, 0.0, 0.5);

    public static final ModConfigSpec.BooleanValue SWIM_SPRINT_ONCE = COMMON_BUILDER
            .comment("Press the sprint key once while in the water to start fast swimming (also at the surface, where vanilla needs the head "
                    + "under water). It lasts while you keep moving forward and stops when you stop, sneak or leave the water")
            .define("swimSprintOnce", true);

    public static final ModConfigSpec.DoubleValue SWIM_FAST_MULTIPLIER = COMMON_BUILDER
            .comment("Fast swimming speed compared to vanilla fast swimming (1 = the same, 1.6 = 60 % faster)")
            .defineInRange("swimFastMultiplier", 1.6, 1.0, 4.0);

    public static final ModConfigSpec.BooleanValue SWIM_DASH = COMMON_BUILDER
            .comment("Press jump (Space) while swimming to dash where the camera points, up and down included")
            .define("swimDash", true);

    public static final ModConfigSpec.DoubleValue SWIM_DASH_SPEED = COMMON_BUILDER
            .comment("Push of the swim dash (blocks per tick). The water slows it down quickly: about 5 blocks with the default")
            .defineInRange("swimDashSpeed", 0.75, 0.1, 3.0);

    public static final ModConfigSpec.DoubleValue SWIM_DASH_COOLDOWN_SECONDS = COMMON_BUILDER
            .comment("Seconds before the swim dash can be used again (it resets when a dolphin jump leaves the water)")
            .defineInRange("swimDashCooldownSeconds", 1.5, 0.2, 30.0);

    public static final ModConfigSpec.BooleanValue SWIM_DASH_USES_JUMP = COMMON_BUILDER
            .comment("Swim dash with Space instead of the dash key (Q). Off: Q dashes in the water like on land and Space always swims up")
            .define("swimDashWithSpace", false);

    public static final ModConfigSpec.BooleanValue SWIM_DOLPHIN = COMMON_BUILDER
            .comment("Dashing upwards near the surface throws you out of the water like a dolphin, and the dash cooldown resets when you leave the water so you can chain jumps")
            .define("swimDolphinJump", true);

    public static final ModConfigSpec.DoubleValue SWIM_DOLPHIN_LAUNCH = COMMON_BUILDER
            .comment("Upward speed (blocks per tick) with which the dolphin jump leaves the water. A normal jump is 0.42; about 3 blocks high with the default")
            .defineInRange("swimDolphinLaunchSpeed", 0.75, 0.3, 1.6);

    public static final ModConfigSpec.DoubleValue SWIM_DOLPHIN_REACH = COMMON_BUILDER
            .comment("Highest distance (in blocks) from your eyes to the water surface for the dash to become a dolphin jump")
            .defineInRange("swimDolphinReach", 3.0, 0.5, 8.0);

    public static final ModConfigSpec.BooleanValue SWIM_SURFACE_FLOAT = COMMON_BUILDER
            .comment("At the water surface you float with your head out (you can breathe) and do not sink. You only dive by swimming fast",
                    "(sprint key) while looking down at least swimDiveLook degrees; otherwise fast swimming skims along the surface")
            .define("swimSurfaceFloat", true);

    public static final ModConfigSpec.DoubleValue SWIM_SINK_SPEED = COMMON_BUILDER
            .comment("Hold sneak in the water to dive straight down fast: speed in blocks per tick (0 = off)")
            .defineInRange("swimSinkSpeed", 0.42, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue SWIM_DODGE = COMMON_BUILDER
            .comment("Dodge in the water, like when flying in creative")
            .define("swimDodge", true);

    public static final ModConfigSpec.DoubleValue WATER_CAMERA = COMMON_BUILDER
            .comment("How much the camera moves with you in the water: floating, every stroke, turns, and much more when waves drag you (0 = not at all)")
            .defineInRange("waterCamera", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue SWIM_BACKWARD = COMMON_BUILDER
            .comment("Swimming backwards (S in the water, also underwater): how much faster than Minecraft (1 = the same)")
            .defineInRange("swimBackward", 1.35, 1.0, 3.0);

    public static final ModConfigSpec.DoubleValue WATER_PRESSURE = COMMON_BUILDER
            .comment("Water pressure: how much slower you swim UP at 40 blocks deep or more (0.65 = 65% slower; it starts at 5 blocks; 0 = off).",
                    "Conduit Power cancels it")
            .defineInRange("waterPressure", 0.65, 0.0, 0.75);

    // (hasta el 2027-01-02 era "swimDiveAngle", 20 grados: se sumergía sin querer)
    public static final ModConfigSpec.DoubleValue SWIM_DIVE_LOOK = COMMON_BUILDER
            .comment("Degrees you must look down, while swimming fast at the surface, to dive")
            .defineInRange("swimDiveLook", 50.0, 5.0, 80.0);

    public static final ModConfigSpec.BooleanValue CLIMBABLE_BLOCKS = COMMON_BUILDER
            .comment("Players can climb fences, bamboo, chains, iron bars... like a ladder (walk into them or jump; sneak to hold on).",
                    "Only players: animals and monsters do not. The blocks are in the block tag comfysmovements:player_climbable,",
                    "which a datapack can change")
            .define("climbableBlocks", true);

    public static final ModConfigSpec.BooleanValue BETTER_CLIMBING = CLIENT_BUILDER
            .comment("Better ladders (like the mod Better Climbing): climbing speeds up the longer you keep going up, looking down makes you",
                    "go down faster, you can jump off a ladder and bumping into one without pushing does not make you climb.",
                    "Applies to everything vanilla lets you climb (ladders, vines, scaffolding...). Off automatically if the mod better_climbing is installed")
            .define("betterClimbing", true);

    public static final ModConfigSpec.DoubleValue BETTER_CLIMBING_UP_BOOST = CLIENT_BUILDER
            .comment("Climbing-up speed multiplier after a full 3 seconds of nonstop climbing (1 = no acceleration; the base is always 1.25x)")
            .defineInRange("betterClimbingUpBoost", 2.0, 1.0, 4.0);

    public static final ModConfigSpec.DoubleValue BETTER_CLIMBING_LOOK_ANGLE = CLIENT_BUILDER
            .comment("Degrees you must look down to go down a ladder faster than normal (90 = straight down gives the top speed)")
            .defineInRange("betterClimbingLookAngle", 20.0, 0.0, 85.0);

    public static final ModConfigSpec.DoubleValue BETTER_CLIMBING_MAX_DOWN = CLIENT_BUILDER
            .comment("Top speed (blocks per tick) going down a ladder while looking straight down (vanilla is 0.15)")
            .defineInRange("betterClimbingMaxDownSpeed", 0.4, 0.15, 1.0);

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
            .comment("Strength of the screen effect during the slow motion (cold veil, glowing edges and ripples) (0 = off, 1 = normal)")
            .defineInRange("slowMotionScreenEffect", 1.0, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue SHOW_DODGED_TEXT = CLIENT_BUILDER
            .comment("Show the floating 'Dodged!' text over the head of whoever does a perfect dodge")
            .define("showDodgedText", true);

    public static final ModConfigSpec.BooleanValue CAMERA_EFFECTS = CLIENT_BUILDER
            .comment("Let the mod move the camera: tilt it while running along walls, dip it on hard landings and turn your view to "
                    + "face the wall when you grab it. Off by default so it does not fight with camera mods (Punchy Moves, Shoulder Surfing...)")
            .define("cameraEffects", false);

    public static final ModConfigSpec.BooleanValue DIVE_ROLL_CAMERA = CLIENT_BUILDER
            .comment("In first person, the camera does a full vertical 360 with the forward rolls (the one at the end of a dive, "
                    + "the landing roll of the dodge key and the forward dodge). This one is separate from cameraEffects and is on by default")
            .define("diveRollCamera", true);

    public static final ModConfigSpec.DoubleValue WALL_RUN_CAMERA_TILT = CLIENT_BUILDER
            .comment("Degrees the camera tilts away from the wall while running along it, in first person (0 = no tilt)")
            .defineInRange("wallRunCameraTilt", 8.0, 0.0, 20.0);

    public static final ModConfigSpec.BooleanValue CRAWL_TOGGLE = CLIENT_BUILDER
            .comment("The crawl key switches crawling on and off (false = crawl only while holding the key)")
            .define("crawlToggle", true);

    public static final ModConfigSpec.DoubleValue DOOR_BASH_CAMERA_SHAKE = CLIENT_BUILDER
            .comment("How much the camera shakes when you bash a door open, in first and third person (1 = normal, 0 = off)")
            .defineInRange("doorBashCameraShake", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue GROUND_POUND_BLOCKS = CLIENT_BUILDER
            .comment("When a ground pound hits the floor, the blocks around jump up in a wave (only a drawing: no real block moves)")
            .define("groundPoundBlocks", true);

    public static final ModConfigSpec.DoubleValue GROUND_POUND_CAMERA_SHAKE = CLIENT_BUILDER
            .comment("How much the camera shakes when a ground pound hits the floor (1 = normal, 0 = off)")
            .defineInRange("groundPoundCameraShake", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue SLIDE_WIND_HUD = CLIENT_BUILDER
            .comment("Wind effect on the screen (light vignette and speed lines) while you slide")
            .define("slideWindHud", true);

    public static final ModConfigSpec.DoubleValue FLIGHT_WIND = CLIENT_BUILDER
            .comment("Wind on the screen while flying in creative: the faster you fly, the more wind (0 = off, 1 = full)")
            .defineInRange("flightWind", 0.7, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue DASH_WIND = CLIENT_BUILDER
            .comment("Wind when you dash (Q): air rings when you start, wind streaks and low mist along the way (HD trails, not particles)")
            .define("dashWind", true);

    public static final ModConfigSpec.DoubleValue BOOSTED_DASH_FOV = CLIENT_BUILDER
            .comment("Boosted dash (dash while fast sprinting): how many degrees the field of view widens for an instant (0 = off)")
            .defineInRange("boostedDashFov", 7.0, 0.0, 20.0);

    public static final ModConfigSpec.BooleanValue DASH_AFTERIMAGES = CLIENT_BUILDER
            .comment("Afterimages when you dash: translucent copies of the body left behind along the way, which fade away")
            .define("dashAfterimages", true);

    public static final ModConfigSpec.BooleanValue CRAWL_ALL_FOURS = CLIENT_BUILDER
            .comment("Draw crawling players on all fours (hands and knees on the ground, with bent elbows and",
                    "knees) instead of the stiff vanilla pose. Only changes how it looks: crawling still fits through 1-block gaps")
            .define("crawlAllFours", true);

    public static final ModConfigSpec.BooleanValue CRAWL_INTERRUPT = CLIENT_BUILDER
            .comment("Stop crawling when you do something with your hands (attack, mine, place...), use an item (eat, drink, draw a "
                    + "bow, block...) or get hit")
            .define("crawlInterrupt", true);

    public static final ModConfigSpec.BooleanValue CRAWL_CANCEL_ON_MOVE = CLIENT_BUILDER
            .comment("Stop crawling when you start sprinting (jumping does not: you keep crawling)")
            .define("crawlCancelOnMove", true);

    // CAMINAR LENTO (ver client/SlowWalk)
    public static final ModConfigSpec.BooleanValue SLOW_WALK = CLIENT_BUILDER
            .comment("The slow walk key (Caps Lock by default) switches between walking slowly and walking normally. You can still sprint;",
                    "when you stop sprinting you walk slowly again. It only changes when you press the key")
            .define("slowWalk", true);

    public static final ModConfigSpec.DoubleValue SLOW_WALK_SPEED = CLIENT_BUILDER
            .comment("How fast you walk in slow walk mode (1 = normal speed)")
            .defineInRange("slowWalkSpeed", 0.45, 0.15, 0.85);

    public static final ModConfigSpec.BooleanValue SWIM_ANIMATIONS = CLIENT_BUILDER
            .comment("Draw the new swimming animations (arm strokes, kicks, dash glide and dolphin jump) on all players.",
                    "Off = Minecraft's normal swimming pose")
            .define("swimAnimations", true);

    public static final ModConfigSpec.BooleanValue SWIM_EFFECTS = CLIENT_BUILDER
            .comment("Water trails behind the hands and feet while swimming fast, the rings and streaks of the swim dash and a few bubbles")
            .define("swimEffects", true);

    public static final ModConfigSpec.BooleanValue SWIM_COOLDOWN_BAR = CLIENT_BUILDER
            .comment("Show the thin swim dash cooldown bar above the air bar while swimming")
            .define("swimCooldownBar", true);

    public static final ModConfigSpec.BooleanValue DASH_ANIMATIONS = CLIENT_BUILDER
            .comment("Animations of the dash, long jump, air and cliff dives, double jump, backflips, back handspring, door bash and "
                    + "cannonball. Off = the moves still work, without their animation (so other mods can animate the player)")
            .define("dashAnimations", true);

    public static final ModConfigSpec.BooleanValue DODGE_ANIMATIONS = CLIENT_BUILDER
            .comment("Animations of the dodges, backstep and rolls (landing roll, dive roll). Off = the moves still work, without animation")
            .define("dodgeAnimations", true);

    public static final ModConfigSpec.BooleanValue WALL_ANIMATIONS = CLIENT_BUILDER
            .comment("Animations of wall running, wall jumping, wall sliding, climbing and mantling ledges. Off = the moves still work, "
                    + "without animation")
            .define("wallAnimations", true);

    public static final ModConfigSpec.BooleanValue SLIDE_ANIMATION = CLIENT_BUILDER
            .comment("Animation (and dust) of the slide. Off = the slide still works, without animation")
            .define("slideAnimation", true);

    public static final ModConfigSpec.BooleanValue JUMP_ANIMATIONS = CLIENT_BUILDER
            .comment("Normal jumps have their own animation: standing, walking and running jumps (and sometimes a front flip)")
            .define("jumpAnimations", true);

    public static final ModConfigSpec.BooleanValue TRIDENT_JUMPS = CLIENT_BUILDER
            .comment("With a trident in the hand, jumping plants it in the ground and pushes off it, and the double jump is a slash at the ground below")
            .define("tridentJumps", true);

    public static final ModConfigSpec.BooleanValue TRIDENT_JUMP_CAMERA = CLIENT_BUILDER
            .comment("In first person, the view looks down at the ground during the double jump with a trident (the body lies face down)")
            .define("tridentJumpCamera", true);

    public static final ModConfigSpec.DoubleValue JUMP_FLIP_CHANCE = CLIENT_BUILDER
            .comment("Chance that a normal jump is a front flip (never two in a row). 0 = never")
            .defineInRange("jumpFlipChance", 0.2, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue JUMP_PUNCHY_VARIANT = CLIENT_BUILDER
            .comment("With Punchy Moves installed, its own jump animation is one more random variant of the jumps (as likely as the "
                    + "ninja jump, never twice in a row). Off = only this mod's jumps")
            .define("jumpPunchyVariant", true);

    public static final ModConfigSpec.BooleanValue FALL_ANIMATIONS = CLIENT_BUILDER
            .comment("Flailing arms and legs while falling from very high, and the landing animations (soft from 3+ blocks, heavy from 6+)")
            .define("fallAnimations", true);

    // (Las opciones de primera persona, firstPersonAnimations y firstPersonYieldToPunchy, y la de los dobleces, limbBends, están ahora en
    // Comfy's Core: config/comfyscore-client.toml. Core copió los valores que había aquí la primera vez que arrancó)
    // (Las del CUERPO VIVO, proceduralWalk, walkBodyDrop, handReach, containerHands, lookReach, sunShade, edgeBalance, hungerLimp,
    // ladderBodyLock, stealthCrouch, eatAnimation y ladderAnimation, están ahora en Comfy's Animations: config/comfysanimations-client.toml.
    // Animations copia los valores que había aquí la primera vez que arranca)

    // Salto de pared "suelto" (en el aire junto a una pared): solo con un giro brusco de cámara de al menos estos grados, de la pared hacia fuera, en el
    // último instante (0 = sin exigirlo). (Hasta el 2027-01-02 era "wallJumpFlickAngle", 35 grados en 0,4 s: salía con mover la cámara normal)
    public static final ModConfigSpec.DoubleValue WALL_JUMP_FLICK_ANGLE = CLIENT_BUILDER
            .comment("Free wall jump (in the air next to a wall, not wall-running or sliding): only after a sharp camera turn of at least",
                    "these degrees in the last quarter of a second, from the wall towards where you want to go. 0 = always allowed")
            .defineInRange("wallJumpFlick", 60.0, 0.0, 180.0);

    // ---- FLOTAR EN LO ALTO DEL SALTO (client/JumpHang, 2026-12-22): el salto no se siente tan rápido
    public static final ModConfigSpec.BooleanValue JUMP_HANG = CLIENT_BUILDER
            .comment("Hang time: at the top of a jump the character floats for a moment (low gravity that eases back to normal), so jumps do",
                    "not feel so fast. The jump height does not change (still 1.25 blocks). Not in water, on ladders, with elytra, levitation",
                    "or slow falling, while riding, or during a dash, dodge, slide, vault or wall move")
            .define("jumpHang", true);

    public static final ModConfigSpec.IntValue JUMP_HANG_MILLIS = CLIENT_BUILDER
            .comment("How long the float at the top of the jump lasts (milliseconds; 50 = one tick). The jump stays in the air about half",
                    "of this longer")
            .defineInRange("jumpHangMillis", 200, 50, 400);

    public static final ModConfigSpec.DoubleValue JUMP_HANG_GRAVITY = CLIENT_BUILDER
            .comment("Gravity at the start of the float (1 = normal, 0 = none). It eases back to normal by the end of the float")
            .defineInRange("jumpHangGravity", 0.1, 0.0, 1.0);

    // (jumpHangDoubleJump se quitó el 2026-12-24: el doble salto ya nunca flota, solo el primer salto)

    public static final ModConfigSpec.BooleanValue JUMP_HANG_KEEP_DISTANCE = CLIENT_BUILDER
            .comment("While floating the air slows you down a little, so a sprint jump reaches as far as in vanilla (parkour gaps stay the",
                    "same). Off = the float also carries you a bit further")
            .define("jumpHangKeepDistance", true);

    public static final ModConfigSpec COMMON_SPEC = COMMON_BUILDER.build();
    public static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    // ¿Se dibuja la animación de este movimiento? (los ajustes de Animaciones: cada grupo se puede apagar para usar las de otros mods)
    public static boolean animationEnabled(Move move) {
        if (!CLIENT_SPEC.isLoaded()) {
            return true;
        }
        return switch (move) {
            case JUMP_STAND, JUMP_WALK, JUMP_RUN, JUMP_FLIP, JUMP_STAND_MIRROR, JUMP_WALK_MIRROR, JUMP_RUN_MIRROR, JUMP_MARIO, JUMP_STAR,
                    JUMP_CHEER -> JUMP_ANIMATIONS.get();
            case FALLING, FALL_GLIDE, LAND_LIGHT, LAND_SOFT, LAND_HEAVY, LAND_LIGHT_EARLY, LAND_SOFT_EARLY, LAND_HEAVY_EARLY, HARD_LANDING,
                    HAY_LANDING -> FALL_ANIMATIONS.get();
            case DASH_FORWARD, DASH_BACK, DASH_LEFT, DASH_RIGHT, LONG_JUMP, AIR_DIVE, CLIFF_DIVE, DOUBLE_JUMP, BACK_HANDSPRING,
                    WALL_BACKFLIP, DOOR_BASH, CANNONBALL, FENCE_VAULT, GROUND_POUND, GROUND_POUND_LAND, FLY_DASH -> DASH_ANIMATIONS.get();
            case DODGE_FORWARD, DODGE_LEFT, DODGE_RIGHT, DODGE_BACK, BACKSTEP, BREAKFALL, DIVE_ROLL, DODGE_BALL, FLY_DODGE_LEFT, FLY_DODGE_RIGHT,
                    FLY_DODGE_BACK, FLY_DODGE_FORWARD, FLY_ROLL_LEFT, FLY_ROLL_RIGHT -> DODGE_ANIMATIONS.get();
            case WALL_RUN_LEFT, WALL_RUN_RIGHT, WALL_RUN_UP, WALL_JUMP, WALL_SLIDE, CLIMB_HANG, CLIMB_SHIMMY_LEFT, CLIMB_SHIMMY_RIGHT,
                    CLIMB_UP, LEDGE_MANTLE, CLING_JUMP, WALL_JUMP_ALT, LEDGE_HANG, LEDGE_SHIMMY_LEFT, LEDGE_SHIMMY_RIGHT -> WALL_ANIMATIONS.get();
            case SLIDE -> SLIDE_ANIMATION.get();
            default -> true;
        };
    }

    // Segundos de config pasados a ticks de juego
    public static int dashCooldownTicks() {
        return toTicks(DASH_COOLDOWN_SECONDS.get());
    }

    public static int dodgeCooldownTicks() {
        return toTicks(DODGE_COOLDOWN_SECONDS.get());
    }

    public static int swimDashCooldownTicks() {
        return toTicks(SWIM_DASH_COOLDOWN_SECONDS.get());
    }

    public static int toTicks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }
}
