package com.comfyghoster.comfyscamera.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

// LOS GESTOS DE CÁMARA: para que otros mods (de combate, por ejemplo) sepan cómo mueve el jugador la cámara mientras pelea (por ejemplo, un tirón brusco hacia
// arriba al acabar un combo = remate con gancho hacia arriba). API PÚBLICA, pensada para leerse por reflexión (sin depender de este mod):
//  - yawSpeed() / pitchSpeed(): grados por tick que gira la cámara, suavizados (izquierda/arriba = negativo)
//  - consume("UP" | "DOWN" | "LEFT" | "RIGHT") o consume(Gesture): true si hubo ese tirón hace poco, y lo gasta (no vuelve a valer)
//  - peek(): el último gesto aún válido ("UP"...), o null, sin gastarlo
//  - ticksSinceGesture(): ticks desde el último gesto (muy grande si no hubo)
// Funciona con cualquier cámara (primera persona, la del hombro o la de detrás): mira la rotación de la cámara, no la del personaje
public final class CameraGestures {
    public enum Gesture {
        UP, DOWN, LEFT, RIGHT
    }

    // Cuántos grados hay que girar, en cuántos ticks, y durante cuántos ticks vale después. Sin ajustes en el menú mientras ningún mod use
    // los gestos (2026-12-31): si algún día se usan, vuelven a Config
    private static final float DEGREES = 30.0f;
    private static final int WINDOW_TICKS = 4;
    private static final int VALID_TICKS = 10;
    private static final int HISTORY = 20;
    private static final float[] YAW = new float[HISTORY];
    private static final float[] PITCH = new float[HISTORY];
    private static int head;
    private static int filled;
    private static float lastYaw;
    private static float lastPitch;
    private static boolean started;
    private static float yawSpeed;
    private static float pitchSpeed;
    private static Gesture last;
    private static long lastTick = Long.MIN_VALUE / 2;
    private static long ticks;

    private CameraGestures() {
    }

    public static float yawSpeed() {
        return yawSpeed;
    }

    public static float pitchSpeed() {
        return pitchSpeed;
    }

    public static boolean consume(String gesture) {
        try {
            return consume(Gesture.valueOf(gesture));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static boolean consume(Gesture gesture) {
        if (last == gesture && valid()) {
            last = null;
            return true;
        }
        return false;
    }

    public static String peek() {
        return last != null && valid() ? last.name() : null;
    }

    public static long ticksSinceGesture() {
        return ticks - lastTick;
    }

    // Al salir del mundo: que el giro de un mundo a otro no cuente como un tirón
    static void reset() {
        started = false;
        filled = 0;
        last = null;
        yawSpeed = pitchSpeed = 0.0f;
    }

    private static boolean valid() {
        return ticks - lastTick <= VALID_TICKS;
    }

    // Cada tick del cliente
    static void tick() {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            reset();
            return;
        }
        boolean decoupled = ShoulderCamera.isDecoupled();
        float yaw = decoupled ? ShoulderCamera.yaw() : mc.player.getYRot();
        float pitch = decoupled ? ShoulderCamera.pitch() : mc.player.getXRot();
        if (!started) {
            started = true;
            lastYaw = yaw;
            lastPitch = pitch;
            return;
        }
        float dy = Mth.wrapDegrees(yaw - lastYaw);
        float dp = pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        yawSpeed = yawSpeed * 0.5f + dy * 0.5f;
        pitchSpeed = pitchSpeed * 0.5f + dp * 0.5f;
        YAW[head] = dy;
        PITCH[head] = dp;
        head = (head + 1) % HISTORY;
        filled = Math.min(HISTORY, filled + 1);
        // La suma de lo girado en los últimos N ticks: si pasa del umbral, es un tirón
        int window = Math.min(filled, WINDOW_TICKS);
        float sumYaw = 0.0f;
        float sumPitch = 0.0f;
        for (int i = 1; i <= window; i++) {
            int index = (head - i + HISTORY) % HISTORY;
            sumYaw += YAW[index];
            sumPitch += PITCH[index];
        }
        Gesture found = null;
        // (gana el eje en el que más se giró)
        if (Math.abs(sumPitch) >= DEGREES && Math.abs(sumPitch) >= Math.abs(sumYaw)) {
            found = sumPitch < 0.0f ? Gesture.UP : Gesture.DOWN;
        } else if (Math.abs(sumYaw) >= DEGREES) {
            found = sumYaw < 0.0f ? Gesture.LEFT : Gesture.RIGHT;
        }
        if (found != null) {
            last = found;
            lastTick = ticks;
            // Se vacía la ventana: el mismo tirón no cuenta dos veces
            filled = 0;
        }
    }
}
