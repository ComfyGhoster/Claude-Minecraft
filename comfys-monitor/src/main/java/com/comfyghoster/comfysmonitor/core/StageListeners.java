package com.comfyghoster.comfysmonitor.core;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.neoforged.bus.EventBus;
import net.neoforged.bus.GeneratedEventListener;
import net.neoforged.bus.ListenerList;
import net.neoforged.bus.LockHelper;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventListener;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

// LA GRÁFICA MOD A MOD AL DIBUJAR EL MUNDO. Muchos mods dibujan sus efectos "colgándose" del evento RenderLevelStageEvent (después del
// cielo, de las entidades, al final del mundo...). NeoForge guarda, para cada evento, la lista de los que escuchan y los llama uno a uno.
// Aquí se cambia cada uno de esa lista por un "envoltorio" que pone en marcha el cronómetro de la gráfica (GpuSpans), llama al de verdad
// y lo para: el mod funciona exactamente igual, y se sabe cuánto le cuesta a la gráfica lo que dibuja.
//
// La lista está en un campo privado de la librería de eventos: se lee con Unsafe (la herramienta de Java para eso, que usan muchos mods).
// Si algo no cuadra (otra versión de la librería), se apaga solo y no toca nada
public final class StageListeners {
    private static final Pattern CLASS_NAME = Pattern.compile("([a-zA-Z_][\\w]*\\.)+[a-zA-Z_][\\w$]*");

    private static ListenerList list;
    private static EventListener[] wrapped;
    private static boolean failed;

    private StageListeners() {
    }

    // Cada fotograma (con el monitor detallado encendido): si NeoForge rehízo su lista (un mod se apuntó o se borró), se vuelve a envolver
    static void maintain() {
        if (failed) {
            return;
        }
        try {
            if (list == null) {
                list = find();
                if (list == null) {
                    return;
                }
            }
            EventListener[] now = list.getListeners();
            if (now != wrapped) {
                wrap(now);
                wrapped = now;
            }
        } catch (Throwable t) {
            failed = true;
            Monitor.LOG.warn("[Comfy's Monitor] No se puede medir la gráfica de cada mod al dibujar el mundo: {}", t.toString());
        }
    }

    @SuppressWarnings("unchecked")
    private static ListenerList find() throws ReflectiveOperationException {
        if (!(NeoForge.EVENT_BUS instanceof EventBus bus)) {
            failed = true;
            return null;
        }
        Field field = EventBus.class.getDeclaredField("listenerLists");
        Field theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) theUnsafe.get(null);
        @SuppressWarnings("deprecation")
        long offset = unsafe.objectFieldOffset(field);
        Object helper = unsafe.getObject(bus, offset);
        if (!(helper instanceof LockHelper<?, ?> lists)) {
            failed = true;
            return null;
        }
        // (todavía no existe si aún no se ha dibujado ningún mundo: se vuelve a mirar en el siguiente fotograma)
        return ((LockHelper<Class<?>, ListenerList>) lists).get(RenderLevelStageEvent.class);
    }

    private static void wrap(EventListener[] listeners) {
        for (int i = 0; i < listeners.length; i++) {
            EventListener listener = listeners[i];
            if (listener instanceof Timed) {
                continue;
            }
            String owner = ownerClass(listener);
            if (owner == null || owner.startsWith("com.comfyghoster.comfysmonitor.")) {
                continue;
            }
            int c = ModResolver.classifyClass(owner, null);
            int index = c & ~ModResolver.WRAP;
            String mod = c == ModResolver.SKIP ? null : index == ModResolver.VANILLA ? "Minecraft" : ModResolver.name(index);
            if (mod == null || "?".equals(mod)) {
                mod = owner.substring(0, Math.max(0, owner.lastIndexOf('.')));
            }
            listeners[i] = new Timed(listener, mod);
        }
    }

    // La clase del mod que escucha: sale del nombre del oyente ("class com.mod.Eventos onRender(...)" o "com.mod.Clase$$Lambda...")
    private static String ownerClass(EventListener listener) {
        String text = listener.toString();
        int lambda = text.indexOf("$$Lambda");
        if (lambda > 0) {
            text = text.substring(0, lambda);
        }
        Matcher m = CLASS_NAME.matcher(text);
        if (!m.find()) {
            return null;
        }
        String name = m.group();
        // (los oyentes que NeoForge genera solos no dicen de quién son)
        return name.startsWith("net.neoforged.bus.") ? null : name;
    }

    // (EventListener es una clase "sellada": solo pueden heredar de ella las que la librería permite. GeneratedEventListener es la base de
    // los oyentes que NeoForge crea sobre la marcha, así que está abierta a cualquiera: el envoltorio hereda de esa)
    // Más de esto de procesador (20 microsegundos) en una llamada = ese oyente dibuja algo en ese momento: se le pone el cronómetro de la
    // gráfica. Los que no hacen nada en ese momento vuelven enseguida y no se cronometran (si no, serían cientos de cronómetros por
    // fotograma: cada oyente recibe TODOS los momentos del dibujado, aunque solo dibuje en uno)
    private static final long BUSY_NS = 20_000L;

    // Lo que se sabe de un oyente en un momento del dibujado
    private static final class StageState {
        final String key;
        boolean busy;

        StageState(String key) {
            this.key = key;
        }
    }

    private static final class Timed extends GeneratedEventListener {
        private final EventListener inner;
        private final String mod;
        private final Map<RenderLevelStageEvent.Stage, StageState> states = new IdentityHashMap<>();

        Timed(EventListener inner, String mod) {
            this.inner = inner;
            this.mod = mod;
        }

        @Override
        public void invoke(Event event) {
            if (!(event instanceof RenderLevelStageEvent stage) || !GpuSpans.enabled()) {
                inner.invoke(event);
                return;
            }
            StageState state = states.get(stage.getStage());
            if (state == null) {
                state = new StageState("evento:" + mod + "|" + stage.getStage());
                states.put(stage.getStage(), state);
            }
            if (state.busy) {
                GpuSpans.begin(state.key);
                try {
                    inner.invoke(event);
                } finally {
                    GpuSpans.end();
                }
                return;
            }
            long start = System.nanoTime();
            inner.invoke(event);
            if (System.nanoTime() - start > BUSY_NS) {
                state.busy = true;
            }
        }

        @Override
        public String toString() {
            return inner.toString();
        }
    }
}
