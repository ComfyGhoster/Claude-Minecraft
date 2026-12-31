package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysfirstperson.Config;
import com.comfyghoster.comfysfirstperson.mixin.CameraAccessor;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LAS MANOS QUE TOCAN, DESDE LOS OJOS: Comfy's Animations (HandReach) decide cuándo y DÓNDE va cada puño (el mango de la palanca, el pomo de la
// puerta, el borde de la tapa del cofre...), en un punto del mundo; aquí el brazo entra desde abajo y desde su lado y llega a ese mismo punto,
// con el codo doblado lo justo. Así la mano toca de verdad lo que ves y va con ello al moverlo. Si caería justo en el centro de la vista, agarra
// un poco al lado, para no tapar la mirilla. Sin Animations (o con una versión que no lo dice), nada
final class TouchHands {
    private static final float PX = 0.9375f / 16.0f;
    // El brazo del modelo (píxeles): el codo, el centro del puño desde el codo y lo que va hacia fuera
    private static final float ELBOW = 4.0f;
    private static final float FOREARM = 5.5f;
    private static final float ARM_SIDE = 1.0f;
    // El hombro, respecto a los ojos (píxeles): a su lado, abajo y delante; y cuánto sigue a la mirada arriba y abajo
    private static final float SHOULDER_SIDE = 6.0f;
    private static final float SHOULDER_DOWN = 6.5f;
    private static final float SHOULDER_AHEAD = 2.0f;
    private static final float FOLLOW = 0.8f;
    // Lo despejado que queda el centro de la vista (bloques, a un bloque de distancia)
    private static final double CLEAR = 0.17;

    // Lo que se puede alargar el brazo
    private static final float MAX_STRETCH = 1.7f;

    private static boolean looked;
    private static Method touch;
    private static Method only;

    private static final Vector3f[] shoulder = { new Vector3f(), new Vector3f() };
    private static final Quaternionf[] turn = { new Quaternionf(), new Quaternionf() };
    private static final float[] bend = new float[2];
    private static final float[] stretch = { 1.0f, 1.0f };

    private TouchHands() {
    }

    private static void load() {
        if (looked) {
            return;
        }
        looked = true;
        try {
            Class<?> c = Class.forName("com.comfyghoster.comfysanimations.client.HandReach");
            touch = c.getMethod("touch", AbstractClientPlayer.class, boolean.class, float.class);
            only = c.getMethod("onlyTouching", AbstractClientPlayer.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            touch = null;
            only = null;
        }
    }

    // ¿Sabe Animations dónde va cada mano? (si no, se usan los encuadres fijos de Poses.reactArm)
    static boolean supported() {
        load();
        return touch != null && only != null;
    }

    // ¿Las manos solo tocan algo concreto? Entonces el resto (el otro brazo, el cuerpo) sigue como en reposo
    static boolean onlyTouching(AbstractClientPlayer player) {
        if (!supported()) {
            return false;
        }
        try {
            return (Boolean) only.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            only = null;
            return false;
        }
    }

    private static float[] state(AbstractClientPlayer player, boolean right, float tickDelta) {
        if (!supported()) {
            return null;
        }
        try {
            return (float[]) touch.invoke(null, player, right, tickDelta);
        } catch (ReflectiveOperationException | RuntimeException e) {
            touch = null;
            return null;
        }
    }

    // Lleva el brazo ya colocado ("out") al punto que toca. cede = 0..1, lo que dejan las acciones
    static Vec3f apply(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, float look, Vec3f out, float cede) {
        if (out == null || cede <= 0.0f || type != TransformType.POSITION && type != TransformType.ROTATION && type != TransformType.BEND) {
            return out;
        }
        float[] s = state(player, right, tickDelta);
        if (s == null) {
            return out;
        }
        int a = right ? 0 : 1;
        float w = s[0] * cede;
        switch (type) {
            case POSITION -> {
                solve(player, a, new Vec3(s[1], s[2], s[3]), tickDelta, look, s.length > 4);
                return Poses.blend(out, new Vec3f(shoulder[a].x, shoulder[a].y, shoulder[a].z), w);
            }
            case ROTATION -> {
                Quaternionf q = new Quaternionf().rotationZYX(out.getZ(), out.getY(), out.getX()).slerp(turn[a], w);
                Matrix3f r = q.get(new Matrix3f());
                return new Vec3f((float) Math.atan2(r.m12, r.m22), (float) Math.asin(Mth.clamp(-r.m02, -1.0f, 1.0f)), (float) Math.atan2(r.m01, r.m00));
            }
            default -> {
                return Poses.blend(out, new Vec3f(0.0f, bend[a], 0.0f), w);
            }
        }
    }

    // El tamaño del brazo, con lo que se alarga (de lo calculado al pedir su posición)
    static Vec3f size(AbstractClientPlayer player, boolean right, float tickDelta, Vec3f size, float cede) {
        float[] s = cede <= 0.0f ? null : state(player, right, tickDelta);
        return s == null ? size : new Vec3f(size.getX(), size.getY() * Mth.lerp(s[0] * cede, 1.0f, stretch[right ? 0 : 1]), size.getZ());
    }

    // La altura de la cámara (baja poco a poco al agacharse), en bloques, y dónde cae en el modelo (píxeles)
    static float eyes(AbstractClientPlayer player, float tickDelta) {
        return Minecraft.getInstance().gameRenderer.getMainCamera() instanceof CameraAccessor camera
                ? Mth.lerp(tickDelta, camera.comfysfirstperson$eyeHeightOld(), camera.comfysfirstperson$eyeHeight()) : player.getEyeHeight();
    }

    static float eyeY(AbstractClientPlayer player, float eyes) {
        return (1.501f * 0.9375f - (player.isCrouching() ? 0.125f : 0.0f) - eyes / player.getScale()) / PX;
    }

    // Cuánto va recto ese brazo a propósito, arrastrando la mano por una pared (0 a 1)
    static float straight(AbstractClientPlayer player, boolean right, float tickDelta) {
        float[] s = state(player, right, tickDelta);
        return s != null && s.length > 4 ? s[0] : 0.0f;
    }

    // Cuánto está agarrando algo esa mano (0 a 1): lo que toca no la aparta
    static float grip(AbstractClientPlayer player, boolean right, float tickDelta) {
        float[] s = state(player, right, tickDelta);
        return s != null && s.length <= 4 ? s[0] : 0.0f;
    }

    // "at" = el sitio del puño respecto a los ojos (mundo). Se resuelve en el espacio del modelo: x+ = izquierda, y+ = abajo, z- = delante
    private static void solve(AbstractClientPlayer player, int a, Vec3 at, float tickDelta, float look, boolean straight) {
        float side = a == 0 ? -1.0f : 1.0f;
        float yaw = Mth.lerp(tickDelta, player.yHeadRotO, player.yHeadRot) * Mth.DEG_TO_RAD;
        Vector3f target = new Vector3f((float) (Mth.cos(yaw) * at.x + Mth.sin(yaw) * at.z), (float) -at.y,
                (float) (Mth.sin(yaw) * at.x - Mth.cos(yaw) * at.z));
        // La mirilla, despejada: si el puño cae en el centro, se aparta hacia donde ya estaba (o hacia abajo y a su lado)
        Vector3f view = new Vector3f(0.0f, Mth.sin(look), -Mth.cos(look));
        float ahead = target.dot(view);
        Vector3f off = new Vector3f(target).sub(new Vector3f(view).mul(ahead));
        float clear = (float) CLEAR * Mth.clamp(ahead, 0.4f, 1.6f);
        float from = off.length();
        if (ahead > 0.0f && from < clear) {
            Vector3f away = new Vector3f(side * 0.6f, 0.8f * Mth.cos(look), 0.8f * Mth.sin(look)).mul(clear * 0.35f).add(off);
            off.set(away.normalize(clear));
            target.set(view).mul(ahead).add(off);
        }
        float eyeY = eyeY(player, eyes(player, tickDelta));
        target.div(PX * player.getScale()).add(0.0f, eyeY, 0.0f);
        float pitch = look * FOLLOW;
        float c = Mth.cos(pitch);
        float sn = Mth.sin(pitch);
        shoulder[a].set(side * SHOULDER_SIDE, eyeY + SHOULDER_DOWN * c + SHOULDER_AHEAD * sn, SHOULDER_DOWN * sn - SHOULDER_AHEAD * c);
        // El brazo: si no llega, se alarga un poco (desde los ojos no se nota, y el hombro sigue fuera de la vista: moviéndolo entero se veía el corte
        // de la manga flotando); más allá, se queda estirado hacia ello, como en tercera persona
        float size = Config.HAND_SIZE.get().floatValue();
        Vector3f to = new Vector3f(target).sub(shoulder[a]).div(size);
        float reach = Mth.sqrt(ARM_SIDE * ARM_SIDE + (ELBOW + FOREARM) * (ELBOW + FOREARM)) - 0.35f;
        float distance = Math.max(0.01f, to.length());
        stretch[a] = Mth.clamp(distance / reach, 1.0f, MAX_STRETCH);
        distance = Math.min(distance, reach);
        float cos = (distance * distance - ARM_SIDE * ARM_SIDE - ELBOW * ELBOW - FOREARM * FOREARM) / (2.0f * ELBOW * FOREARM);
        if (straight) {
            // (la mano que se arrastra por una pared: el brazo recto; lo que sobra de largo no se dobla, se acorta)
            stretch[a] = Mth.clamp(to.length() / reach, 0.5f, MAX_STRETCH);
            cos = 1.0f;
        }
        bend[a] = Math.max(-2.3f, -(float) Math.acos(Mth.clamp(cos, -1.0f, 1.0f)));
        Vector3f fist = new Vector3f(side * ARM_SIDE, ELBOW + FOREARM * Mth.cos(bend[a]), FOREARM * Mth.sin(bend[a])).normalize();
        // (el codo, abajo y hacia fuera)
        Vector3f elbow = new Vector3f(side * 0.5f, 0.9f * c, 0.9f * sn);
        turn[a].set(frame(to.normalize(), elbow).mul(frame(fist, new Vector3f(0.0f, 0.0f, 1.0f)).transpose()).getNormalizedRotation(new Quaternionf()));
    }

    // Tres ejes: "main" y, a escuadra, lo más parecido posible a "hint"
    private static Matrix3f frame(Vector3f main, Vector3f hint) {
        Vector3f second = new Vector3f(hint).sub(new Vector3f(main).mul(hint.dot(main)));
        if (second.lengthSquared() < 1.0E-6f) {
            second.set(main.y, main.z, main.x).sub(new Vector3f(main).mul(main.y * main.x + main.z * main.y + main.x * main.z));
        }
        second.normalize();
        return new Matrix3f(main, second, new Vector3f(main).cross(second));
    }
}
