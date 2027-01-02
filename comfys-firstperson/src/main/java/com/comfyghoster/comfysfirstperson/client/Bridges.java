package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Otros mods Comfy's, por reflexión (ninguno es obligatorio): lo entrecerrados que están los ojos con Comfy's Zoom (para bajar los brazos y
// que no estorben) y si se está corriendo rápido con Comfy's Movements (para su animación propia de brazos)
final class Bridges {
    private static boolean triedZoom;
    private static Method zoom;
    private static boolean triedHand;
    private static Method hand;
    private static boolean triedFast;
    private static Method fast;

    private Bridges() {
    }

    private static boolean triedStep;
    private static Method step;

    // Lo que va retrasada la cámara de Comfy's Camera al subir un escalón (bloques; 0 sin ese mod)
    static float stepOffset() {
        if (!triedStep) {
            triedStep = true;
            if (ModList.get().isLoaded("comfyscamera")) {
                try {
                    step = Class.forName("com.comfyghoster.comfyscamera.client.FirstPersonStability").getMethod("stepOffset");
                } catch (ReflectiveOperationException | LinkageError e) {
                    step = null;
                }
            }
        }
        if (step == null) {
            return 0.0f;
        }
        try {
            return ((Number) step.invoke(null)).floatValue();
        } catch (ReflectiveOperationException e) {
            return 0.0f;
        }
    }

    // Cuánto zoom hay ahora (0 = nada, 1 = del todo)
    static float zoom() {
        if (!triedZoom) {
            triedZoom = true;
            if (ModList.get().isLoaded("comfyszoom")) {
                try {
                    zoom = Class.forName("com.comfyghoster.comfyszoom.client.Zoom").getMethod("engageAmount");
                } catch (ReflectiveOperationException | LinkageError e) {
                    zoom = null;
                }
            }
        }
        if (zoom == null) {
            return 0.0f;
        }
        try {
            return ((Number) zoom.invoke(null)).floatValue();
        } catch (ReflectiveOperationException e) {
            return 0.0f;
        }
    }

    // Qué hace la mano derecha de las "manos que tocan" de Comfy's Animations (HandReach.mode: 3 cofre abierto, 4 mirando un cofre, 5 un
    // botón o puerta, 6 visera al sol...; 0 = nada o sin Animations). Antes estaba en Comfy's Movements
    static int handMode(AbstractClientPlayer player) {
        if (!triedHand) {
            triedHand = true;
            if (ModList.get().isLoaded("comfysanimations")) {
                try {
                    hand = Class.forName("com.comfyghoster.comfysanimations.client.HandReach").getMethod("mode", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    hand = null;
                }
            }
        }
        if (hand == null) {
            return 0;
        }
        try {
            return (Integer) hand.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    private static boolean triedDash;
    private static Method dash;

    // Cuándo fue el último dash en el agua de Comfy's Movements (milisegundos; muy antiguo si no hay)
    // Cuántos grados baja la vista por un movimiento de Comfy's Movements (el doble salto con el tridente); 0 sin él
    private static java.lang.reflect.Method viewDrop;
    private static boolean triedDrop;

    static float viewDrop(float partialTick) {
        if (!triedDrop) {
            triedDrop = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    viewDrop = Class.forName("com.comfyghoster.comfysmovements.client.MovementsClientApi").getMethod("viewDrop", float.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    viewDrop = null;
                }
            }
        }
        if (viewDrop == null) {
            return 0.0f;
        }
        try {
            return (Float) viewDrop.invoke(null, partialTick);
        } catch (ReflectiveOperationException e) {
            return 0.0f;
        }
    }

    static long swimDashMillis() {
        if (!triedDash) {
            triedDash = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    dash = Class.forName("com.comfyghoster.comfysmovements.client.MovementsClientApi").getMethod("lastSwimDashMillis");
                } catch (ReflectiveOperationException | LinkageError e) {
                    dash = null;
                }
            }
        }
        if (dash == null) {
            return Long.MIN_VALUE / 2;
        }
        try {
            return ((Number) dash.invoke(null)).longValue();
        } catch (ReflectiveOperationException e) {
            return Long.MIN_VALUE / 2;
        }
    }

    private static boolean triedAir;
    private static Method turtle;
    private static Method flight;

    private static void resolveAir() {
        if (triedAir) {
            return;
        }
        triedAir = true;
        if (ModList.get().isLoaded("comfysanimations")) {
            try {
                turtle = Class.forName("com.comfyghoster.comfysanimations.client.TurtleSwim").getMethod("firstPerson", AbstractClientPlayer.class,
                        float.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                turtle = null;
            }
            try {
                flight = Class.forName("com.comfyghoster.comfysanimations.client.FlightPose").getMethod("firstPerson", AbstractClientPlayer.class,
                        float.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                flight = null;
            }
        }
    }

    // El nado de tortuga de Comfy's Animations: {cuánto se ve, dónde va la brazada (0 a 1), cuánto se mantiene a flote quieto, cuánto avanza}
    // o null (sin Animations, apagado o sin nadar así)
    static float[] turtle(AbstractClientPlayer player, float delta) {
        resolveAir();
        return call(turtle, player, delta);
    }

    // El vuelo de Comfy's Animations: {cuánto vuela como Superman, lo rápido (0 a 1), los dos puños delante, 1 si el puño delantero es el
    // derecho, cuánto flota quieto, cuánto va corriendo, cuánto baja con los brazos en alto} o null
    static float[] flight(AbstractClientPlayer player, float delta) {
        resolveAir();
        float[] now = call(flight, player, delta);
        // (un Animations anterior no da los dos últimos: siempre de Superman y nunca con los brazos en alto)
        return now == null || now.length >= 7 ? now : new float[] { now[0], now[1], now[2], now[3], now[4], 1.0f, 0.0f };
    }

    private static float[] call(Method m, AbstractClientPlayer player, float delta) {
        if (m == null) {
            return null;
        }
        try {
            return (float[]) m.invoke(null, player, delta);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    private static Method cartoon;
    private static boolean triedCartoon;
    private static final float[] NO_CARTOON = new float[3];

    // Correr de dibujo animado (Comfy's Animations, StepAnimator): cuánto (0 a 1) y cómo va el brazo derecho y el izquierdo (1 atrás, -1 delante)
    static float[] cartoonRun(AbstractClientPlayer player, float tickDelta) {
        if (!triedCartoon) {
            triedCartoon = true;
            if (ModList.get().isLoaded("comfysanimations")) {
                try {
                    cartoon = Class.forName("com.comfyghoster.comfysanimations.client.StepAnimator").getMethod("cartoonRun", AbstractClientPlayer.class, float.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    cartoon = null;
                }
            }
        }
        if (cartoon == null) {
            return NO_CARTOON;
        }
        try {
            return cartoon.invoke(null, player, tickDelta) instanceof float[] f && f.length >= 3 ? f : NO_CARTOON;
        } catch (ReflectiveOperationException e) {
            return NO_CARTOON;
        }
    }

    // ¿Corre rápido (el sprint mantenido de Comfy's Movements)?
    static boolean fastSprint(AbstractClientPlayer player) {
        if (!triedFast) {
            triedFast = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    fast = Class.forName("com.comfyghoster.comfysmovements.client.MovementsClientApi").getMethod("isFastSprinting", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    fast = null;
                }
            }
        }
        if (fast == null) {
            return false;
        }
        try {
            return (Boolean) fast.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
