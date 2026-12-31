package com.comfyghoster.comfysmonitor.dev;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysmonitor.Config;
import com.comfyghoster.comfysmonitor.MonitorEvents;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Overlay;
import com.comfyghoster.comfysmonitor.client.tabs.HistoryTab;
import com.comfyghoster.comfysmonitor.client.tabs.ModsTab;
import com.comfyghoster.comfysmonitor.core.AllocTracker;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.FrameTimer;
import com.comfyghoster.comfysmonitor.core.History;
import com.comfyghoster.comfysmonitor.core.ModResolver;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.ReportWriter;
import com.comfyghoster.comfysmonitor.core.Session;
import com.comfyghoster.comfysmonitor.core.SessionJson;
import com.comfyghoster.comfysmonitor.core.SessionManager;
import com.comfyghoster.comfysmonitor.core.Severity;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysmonitor-prueba.txt. Prueba completa del monitor (con sesiones
// automáticas cortitas: 0,2 min de espera y 0,3 min de sesión):
// 1. abre (o crea) un mundo de prueba con animales y bloques con datos
// 2. mide los FPS con el monitor APAGADO (esperando la primera sesión) y DURANTE una sesión automática (sin nada a la vista)
// 3. una segunda sesión automática con DevLagMaker encendido (lag a propósito): tiene que salir CRÍTICA y con Comfy's Monitor de culpable
// 4. el mini panel con la marca REC, y una sesión EN DIRECTO (botón REC) con un solo tirón de 150 ms (gravedad "atención") mientras se
//    hacen capturas de todas las pestañas en modo claro y noche (y un mod desplegado)
// 5. el HISTÓRICO: por días y por semanas, un grupo marcado y la ventana de "¿Seguro?", abrir una sesión guardada y borrar una
// 6. JFR (memoria por mod), un informe exportado y, al final, se cierra el juego con una sesión en directo a medias (se guarda "incompleta")
// Todo sale en el registro con "[DevMonitorTest]" y las capturas en run/screenshots/comfysmonitor-*.png
public final class DevMonitorTest {
    private static final String WORLD = "comfysmonitor-prueba";
    private static final String[] TABS = { "summary", "mods", "stutters", "entities", "memory", "gpu" };
    private static int ticks = -1;
    private static final List<Integer> fps = new ArrayList<>();
    private static MonitorScreen screen;

    private DevMonitorTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    // Qué prueba hacer, según el archivo que haya en run/: la completa, o las de cierres inesperados (ver DevCrashTest)
    static final int FULL = 0;
    static final int CRASH = 1;
    static final int HALT = 2;
    static final int VERIFY = 3;
    static final int ADVICE = 4;
    static final int EXTRA = 5;
    static final String[] MARKERS = { "comfysmonitor-prueba.txt", "comfysmonitor-crash.txt", "comfysmonitor-halt.txt", "comfysmonitor-historia.txt",
            "comfysmonitor-consejos.txt", "comfysmonitor-extra.txt" };
    private static int mode = -1;

    private static int findMode(Minecraft mc) {
        for (int m = 0; m < MARKERS.length; m++) {
            if (new File(mc.gameDirectory, MARKERS[m]).exists()) {
                return m;
            }
        }
        return -1;
    }

    private static void startCrashMode(Minecraft mc) {
        mc.options.framerateLimit().set(260);
        mc.options.enableVsync().set(false);
        mc.options.pauseOnLostFocus = false;
        Config.DARK_MODE.set(false);
        // (sin sesiones automáticas: solo la sesión en directo de la prueba)
        SessionManager.autoEnabled = false;
        overlay(false);
        log("empieza la prueba {} ; sesiones guardadas antes: {}", MARKERS[mode], listSessions(mc));
        openWorld(mc);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && mc.getOverlay() == null && mc.level == null && findMode(mc) >= 0) {
                ticks = 0;
                mode = findMode(mc);
                if (mode != FULL) {
                    startCrashMode(mc);
                    return;
                }
                mc.options.framerateLimit().set(260);
                mc.options.enableVsync().set(false);
                mc.options.pauseOnLostFocus = false;
                Config.DARK_MODE.set(false);
                // Sesiones automáticas cortitas para la prueba (se guardan: si no, al recargarse el archivo volverían a 5 y 10 min)
                Config.AUTO_SESSIONS.set(true);
                Config.AUTO_INTERVAL_MINUTES.set(0.2);
                Config.AUTO_SESSION_MINUTES.set(0.3);
                Config.AUTO_SESSIONS.save();
                SessionManager.autoEnabled = true;
                SessionManager.intervalMinutes = 0.2;
                SessionManager.sessionMinutes = 0.3;
                overlay(false);
                log("empieza la prueba; mods conocidos: {}; sesiones guardadas antes: {}", ModResolver.installed(), countSessions(mc));
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        MinecraftServer server = mc.getSingleplayerServer();
        if (t == 5 && mc.screen != null && !(mc.screen instanceof MonitorScreen)) {
            mc.setScreen(null);
        }
        if (t == 20 && server != null) {
            prepareWorld(server, mc.player.getUUID());
        }
        if (mode == ADVICE) {
            DevAdviceTest.tick(mc, t);
            return;
        }
        if (mode == EXTRA) {
            DevExtraTest.tick(mc, t);
            return;
        }
        if (mode != FULL) {
            DevCrashTest.tick(mc, t, mode);
            return;
        }
        if (t % 100 == 0) {
            log("estado: sesión={} ({}), próxima automática en {} ms, monitor encendido={}", SessionManager.recording(),
                    SessionManager.live() ? "directo" : "auto", SessionManager.nextAutoInMs(), Monitor.on);
        }
        // ---- Coste: APAGADO (esperando la primera sesión) y DURANTE una sesión automática
        sampleFps(mc, t, 60, 220, "monitor APAGADO (esperando la sesión automática)");
        sampleFps(mc, t, 280, 560, "DURANTE una sesión automática (sin nada a la vista)");
        sampleFps(mc, t, 620, 820, "monitor APAGADO otra vez (entre sesiones)");
        // ---- Segunda sesión automática con lag a propósito: tiene que salir crítica
        if (t == 825) {
            DevLagMaker.renderLag = true;
            DevLagMaker.serverLag = true;
            DevLagMaker.garbage = true;
            log("DevLagMaker encendido para la 2ª sesión automática");
        }
        if (t == 1215) {
            DevLagMaker.renderLag = false;
            DevLagMaker.serverLag = false;
            DevLagMaker.garbage = false;
            MonitorEvents.setAutoSessions(false);
            log("sesiones automáticas apagadas; archivos: {}", listSessions(mc));
            overlay(true);
        }
        sampleFps(mc, t, 1220, 1380, "mini panel (F6), sin sesión");
        // ---- Sesión en directo (botón REC): mini panel con la marca REC y luego el panel, pestaña a pestaña
        if (t == 1385) {
            SessionManager.toggleLive();
            log("REC: sesión en directo empezada = {}", SessionManager.live());
        }
        if (t == 1415) {
            shot(mc, "mini-panel-rec");
        }
        if (t == 1425) {
            fps.clear();
            screen = new MonitorScreen();
            mc.setScreen(screen);
            log("panel abierto (con la sesión en directo grabando)");
        }
        if (t == 1427) {
            logOpening();
        }
        if (t == 1450) {
            DevLagMaker.lagOnce(150);
        }
        int panelStart = 1435;
        int perTab = 36;
        for (int pass = 0; pass < 2; pass++) {
            int base = panelStart + pass * (TABS.length + 1) * perTab;
            for (int i = 0; i <= TABS.length; i++) {
                int tabStart = base + i * perTab;
                String tab = i < TABS.length ? TABS[i] : "mods";
                String name = (pass == 0 ? "claro-" : "noche-") + (i < TABS.length ? tab : "mods-desplegado");
                if (t == tabStart && screen != null) {
                    if (i == 0 && pass == 1) {
                        Config.DARK_MODE.set(true);
                    }
                    screen.devSelect(tab);
                    if (i == TABS.length) {
                        ModsTab mods = (ModsTab) screen.tab("mods");
                        mods.devExpandTop(screen.devSnapshot());
                    }
                    fps.clear();
                }
                if (t > tabStart && t < tabStart + perTab && (t - tabStart) % 10 == 0) {
                    fps.add(mc.getFps());
                }
                if (t == tabStart + 28) {
                    shot(mc, name);
                }
                if (t == tabStart + perTab - 1) {
                    log("FPS con el panel en '{}' ({}): {} · el panel tarda {} ms por fotograma en dibujarse", tab, pass == 0 ? "claro" : "noche",
                            average(), Fmt.dec(MonitorScreen.drawMs, 3, false));
                }
            }
        }
        int after = panelStart + 2 * (TABS.length + 1) * perTab;
        // ---- Se para la sesión en directo (se guarda) y se mira el histórico
        if (t == after) {
            logSnapshot(Monitor.snapshot);
            SessionManager.toggleLive();
            log("REC: sesión en directo parada (se guarda como terminada)");
        }
        if (t == after + 15 && screen != null) {
            screen.devSelect("history");
        }
        if (t == after + 40) {
            HistoryTab h = history();
            log("histórico ({} sesiones): {}", h == null ? -1 : h.devCount(), h == null ? "" : h.devDescribe());
            shot(mc, "noche-historico-dias");
        }
        if (t == after + 45) {
            Config.DARK_MODE.set(false);
            HistoryTab h = history();
            if (h != null) {
                h.devGrouping(1);
            }
        }
        if (t == after + 60) {
            shot(mc, "claro-historico-semanas");
        }
        if (t == after + 65) {
            HistoryTab h = history();
            if (h != null) {
                h.devGrouping(0);
                h.devSelectGroup(0);
                h.deleteSelected();
            }
        }
        if (t == after + 78) {
            shot(mc, "claro-historico-confirmar");
        }
        if (t == after + 82 && screen != null) {
            // (no se borra: se cancela; luego se borra solo una)
            screen.devConfirm(false);
            HistoryTab h = history();
            int critical = h == null ? -1 : h.devFind(Severity.CRITICAL, Session.AUTO);
            log("se abre la sesión crítica (posición {})", critical);
            if (critical >= 0) {
                h.devOpen(critical);
            }
        }
        if (t == after + 100) {
            shot(mc, "claro-sesion-guardada-resumen");
            Snapshot s = screen == null ? null : screen.devSnapshot();
            if (s != null) {
                log("sesión guardada abierta: pasado={} gravedad={} tirones={} culpable='{}' veredicto={} ({})", s.past, Severity.spanishName(s.severity),
                        s.stutterCount, s.culprit, s.verdict, s.verdictMod);
            }
        }
        if (t == after + 102 && screen != null) {
            screen.devSelect("stutters");
        }
        if (t == after + 118) {
            shot(mc, "claro-sesion-guardada-tirones");
        }
        if (t == after + 122 && screen != null) {
            screen.devSelect("mods");
        }
        if (t == after + 138) {
            shot(mc, "claro-sesion-guardada-mods");
        }
        if (t == after + 142 && screen != null) {
            screen.backToLive();
            screen.devSelect("history");
        }
        if (t == after + 150) {
            HistoryTab h = history();
            int good = h == null ? -1 : h.devFind(Severity.GOOD, Session.AUTO);
            if (good < 0 && h != null) {
                good = h.devFind(Severity.WARN, Session.AUTO);
            }
            SessionJson.Summary e = h == null ? null : h.devEntry(good);
            if (e != null) {
                log("se borra una sesión: {} (existe json={}, txt={})", e.base(), e.json().exists(), e.txt().exists());
                h.devDelete(good);
                screen.devConfirm(true);
                deleted = e;
            }
        }
        if (t == after + 175) {
            if (deleted != null) {
                log("tras borrar {}: json existe={}, txt existe={}", deleted.base(), deleted.json().exists(), deleted.txt().exists());
            }
            shot(mc, "claro-historico-borrado");
            log("archivos ahora: {}", listSessions(mc));
            mc.setScreen(null);
            screen = null;
            DevLagMaker.garbage = true;
        }
        // ---- JFR (memoria por mod): mini panel + basura, apagado y encendido
        int jfr = after + 180;
        sampleFps(mc, t, jfr, jfr + 120, "mini panel + basura, JFR APAGADO");
        if (t == jfr + 120) {
            MonitorEvents.setJfr(true);
        }
        sampleFps(mc, t, jfr + 200, jfr + 320, "mini panel + basura, JFR ENCENDIDO (" + AllocTracker.status + ")");
        if (t == jfr + 330) {
            MonitorEvents.setJfr(false);
            DevLagMaker.garbage = false;
            screen = new MonitorScreen();
            mc.setScreen(screen);
            screen.devSelect("summary");
        }
        if (t == jfr + 345 && screen != null) {
            screen.devExport();
        }
        if (t == jfr + 353) {
            shot(mc, "claro-exportado");
        }
        if (t == jfr + 375) {
            log("informe exportado: {} (error: {})", ReportWriter.lastPath, ReportWriter.lastError);
            mc.setScreen(null);
            screen = null;
            overlay(false);
            // Una última sesión en directo que se queda a medias al cerrar el juego: tiene que guardarse como "incompleta"
            SessionManager.toggleLive();
        }
        if (t == jfr + 420) {
            Config.DARK_MODE.set(false);
            Config.AUTO_SESSIONS.set(true);
            Config.AUTO_INTERVAL_MINUTES.set(5.0);
            Config.AUTO_SESSION_MINUTES.set(10.0);
            Config.AUTO_SESSIONS.save();
            log("fin de la prueba (se cierra el juego con una sesión en directo grabando)");
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    private static SessionJson.Summary deleted;

    private static HistoryTab history() {
        return screen == null ? null : (HistoryTab) screen.tab("history");
    }

    private static int countSessions(Minecraft mc) {
        File[] files = ReportWriter.folder(mc.gameDirectory).listFiles((d, n) -> n.startsWith("sesion-") && n.endsWith(".json"));
        return files == null ? 0 : files.length;
    }

    static String listSessions(Minecraft mc) {
        File[] files = ReportWriter.folder(mc.gameDirectory).listFiles((d, n) -> n.startsWith("sesion-"));
        if (files == null) {
            return "-";
        }
        StringBuilder b = new StringBuilder();
        for (File f : files) {
            b.append(f.getName()).append(" (").append(f.length()).append(" B); ");
        }
        return b.toString();
    }

    // Enciende o apaga el mini panel también en el archivo de opciones (si no, al recargarse el archivo volvería a como estaba)
    static void overlay(boolean show) {
        Config.SHOW_OVERLAY.set(show);
        Config.SHOW_OVERLAY.save();
        Monitor.setOverlay(show);
    }

    // Toma FPS una vez por segundo entre "from" y "to" (sin contar el primer segundo) y al final apunta la media
    static void sampleFps(Minecraft mc, int t, int from, int to, String label) {
        if (t == from) {
            fps.clear();
        }
        if (t > from + 20 && t <= to && (t - from) % 20 == 0) {
            fps.add(mc.getFps());
        }
        if (t == to) {
            log("FPS {}: {}{}", label, average(), Monitor.overlayVisible() ? " · el mini panel tarda " + Fmt.dec(Overlay.drawMs, 3, false) + " ms por fotograma" : "");
        }
    }

    private static String average() {
        if (fps.isEmpty()) {
            return "sin datos";
        }
        double sum = 0;
        for (int v : fps) {
            sum += v;
        }
        double avg = sum / fps.size();
        return Fmt.dec(avg, 1, false) + " FPS (" + Fmt.dec(1000.0 / Math.max(1, avg), 2, false) + " ms por fotograma) " + fps;
    }

    private static void logOpening() {
        StringBuilder b = new StringBuilder();
        long from = MonitorScreen.devOpenedAtFrame;
        for (long k = from; k < from + 6 && k < FrameTimer.frames; k++) {
            b.append(Fmt.dec(FrameTimer.FRAME_MS[(int) (k & (FrameTimer.CAP - 1))], 1, false)).append(" ms; ");
        }
        log("primer dibujo del panel: {} ms · fotogramas al abrir: {} · mediana normal {} ms", Fmt.dec(MonitorScreen.devFirstFrameMs, 2, false), b,
                Fmt.dec(com.comfyghoster.comfysmonitor.core.Sampler.medianFrameMs, 1, false));
    }

    private static void logSnapshot(Snapshot s) {
        log("resumen en directo: FPS {} · 1% {} · veredicto {} ({}) · GPU {} ms ({}) · CPU {} % · coste del muestreo {} %", Fmt.dec(s.fps, 0, false),
                Fmt.dec(s.low1, 0, false), s.verdict, s.verdictMod, Fmt.dec(s.gpuFrameMs, 2, false), s.gpuStatus, Fmt.dec(s.processCpu, 0, false),
                Fmt.dec(s.samplerCostPct, 2, false));
        for (int i = 0; i < s.culprits.length; i++) {
            Snapshot.ModRow m = s.culprits[i];
            log("  sospechoso {}: {} puntuación {} dibujo {}% servidor {}% tirones {} ({} ms)", i + 1, m.name, Fmt.dec(m.score, 1, false),
                    Fmt.dec(m.render10, 1, false), Fmt.dec(m.server10, 1, false), m.stutterTop, Fmt.dec(m.stutterMs, 0, false));
        }
    }

    static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysmonitor-" + name + ".png", mc.getMainRenderTarget(),
                message -> log("captura {}: {}", name, message.getString()));
    }

    static void log(String text, Object... args) {
        Monitor.LOG.info("[DevMonitorTest] t=" + ticks + " " + text, args);
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    // De día, en creativo, con animales alrededor y una fila de cofres, hornos y tolvas (bloques con datos)
    private static void prepareWorld(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            p.setGameMode(GameType.CREATIVE);
            ServerLevel level = p.serverLevel();
            level.setDayTime(6000L);
            BlockPos base = p.blockPosition();
            EntityType<?>[] types = { EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN, EntityType.VILLAGER };
            int count = 0;
            for (int i = 0; i < 40; i++) {
                EntityType<?> type = types[i % types.length];
                int x = base.getX() + 4 + (i % 8) * 2;
                int z = base.getZ() + 6 + (i / 8) * 2;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                Entity e = type.create(level);
                if (e != null) {
                    e.moveTo(x + 0.5, y, z + 0.5, 0.0f, 0.0f);
                    level.addFreshEntity(e);
                    count++;
                }
            }
            int blocks = 0;
            for (int i = 0; i < 24; i++) {
                int x = base.getX() - 6 - (i % 6);
                int z = base.getZ() + 6 + (i / 6);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                var state = i % 3 == 0 ? Blocks.CHEST.defaultBlockState() : i % 3 == 1 ? Blocks.FURNACE.defaultBlockState()
                        : Blocks.HOPPER.defaultBlockState();
                level.setBlockAndUpdate(new BlockPos(x, y, z), state);
                blocks++;
            }
            p.teleportTo(level, base.getX() + 0.5, p.getY(), base.getZ() - 4.5, 0.0f, 20.0f);
            log("mundo preparado: {} animales, {} bloques con datos", count, blocks);
        });
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261121L, true, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
    }
}
