package com.comfyghoster.comfysmonitor.core;

import java.time.Duration;
import java.util.List;

import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordingStream;

// La parte que habla con JFR de verdad (ver AllocTracker). Solo se carga si se activa la opción; si este Java no tiene JFR, falla aquí
// dentro y AllocTracker lo recoge sin que el juego se entere
final class JfrStream {
    private JfrStream() {
    }

    static Object start() {
        RecordingStream rs = new RecordingStream();
        // Unos 100 avisos por segundo como mucho ("throttle"): suficiente para repartir. Aun así JFR cuesta bastante (ver AllocTracker)
        rs.enable("jdk.ObjectAllocationSample").with("throttle", "100/s").withStackTrace();
        rs.setMaxAge(Duration.ofSeconds(10));
        rs.setOrdered(false);
        rs.setReuse(true);
        rs.onEvent("jdk.ObjectAllocationSample", JfrStream::onEvent);
        rs.onError(t -> Monitor.LOG.warn("[Comfy's Monitor] JFR: {}", t.toString()));
        rs.startAsync();
        return rs;
    }

    static void stop(Object stream) {
        ((RecordingStream) stream).close();
    }

    private static void onEvent(RecordedEvent event) {
        try {
            long weight = event.getLong("weight");
            RecordedStackTrace stack = event.getStackTrace();
            int mod = ModResolver.VANILLA;
            if (stack != null) {
                mod = attribute(stack.getFrames());
            }
            AllocTracker.add(mod, weight);
        } catch (Throwable ignored) {
            // (un aviso raro no debe parar nada)
        }
    }

    // Igual que el muestreador: desde la línea más interna hacia fuera, el primer mod que no sea Minecraft
    private static int attribute(List<RecordedFrame> frames) {
        boolean sawGame = false;
        for (RecordedFrame frame : frames) {
            if (!frame.isJavaFrame()) {
                continue;
            }
            RecordedMethod method = frame.getMethod();
            if (method == null || method.getType() == null) {
                continue;
            }
            int c = ModResolver.classifyClass(method.getType().getName(), method.getName());
            if (c == ModResolver.SKIP) {
                continue;
            }
            boolean wrap = (c & ModResolver.WRAP) != 0;
            int index = c & ~ModResolver.WRAP;
            if (index == ModResolver.VANILLA) {
                sawGame = true;
                continue;
            }
            if (wrap && sawGame) {
                continue;
            }
            return index;
        }
        return ModResolver.VANILLA;
    }
}
