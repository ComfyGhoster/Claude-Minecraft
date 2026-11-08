package com.comfyghoster.comfysmelodies;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (config/comfysmelodies-client.toml). También se editan en el juego: Mods > Comfy's Melodies > Config
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.push("rhythm");
    }

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SITUATIONS_WITH_PAUSES = BUILDER
            .comment("Situations that behave like vanilla Minecraft: after a song ends there is a silence before the next one.",
                    "The rest (night, combat, boss, raid, menu) chain songs without pauses.",
                    "Valid names: menu, boss, raid, combat, underwater, cave, nether, end, night, day")
            .defineListAllowEmpty("situationsWithPauses", List.of("day", "cave", "underwater", "nether", "end"),
                    () -> "day", o -> o instanceof String s && Situation.byName(s) != null);

    public static final ModConfigSpec.IntValue PAUSE_MIN_SECONDS = BUILDER
            .comment("Shortest silence between two songs in the situations listed above (seconds)")
            .defineInRange("pauseMinSeconds", 30, 0, 1200);

    public static final ModConfigSpec.IntValue PAUSE_MAX_SECONDS = BUILDER
            .comment("Longest silence between two songs in the situations listed above (seconds)")
            .defineInRange("pauseMaxSeconds", 90, 0, 1200);

    public static final ModConfigSpec.IntValue AFTER_COMBAT_SILENCE_SECONDS = BUILDER
            .comment("Silence after a fight (or boss / raid) ends, before the calm music comes back (seconds)")
            .defineInRange("afterCombatSilenceSeconds", 4, 0, 60);

    static {
        BUILDER.pop();
        BUILDER.push("combat");
    }

    public static final ModConfigSpec.IntValue COMBAT_RADIUS = BUILDER
            .comment("Hostile mobs in attack mode closer than this (blocks) start the combat music")
            .defineInRange("combatRadius", 16, 4, 48);

    public static final ModConfigSpec.IntValue COMBAT_HOLD_SECONDS = BUILDER
            .comment("Seconds without danger before the combat music fades away (avoids jumping back and forth)")
            .defineInRange("combatHoldSeconds", 8, 1, 60);

    static {
        BUILDER.pop();
        BUILDER.push("fades");
    }

    public static final ModConfigSpec.DoubleValue FADE_SECONDS = BUILDER
            .comment("Duration of a normal crossfade between two songs (seconds)")
            .defineInRange("fadeSeconds", 3.0, 0.0, 15.0);

    public static final ModConfigSpec.DoubleValue COMBAT_FADE_IN_SECONDS = BUILDER
            .comment("How fast the combat / boss / raid music comes in (seconds)")
            .defineInRange("combatFadeInSeconds", 1.0, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue COMBAT_FADE_OUT_SECONDS = BUILDER
            .comment("How slowly the combat / boss / raid music goes away when the fight ends (seconds)")
            .defineInRange("combatFadeOutSeconds", 4.0, 0.0, 15.0);

    public static final ModConfigSpec.IntValue STABLE_SECONDS = BUILDER
            .comment("Seconds a new place (cave, biome, underwater...) must last before the music changes.",
                    "Avoids switching songs when you just peek into a cave. Combat, bosses and raids ignore this")
            .defineInRange("stableSeconds", 3, 0, 30);

    static {
        BUILDER.pop();
        BUILDER.push("toast");
    }

    public static final ModConfigSpec.BooleanValue NOW_PLAYING_TOAST = BUILDER
            .comment("Show the \"Now playing\" notification when a song starts")
            .define("nowPlayingToast", true);

    public static final ModConfigSpec.IntValue TOAST_SECONDS = BUILDER
            .comment("How long the \"Now playing\" notification stays on screen (seconds)")
            .defineInRange("toastSeconds", 5, 1, 20);

    static {
        BUILDER.pop();
    }

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
