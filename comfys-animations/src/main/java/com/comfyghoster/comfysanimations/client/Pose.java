package com.comfyghoster.comfysanimations.client;

import net.minecraft.util.Mth;

// UNA POSTURA DEL CUERPO ENTERO: cuánto gira cada parte (en radianes) y cuánto se doblan codos y rodillas.
// Las animaciones (de espera y de reacción) rellenan una Pose en cada fotograma y la capa la aplica al modelo.
//  - head y body se SUMAN a lo que ya hay (así se respeta hacia dónde mira el jugador)
//  - brazos y piernas son valores ABSOLUTOS (la capa mezcla desde la postura normal hasta estos según el peso)
//  - los dobleces (elbow/knee) van en positivo: la capa ya pone el signo que pide bendy-lib (codos negativo, rodillas positivo)
public final class Pose {
    // [0] = X (cabeceo, adelante/atrás), [1] = Y (giro), [2] = Z (inclinación lateral)
    public final float[] head = new float[3];
    public final float[] body = new float[3];
    public final float[] rightArm = new float[3];
    public final float[] leftArm = new float[3];
    public final float[] rightLeg = new float[3];
    public final float[] leftLeg = new float[3];
    public float rightElbow;
    public float leftElbow;
    public float rightKnee;
    public float leftKnee;
    // Sube (+) o baja (-) todo el cuerpo (en bloques)
    public float bodyY;

    // Postura RELAJADA de partida: brazos colgando con los codos algo sueltos, rodillas apenas flexionadas y una respiración suave.
    // "t" es el tiempo en ticks (para que respire)
    public void relaxed(float t) {
        float breath = Mth.sin(t * 0.09f);
        set(head, 0.02f * breath, 0, 0);
        set(body, 0.015f * breath, 0, 0);
        set(rightArm, 0.03f * breath, 0, 0.07f + 0.02f * breath);
        set(leftArm, 0.03f * breath, 0, -0.07f - 0.02f * breath);
        set(rightLeg, 0, 0.04f, 0.03f);
        set(leftLeg, 0, -0.04f, -0.03f);
        rightElbow = 0.18f + 0.03f * breath;
        leftElbow = 0.18f + 0.03f * breath;
        rightKnee = 0.06f;
        leftKnee = 0.06f;
        bodyY = 0;
    }

    // Lo mismo pero al revés (derecha <-> izquierda): así cada animación puede salir con un lado o el otro y no aburre
    public void mirror() {
        swap(rightArm, leftArm);
        swap(rightLeg, leftLeg);
        float e = rightElbow;
        rightElbow = leftElbow;
        leftElbow = e;
        float k = rightKnee;
        rightKnee = leftKnee;
        leftKnee = k;
        // Al reflejar, los giros (Y) y las inclinaciones laterales (Z) cambian de sentido
        for (float[] part : new float[][] { head, body, rightArm, leftArm, rightLeg, leftLeg }) {
            part[1] = -part[1];
            part[2] = -part[2];
        }
    }

    private static void swap(float[] a, float[] b) {
        for (int i = 0; i < 3; i++) {
            float tmp = a[i];
            a[i] = b[i];
            b[i] = tmp;
        }
    }

    public static void set(float[] part, float x, float y, float z) {
        part[0] = x;
        part[1] = y;
        part[2] = z;
    }

    // Suma a una parte "cantidad" veces el movimiento (x, y, z)
    public static void add(float[] part, float amount, float x, float y, float z) {
        part[0] += x * amount;
        part[1] += y * amount;
        part[2] += z * amount;
    }

    // Curva suave de 0 a 1 (empieza y acaba despacio)
    public static float smooth(float x) {
        x = Mth.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    // Sube suave entre "a" y "b" (ticks), se queda en 1 y baja suave entre "c" y "d". Sirve para encadenar gestos dentro de una animación
    public static float window(float t, float a, float b, float c, float d) {
        return smooth((t - a) / Math.max(0.001f, b - a)) * (1.0f - smooth((t - c) / Math.max(0.001f, d - c)));
    }
}
