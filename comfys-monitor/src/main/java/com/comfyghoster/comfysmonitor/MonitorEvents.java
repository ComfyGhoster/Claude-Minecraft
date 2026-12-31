package com.comfyghoster.comfysmonitor;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Overlay;
import com.comfyghoster.comfysmonitor.core.ChatWarnings;
import com.comfyghoster.comfysmonitor.core.EntityStats;
import com.comfyghoster.comfysmonitor.core.FrameTimer;
import com.comfyghoster.comfysmonitor.core.GpuTimer;
import com.comfyghoster.comfysmonitor.core.Hotspots;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.Sampler;
import com.comfyghoster.comfysmonitor.core.StartupProfiler;
import com.comfyghoster.comfysmonitor.core.WorldStats;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import com.comfyghoster.comfysmonitor.core.SessionManager;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Los "eventos": avisos que NeoForge da en momentos concretos (empieza un fotograma, acaba un tick del servidor, se pulsa una tecla...).
// Aquí nos apuntamos a los que necesita el monitor. Cada uno mira primero si el monitor está encendido: si no, se va sin hacer nada.
// "Prioridad" HIGHEST = de los primeros en enterarse; LOWEST = de los últimos (así el cronómetro incluye el trabajo de los otros mods)
public final class MonitorEvents {
    // Las teclas: Y abre (y cierra) el panel, F6 enciende o apaga el mini panel. Salen en Opciones > Controles, en la categoría
    // "Comfy's Monitor". IN_GAME: no se disparan mientras escribes en el chat
    public static final KeyMapping PANEL_KEY = new KeyMapping("key.comfysmonitor.panel", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Y, "key.categories.comfysmonitor");
    public static final KeyMapping OVERLAY_KEY = new KeyMapping("key.comfysmonitor.overlay", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, "key.categories.comfysmonitor");

    private static boolean wasOn;
    private static boolean wasDetail;

    private MonitorEvents() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(PANEL_KEY);
            event.register(OVERLAY_KEY);
        });
        modBus.addListener((RegisterGuiLayersEvent event) -> event
                .registerAboveAll(ResourceLocation.fromNamespaceAndPath(ComfysMonitor.MODID, "overlay"), Overlay::render));
        modBus.addListener((ModConfigEvent.Loading event) -> applyConfig(event.getConfig().getSpec()));
        modBus.addListener((ModConfigEvent.Reloading event) -> applyConfig(event.getConfig().getSpec()));

        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderFrameEvent.Pre.class, event -> framePre());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderFrameEvent.Post.class, event -> GpuTimer.mark(GpuTimer.FRAME_END));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.class, MonitorEvents::stage);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderGuiEvent.Pre.class, event -> GpuTimer.mark(GpuTimer.GUI_START));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ClientTickEvent.Pre.class, event -> {
            if (Monitor.on) {
                FrameTimer.clientTickPre(System.nanoTime());
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ClientTickEvent.Post.class, event -> {
            if (Monitor.on) {
                long now = System.nanoTime();
                FrameTimer.clientTickPost(now);
                boolean paused = Minecraft.getInstance().isPaused();
                Monitor.gamePaused = paused;
                if (paused) {
                    Monitor.lastPausedNs = now;
                }
            }
            keys();
            SessionManager.tick(Minecraft.getInstance());
            StartupProfiler.clientTick(Minecraft.getInstance());
            ChatWarnings.clientTick(Minecraft.getInstance());
            if (Monitor.on) {
                Hotspots.clientTick(Minecraft.getInstance());
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Pre.class, event -> {
            if (Monitor.on) {
                FrameTimer.serverTickPre(System.nanoTime());
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerTickEvent.Post.class, event -> {
            if (Monitor.on) {
                FrameTimer.serverTickPost(System.nanoTime());
                Hotspots.serverTick();
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> Monitor.serverThread = event.getServer().getRunningThread());
        // La carga: la pantalla de título marca el final; entrar a un mundo empieza al arrancar el servidor de dentro o al conectar
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Opening.class, event -> {
            if (event.getNewScreen() instanceof net.minecraft.client.gui.screens.TitleScreen) {
                StartupProfiler.onTitle();
            } else if (event.getNewScreen() instanceof net.minecraft.client.gui.screens.ConnectScreen) {
                StartupProfiler.joinStarted();
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerAboutToStartEvent.class, event -> StartupProfiler.joinStarted());
        // Al salir del mundo (o cerrar el juego): la sesión a medias se guarda, marcada como incompleta
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> SessionManager.onLeaveWorld());
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> {
            Monitor.serverThread = null;
            FrameTimer.serverStopped();
        });
    }

    // Copia las opciones del archivo a variables rápidas (y enciende o apaga lo que toque)
    private static void applyConfig(Object spec) {
        if (spec != Config.SPEC) {
            return;
        }
        Monitor.intervalMs = Config.SAMPLE_INTERVAL_MS.get();
        ChatWarnings.enabled = Config.CHAT_WARNINGS.get();
        Monitor.trackers = Config.WORLD_STATS.get();
        Monitor.stutterMultiplier = Config.STUTTER_MULTIPLIER.get().floatValue();
        Monitor.jfrWanted = Config.JFR_ALLOCATION.get();
        com.comfyghoster.comfysmonitor.core.GpuTimer.syncDiagnostic = Config.GPU_SYNC_DIAGNOSTIC.get();
        SessionManager.autoEnabled = Config.AUTO_SESSIONS.get();
        SessionManager.intervalMinutes = Config.AUTO_INTERVAL_MINUTES.get();
        SessionManager.sessionMinutes = Config.AUTO_SESSION_MINUTES.get();
        Overlay.showRec = Config.SHOW_REC_INDICATOR.get();
        Monitor.setOverlay(Config.SHOW_OVERLAY.get());
    }

    // Al empezar cada fotograma (en el hilo de dibujo)
    private static void framePre() {
        if (Monitor.renderThread == null) {
            // (la primera vez: este es el hilo de dibujo; ahora ya se puede arrancar el muestreador)
            Monitor.renderThread = Thread.currentThread();
            Sampler.start();
        }
        boolean on = Monitor.on;
        boolean detail = Monitor.detail;
        if (!on) {
            if (wasOn) {
                FrameTimer.pause();
            }
            if (wasDetail) {
                GpuTimer.stop();
            }
            wasOn = false;
            wasDetail = false;
            return;
        }
        if (wasDetail && !detail) {
            GpuTimer.stop();
        }
        wasOn = true;
        wasDetail = detail;
        try {
            Minecraft mc = Minecraft.getInstance();
            int limit = mc.level != null || (mc.screen == null && mc.getOverlay() == null) ? mc.getWindow().getFramerateLimit() : 60;
            Monitor.fpsLimit = limit;
            Monitor.vsync = mc.options.enableVsync().get();
            long now = System.nanoTime();
            FrameTimer.framePre(now, limit);
            EntityStats.resetRenderDepth();
            GpuTimer.mark(GpuTimer.FRAME_START);
            com.comfyghoster.comfysmonitor.core.GpuSpans.frameStart();
            // (2 veces por segundo: cuántas partículas hay vivas)
            WorldStats.countActive(now);
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] Error al medir un fotograma: {}", t.toString());
        }
    }

    // Las fases del dibujo del mundo (para la pestaña Gráfica)
    private static void stage(RenderLevelStageEvent event) {
        if (!Monitor.detail) {
            return;
        }
        RenderLevelStageEvent.Stage stage = event.getStage();
        int mark;
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            mark = GpuTimer.AFTER_SKY;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            mark = GpuTimer.AFTER_TERRAIN;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            mark = GpuTimer.AFTER_ENTITIES;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            mark = GpuTimer.AFTER_BLOCK_ENTITIES;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || stage == RenderLevelStageEvent.Stage.AFTER_TRIPWIRE_BLOCKS) {
            mark = GpuTimer.AFTER_TRANSLUCENT;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            mark = GpuTimer.AFTER_PARTICLES;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            mark = GpuTimer.AFTER_LEVEL;
        } else {
            return;
        }
        GpuTimer.mark(mark);
    }

    // Las teclas (se miran cada tick)
    private static void keys() {
        Minecraft mc = Minecraft.getInstance();
        while (PANEL_KEY.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                mc.setScreen(new MonitorScreen());
            }
        }
        while (OVERLAY_KEY.consumeClick()) {
            toggleOverlay();
        }
    }

    public static void toggleOverlay() {
        boolean show = !Config.SHOW_OVERLAY.get();
        Config.SHOW_OVERLAY.set(show);
        Config.SHOW_OVERLAY.save();
        Monitor.setOverlay(show);
    }

    public static void setAutoSessions(boolean value) {
        Config.AUTO_SESSIONS.set(value);
        Config.AUTO_SESSIONS.save();
        SessionManager.autoEnabled = value;
    }

    public static void setJfr(boolean value) {
        Config.JFR_ALLOCATION.set(value);
        Config.JFR_ALLOCATION.save();
        Monitor.jfrWanted = value;
    }

    public static void setDarkMode(boolean value) {
        Config.DARK_MODE.set(value);
        Config.DARK_MODE.save();
    }
}
