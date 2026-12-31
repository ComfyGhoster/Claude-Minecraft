package com.comfyghoster.comfyscamera;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de la cámara (config/comfyscamera-client.toml). Salen solas en la pantalla de ajustes de Comfy's HUD, por grupos
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // ---- La cámara
    static {
        BUILDER.push("camera");
    }

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Over-the-shoulder camera in third person (F5)")
            .define("shoulderCamera", true);

    public static final ModConfigSpec.BooleanValue EXTRA_F5_MODE = BUILDER
            .comment("Keep the normal camera behind the player as one more step of F5 (first person, shoulder, behind, top-down, front) instead of",
                    "replacing it with the shoulder camera")
            .define("extraF5Mode", false);
    public static final ModConfigSpec.BooleanValue FRONT_VIEW = BUILDER
            .comment("Front third-person view (the camera looking at your face), as a step of F5. Off: F5 skips it and goes back to",
                    "first person")
            .define("frontCamera", true);

    // La transición al cambiar de vista (ViewTransition)
    public static final ModConfigSpec.DoubleValue VIEW_TRANSITION = BUILDER
            .comment("How long the camera takes to glide from one view to another when you change it with F5 (seconds). 0 = instant cut")
            .defineInRange("viewTransition", 0.3, 0.0, 1.0);

    // La vista cenital: desde lo alto, un poco por detrás. El ratón la gira alrededor; subirlo o bajarlo apunta más lejos o más cerca
    public static final ModConfigSpec.BooleanValue TOP_VIEW = BUILDER
            .comment("Top-down view (the camera high above the player), as one more step of F5 after the back view")
            .define("topView", true);

    public static final ModConfigSpec.DoubleValue FRONT_DISTANCE = BUILDER
            .comment("Front view: how far in front of the player the camera is (blocks)")
            .defineInRange("frontDistance", 3.2, 1.0, 8.0);

    public static final ModConfigSpec.DoubleValue FRONT_HEIGHT = BUILDER
            .comment("Front view: how high above the eyes the camera is (blocks)")
            .defineInRange("frontHeight", 0.0, -1.0, 2.0);

    public static final ModConfigSpec.DoubleValue FRONT_SIDE = BUILDER
            .comment("Front view: how far to the side the camera is (blocks, 0 = centered)")
            .defineInRange("frontSide", 0.0, -2.0, 2.0);

    public static final ModConfigSpec.DoubleValue TOP_HEIGHT = BUILDER
            .comment("Top-down view: how high above the eyes the camera is (blocks)")
            .defineInRange("topHeight", 7.0, 2.0, 20.0);

    public static final ModConfigSpec.DoubleValue TOP_BACK = BUILDER
            .comment("Top-down view: how far behind the player the camera is (blocks, 0 = right above)")
            .defineInRange("topBack", 2.5, 0.0, 12.0);

    public static final ModConfigSpec.DoubleValue TOP_ANGLE = BUILDER
            .comment("Top-down view: the angle it starts with (degrees, 85 = straight down). The mouse changes it")
            .defineInRange("topAngle", 62.0, 45.0, 85.0);

    public static final ModConfigSpec.BooleanValue REMEMBER_VIEW = BUILDER
            .comment("Remember whether you were in first or third person and keep it when you join a world again (Minecraft always",
                    "starts in first person). With Comfy's Cinematics, the camera flies there smoothly at the end of the join cinematic")
            .define("rememberView", true);

    public static final ModConfigSpec.DoubleValue SIDE = BUILDER
            .comment("How far to the side of the head the camera is (blocks)")
            .defineInRange("sideOffset", 0.75, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue HEIGHT = BUILDER
            .comment("How high above the eyes the camera is (blocks)")
            .defineInRange("heightOffset", 0.2, -1.0, 2.0);

    public static final ModConfigSpec.BooleanValue AIM_CENTER = BUILDER
            .comment("While drawing a bow (or a trident, or holding a loaded crossbow) the camera moves to the center, right behind the player,",
                    "with the crosshair over them, and a bit closer")
            .define("aimCenter", true);

    // Al apuntar, la cámara sube un poco (como pulsar la flecha de subir unos instantes) para que la cabeza no tape la mira. Se suma a la
    // altura que haya puesto el jugador solo mientras apunta y vuelve sola al soltar (no cambia la altura guardada)
    public static final ModConfigSpec.BooleanValue AIM_RAISE = BUILDER
            .comment("While aiming a bow, crossbow or trident the camera rises a little so the head of the player does not block the view")
            .define("aimRaise", true);

    public static final ModConfigSpec.DoubleValue AIM_RAISE_AMOUNT = BUILDER
            .comment("How much the camera rises while aiming (blocks)")
            .defineInRange("aimRaiseAmount", 0.35, 0.0, 1.5);

    public static final ModConfigSpec.BooleanValue LOOK_DOWN_CENTER = BUILDER
            .comment("Looking down, the camera slides to the center above the player (the crosshair over them), to place blocks under your feet")
            .define("lookDownCenter", true);

    // ---- Encuadres según la situación (Framing)
    public static final ModConfigSpec.BooleanValue FENCE_CAMERA = BUILDER
            .comment("On top of fences and walls the camera goes a bit higher, more centered and farther, to see where you step")
            .define("fenceCamera", true);

    public static final ModConfigSpec.BooleanValue LADDER_CAMERA = BUILDER
            .comment("Climbing ladders and vines the camera centers, rises and moves back a little, to see upwards")
            .define("ladderCamera", true);

    public static final ModConfigSpec.BooleanValue ELYTRA_CAMERA = BUILDER
            .comment("Flying with elytra the camera goes centered behind, farther and higher, tilts with your turns and widens with speed")
            .define("elytraCamera", true);

    public static final ModConfigSpec.BooleanValue PROXIMITY_CAMERA = BUILDER
            .comment("Aiming at a block very close to you the camera loses most of the shoulder offset and gets closer, so the crosshair",
                    "and the block match")
            .define("proximityCamera", true);

    public static final ModConfigSpec.BooleanValue ADAPTIVE_CAMERA = BUILDER
            .comment("Adaptive mode: in tight spaces (a low ceiling, like a house or a small cave, or walls very close) the camera switches",
                    "to first person by itself and back to third person in open spaces. In big caves the third person camera gets a bit closer")
            .define("adaptiveCamera", true);

    public static final ModConfigSpec.BooleanValue MAP_CAMERA = BUILDER
            .comment("Holding a map and looking down the camera comes closer over the shoulder, centered, to read it")
            .define("mapCamera", true);

    public static final ModConfigSpec.BooleanValue TRIDENT_CAMERA = BUILDER
            .comment("Drawing a trident (or a spear from other mods) the camera centers like with a bow")
            .define("tridentCamera", true);

    public static final ModConfigSpec.DoubleValue DISTANCE = BUILDER
            .comment("How far behind the player the camera is (blocks)")
            .defineInRange("distance", 2.6, 1.0, 8.0);

    public static final ModConfigSpec.DoubleValue SMOOTHING = BUILDER
            .comment("How softly the camera follows the player (0 = glued to the player, higher = more delay)")
            .defineInRange("followSmoothing", 0.45, 0.0, 0.9);

    public static final ModConfigSpec.DoubleValue SENSITIVITY = BUILDER
            .comment("Mouse sensitivity while the camera turns on its own: shoulder and top-down views (1 = the same as the game)")
            .defineInRange("sensitivity", 1.0, 0.2, 3.0);

    public static final ModConfigSpec.DoubleValue FADE_DISTANCE = BUILDER
            .comment("When the camera gets closer than this to your head (against a wall), your character becomes see-through")
            .defineInRange("fadeDistance", 1.3, 0.0, 3.0);

    public static final ModConfigSpec.DoubleValue MIN_ALPHA = BUILDER
            .comment("How visible the character stays when the camera is right on top of it (0 = invisible, 1 = solid)")
            .defineInRange("minAlpha", 0.25, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue STEP_SMOOTHING = BUILDER
            .comment("First person: when you step up stairs, slabs or small blocks, the camera and arms rise smoothly instead of jumping")
            .define("stepSmoothing", true);

    public static final ModConfigSpec.DoubleValue STEP_SMOOTHING_STRENGTH = BUILDER
            .comment("How soft that rise is (0 = quick, 1 = very soft)")
            .defineInRange("stepSmoothingStrength", 0.5, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue ARM_STABILITY = BUILDER
            .comment("First person: the arms lag less behind the view when you turn the mouse sharply")
            .define("armStability", true);

    public static final ModConfigSpec.DoubleValue ARM_MAX_SWAY = BUILDER
            .comment("How many degrees the arms can lag behind the view at most")
            .defineInRange("armMaxSway", 8.0, 0.0, 45.0);

    // ---- El movimiento con la cámara al hombro
    static {
        BUILDER.pop();
        BUILDER.push("movement");
    }

    public static final ModConfigSpec.BooleanValue FREE_MOVEMENT = BUILDER
            .comment("Free movement: the camera turns on its own and the character turns towards where it walks. When you attack, use or",
                    "aim, it faces where the crosshair points")
            .define("freeMovement", true);

    public static final ModConfigSpec.DoubleValue TURN_SPEED = BUILDER
            .comment("How quickly the character turns towards where it walks (0.1 = slowly, 1 = at once)")
            .defineInRange("turnSpeed", 0.35, 0.05, 1.0);

    public static final ModConfigSpec.IntValue AIM_HOLD_TICKS = BUILDER
            .comment("After attacking or using something, ticks the character keeps facing the crosshair (20 = 1 second)")
            .defineInRange("aimHoldTicks", 15, 0, 100);

    // ---- Los gestos de cámara (para los mods que quieran leerlos: CameraGestures)
    static {
        BUILDER.pop();
        BUILDER.push("gestures");
    }

    public static final ModConfigSpec.DoubleValue GESTURE_DEGREES = BUILDER
            .comment("How many degrees you must flick the camera to count as a gesture (up, down, left, right). Only matters with a mod that reads these",
                    "gestures")
            .defineInRange("gestureDegrees", 30.0, 5.0, 180.0);

    public static final ModConfigSpec.IntValue GESTURE_WINDOW_TICKS = BUILDER
            .comment("In how many ticks the flick must happen (fewer = it must be quicker)")
            .defineInRange("gestureWindowTicks", 4, 1, 20);

    public static final ModConfigSpec.IntValue GESTURE_VALID_TICKS = BUILDER
            .comment("For how many ticks a gesture can still be used after it happens")
            .defineInRange("gestureValidTicks", 10, 1, 60);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
