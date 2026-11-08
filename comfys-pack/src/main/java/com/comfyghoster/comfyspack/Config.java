package com.comfyghoster.comfyspack;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfyspack-client.toml). También se editan dentro del juego: Mods > Comfy's Pack > Config
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue REPLACE_INVENTORY = BUILDER
            .comment("Open the fantasy inventory instead of the normal one (with the inventory key of Minecraft). "
                    + "The classic inventory (with the recipe book) is always one click away: the book button")
            .define("replaceInventory", true);

    public static final ModConfigSpec.DoubleValue PANEL_SIZE = BUILDER
            .comment("Size of the inventory panel on the screen (1.0 = as big as it fits)")
            .defineInRange("panelSize", 1.0, 0.5, 1.0);

    public static final ModConfigSpec.BooleanValue SHOW_POUCH = BUILDER
            .comment("Show the leather pouch hanging from the hip of the players")
            .define("showPouch", true);

    public static final ModConfigSpec.BooleanValue SHOW_HIP_COMPASS = BUILDER
            .comment("Show the golden compass hanging from the belt (left side) of every player")
            .define("showHipCompass", true);

    public static final ModConfigSpec.BooleanValue SHOW_COMPASS_HUD = BUILDER
            .comment("Show the compass bar at the top of the screen (cardinal points, other players and your last death point)")
            .define("showCompassHud", true);

    public static final ModConfigSpec.IntValue COMPASS_HUD_WIDTH = BUILDER
            .comment("Width of the compass bar (GUI pixels)")
            .defineInRange("compassHudWidth", 220, 100, 600);

    public static final ModConfigSpec.BooleanValue SHOW_STATUS_HUD = BUILDER
            .comment("Show your character portrait with the health, hunger and mana bars at the top left of the screen")
            .define("showStatusHud", true);

    public static final ModConfigSpec.BooleanValue SHOW_BAR_NUMBERS = BUILDER
            .comment("Show the exact value as numbers next to the health, hunger and mana bars (for example 17.5/20), at 90% opacity")
            .define("showBarValues", true);

    public static final ModConfigSpec.BooleanValue CUSTOM_HOTBAR = BUILDER
            .comment("Draw the fantasy hotbar (same style as the inventory) instead of the vanilla one. "
                    + "With the portrait HUD on, the vanilla hearts, food and armor are hidden too")
            .define("customHotbar", true);

    public static final ModConfigSpec.IntValue HOTBAR_RAISE = BUILDER
            .comment("Extra pixels to lift the hotbar from the bottom edge of the screen")
            .defineInRange("hotbarRaise", 0, 0, 120);

    public static final ModConfigSpec.BooleanValue HIDE_VANILLA_BARS = BUILDER
            .comment("Hide the vanilla hearts, food and armor above the hotbar (they are already in the portrait HUD)")
            .define("hideVanillaBars", false);

    public static final ModConfigSpec.BooleanValue REPLACE_MANA_BAR = BUILDER
            .comment("Hide the mana bar of Iron's Spells 'n Spellbooks (the mana is shown in the portrait HUD)")
            .define("replaceManaBar", true);

    static final ModConfigSpec SPEC = BUILDER.build();
}
