package com.comfyghoster.comfyshud;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfyshud-client.toml). También se editan dentro del juego: Mods > Comfy's HUD > Config
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // Las tres piezas del HUD que se pueden apagar por separado (van las primeras: es lo que más se busca). Al apagar la barra rápida o la
    // vida vuelven las de Minecraft; el muñeco no tiene equivalente en Minecraft: desaparece sin más
    public static final ModConfigSpec.BooleanValue CUSTOM_HOTBAR = BUILDER
            .comment("Draw the Comfy's hotbar (carved wood, same style as the inventory). Off = the hotbar of Minecraft")
            .define("customHotbar", true);

    public static final ModConfigSpec.BooleanValue SHOW_HEALTH = BUILDER
            .comment("Draw the health, hunger and armor of Comfy's HUD. Off = the hearts, food and armor of Minecraft")
            .define("showHealth", true);

    public static final ModConfigSpec.BooleanValue SHOW_PAPER_DOLL = BUILDER
            .comment("Show the paper doll: your animated character in a corner of the screen. Off = only the experience and the mana, cold and "
                    + "heat bars stay there (and with the hotbar of Minecraft, the experience goes back above it)")
            .define("showPaperDoll", true);

    public static final ModConfigSpec.BooleanValue REPLACE_INVENTORY = BUILDER
            .comment("Open the fantasy inventory instead of the normal one (with the inventory key of Minecraft). "
                    + "The classic inventory (with the recipe book) is always one click away: the gem at the top of the panel")
            .define("replaceInventory", true);

    public static final ModConfigSpec.BooleanValue REPLACE_CREATIVE_INVENTORY = BUILDER
            .comment("In creative mode, open the creative inventory with the style of the fantasy inventory (wooden frame, tabs on the side and "
                    + "your character on the stump). Off = the creative inventory of Minecraft")
            .define("replaceCreativeInventory", true);

    public static final ModConfigSpec.BooleanValue TRASH_SLOT = BUILDER
            .comment("Trash can in the fantasy inventory. It keeps the last item you drop on it (left click = the whole stack, right click = one) and "
                    + "destroys it when you put a different one on top; click with an empty cursor to take it back. It needs Comfy's HUD on the server too")
            .define("trashSlot", true);

    public static final ModConfigSpec.BooleanValue TRASH_CONFIRM = BUILDER
            .comment("Ask for a second click before destroying enchanted or rare items in the trash can")
            .define("trashConfirm", true);

    public static final ModConfigSpec.DoubleValue PANEL_SIZE = BUILDER
            .comment("Size of the inventory panel (1.0 = same size as the HUD: it follows the GUI scale of the game, and only shrinks if it does not fit)")
            .defineInRange("panelSize", 1.0, 0.5, 2.0);

    public static final ModConfigSpec.BooleanValue SHOW_EFFECTS_PANEL = BUILDER
            .comment("Show your active effects (good and bad, with the time left) in a panel to the left of the fantasy inventory and the "
                    + "accessories window. Off: they are only shown at the top right of the screen, as in Minecraft")
            .define("showEffectsPanel", true);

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

    // Cómo se ven la vida y el hambre: ICONS = filas de corazones, muslos y petos (client/StatIcons, por defecto);
    // GLASS = el estilo de antes (corazón de cristal o el orbe, y la manzana)
    public enum StatsStyle {
        ICONS, GLASS
    }

    public static final ModConfigSpec.EnumValue<StatsStyle> STATS_STYLE = BUILDER
            .comment("How health and hunger are shown. ICONS = rows of hearts and drumsticks (2 points each). "
                    + "GLASS = the previous style: a big glass heart (or the health orb, see heartHud) and the hunger apple")
            .defineEnum("statsStyle", StatsStyle.ICONS);

    // Al comer, el muslo y lo que ha rellenado, flotando junto al jugador (client/FoodGain; necesita Comfy's Core)
    public static final ModConfigSpec.BooleanValue FOOD_GAIN = BUILDER
            .comment("When you eat, a drumstick with how much it filled (+1, +2.5...) floats next to you. Needs Comfy's Core")
            .define("foodGain", true);

    // El daño que haces, flotando junto al enemigo (client/DamageNumbers; necesita Comfy's Core)
    public static final ModConfigSpec.BooleanValue DAMAGE_NUMBERS = BUILDER
            .comment("The damage you deal floats next to the enemy, coloured by how strong it was. Needs Comfy's Core (and this mod on the server)")
            .define("damageNumbers", true);

    public static final ModConfigSpec.BooleanValue DAMAGE_NUMBERS_OTHERS = BUILDER
            .comment("In multiplayer, also show the damage dealt by the other players near you")
            .define("damageNumbersOthers", true);

    // El icono de la fila de la armadura
    public enum ArmorIcon {
        CHESTPLATE, SHIELD
    }

    public static final ModConfigSpec.EnumValue<ArmorIcon> ARMOR_ICON = BUILDER
            .comment("Icon of the armor row: a steel chestplate or a shield")
            .defineEnum("armorIcon", ArmorIcon.CHESTPLATE);

    // (Estilo GLASS) La vida como un CORAZÓN DE CRISTAL junto a la manzana (en vez del orbe grande)
    public static final ModConfigSpec.BooleanValue HEART_HUD = BUILDER
            .comment("GLASS style only: show health as a big glass heart next to the hunger apple (off = the big health orb)")
            .define("heartHud", true);

    // Viñeta roja alrededor de la pantalla con poca vida (client/LowHealthVignette)
    public static final ModConfigSpec.BooleanValue LOW_HEALTH_VIGNETTE = BUILDER
            .comment("Low health shows a dark red vignette around the screen, stronger (and beating like a heart) the lower your health")
            .define("lowHealthVignette", true);

    // Latidos del corazón con poca vida (client/Heartbeat): más fuertes y rápidos cuanta menos vida
    public static final ModConfigSpec.BooleanValue LOW_HEALTH_HEARTBEAT = BUILDER
            .comment("Low health plays a heartbeat, louder and faster the lower your health")
            .define("lowHealthHeartbeat", true);

    // Quedarse sin aire bajo el agua se siente, sin indicador (client/LowAir)
    public static final ModConfigSpec.BooleanValue LOW_AIR_EFFECTS = BUILDER
            .comment("Running out of air underwater has no meter: a black vignette closes in, the camera trembles and your heart races (off = Minecraft bubbles)")
            .define("lowAirEffects", true);

    public static final ModConfigSpec.DoubleValue LOW_AIR_SHAKE = BUILDER
            .comment("How much the camera trembles when you run out of air (0 = not at all)")
            .defineInRange("lowAirShake", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue MOUNT_HUD = BUILDER
            .comment("Riding a horse (or any living mount) shows its health in its own orb, next to your portrait")
            .define("mountHud", true);

    public static final ModConfigSpec.BooleanValue HEART_BREAK_SOUND = BUILDER
            .comment("When a strong or critical hit lands (or your health drops very low), the glass heart cracks with a breaking glass sound")
            .define("heartBreakSound", true);

    public static final ModConfigSpec.BooleanValue SHOW_BAR_NUMBERS = BUILDER
            .comment("Show the exact value as numbers next to the health, hunger and mana bars (for example 17.5/20), at 90% opacity")
            .define("showBarValues", true);

    public static final ModConfigSpec.BooleanValue CUSTOM_CROSSHAIR = BUILDER
            .comment("Draw the Comfy's crosshair instead of the vanilla one: \"> <\" in the center (corners when aiming at a creature) and, while "
                    + "your weapon or tool recharges after a hit, a line on each side that fills from the center outwards")
            .define("customCrosshair", true);

    public static final ModConfigSpec.BooleanValue REPLACE_MANA_BAR = BUILDER
            .comment("Hide the mana bar of Iron's Spells 'n Spellbooks (the mana is shown in the portrait HUD)")
            .define("replaceManaBar", true);

    public static final ModConfigSpec.BooleanValue SETTINGS_DARK_MODE = BUILDER
            .comment("Comfy's settings screen in dark mode (night) instead of light mode. Changed with the sun/moon button at the top of the screen")
            .define("settingsDarkMode", false);

    // El clic de 8 bits de los botones (client/RetroClick)
    public static final ModConfigSpec.BooleanValue RETRO_BUTTON_CLICK = BUILDER
            .comment("Buttons make a retro 8-bit click (in every menu of the game). Off = the click of Minecraft, or of your resource pack")
            .define("retroButtonClick", true);

    public static final ModConfigSpec SPEC = BUILDER.build();
}
