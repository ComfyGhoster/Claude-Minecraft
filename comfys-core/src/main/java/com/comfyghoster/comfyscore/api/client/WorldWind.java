package com.comfyghoster.comfyscore.api.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

// EL VIENTO DEL MUNDO, para todos los mods Comfy's: el mismo que mece las plantas. Lo decide Comfy's Atmosphere (wind.WindField) y se lee por
// aquí, así ningún mod depende de él: si no está instalado, no hay viento (todo ceros).
// Y el RELOJ de lo que se mueve con el aire (pelo, telas...): se para con la pausa del juego y sigue por donde iba
public final class WorldWind {
    private static boolean looked;
    private static MethodHandle field;
    private static double seconds;
    private static long lastNanos;

    private WorldWind() {
    }

    // (lo llama Core al empezar cada fotograma)
    public static void onFrame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        if (!paused() && lastNanos != 0L) {
            seconds += Math.min(0.25, (now - lastNanos) / 1.0e9);
        }
        lastNanos = now;
    }

    public static boolean paused() {
        return Minecraft.getInstance().isPaused();
    }

    // Segundos de juego sin contar las pausas
    public static double seconds() {
        return seconds;
    }

    public static long nanos() {
        return (long) (seconds * 1.0e9);
    }

    // A qué velocidad va el aire en ese punto del mundo (bloques por segundo), ya con las ráfagas y con lo resguardado que está (bajo techo o
    // detrás de un muro, nada). Una brisa va a 1-3; un vendaval pasa de 10
    public static Vector3f at(double x, double y, double z, Vector3f out) {
        out.set(0.0f);
        if (!looked) {
            looked = true;
            try {
                field = MethodHandles.publicLookup().findStatic(Class.forName("com.comfyghoster.comfysatmosphere.wind.WindField"), "at",
                        MethodType.methodType(void.class, double.class, double.class, double.class, Vector3f.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                field = null;
            }
        }
        if (field != null) {
            try {
                field.invokeExact(x, y, z, out);
            } catch (Throwable e) {
                field = null;
                out.set(0.0f);
            }
        }
        return out;
    }
}
