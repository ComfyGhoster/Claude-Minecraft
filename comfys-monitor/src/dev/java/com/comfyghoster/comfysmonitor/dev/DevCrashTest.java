package com.comfyghoster.comfysmonitor.dev;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import com.comfyghoster.comfysmonitor.Config;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.tabs.HistoryTab;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.Sampler;
import com.comfyghoster.comfysmonitor.core.SessionJson;
import com.comfyghoster.comfysmonitor.core.SessionManager;
import com.comfyghoster.comfysmonitor.core.Severity;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.client.Minecraft;

// Herramienta de desarrollo: pruebas de CIERRES INESPERADOS y del TPS (solo con runClient). Según el archivo que haya en run/:
// - comfysmonitor-crash.txt: graba una sesión en directo con el servidor lento a propósito (TPS bajo), y a los ~48 s provoca un CRASH
//   (una excepción en un tick, como haría un mod con un fallo). Minecraft escribe su informe de error y se cierra: la sesión tiene que
//   guardarse sola (por el "shutdown hook"), enlazando ese informe de error
// - comfysmonitor-halt.txt: igual, pero a los ~48 s Java se cierra DE GOLPE (Runtime.halt, como si se matara el proceso o se fuera la
//   luz): no da tiempo a nada. Queda el guardado de seguridad ("-parcial") y la próxima vez que se abra el juego se pasa al histórico
// - comfysmonitor-historia.txt: abre el histórico, comprueba las sesiones interrumpidas, las abre y hace capturas
// Cada prueba cambia su archivo a ".off" antes de cerrar el juego (para que la siguiente vez no se repita)
final class DevCrashTest {
    private static MonitorScreen screen;

    private DevCrashTest() {
    }

    static void tick(Minecraft mc, int t, int mode) {
        if (mode == DevMonitorTest.VERIFY) {
            verify(mc, t);
            return;
        }
        if (t == 30) {
            DevMonitorTest.overlay(true);
            DevLagMaker.slowServerMs = 80;
            SessionManager.toggleLive();
            DevMonitorTest.log("sesión en directo empezada = {} · servidor lento a propósito (80 ms por tick)", SessionManager.live());
        }
        if (t == 300) {
            logTps("servidor lento");
            DevMonitorTest.shot(mc, "overlay-tps-lento");
        }
        if (t == 320) {
            screen = new MonitorScreen();
            mc.setScreen(screen);
            screen.devSelect("summary");
        }
        if (t == 360) {
            DevMonitorTest.shot(mc, "claro-resumen-tps-lento");
        }
        if (t == 380) {
            mc.setScreen(null);
            screen = null;
            DevLagMaker.slowServerMs = 0;
            DevMonitorTest.log("servidor normal otra vez");
        }
        if (t == 560) {
            logTps("servidor normal");
            DevMonitorTest.shot(mc, "overlay-tps-normal");
        }
        if (t == 620) {
            // (un tirón en los últimos 30 s, para "Lo último antes del cierre")
            DevLagMaker.lagOnce(200);
        }
        if (t == 1000) {
            DevMonitorTest.log("antes del cierre: {}", DevMonitorTest.listSessions(mc));
            off(mc, DevMonitorTest.MARKERS[mode]);
            if (mode == DevMonitorTest.CRASH) {
                DevMonitorTest.log("se provoca un CRASH a propósito");
                throw new RuntimeException("Prueba de crash de Comfy's Monitor (a propósito)");
            }
            DevMonitorTest.log("Java se cierra DE GOLPE (Runtime.halt: sin avisar a nadie)");
            Runtime.getRuntime().halt(1);
        }
    }

    // ---- Comprobación (en la vez siguiente): el histórico con las sesiones interrumpidas
    private static void verify(Minecraft mc, int t) {
        if (t == 30) {
            DevMonitorTest.log("sesiones al abrir: {}", DevMonitorTest.listSessions(mc));
            screen = new MonitorScreen();
            mc.setScreen(screen);
            screen.devSelect("history");
        }
        if (t == 60) {
            HistoryTab h = history();
            DevMonitorTest.log("histórico ({} sesiones): {}", h == null ? -1 : h.devCount(), h == null ? "" : h.devDescribe());
            for (int i = 0; h != null && i < h.devCount(); i++) {
                SessionJson.Summary e = h.devEntry(i);
                if (e != null && e.interrupted()) {
                    DevMonitorTest.log("  interrumpida: {} · gravedad {} · motivo '{}' · informe de error {} · TPS {}", e.base(),
                            Severity.spanishName(e.severity()), e.reason(), e.crashFile(), e.tpsKnown() ? Fmt.dec(e.tps(), 1, false) : "-");
                }
            }
            DevMonitorTest.shot(mc, "claro-historico-interrumpidas");
        }
        if (t == 65) {
            open(true);
        }
        if (t == 90) {
            logOpened("con crash");
            DevMonitorTest.shot(mc, "claro-sesion-crash-resumen");
        }
        if (t == 92 && screen != null) {
            screen.devSelect("stutters");
        }
        if (t == 110) {
            DevMonitorTest.shot(mc, "claro-sesion-crash-tirones");
        }
        if (t == 112 && screen != null) {
            screen.backToLive();
            screen.devSelect("history");
        }
        if (t == 120) {
            open(false);
        }
        if (t == 145) {
            logOpened("cortada de golpe");
            DevMonitorTest.shot(mc, "claro-sesion-cortada-resumen");
        }
        if (t == 150 && screen != null) {
            Config.DARK_MODE.set(true);
            screen.backToLive();
            screen.devSelect("history");
        }
        if (t == 175) {
            DevMonitorTest.shot(mc, "noche-historico-interrumpidas");
        }
        if (t == 180) {
            Config.DARK_MODE.set(false);
            mc.setScreen(null);
            screen = null;
            off(mc, DevMonitorTest.MARKERS[DevMonitorTest.VERIFY]);
            DevMonitorTest.log("fin de la comprobación");
            mc.stop();
        }
    }

    private static void open(boolean withCrash) {
        HistoryTab h = history();
        int i = h == null ? -1 : h.devFindInterrupted(withCrash);
        DevMonitorTest.log("se abre la sesión interrumpida {} (posición {})", withCrash ? "con crash" : "sin informe de error", i);
        if (i >= 0) {
            h.devOpen(i);
        }
    }

    private static void logOpened(String label) {
        Snapshot s = screen == null ? null : screen.devSnapshot();
        if (s == null || !s.past) {
            DevMonitorTest.log("no se abrió la sesión {}", label);
            return;
        }
        DevMonitorTest.log("sesión {} abierta: interrumpida={} gravedad={} motivo='{}' informe de error={} ({}) · TPS {} (peor {}, {} s por debajo de 15, estimado={}) · veredicto {} ({}) · línea de TPS con {} trocitos",
                label, s.interrupted, Severity.spanishName(s.severity), s.endReason, s.crashFile, s.crashDesc, Fmt.dec(s.tps, 1, false),
                Fmt.dec(s.tpsMin, 1, false), s.tpsBelow15S, s.tpsEstimated, s.verdict, s.verdictMod, s.tpsTimeline.length);
        try {
            File txt = new File(com.comfyghoster.comfysmonitor.core.ReportWriter.folder(Minecraft.getInstance().gameDirectory), s.fileBase + ".txt");
            String text = Files.readString(txt.toPath(), StandardCharsets.UTF_8);
            int from = text.indexOf("== CIERRE INESPERADO");
            int to = text.indexOf("== LOS MÁS SOSPECHOSOS");
            DevMonitorTest.log("informe {}: {}", txt.getName(), from >= 0 && to > from ? "\n" + text.substring(from, to) : "(sin sección de cierre)");
        } catch (Exception e) {
            DevMonitorTest.log("no se pudo leer el informe: {}", e.toString());
        }
    }

    // El TPS de verdad (ticks del servidor) y el ESTIMADO por la hora del mundo (el que se usaría en un servidor ajeno)
    private static void logTps(String label) {
        Snapshot s = Monitor.snapshot;
        Snapshot est = Sampler.estimateTpsNow();
        DevMonitorTest.log("TPS ({}): real {} (peor segundo {}, {} s por debajo de 15, {} ms por tick) · estimado {} (peor {}, {} s por debajo de 15) · veredicto {} ({})",
                label, Fmt.dec(s.tps, 1, false), Fmt.dec(s.tpsMin, 1, false), s.tpsBelow15S, Fmt.dec(s.msptAvg, 1, false),
                est.tpsKnown ? Fmt.dec(est.tps, 1, false) : "-", Fmt.dec(est.tpsMin, 1, false), est.tpsBelow15S, s.verdict, s.verdictMod);
    }

    private static HistoryTab history() {
        return screen == null ? null : (HistoryTab) screen.tab("history");
    }

    // El archivo de la prueba pasa a ".off" (para que no se repita al abrir otra vez)
    private static void off(Minecraft mc, String name) {
        File marker = new File(mc.gameDirectory, name);
        File off = new File(mc.gameDirectory, name + ".off");
        off.delete();
        DevMonitorTest.log("{} -> .off: {}", name, marker.renameTo(off));
    }
}
