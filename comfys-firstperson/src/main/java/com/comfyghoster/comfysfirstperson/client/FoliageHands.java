package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// APARTAR LA VEGETACIÓN EN PRIMERA PERSONA: Comfy's Animations (FoliageSweep) decide CUÁNDO y con QUÉ mano se aparta la hierba de la cara
// (la mano entra, se queda apartando mientras haya planta y sale al dejarla); aquí se dibuja ese gesto ENCUADRADO desde los ojos: la mano entra por abajo hasta delante de la cara,
// cruzando un poco hacia el centro, y barre hacia fuera de su lado, con el codo doblado y la palma hacia fuera. Si Animations no está, nada
final class FoliageHands {
    private static boolean looked;
    private static Method sweep;
    private static Method density;

    private FoliageHands() {
    }

    private static void load() {
        if (looked) {
            return;
        }
        looked = true;
        try {
            Class<?> c = Class.forName("com.comfyghoster.comfysanimations.client.FoliageSweep");
            sweep = c.getMethod("sweep", AbstractClientPlayer.class, boolean.class, float.class);
            density = c.getMethod("density", AbstractClientPlayer.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            sweep = null;
            density = null;
        }
    }

    private static float[] state(AbstractClientPlayer player, boolean right, float tickDelta) {
        load();
        if (sweep == null) {
            return null;
        }
        try {
            return (float[]) sweep.invoke(null, player, right, tickDelta);
        } catch (ReflectiveOperationException | RuntimeException e) {
            sweep = null;
            return null;
        }
    }

    // ¿Hace falta sacar la mano secundaria (la izquierda; la derecha para los zurdos)? (hay vegetación delante o esa mano está apartando)
    static boolean wantsOffHand(AbstractClientPlayer player) {
        load();
        if (density == null) {
            return false;
        }
        try {
            float[] s = state(player, !Poses.mainArm(player, true), 1.0f);
            return (s != null && s[0] > 0.01f) || (Float) density.invoke(null, player) > 0.14f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            density = null;
            return false;
        }
    }

    // Mezcla el gesto sobre la pose que ya lleva el brazo ("cede" = 0..1, lo que dejan las acciones y usar objetos)
    static Vec3f apply(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, float look, Vec3f out, float cede) {
        if (out == null || cede <= 0.0f || (type != TransformType.ROTATION && type != TransformType.POSITION && type != TransformType.BEND)) {
            return out;
        }
        float[] s = state(player, right, tickDelta);
        if (s == null || s[0] <= 0.001f) {
            return out;
        }
        return Poses.blend(out, arm(right, type, s[1], s[2], look), s[0] * cede);
    }

    // El gesto (encuadrado) en el instante p (0..1). Claves: { p, cabeceo, giro hacia dentro, inclinación hacia fuera, codo, x (hacia el
    // centro +), y (abajo +), z (adelante -) } para la mano derecha; la izquierda es su espejo
    private static final float[][] KEYS = {
            { 0.00f, -1.05f, 0.05f, 0.00f, 0.55f, 0.0f, 2.0f, 0.0f },
            { 0.28f, -2.05f, 0.55f, -0.05f, 1.10f, 3.2f, -2.4f, -1.0f },
            { 0.52f, -2.00f, 0.05f, 0.10f, 0.90f, 1.2f, -2.6f, -1.2f },
            // (0,80 = la mano SOSTIENE la planta apartada mientras siga habiendo vegetación: Animations deja el gesto ahí, sin repetirlo.
            // Por eso va algo más alta y hacia dentro: se ve a un lado de la vista, a la altura de la cara, sujetando la hierba)
            { 0.80f, -1.85f, -0.50f, 0.30f, 0.50f, -1.7f, -2.1f, -0.8f },
            { 1.00f, -1.20f, -0.30f, 0.15f, 0.40f, -1.0f, 1.2f, 0.0f } };

    private static Vec3f arm(boolean right, TransformType type, float p, float amount, float look) {
        p = Mth.clamp(p, 0.0f, 1.0f);
        int i = 0;
        while (i < KEYS.length - 2 && p > KEYS[i + 1][0]) {
            i++;
        }
        float[] a = KEYS[i];
        float[] b = KEYS[i + 1];
        float t = (p - a[0]) / (b[0] - a[0]);
        t = t * t * (3.0f - 2.0f * t);
        float pitch = Mth.lerp(t, a[1], b[1]);
        float in = Mth.lerp(t, a[2], b[2]) * amount;
        float outRoll = Mth.lerp(t, a[3], b[3]) * amount;
        float bend = Mth.lerp(t, a[4], b[4]);
        float dx = Mth.lerp(t, a[5], b[5]) * amount;
        float dy = Mth.lerp(t, a[6], b[6]);
        float dz = Mth.lerp(t, a[7], b[7]);
        // (en el modelo el brazo derecho está en x negativa: hacia el centro es +x para la derecha y -x para la izquierda)
        float s = right ? -1.0f : 1.0f;
        return switch (type) {
            case ROTATION -> new Vec3f(pitch + look, in * s, -outRoll * s);
            case POSITION -> new Vec3f(4.5f * s - dx * s, Poses.restDown() + dy, Poses.restForward() + dz);
            case BEND -> new Vec3f(0.0f, -bend, 0.0f);
            default -> null;
        };
    }
}
