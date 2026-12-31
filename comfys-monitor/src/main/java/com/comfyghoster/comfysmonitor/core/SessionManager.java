package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;

// El "reloj" de las sesiones (va en el hilo de dibujo, una vez por tick: solo compara horas, no cuesta nada).
//
// Sesiones AUTOMÁTICAS (si están activadas): mientras juegas en un mundo,
//   [X minutos con el monitor APAGADO del todo] -> [sesión de Y minutos midiéndolo todo] -> informe al histórico -> y otra vez.
// Sesión EN DIRECTO (botón REC del panel): mide sin parar hasta que la vuelves a pulsar; mientras tanto, las automáticas esperan.
// Si sales del mundo (o cierras el juego) con una sesión a medias, se guarda igual, marcada como "incompleta"
public final class SessionManager {
    private static Session current;
    private static long nextAutoAtMs;
    private static boolean liveWanted;
    // Opciones (las copia MonitorEvents al cargar la config)
    public static volatile boolean autoEnabled = true;
    public static volatile double intervalMinutes = 5.0;
    public static volatile double sessionMinutes = 10.0;
    // (para el aviso del panel: la última sesión guardada)
    public static volatile long lastSavedAtMs;

    private SessionManager() {
    }

    public static boolean recording() {
        return current != null;
    }

    public static boolean live() {
        return current != null && current.type == Session.LIVE;
    }

    public static long elapsedMs() {
        return current == null ? 0 : System.currentTimeMillis() - current.startWall;
    }

    // Cuánto falta para la próxima sesión automática (o -1 si no hay ninguna programada)
    public static long nextAutoInMs() {
        if (current != null || !autoEnabled || nextAutoAtMs == 0) {
            return -1;
        }
        return Math.max(0, nextAutoAtMs - System.currentTimeMillis());
    }

    public static long autoRemainingMs() {
        if (current == null || current.type != Session.AUTO) {
            return -1;
        }
        return Math.max(0, current.startWall + (long) (sessionMinutes * 60_000.0) - System.currentTimeMillis());
    }

    // El botón REC del panel
    public static void toggleLive() {
        liveWanted = !live();
        tick(Minecraft.getInstance());
    }

    public static void tick(Minecraft mc) {
        try {
            boolean inWorld = mc.level != null && mc.player != null;
            long now = System.currentTimeMillis();
            if (!inWorld) {
                if (current != null) {
                    end(mc, "saliste del mundo", false, false);
                }
                liveWanted = false;
                nextAutoAtMs = 0;
                return;
            }
            if (liveWanted) {
                if (current != null && current.type == Session.AUTO) {
                    end(mc, "interrumpida por una sesión en directo", false, false);
                }
                if (current == null) {
                    start(Session.LIVE);
                }
                return;
            }
            if (current != null && current.type == Session.LIVE) {
                // Se pulsó otra vez el botón: la sesión en directo acaba completa y las automáticas vuelven a contar desde ahora
                end(mc, "", true, false);
                nextAutoAtMs = now + intervalMs();
                return;
            }
            if (!autoEnabled) {
                if (current != null) {
                    end(mc, "sesiones automáticas desactivadas", false, false);
                }
                nextAutoAtMs = 0;
                return;
            }
            if (current == null) {
                if (nextAutoAtMs == 0) {
                    nextAutoAtMs = now + intervalMs();
                }
                if (now >= nextAutoAtMs) {
                    start(Session.AUTO);
                }
            } else if (now - current.startWall >= (long) (sessionMinutes * 60_000.0)) {
                end(mc, "", true, false);
                nextAutoAtMs = now + intervalMs();
            }
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] Error en las sesiones: {}", t.toString());
        }
    }

    private static long intervalMs() {
        return (long) (intervalMinutes * 60_000.0);
    }

    private static void start(byte type) {
        Session s = new Session(type, GameInfo.describe(), Minecraft.getInstance().gameDirectory);
        current = s;
        Sampler.requestStart(s);
        Monitor.setSession(true);
        Monitor.LOG.info("[Comfy's Monitor] Empieza una sesión {}", type == Session.LIVE ? "en directo" : "automática");
    }

    // Acaba la sesión: el muestreador hace el informe. "wait": esperar a que esté escrito (al salir del mundo o cerrar el juego, para que
    // no se pierda), como mucho 3 s
    private static void end(Minecraft mc, String reason, boolean complete, boolean wait) {
        Session s = current;
        current = null;
        if (s == null) {
            return;
        }
        CountDownLatch done = new CountDownLatch(1);
        File gameDir = mc.gameDirectory;
        Sampler.requestEnd(s, reason, complete, gameDir, done);
        Monitor.setSession(false);
        lastSavedAtMs = System.currentTimeMillis();
        if (wait) {
            try {
                done.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // Al salir del mundo o cerrar el juego (evento LoggingOut): se guarda lo que haya, esperando a que esté escrito
    public static void onLeaveWorld() {
        Minecraft mc = Minecraft.getInstance();
        liveWanted = false;
        nextAutoAtMs = 0;
        if (current != null) {
            if (crashing()) {
                // Es un CRASH: Minecraft "sale del mundo" antes de escribir su informe de error. La sesión se deja abierta y la guarda el
                // "shutdown hook" al cerrarse Java, ya con el informe de error enlazado
                Monitor.LOG.warn("[Comfy's Monitor] El juego está teniendo un crash: la sesión se guardará al cerrarse");
                return;
            }
            end(mc, "saliste del mundo", false, true);
        }
    }

    // ¿Estamos dentro del guardado de emergencia de un crash de Minecraft? (se mira quién nos ha llamado; solo pasa al salir del mundo)
    private static boolean crashing() {
        for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
            if (e.getClassName().equals("net.minecraft.client.Minecraft")
                    && (e.getMethodName().equals("emergencySave") || e.getMethodName().equals("emergencySaveAndCrash"))) {
                return true;
            }
        }
        return false;
    }
}
