package com.comfyghoster.comfysmelodies;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (config/comfysmelodies-client.toml). También se editan en el juego: Mods > Comfy's Melodies > Config
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.push("rhythm");
    }

    // Interruptor general de los silencios. Encendido (de serie): silencios entre canciones y los bucles se apagan tras unos minutos.
    // Apagado: siempre suena música, una canción tras otra, como Melodies antes (estilo Terraria)
    public static final ModConfigSpec.BooleanValue DYNAMIC_SILENCES = BUILDER
            .comment("Dynamic silences: pauses between songs so the music doesn't get tiring. Off: there is always music, song after song (Terraria style)")
            .define("dynamicSilences", true);

    // El menú de pausa no corta la música (de serie). Apagado: como Minecraft, la música se congela al pausar
    public static final ModConfigSpec.BooleanValue MUSIC_IN_PAUSE = BUILDER
            .comment("Keep the music playing in the pause menu. Off: the music freezes while the game is paused, like vanilla")
            .define("musicInPause", true);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SITUATIONS_WITH_PAUSES = BUILDER
            .comment("Situations that behave like vanilla Minecraft: after a song ends there is a silence before the next one.",
                    "The rest (combat, boss, raid, menu) chain songs without pauses.",
                    "Valid names: menu, boss, raid, zombie_moon, combat, underwater, cave, nether, end, night, day")
            .defineListAllowEmpty("situationsWithPauses", List.of("day", "night", "cave", "underwater", "nether", "end"),
                    () -> "day", o -> o instanceof String s && Situation.byName(s) != null);

    // MÚSICA DE BIOMA QUE SE REANUDA: al cambiar de bioma, su tema se pausa (no termina) y, si vuelves antes de biomeResumeMinutes, sigue
    // donde quedó; pasado ese tiempo, la próxima vez empieza de 0
    public static final ModConfigSpec.BooleanValue RESUME_BIOME_MUSIC = BUILDER
            .comment("Biome music is paused (not stopped) when you leave the biome and resumes where it was if you come back in time")
            .define("resumeBiomeMusic", true);

    public static final ModConfigSpec.IntValue BIOME_RESUME_MINUTES = BUILDER
            .comment("Minutes a paused biome song is kept. After that it is released and starts from the beginning next time")
            .defineInRange("biomeResumeMinutes", 5, 1, 30);

    public static final ModConfigSpec.BooleanValue RESUME_CAVE_MUSIC = BUILDER
            .comment("Also pause and resume cave songs that have a biome filter (off = cave songs stop as before)")
            .define("resumeCaveMusic", false);

    // Que la música de Minecraft siga sonando a la vez que la de Comfy's Melodies (por defecto no: se silencia)
    public static final ModConfigSpec.BooleanValue PLAY_WITH_VANILLA = BUILDER
            .comment("Let Minecraft's own music keep playing together with Comfy's Melodies (off = Minecraft's music is muted while ours plays)")
            .define("playWithVanillaMusic", false);

    // En las cuevas, pelear no cambia a la música de combate (suena la de la cueva). Jefes y asaltos sí
    public static final ModConfigSpec.BooleanValue CAVE_KEEPS_MUSIC = BUILDER
            .comment("In caves, fighting does not switch to combat music: the cave ambience keeps playing (bosses and raids still do)")
            .define("caveKeepsMusic", true);

    public static final ModConfigSpec.IntValue PAUSE_MIN_SECONDS = BUILDER
            .comment("Shortest silence between two songs in the situations listed above (seconds)")
            .defineInRange("pauseMinSeconds", 45, 0, 1200);

    public static final ModConfigSpec.IntValue PAUSE_MAX_SECONDS = BUILDER
            .comment("Longest silence between two songs in the situations listed above (seconds)")
            .defineInRange("pauseMaxSeconds", 150, 0, 1200);

    // Los temas de bioma son bucles: sin límite no se callarían nunca mientras sigas en el bioma. Suenan un rato al azar entre estos
    // minutos, se apagan poco a poco, hay un silencio (como entre canciones) y vuelven a empezar. Para no saturar con música
    public static final ModConfigSpec.IntValue LOOP_PLAY_MIN_MINUTES = BUILDER
            .comment("Biome loops (forest, swamp, desert...) play at least this many minutes before fading into a silence",
                    "(only in the situations with pauses listed above). 0 = loops never stop")
            .defineInRange("loopPlayMinMinutes", 3, 0, 60);

    public static final ModConfigSpec.IntValue LOOP_PLAY_MAX_MINUTES = BUILDER
            .comment("Biome loops play at most this many minutes before fading into a silence")
            .defineInRange("loopPlayMaxMinutes", 5, 0, 60);

    public static final ModConfigSpec.IntValue AFTER_COMBAT_SILENCE_SECONDS = BUILDER
            .comment("Silence after a fight (or boss / raid) ends, before the calm music comes back (seconds).",
                    "0 = no silence: the music of the place fades in while the fight music fades out")
            .defineInRange("afterCombatSilenceSeconds", 0, 0, 60);

    static {
        BUILDER.pop();
        BUILDER.push("combat");
    }

    // Para quien quiere disfrutar la música sin que las peleas la corten: apagada, las peleas normales no cambian la canción
    public static final ModConfigSpec.BooleanValue COMBAT_MUSIC = BUILDER
            .comment("Play combat music during normal fights. Off: fights don't interrupt the song that is playing")
            .define("combatMusic", true);

    // Lo mismo para jefes y asaltos (barras de jefe en pantalla)
    public static final ModConfigSpec.BooleanValue BOSS_MUSIC = BUILDER
            .comment("Play boss / raid music when a boss bar is on screen. Off: bosses and raids don't interrupt the song either")
            .define("bossMusic", true);

    // El tema de la luna zombie (si está Comfy's Scary Monsters): toda esa noche, también en las peleas (no en jefes, asaltos ni cuevas)
    public static final ModConfigSpec.BooleanValue ZOMBIE_MOON_MUSIC = BUILDER
            .comment("On a zombie moon night (Comfy's Scary Monsters) its own theme plays all night in the Overworld, also during fights",
                    "(bosses, raids and caves keep their music). Off: the normal night and combat music")
            .define("zombieMoonMusic", true);

    public static final ModConfigSpec.IntValue COMBAT_RADIUS = BUILDER
            .comment("Hostile mobs in attack mode closer than this (blocks) start the combat music")
            .defineInRange("combatRadius", 16, 4, 48);

    public static final ModConfigSpec.IntValue COMBAT_HOLD_SECONDS = BUILDER
            .comment("Seconds without danger before the combat music fades away (avoids jumping back and forth)")
            .defineInRange("combatHoldSeconds", 8, 1, 60);

    public static final ModConfigSpec.IntValue COMBAT_END_SECONDS = BUILDER
            .comment("When no enemy is left nearby (all killed or gone), the combat music ends after only this many seconds")
            .defineInRange("combatEndSeconds", 2, 0, 30);

    static {
        BUILDER.pop();
        BUILDER.push("fades");
    }

    public static final ModConfigSpec.DoubleValue FADE_SECONDS = BUILDER
            .comment("Duration of a normal crossfade between two songs (seconds)")
            .defineInRange("fadeSeconds", 1.5, 0.0, 15.0);

    public static final ModConfigSpec.DoubleValue COMBAT_FADE_IN_SECONDS = BUILDER
            .comment("How fast the combat / boss / raid music comes in (seconds)")
            .defineInRange("combatFadeInSeconds", 1.0, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue COMBAT_FADE_OUT_SECONDS = BUILDER
            .comment("How slowly the combat / boss / raid music goes away when the fight ends (seconds)")
            .defineInRange("combatFadeOutSeconds", 1.5, 0.0, 15.0);

    public static final ModConfigSpec.IntValue STABLE_SECONDS = BUILDER
            .comment("Seconds a new place (cave, biome, underwater...) must last before the music changes.",
                    "Avoids switching songs when you just peek into a cave. Combat, bosses and raids ignore this")
            .defineInRange("stableSeconds", 1, 0, 30);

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
