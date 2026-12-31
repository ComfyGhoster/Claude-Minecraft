package com.comfyghoster.comfysmonitor.dev;

import java.io.File;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.comfyghoster.comfysmonitor.Config;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.tabs.AdviceTab;
import com.comfyghoster.comfysmonitor.client.tabs.WorldTab;
import com.comfyghoster.comfysmonitor.core.Advisor;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.Hotspots;
import com.comfyghoster.comfysmonitor.core.LogSpam;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.MixinOverlap;
import com.comfyghoster.comfysmonitor.core.NetStats;
import com.comfyghoster.comfysmonitor.core.SessionManager;
import com.comfyghoster.comfysmonitor.core.WorldStats;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

// Herramienta de desarrollo (archivo run/comfysmonitor-consejos.txt): prueba de las pestañas CONSEJOS y MUNDO.
// Crea a propósito muchas partículas (llamas), sonidos y líneas de aviso en el registro (todo desde este código, así que el culpable
// tiene que salir "Comfy's Monitor"), hace capturas de cada sección y mide los FPS:
// - sin nada, con el panel en Consejos y en Mundo
// - con las partículas a tope y el monitor APAGADO / ENCENDIDO (lo que cuesta contarlas)
// Si existe run/comfysmonitor-modpack.txt.pending (con la ruta de una carpeta de mods), a mitad de prueba se analiza esa lista de mods
// (la del modpack de verdad) para ver los consejos de mods repetidos con un caso real
final class DevAdviceTest {
    private static final Logger SPAM = LogManager.getLogger(DevAdviceTest.class);
    private static MonitorScreen screen;
    private static boolean particles;
    private static boolean sounds;
    private static boolean logSpam;
    private static long hook0;
    private static long walk0;
    private static long walks0;

    private DevAdviceTest() {
    }

    static void tick(Minecraft mc, int t) {
        generators(mc, t);
        if (t == 30) {
            SessionManager.autoEnabled = false;
            DevMonitorTest.overlay(true);
            particles = true;
            sounds = true;
            logSpam = true;
            DevMonitorTest.log("generadores encendidos: partículas (300 llamas por tick), sonidos (2 por tick) y avisos en el registro (5 por tick)");
        }
        if (t == 200) {
            screen = new MonitorScreen();
            mc.setScreen(screen);
            screen.devSelect("advice");
        }
        if (t == 203) {
            logTabFirst();
        }
        if (t == 260) {
            logAdvice("consejos del juego de prueba");
            logWorld();
            DevMonitorTest.shot(mc, "claro-consejos");
        }
        if (t == 262 && screen != null) {
            AdviceTab tab = (AdviceTab) screen.tab("advice");
            tab.devCloseAll();
            tab.devOpen("data_particles");
            tab.devOpen("data_log");
            screen.scrollTo(tab.devOffsetOf("data_particles"));
        }
        if (t == 290) {
            DevMonitorTest.shot(mc, "claro-consejos-datos");
        }
        if (t == 292 && screen != null) {
            AdviceTab tab = (AdviceTab) screen.tab("advice");
            tab.devCloseAll();
            tab.devOpen("java_flags");
            tab.devOpen("mem_");
            screen.scrollTo(tab.devOffsetOf("java_flags"));
        }
        if (t == 318) {
            DevMonitorTest.shot(mc, "claro-consejos-java");
        }
        if (t == 320 && screen != null) {
            AdviceTab tab = (AdviceTab) screen.tab("advice");
            tab.devCloseAll();
            DevMonitorTest.log("partes del juego que tocan varios mods: {} (error: {})", tab.devMixinRows(), MixinOverlap.error);
            if (MixinOverlap.result != null) {
                for (int i = 0; i < Math.min(8, MixinOverlap.result.size()); i++) {
                    MixinOverlap.Target mt = MixinOverlap.result.get(i);
                    DevMonitorTest.log("  {} ({}): {}", mt.simpleName(), mt.hot() ? "caliente" : "normal", String.join(", ", mt.mods()));
                }
            }
        }
        if (t == 324 && screen != null) {
            screen.scrollTo(((AdviceTab) screen.tab("advice")).devMixinOffset() - 20);
        }
        if (t == 345) {
            DevMonitorTest.shot(mc, "claro-consejos-parches");
        }
        // ---- Mundo
        if (t == 350 && screen != null) {
            screen.devSelect("world");
        }
        if (t == 353) {
            logTabFirst();
        }
        if (t == 380) {
            logWorld();
            DevMonitorTest.shot(mc, "claro-mundo-particulas");
        }
        if (t == 382 && screen != null) {
            screen.scrollTo(((WorldTab) screen.tab("world")).devOffset("sounds"));
        }
        if (t == 400) {
            DevMonitorTest.shot(mc, "claro-mundo-sonidos-red");
        }
        if (t == 402 && screen != null) {
            screen.scrollTo(((WorldTab) screen.tab("world")).devOffset("log"));
        }
        if (t == 420) {
            DevMonitorTest.shot(mc, "claro-mundo-registro");
        }
        if (t == 422 && screen != null) {
            screen.scrollTo(((WorldTab) screen.tab("world")).devOffset("hotspots"));
        }
        if (t == 445) {
            Hotspots.View h = Hotspots.view;
            DevMonitorTest.log("puntos calientes: {}", h == null ? "-" : h.spots().length + " chunks, " + h.totalEntities() + " entidades");
            DevMonitorTest.shot(mc, "claro-mundo-calientes");
        }
        if (t == 450 && screen != null) {
            Config.DARK_MODE.set(true);
            screen.devSelect("advice");
        }
        if (t == 475) {
            DevMonitorTest.shot(mc, "noche-consejos");
        }
        if (t == 477 && screen != null) {
            screen.devSelect("world");
        }
        if (t == 500) {
            DevMonitorTest.shot(mc, "noche-mundo");
            Config.DARK_MODE.set(false);
        }
        // ---- El modpack de verdad (solo la lista de mods)
        if (t == 505) {
            File pending = new File(mc.gameDirectory, "comfysmonitor-modpack.txt.pending");
            if (pending.exists() && pending.renameTo(new File(mc.gameDirectory, "comfysmonitor-modpack.txt")) && screen != null) {
                Advisor.refreshAsync(true);
                screen.devSelect("advice");
                ((AdviceTab) screen.tab("advice")).devCloseAll();
                screen.scrollTo(0);
            } else {
                DevMonitorTest.log("sin carpeta de modpack para analizar");
            }
        }
        if (t == 560) {
            logAdvice("consejos con la lista de mods del modpack");
            DevMonitorTest.shot(mc, "claro-consejos-modpack");
        }
        if (t == 562 && screen != null) {
            AdviceTab tab = (AdviceTab) screen.tab("advice");
            tab.devOpen("dup_niebla");
            tab.devOpen("dup_sonido_ambiente");
            screen.scrollTo(tab.devOffsetOf("dup_"));
        }
        if (t == 590) {
            DevMonitorTest.shot(mc, "claro-consejos-duplicados");
        }
        if (t == 592 && screen != null) {
            AdviceTab tab = (AdviceTab) screen.tab("advice");
            tab.devCloseAll();
            tab.devOpen("perf_missing");
            screen.scrollTo(tab.devOffsetOf("perf_missing"));
        }
        if (t == 615) {
            DevMonitorTest.shot(mc, "claro-consejos-rendimiento");
            File marker = new File(mc.gameDirectory, "comfysmonitor-modpack.txt");
            if (marker.exists()) {
                marker.renameTo(new File(mc.gameDirectory, "comfysmonitor-modpack.txt.pending"));
            }
            particles = false;
            sounds = false;
            logSpam = false;
            mc.setScreen(null);
            screen = null;
            DevMonitorTest.overlay(false);
        }
        // ---- Coste: sin nada / panel en Consejos / panel en Mundo / partículas a tope con el monitor apagado y encendido
        DevMonitorTest.sampleFps(mc, t, 640, 780, "monitor APAGADO, sin generadores");
        if (t == 785) {
            screen = new MonitorScreen();
            mc.setScreen(screen);
            screen.devSelect("advice");
        }
        DevMonitorTest.sampleFps(mc, t, 790, 930, "panel en CONSEJOS");
        if (t == 931) {
            DevMonitorTest.log("el panel tarda {} ms por fotograma (Consejos)", Fmt.dec(MonitorScreen.drawMs, 3, false));
            screen.devSelect("world");
        }
        DevMonitorTest.sampleFps(mc, t, 940, 1080, "panel en MUNDO");
        if (t == 1081) {
            DevMonitorTest.log("el panel tarda {} ms por fotograma (Mundo)", Fmt.dec(MonitorScreen.drawMs, 3, false));
            mc.setScreen(null);
            screen = null;
            particles = true;
        }
        DevMonitorTest.sampleFps(mc, t, 1090, 1230, "300 partículas por tick, monitor APAGADO (" + Monitor.on + ")");
        if (t == 1231) {
            DevMonitorTest.overlay(true);
        }
        if (t == 1240) {
            hook0 = WorldStats.hookNs;
            walk0 = WorldStats.walkNs;
            walks0 = WorldStats.walks;
        }
        DevMonitorTest.sampleFps(mc, t, 1240, 1380, "300 partículas por tick, monitor ENCENDIDO (mini panel) · se cuentan");
        if (t == 1380) {
            DevMonitorTest.log("coste de contar partículas (7 s): {} ms en los parches ({} ms por segundo), de ellos {} ms mirando {} pilas", 
                    Fmt.dec((WorldStats.hookNs - hook0) / 1e6, 1, false), Fmt.dec((WorldStats.hookNs - hook0) / 7e6, 2, false),
                    Fmt.dec((WorldStats.walkNs - walk0) / 1e6, 1, false), WorldStats.walks - walks0);
        }
        if (t == 1381) {
            logWorld();
            particles = false;
            DevMonitorTest.overlay(false);
            new File(mc.gameDirectory, DevMonitorTest.MARKERS[DevMonitorTest.ADVICE]).renameTo(new File(mc.gameDirectory,
                    DevMonitorTest.MARKERS[DevMonitorTest.ADVICE] + ".off"));
            DevMonitorTest.log("fin de la prueba de consejos y mundo");
            mc.stop();
        }
    }

    // Partículas, sonidos y avisos a propósito (desde este código: el culpable tiene que ser Comfy's Monitor)
    private static void generators(Minecraft mc, int t) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        var p = mc.player;
        var r = mc.level.random;
        if (particles) {
            for (int i = 0; i < 300; i++) {
                mc.level.addParticle(ParticleTypes.FLAME, p.getX() + (r.nextDouble() - 0.5) * 12, p.getY() + r.nextDouble() * 4,
                        p.getZ() + 3 + (r.nextDouble() - 0.5) * 12, 0, 0.01, 0);
            }
        }
        if (sounds) {
            for (int i = 0; i < 2; i++) {
                mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 0.02f, 1.0f, false);
            }
        }
        if (logSpam) {
            for (int i = 0; i < 5; i++) {
                SPAM.warn("Prueba de spam: no se encontró el chunk {} (esto es a propósito)", t * 5 + i);
            }
        }
    }

    private static void logTabFirst() {
        DevMonitorTest.log("primer dibujo de la pestaña '{}': {} ms", MonitorScreen.devTabFirstKey, Fmt.dec(MonitorScreen.devTabFirstFrameMs, 2, false));
    }

    private static void logAdvice(String label) {
        Advisor.Result r = Advisor.result;
        if (r == null) {
            DevMonitorTest.log("{}: aún sin resultado (ocupado={})", label, Advisor.busy);
            return;
        }
        DevMonitorTest.log("{}: {} consejos ({} críticos, {} importantes, {} sugerencias), mods analizados {}, origen {}", label, r.items().size(),
                r.critical(), r.important(), r.suggestions(), r.mods(), r.source());
        for (Advisor.Advice a : r.items()) {
            DevMonitorTest.log("  [{}] {} · {} · {}", a.severity(), a.id(), a.title(), a.evidence());
        }
    }

    private static void logWorld() {
        WorldStats.View w = WorldStats.view;
        DevMonitorTest.log("mundo: {} partículas vivas, {}/s creadas, lógica {} ms/tick, dibujo {} ms/fotograma; sonidos {}/s", w.particlesActive(),
                Fmt.dec(w.particlesPerSec(), 0, false), Fmt.dec(w.particleTickMs(), 2, false), Fmt.dec(w.particleRenderMs(), 2, false),
                Fmt.dec(w.soundsPerSec(), 1, false));
        for (WorldStats.KeyRow row : w.particleMods()) {
            DevMonitorTest.log("  partículas de {}: {}/s ({} %)", row.name(), Fmt.dec(row.perSec(), 0, false), Fmt.dec(row.pct(), 0, false));
        }
        for (WorldStats.KeyRow row : w.particleTypes()) {
            DevMonitorTest.log("  tipo {} ({}): {}/s", row.name(), row.mod(), Fmt.dec(row.perSec(), 0, false));
        }
        for (WorldStats.KeyRow row : w.soundMods()) {
            DevMonitorTest.log("  sonidos de {}: {}/s", row.name(), Fmt.dec(row.perSec(), 1, false));
        }
        NetStats.View n = NetStats.view;
        DevMonitorTest.log("red: llegan {}/s, salen {}/s, {} tipos", Fmt.dec(n.inPerSec(), 1, false), Fmt.dec(n.outPerSec(), 1, false), n.rows().length);
        LogSpam.View l = LogSpam.view;
        for (LogSpam.ModRow row : l.mods()) {
            DevMonitorTest.log("  registro de {}: {} líneas/min ({} avisos, {} errores, {} en total)", row.mod(), Fmt.dec(row.linesPerMin(), 0, false),
                    row.warns(), row.errors(), row.lines());
        }
    }
}
