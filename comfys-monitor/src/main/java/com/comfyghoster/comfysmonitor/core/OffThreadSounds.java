package com.comfyghoster.comfysmonitor.core;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.resources.sounds.SoundInstance;

// SONIDOS FUERA DEL HILO PRINCIPAL. El motor de sonido de Minecraft guarda los sonidos que están sonando en una lista que
// NO está preparada para que la toquen dos hilos a la vez: solo el hilo de dibujo debe añadir o quitar sonidos. Si un mod lo
// hace desde otro hilo (el del servidor integrado, el de red, uno suyo...), tarde o temprano la lista cambia mientras otro la
// recorre y el juego crashea con ConcurrentModificationException, normalmente en un momento con muchos sonidos (una horda).
// Aquí se apunta en el registro (latest.log) quién lo hizo, con la pila completa, una sola vez por culpable
public final class OffThreadSounds {
    private static final int MAX_REPORTS = 24;
    private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

    private OffThreadSounds() {
    }

    public static void report(String action, @Nullable SoundInstance sound) {
        try {
            if (SEEN.size() >= MAX_REPORTS) {
                return;
            }
            Thread thread = Thread.currentThread();
            Throwable where = new Throwable("Stack of the off-thread sound call");
            String caller = caller(where.getStackTrace());
            if (!SEEN.add(thread.getName() + '|' + caller)) {
                return;
            }
            String id = sound == null ? "?" : String.valueOf(sound.getLocation());
            Monitor.LOG.warn("[Comfy's Monitor] A sound was {} OUTSIDE the main thread (thread '{}', sound {}, caller {}). "
                    + "This can crash the game (ConcurrentModificationException in the sound engine); report it to that mod.",
                    action, thread.getName(), id, caller, where);
        } catch (Throwable ignored) {
            // (medir nunca debe romper el juego)
        }
    }

    // La primera línea de la pila que no es de Minecraft, NeoForge, Java ni de este monitor: el mod que pidió el sonido
    private static String caller(StackTraceElement[] stack) {
        for (StackTraceElement e : stack) {
            String c = e.getClassName();
            if (c.startsWith("com.comfyghoster.comfysmonitor.") || c.startsWith("net.minecraft.") || c.startsWith("com.mojang.")
                    || c.startsWith("net.neoforged.") || c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("sun.")
                    || c.startsWith("org.spongepowered.") || e.getMethodName().startsWith("handler$")) {
                continue;
            }
            String module = e.getModuleName();
            return (module == null ? "" : module + " · ") + c + "." + e.getMethodName();
        }
        // Todo es de Minecraft: el que llamó lo hizo a través del juego (por ejemplo, level.playSound desde el hilo del servidor)
        return stack.length > 3 ? stack[3].getClassName() + "." + stack[3].getMethodName() : "?";
    }
}
