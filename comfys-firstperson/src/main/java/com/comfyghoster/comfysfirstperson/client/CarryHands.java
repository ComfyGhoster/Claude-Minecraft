package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

// LO QUE LLEVAN LAS MANOS, EN PRIMERA PERSONA (2026-12-22). Dos gestos de Comfy's Animations que en tercera persona ya se ven, encuadrados
// aquí desde los ojos (Animations decide CUÁNDO; aquí solo se dibuja). Si Animations no está, nada:
//  - LA ANTORCHA ALZADA (TorchLight): con una antorcha o un farol en cualquier mano, esa mano sube delante, a su lado de la vista y
//    algo hacia el centro, como alumbrando el camino; se mece con los pasos
//  - SACAR DEL BOLSILLO (EquipDraw): al cambiar de objeto, la mano principal baja por abajo de la pantalla hasta la pierna (mirando abajo,
//    con el cuerpo entero, se ve llegar al bolsillo) y sube con el objeto nuevo, con un pequeño impulso adelante al final
final class CarryHands {
    private static boolean looked;
    private static Method torch;
    private static Method torchMain;
    private static Method draw;

    // La antorcha alzada (mano izquierda; la derecha es su espejo): cabeceo (más negativo = más arriba), giro hacia el centro, inclinación,
    // codo, y la posición del hombro respecto al reposo (x hacia el centro, y arriba, z adelante; en píxeles del modelo)
    private static final float TORCH_PITCH = -1.92f;
    private static final float TORCH_INWARD = 0.22f;
    private static final float TORCH_ROLL = 0.06f;
    private static final float TORCH_ELBOW = 0.42f;
    private static final float TORCH_IN = 1.2f;
    private static final float TORCH_UP = 1.8f;
    private static final float TORCH_FORWARD = 1.0f;

    private CarryHands() {
    }

    private static void load() {
        if (looked) {
            return;
        }
        looked = true;
        try {
            torch = Class.forName("com.comfyghoster.comfysanimations.client.TorchLight").getMethod("raised", AbstractClientPlayer.class,
                    float.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            torch = null;
        }
        try {
            // (aparte: un Comfy's Animations anterior solo tiene la de la segunda mano)
            torchMain = Class.forName("com.comfyghoster.comfysanimations.client.TorchLight").getMethod("raisedMain", AbstractClientPlayer.class,
                    float.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            torchMain = null;
        }
        try {
            draw = Class.forName("com.comfyghoster.comfysanimations.client.EquipDraw").getMethod("firstPerson", AbstractClientPlayer.class,
                    float.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            draw = null;
        }
    }

    static float raised(AbstractClientPlayer player, float tickDelta) {
        load();
        if (torch == null) {
            return 0.0f;
        }
        try {
            return (Float) torch.invoke(null, player, tickDelta);
        } catch (ReflectiveOperationException | RuntimeException e) {
            torch = null;
            return 0.0f;
        }
    }

    // Lo mismo, para la mano principal
    static float raisedMain(AbstractClientPlayer player, float tickDelta) {
        load();
        if (torchMain == null) {
            return 0.0f;
        }
        try {
            return (Float) torchMain.invoke(null, player, tickDelta);
        } catch (ReflectiveOperationException | RuntimeException e) {
            torchMain = null;
            return 0.0f;
        }
    }

    private static float[] drawing(AbstractClientPlayer player, float tickDelta) {
        load();
        if (draw == null) {
            return null;
        }
        try {
            return (float[]) draw.invoke(null, player, tickDelta);
        } catch (ReflectiveOperationException | RuntimeException e) {
            draw = null;
            return null;
        }
    }

    // ¿Es este brazo el de la mano principal?
    private static boolean mainArm(AbstractClientPlayer player, boolean right) {
        return (player.getMainArm() == HumanoidArm.RIGHT) == right;
    }

    // LA ANTORCHA: se mezcla sobre la pose encuadrada del brazo que la lleva ("cede" = lo que dejan las acciones y el entorno).
    // Va ANTES de seguir la mirada (followView), como el reposo: así la luz sube y baja con lo que miras
    static Vec3f torch(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, float look, Vec3f out, float cede) {
        if (out == null || cede <= 0.0f
                || (type != TransformType.ROTATION && type != TransformType.POSITION && type != TransformType.BEND)) {
            return out;
        }
        float w = (mainArm(player, right) ? raisedMain(player, tickDelta) : raised(player, tickDelta)) * cede;
        if (w <= 0.001f) {
            return out;
        }
        // El vaivén de los pasos (más corriendo) y la llama que "rebota" con cada pisada
        float walkPos = player.walkAnimation.position(tickDelta);
        float walkAmt = Math.min(1.0f, player.walkAnimation.speed(tickDelta));
        float sway = (player.isSprinting() ? 0.1f : 0.06f) * walkAmt;
        float bob = Math.abs(Mth.cos(walkPos * 0.6662f)) * walkAmt;
        // (en el modelo el brazo derecho está en x negativa: hacia el centro es +x para la derecha y -x para la izquierda)
        float s = right ? -1.0f : 1.0f;
        Vec3f pose = switch (type) {
            case ROTATION -> new Vec3f(TORCH_PITCH + look + Mth.sin(walkPos * 0.6662f) * sway, TORCH_INWARD * s, -TORCH_ROLL * s);
            case POSITION -> new Vec3f(4.5f * s - TORCH_IN * s, Poses.restDown() - TORCH_UP + bob * 0.5f,
                    Poses.restForward() - TORCH_FORWARD);
            case BEND -> new Vec3f(0.0f, -TORCH_ELBOW - bob * 0.08f, 0.0f);
            default -> null;
        };
        return Poses.blend(out, pose, w);
    }

    // SACAR DEL BOLSILLO: va al FINAL (después de seguir la mirada y de colgar del cuerpo): la mano deja el encuadre y baja hasta la pose
    // del bolsillo de tercera persona, colgada del hombro de verdad (value0 ya la trae: EquipDraw está debajo de esta capa)
    static Vec3f pocket(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, Vec3f out, Vec3f value0, float cede) {
        if (out == null || cede <= 0.0f || !mainArm(player, right)
                || (type != TransformType.ROTATION && type != TransformType.POSITION && type != TransformType.BEND)) {
            return out;
        }
        float[] d = drawing(player, tickDelta);
        if (d == null) {
            return out;
        }
        Vec3f result = Poses.blend(out, Poses.hangArm(type, value0), d[0] * cede);
        if (type == TransformType.ROTATION && d[1] > 0.0f) {
            // (el impulso final: la mano se adelanta un poco, enseñando el objeto, y vuelve)
            result = new Vec3f(result.getX() - d[1] * 0.22f * cede, result.getY(), result.getZ());
        }
        return result;
    }
}
