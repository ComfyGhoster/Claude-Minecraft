package com.comfyghoster.comfysatlas;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de cliente de Comfy's Atlas (config/comfysatlas-client.toml). Cada una tiene su texto traducido en los archivos de idioma
// ("comfysatlas.configuration.<nombre>")
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue MAP_IN_HAND = BUILDER
            .comment("Holding the Atlas shows the live map on its two pages (off: the pages show plain parchment)")
            .define("mapInHand", true);

    public static final ModConfigSpec.BooleanValue ROTATE_MAP = BUILDER
            .comment("The map in your hands turns with you (where you look is always up). Off: north is always up and the arrow turns")
            .define("rotateMap", false);

    // (hasta el 2027-01-02 se llamaba "handZoom" y era 1: demasiado cerca)
    public static final ModConfigSpec.DoubleValue HAND_ZOOM = BUILDER
            .comment("Zoom of the map in your hands: pixels of the page per block (more = closer, less = more terrain)")
            .defineInRange("handMapZoom", 0.5, 0.1, 4.0);

    public static final ModConfigSpec.DoubleValue BOOK_SIZE = BUILDER
            .comment("How big the book is in first person, held with both hands")
            .defineInRange("bookSize", 1.0, 0.6, 1.5);

    public static final ModConfigSpec.DoubleValue SCREEN_ZOOM = BUILDER
            .comment("Zoom the big map (M) opens with: pixels per block (the wheel changes it, and the book remembers it)")
            .defineInRange("screenZoom", 1.5, 0.03, 8.0);

    public static final ModConfigSpec.BooleanValue HEAD_ICONS = BUILDER
            .comment("Creatures on the map are shown with their face. Off: simple dots")
            .define("headIcons", true);

    public static final ModConfigSpec.DoubleValue ICON_SIZE = BUILDER
            .comment("How big the creature icons are on every map")
            .defineInRange("iconSize", 1.0, 0.4, 3.0);

    public static final ModConfigSpec.BooleanValue MAP_ON_HUD = BUILDER
            .comment("In third person, carrying the Atlas in your inventory shows the map on the screen")
            .define("mapOnHud", true);

    public static final ModConfigSpec.BooleanValue QUESTS_ON_HUD = BUILDER
            .comment("Show your active quests at the left of the screen: just text, dim until something advances")
            .define("questsOnHud", true);

    public static final ModConfigSpec.DoubleValue HUD_ZOOM = BUILDER
            .comment("Zoom of the map on the screen: pixels of the map per block (more = closer)")
            .defineInRange("hudZoom", 1.0, 0.25, 4.0);

    public static final ModConfigSpec.BooleanValue SHOW_CLOUDS = BUILDER
            .comment("Clouds cover the areas you have not explored yet, and clear as you arrive. Off: blank paper")
            .define("showClouds", true);

    public static final ModConfigSpec.BooleanValue SHOW_HOSTILE = BUILDER
            .comment("Show nearby hostile creatures on the map (red border)")
            .define("showHostile", true);

    public static final ModConfigSpec.BooleanValue SHOW_FRIENDLY = BUILDER
            .comment("Show nearby friendly creatures on the map (dark border)")
            .define("showFriendly", true);

    public static final ModConfigSpec.BooleanValue REQUIRE_BOOK = BUILDER
            .comment("The M key only opens the Atlas if you carry one in your inventory. Off: M always works")
            .define("requireBook", true);

    public static final ModConfigSpec.IntValue SHADING = BUILDER
            .comment("Relief shading of the map: 0 = flat, 1 = simple, 2 = soft (light from the north-west and shadows), 3 = soft + contour lines")
            .defineInRange("shading", 2, 0, 3);

    public static final ModConfigSpec.IntValue CHUNKS_PER_TICK = BUILDER
            .comment("How many chunks are drawn into the map each tick (more = the map fills faster, but costs more)")
            .defineInRange("chunksPerTick", 4, 1, 32);

    public static final ModConfigSpec.BooleanValue SAVE_EXPLORED = BUILDER
            .comment("Remember explored areas between sessions (saved per world in the folder comfysatlas/ of the game)")
            .define("saveExplored", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
