package com.comfyghoster.comfysmonitor;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

// Opciones del mod (config/comfysmonitor-client.toml). También se cambian en el juego: Mods > Comfy's Monitor > Config, o en la pantalla
// de ajustes de Comfy's HUD (lee cualquier mod "comfys..." con las claves "comfysmonitor.configuration.<opción>").
// Un "ModConfigSpec" es la descripción de las opciones: su nombre, su valor por defecto, su rango y un comentario en inglés para el archivo
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // En qué esquina va el mini panel (F6)
    public enum Corner implements TranslatableEnum {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("comfysmonitor.configuration.overlayCorner." + name().toLowerCase(Locale.ROOT));
        }
    }

    // ---- Sesiones automáticas: X minutos sin medir nada (coste cero), luego una sesión de Y minutos que lo mide todo y guarda su
    // informe en el histórico; y vuelta a empezar, mientras estés en un mundo
    public static final ModConfigSpec.BooleanValue AUTO_SESSIONS = BUILDER
            .comment("Automatic monitoring sessions while you play: wait (monitor fully off), then measure everything for a while,",
                    "save the report to the history and start again")
            .define("autoSessions", true);

    public static final ModConfigSpec.DoubleValue AUTO_INTERVAL_MINUTES = BUILDER
            .comment("Minutes with the monitor fully off between two automatic sessions")
            .defineInRange("autoIntervalMinutes", 5.0, 0.1, 240.0);

    public static final ModConfigSpec.DoubleValue AUTO_SESSION_MINUTES = BUILDER
            .comment("How long each automatic session measures (minutes)")
            .defineInRange("autoSessionMinutes", 10.0, 0.1, 240.0);

    public static final ModConfigSpec.BooleanValue SHOW_REC_INDICATOR = BUILDER
            .comment("Show a small \"REC\" mark in a corner while a session is recording")
            .define("showRecIndicator", true);

    public static final ModConfigSpec.IntValue SAMPLE_INTERVAL_MS = BUILDER
            .comment("How often (milliseconds) the monitor looks at what the game is doing. Smaller = more precise but a bit more work")
            .defineInRange("sampleIntervalMs", 10, 2, 50);

    public static final ModConfigSpec.DoubleValue STUTTER_MULTIPLIER = BUILDER
            .comment("A frame counts as a stutter when it takes longer than 50 ms and longer than this many times a normal frame")
            .defineInRange("stutterMultiplier", 2.5, 1.5, 6.0);

    public static final ModConfigSpec.EnumValue<Corner> OVERLAY_CORNER = BUILDER
            .comment("Corner of the screen for the small overlay (F6)")
            .defineEnum("overlayCorner", Corner.TOP_LEFT);

    public static final ModConfigSpec.BooleanValue SHOW_OVERLAY = BUILDER
            .comment("Show the small overlay (also toggled with F6)")
            .define("showOverlay", false);

    public static final ModConfigSpec.BooleanValue DARK_MODE = BUILDER
            .comment("Monitor panel in dark mode (night) instead of light mode. Changed with the sun/moon button at the top of the panel")
            .define("darkMode", false);

    public static final ModConfigSpec.BooleanValue WORLD_STATS = BUILDER
            .comment("While the monitor measures, also count particles, sounds, network packets and log lines per mod (World tab).",
                    "Turn it off if you only want the basic numbers: it saves a little work when there are many particles or packets")
            .define("worldStats", true);

    public static final ModConfigSpec.BooleanValue CHAT_WARNINGS = BUILDER
            .comment("Write a warning in the chat when the server lags a lot (under 10 TPS for 10 seconds).",
                    "It only works while the monitor is measuring (a session, the overlay or the panel)")
            .define("chatWarnings", false);

    public static final ModConfigSpec.BooleanValue JFR_ALLOCATION = BUILDER
            .comment("Measure which mods create the most garbage (memory per mod) with Java Flight Recorder.",
                    "Experimental: it costs a little performance, and some Java versions do not have it")
            .define("jfrAllocation", false);

    public static final ModConfigSpec.BooleanValue GPU_SYNC_DIAGNOSTIC = BUILDER
            .comment("Diagnostic mode for the graphics breakdown of 'Hand and post-processing': waits for the graphics card (glFinish)",
                    "before each timestamp of that phase, so work from earlier phases does not leak into it (some AMD and integrated GPUs",
                    "do that). It lowers FPS a lot (20-40 %) while the monitor measures: turn it on for one session and then off")
            .define("gpuSyncDiagnostic", false);

    public static final ModConfigSpec.BooleanValue RELOAD_MEMORY_LOG = BUILDER
            .comment("Write a memory report for every resource reload (F3+T, changing resource packs, game start) in comfysmonitor/recarga-*.txt:",
                    "heap before, peak and after, and which reload listener (textures, models, sounds...) asked for the most memory and time.",
                    "It only works during a reload, so it costs nothing while you play")
            .define("reloadMemoryLog", true);

    static final ModConfigSpec SPEC = BUILDER.build();
}
