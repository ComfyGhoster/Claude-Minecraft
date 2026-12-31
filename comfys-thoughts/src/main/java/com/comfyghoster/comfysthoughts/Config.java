package com.comfyghoster.comfysthoughts;

import java.util.EnumMap;
import java.util.Map;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfysthoughts-client.toml). Los comentarios aparecen en el .toml que ve el jugador
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // Posición del subtítulo primero a propósito: la pantalla de configuración las muestra en este mismo orden
    public static final ModConfigSpec.IntValue SUBTITLE_OFFSET_Y = BUILDER
            .comment("Move the subtitle of the thoughts: pixels down (negative = up)")
            .defineInRange("subtitleOffsetY", 0, -800, 800);

    public static final ModConfigSpec.IntValue SUBTITLE_OFFSET_X = BUILDER
            .comment("Move the subtitle of the thoughts: pixels to the right (negative = left)")
            .defineInRange("subtitleOffsetX", 0, -800, 800);

    public static final ModConfigSpec.DoubleValue VOLUME = BUILDER
            .comment("Volume of the spoken thoughts (1.0 = normal). They also follow the 'Voice & Speech' slider of the sound options")
            .defineInRange("volume", 1.0, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue SHOW_SUBTITLES = BUILDER
            .comment("Show the thought as text on screen, translated to the language of the game")
            .define("showSubtitles", true);

    public static final ModConfigSpec.IntValue GLOBAL_COOLDOWN_SECONDS = BUILDER
            .comment("Minimum seconds of silence between two thoughts, so the character does not talk non-stop")
            .defineInRange("globalCooldownSeconds", 20, 0, 600);

    public static final ModConfigSpec.BooleanValue DUCK_ENABLED = BUILDER
            .comment("Lower the volume of every other sound (including music) while the character speaks")
            .define("duckEnabled", true);

    public static final ModConfigSpec.IntValue DUCK_PERCENT = BUILDER
            .comment("How much the other sounds are lowered while a thought plays (45 = they keep 55 % of their volume)")
            .defineInRange("duckAmount", 45, 0, 100);

    // La MÚSICA va aparte y baja mucho menos (2026-12-24: con el 45 % general la música casi desaparecía al hablar la voz)
    public static final ModConfigSpec.IntValue MUSIC_DUCK_PERCENT = BUILDER
            .comment("How much the MUSIC is lowered while a thought plays (25 = it keeps 75 % of its volume, still clearly audible)")
            .defineInRange("musicDuckAmount", 25, 0, 100);

    public static final ModConfigSpec.BooleanValue VIGNETTE_ENABLED = BUILDER
            .comment("Darken the edges of the screen (cinematic vignette) while the character speaks")
            .define("vignetteEnabled", true);

    public static final ModConfigSpec.DoubleValue VIGNETTE_INTENSITY = BUILDER
            .comment("Multiplier for the vignette (1.0 = corners fade to pure black, 0.0 = invisible). The vignette only touches the edges of the screen")
            .defineInRange("vignetteIntensity", 0.9, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue ZOOM_ENABLED = BUILDER
            .comment("Slightly zoom the camera in during some thoughts. It never happens during combat")
            .define("zoomEnabled", true);

    public static final ModConfigSpec.DoubleValue ZOOM_STRENGTH = BUILDER
            .comment("Multiplier for the zoom of every thought (1.0 = the built-in 3-5 %, 0.0 = no zoom, 2.0 = double)")
            .defineInRange("zoomStrength", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue LOW_HEALTH_POINTS = BUILDER
            .comment("The 'low health' thought triggers when your health drops to this value or lower (in half hearts, 6 = three hearts)")
            .defineInRange("lowHealthPoints", 6.0, 1.0, 19.0);

    public static final ModConfigSpec.IntValue HUNGRY_FOOD_LEVEL = BUILDER
            .comment("The 'hungry' thought triggers when your food level drops to this value or lower (20 = full bar)")
            .defineInRange("hungryFoodLevel", 4, 0, 19);

    public static final ModConfigSpec.IntValue FALL_CRITICAL_BLOCKS = BUILDER
            .comment("A fall of at least this many blocks that leaves you at or below 'lowHealthPoints' triggers the 'critical fall' thought instead of the normal fall one")
            .defineInRange("fallCriticalBlocks", 15, 5, 100);

    public static final ModConfigSpec.IntValue CREEPER_DISTANCE = BUILDER
            .comment("A creeper closer than this many blocks makes the character worry")
            .defineInRange("creeperDistance", 6, 2, 16);

    public static final ModConfigSpec.IntValue DARK_LIGHT_LEVEL = BUILDER
            .comment("In caves, the 'dark' thought triggers when the light level around you is this value or lower (0 = pitch black, 15 = full light)")
            .defineInRange("darkLightLevel", 3, 0, 14);

    public static final ModConfigSpec.IntValue TOOL_LOW_PERCENT = BUILDER
            .comment("The 'tool_low' thought triggers when the item in your hand has this percentage of durability left or less")
            .defineInRange("toolLowDurabilityPercent", 10, 1, 50);

    public static final ModConfigSpec.DoubleValue DIAMOND_FIRST_CHANCE = BUILDER
            .comment("Chance of the thought for the FIRST diamond you see or pick up in each world (1.0 = always)")
            .defineInRange("diamondFirstChance", 1.0, 0.0, 1.0);

    public static final ModConfigSpec.IntValue DIAMOND_COOLDOWN_SECONDS = BUILDER
            .comment("After a diamond thought, no other diamond thought for this many seconds. Stops 'looking at the ore' and 'picking up the diamond' from both talking")
            .defineInRange("diamondCooldownSeconds", 180, 0, 3600);

    public static final ModConfigSpec.IntValue COMBAT_COOLDOWN_SECONDS = BUILDER
            .comment("Minimum seconds between two combat shouts ('Take this!'), only when hitting hostile mobs. The chance (combatChance) is rolled once per opportunity")
            .defineInRange("combatCooldownSeconds", 15, 0, 300);

    public static final ModConfigSpec.IntValue DARK_RELIEF_WINDOW_SECONDS = BUILDER
            .comment("After a 'dark' thought, the character reacts if you light up your surroundings within this many seconds")
            .defineInRange("darkReliefWindowSeconds", 30, 5, 300);

    public static final ModConfigSpec.BooleanValue TOOL_BROKEN_ARMOR = BUILDER
            .comment("Also say a line when a piece of armor breaks (by default only tools, weapons and shields)")
            .define("toolBrokenIncludesArmor", false);

    // Una probabilidad por cada pensamiento (0.0 = nunca, 1.0 = siempre)
    private static final Map<Thought, ModConfigSpec.DoubleValue> CHANCES = new EnumMap<>(Thought.class);

    static {
        for (Thought thought : Thought.values()) {
            CHANCES.put(thought, BUILDER
                    .comment("Chance that the '" + thought.id() + "' thought plays when it happens (0.0 = never, 1.0 = always)")
                    .defineInRange(thought.chanceConfigKey(), thought.defaultChance(), 0.0, 1.0));
        }
    }

    static final ModConfigSpec SPEC = BUILDER.build();

    public static double chance(Thought thought) {
        return CHANCES.get(thought).get();
    }
}
