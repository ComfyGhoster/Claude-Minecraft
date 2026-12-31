package com.comfyghoster.comfysmonitor.dev;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.tabs.AnalysisTab;
import com.comfyghoster.comfysmonitor.client.tabs.HistoryTab;
import com.comfyghoster.comfysmonitor.client.tabs.MemoryTab;
import com.comfyghoster.comfysmonitor.client.tabs.ModsTab;
import com.comfyghoster.comfysmonitor.core.ChatWarnings;
import com.comfyghoster.comfysmonitor.core.ClassHistogram;
import com.comfyghoster.comfysmonitor.core.Compare;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.ModAnalysis;
import com.comfyghoster.comfysmonitor.core.ModrinthLookup;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.SessionManager;
import com.comfyghoster.comfysmonitor.core.StartupProfiler;

import net.minecraft.client.Minecraft;

// Herramienta de desarrollo (archivo run/comfysmonitor-extra.txt): prueba de lo demás:
// ANÁLISIS (resumen, lista, ficha de un mod, dependencias, carga, exportar el mapa y la información de Modrinth), el ÁRBOL DE LLAMADAS,
// la MEMORIA POR MOD, COMPARAR dos sesiones, los AVISOS EN EL CHAT y lo que cuesta todo (FPS y primer dibujo de cada pestaña)
final class DevExtraTest {
    private static MonitorScreen screen;

    private DevExtraTest() {
    }

    static void tick(Minecraft mc, int t) {
        if (t == 30) {
            SessionManager.autoEnabled = false;
            DevMonitorTest.overlay(true);
            screen = new MonitorScreen();
            mc.setScreen(screen);
            screen.devSelect("analysis");
        }
        if (t == 31) {
            DevMonitorTest.log("análisis: ocupado={} {}/{} · primer dibujo de la pestaña '{}': {} ms", ModAnalysis.busy, ModAnalysis.progress,
                    ModAnalysis.total, MonitorScreen.devTabFirstKey, Fmt.dec(MonitorScreen.devTabFirstFrameMs, 2, false));
            DevMonitorTest.shot(mc, "claro-analisis-progreso");
        }
        if (t == 120) {
            ModAnalysis.Result r = ModAnalysis.result;
            if (r != null) {
                DevMonitorTest.log("análisis hecho en {} ms: {} mods, {} librerías ({} que nadie usa: {}), {} en cada tick, {} en cada fotograma", r.tookMs(),
                        r.mods().size(), r.overview().libraries(), r.overview().unusedLibraries().size(), r.overview().unusedLibraries(),
                        r.overview().everyTick().size(), r.overview().everyFrame().size());
                for (ModAnalysis.Mod m : r.mods()) {
                    DevMonitorTest.log("  {}: {} [parches {}, eventos {}, coste {}]", m.id(), m.summary(), m.mixins(), m.hooks(), m.perf().level());
                }
            } else {
                DevMonitorTest.log("análisis: aún sin resultado");
            }
            DevMonitorTest.shot(mc, "claro-analisis-resumen");
        }
        if (t == 125 && screen != null) {
            ((AnalysisTab) screen.tab("analysis")).devView(1);
        }
        if (t == 145) {
            DevMonitorTest.shot(mc, "claro-analisis-mods");
        }
        if (t == 150 && screen != null) {
            ((AnalysisTab) screen.tab("analysis")).devDetail("comfyscombat");
        }
        if (t == 170) {
            DevMonitorTest.shot(mc, "claro-analisis-ficha");
        }
        if (t == 175 && screen != null) {
            ((AnalysisTab) screen.tab("analysis")).devView(2);
        }
        if (t == 195) {
            DevMonitorTest.shot(mc, "claro-analisis-dependencias");
        }
        if (t == 200 && screen != null) {
            ((AnalysisTab) screen.tab("analysis")).devView(3);
        }
        if (t == 220) {
            StartupProfiler.Profile p = StartupProfiler.profile;
            if (p != null) {
                DevMonitorTest.log("carga: {} ms hasta el título, recarga {} ms, entrar al mundo {} ms, {} fotos", p.totalMs(), p.reloadMs(), p.joinMs(),
                        p.samples());
                for (StartupProfiler.Phase ph : p.phases()) {
                    DevMonitorTest.log("  fase {}: {} ms", ph.key(), ph.ms());
                }
                for (int i = 0; i < Math.min(8, p.mods().size()); i++) {
                    StartupProfiler.ModLoad m = p.mods().get(i);
                    DevMonitorTest.log("  mod {}: preparar {} ms, visto {} ms", m.name(), Fmt.dec(m.setupMs(), 0, false), Fmt.dec(m.sampledMs(), 0, false));
                }
            }
            DevMonitorTest.shot(mc, "claro-analisis-carga");
        }
        if (t == 225) {
            ModAnalysis.exportAsync();
        }
        if (t == 260) {
            String path = ModAnalysis.lastExport;
            DevMonitorTest.log("mapa exportado: {}", path);
            try {
                List<String> lines = Files.readAllLines(new File(path).toPath(), StandardCharsets.UTF_8);
                DevMonitorTest.log("mapa ({} líneas), las primeras:\n{}", lines.size(), String.join("\n", lines.subList(0, Math.min(45, lines.size()))));
            } catch (Throwable e) {
                DevMonitorTest.log("no se pudo leer el mapa: {}", e.toString());
            }
            // Modrinth (opcional): solo las huellas de los .jar
            ModrinthLookup.fetchAsync();
            if (screen != null) {
                ((AnalysisTab) screen.tab("analysis")).devView(0);
            }
        }
        if (t == 400) {
            ModAnalysis.Result r = ModAnalysis.result;
            DevMonitorTest.log("Modrinth: {}", r == null ? "-" : r.onlineStatus());
            if (r != null) {
                for (ModAnalysis.Mod m : r.mods()) {
                    if (m.online() != null) {
                        DevMonitorTest.log("  {} → {} {} (actualización: {} {})", m.id(), m.online().title(), m.online().categories(), m.online().update(),
                                m.online().latest());
                    }
                }
            }
            DevMonitorTest.shot(mc, "claro-analisis-modrinth");
        }
        // ---- Árbol de llamadas (con tirones a propósito para que Comfy's Monitor tenga trabajo)
        if (t == 405 && screen != null) {
            DevLagMaker.renderLag = true;
            screen.devSelect("mods");
            ((ModsTab) screen.tab("mods")).devExpandTop(screen.devSnapshot());
        }
        if (t == 408) {
            DevMonitorTest.log("primer dibujo de la pestaña '{}': {} ms", MonitorScreen.devTabFirstKey, Fmt.dec(MonitorScreen.devTabFirstFrameMs, 2, false));
        }
        if (t == 480 && screen != null) {
            DevMonitorTest.log("árbol de llamadas: {} filas", ((ModsTab) screen.tab("mods")).devTreeRows());
            DevMonitorTest.shot(mc, "claro-mods-arbol");
            DevLagMaker.renderLag = false;
        }
        // ---- Memoria por mod
        if (t == 485 && screen != null) {
            screen.devSelect("memory");
            ((MemoryTab) screen.tab("memory")).devRunPerMod();
        }
        if (t == 540 && screen != null) {
            ClassHistogram.Result r = ClassHistogram.result;
            if (r != null) {
                DevMonitorTest.log("memoria por mod: {} MB, el juego parado {} ms (error {})", r.totalBytes() / 1048576, r.tookMs(), r.error());
                for (ClassHistogram.ModMemory m : r.mods()) {
                    DevMonitorTest.log("  {}: {} MB ({} objetos) · {}", m.name(), Fmt.dec(m.bytes() / 1048576.0, 1, false), m.instances(), m.topClasses());
                }
            }
            screen.scrollTo(100_000);
        }
        if (t == 560) {
            DevMonitorTest.shot(mc, "claro-memoria-por-mod");
        }
        // ---- Comparar las dos sesiones más nuevas
        if (t == 565 && screen != null) {
            screen.devSelect("history");
        }
        if (t == 575 && screen != null) {
            ((HistoryTab) screen.tab("history")).devCompare(0, 1);
        }
        if (t == 610) {
            Compare.Result c = Compare.result;
            if (c != null) {
                for (Compare.Line line : c.lines()) {
                    DevMonitorTest.log("  comparar {}: {} → {} ({}, {})", line.label(), line.a(), line.b(), line.delta(), line.better());
                }
                DevMonitorTest.log("  mods añadidos {}, quitados {}, actualizados {} (listas conocidas: {})", c.added(), c.removed(), c.updated(),
                        c.modListsKnown());
            }
            DevMonitorTest.shot(mc, "claro-comparar");
        }
        // ---- Avisos en el chat: servidor muy lento a propósito (hasta que salga el aviso, o 40 s)
        if (t == 615) {
            mc.setScreen(null);
            screen = null;
            ChatWarnings.enabled = true;
            ChatWarnings.lastWarnMs = 0;
            DevLagMaker.slowServerMs = 150;
            DevMonitorTest.log("servidor lento a propósito (150 ms por tick) con los avisos en el chat encendidos");
        }
        if (t > 615 && chatShotAt < 0 && (ChatWarnings.lastWarnMs > 0 || t == 1415)) {
            chatShotAt = t + 10;
            DevMonitorTest.log("aviso en el chat: {}", ChatWarnings.lastWarnMs > 0 ? "sí" : "no salió");
        }
        if (t == chatShotAt) {
            DevMonitorTest.shot(mc, "chat-aviso");
            DevLagMaker.slowServerMs = 0;
            ChatWarnings.enabled = false;
            DevMonitorTest.overlay(false);
            abStart = t + 20;
        }
        // ---- Coste, A/B en la misma partida, con 300 partículas por tick: APAGADO / ENCENDIDO con contadores / ENCENDIDO sin contadores
        if (abStart > 0) {
            int s = t - abStart;
            if (s == 0) {
                particles = true;
            }
            String[] names = { "APAGADO", "ENCENDIDO con partículas/sonidos/red/registro", "ENCENDIDO sin esos contadores" };
            for (int round = 0; round < 2; round++) {
                for (int k = 0; k < 3; k++) {
                    int from = (round * 3 + k) * 130 + 10;
                    if (s == from - 5) {
                        DevMonitorTest.overlay(k != 0);
                        trackers(k == 1);
                    }
                    DevMonitorTest.sampleFps(mc, s, from, from + 120, "A/B " + (round + 1) + " · " + names[k] + " · 300 partículas por tick");
                }
            }
            if (s == 6 * 130 + 20) {
                particles = false;
                trackers(true);
                DevMonitorTest.overlay(false);
            }
            // Panel en Análisis
            int p = 6 * 130 + 40;
            if (s == p) {
                screen = new MonitorScreen();
                mc.setScreen(screen);
                screen.devSelect("analysis");
            }
            if (s == p + 3) {
                DevMonitorTest.log("primer dibujo del panel {} ms; primer dibujo de 'analysis' {} ms", Fmt.dec(MonitorScreen.devFirstFrameMs, 2, false),
                        Fmt.dec(MonitorScreen.devTabFirstFrameMs, 2, false));
            }
            DevMonitorTest.sampleFps(mc, s, p + 5, p + 125, "panel en ANÁLISIS (sin partículas)");
            if (s == p + 126) {
                DevMonitorTest.log("el panel tarda {} ms por fotograma (Análisis) · monitor encendido={}", Fmt.dec(MonitorScreen.drawMs, 3, false),
                        Monitor.on);
                mc.setScreen(null);
                screen = null;
                new File(mc.gameDirectory, DevMonitorTest.MARKERS[DevMonitorTest.EXTRA]).renameTo(new File(mc.gameDirectory,
                        DevMonitorTest.MARKERS[DevMonitorTest.EXTRA] + ".off"));
                DevMonitorTest.log("fin de la prueba extra");
                mc.stop();
            }
        }
        if (particles && mc.player != null && mc.level != null) {
            var pl = mc.player;
            var r = mc.level.random;
            for (int i = 0; i < 300; i++) {
                mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME, pl.getX() + (r.nextDouble() - 0.5) * 12, pl.getY() + r.nextDouble() * 4,
                        pl.getZ() + 3 + (r.nextDouble() - 0.5) * 12, 0, 0.01, 0);
            }
        }
    }

    private static int chatShotAt = -1;
    private static int abStart = -1;
    private static boolean particles;

    // Encender / apagar los contadores de partículas, sonidos, red y registro (y guardarlo, para que no lo deshaga la recarga del archivo)
    private static void trackers(boolean on) {
        com.comfyghoster.comfysmonitor.Config.WORLD_STATS.set(on);
        com.comfyghoster.comfysmonitor.Config.WORLD_STATS.save();
        Monitor.trackers = on;
    }
}
