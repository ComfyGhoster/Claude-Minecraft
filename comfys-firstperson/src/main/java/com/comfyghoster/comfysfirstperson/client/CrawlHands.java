package com.comfyghoster.comfysfirstperson.client;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// GATEANDO EN PRIMERA PERSONA: las manos tienen un PUNTO DE APOYO EN EL MUNDO (sobre el suelo de verdad: losas, escalones...). Mientras está
// apoyada, la mano se queda en ese punto aunque gires la cámara; el brazo se resuelve con IK (hombro -> mano, el codo se dobla para llegar
// justo). Cuando el cuerpo avanza y la mano queda muy atrás (o el brazo no llega), da un PASO: se levanta y se posa en un punto nuevo delante.
// Las dos manos se turnan (nunca se levantan a la vez). Así, mirando abajo se ven las manos sobre el suelo, nunca atravesándolo ni flotando;
// mirando arriba quedan fuera de la vista
public final class CrawlHands {
    // Medidas del modelo (bloques): de píxeles del modelo a bloques del mundo, y el largo del brazo entero (hombro a mano)
    private static final float PX = 0.9375f / 16.0f;
    private static final float ARM = 11.0f * PX;
    // Dónde se posa la mano al dar el paso (bloques, respecto al hombro): delante y algo hacia fuera
    private static final double STEP_AHEAD = 0.5;
    private static final double STEP_OUT = -0.04;
    private static final int STEP_TICKS = 3;

    private final Hand right = new Hand();
    private final Hand left = new Hand();
    private boolean rightTurn = true;

    private static final class Hand {
        Vec3 anchor;
        Vec3 from;
        Vec3 to;
        int stepTick = -1;
    }

    void reset() {
        right.anchor = null;
        left.anchor = null;
        right.stepTick = -1;
        left.stepTick = -1;
    }

    // Una vez por tick: decide si alguna mano tiene que dar el paso
    void tick(AbstractClientPlayer player) {
        advance(right);
        advance(left);
        if (right.stepTick >= 0 || left.stepTick >= 0) {
            return;
        }
        Hand first = rightTurn ? right : left;
        Hand second = rightTurn ? left : right;
        if (needsStep(player, first, rightTurn)) {
            start(player, first, rightTurn);
            rightTurn = !rightTurn;
        } else if (needsStep(player, second, !rightTurn)) {
            start(player, second, !rightTurn);
        }
    }

    private static void advance(Hand h) {
        if (h.stepTick >= 0) {
            h.stepTick++;
            if (h.stepTick >= STEP_TICKS) {
                h.anchor = h.to;
                h.stepTick = -1;
            }
        }
    }

    private boolean needsStep(AbstractClientPlayer player, Hand h, boolean isRight) {
        if (h.anchor == null) {
            return true;
        }
        Vec3 shoulder = shoulder(player, isRight, 1.0f);
        double dist = h.anchor.distanceTo(shoulder);
        Vec3 fwd = forward(player, 1.0f);
        double ahead = h.anchor.subtract(shoulder).dot(fwd);
        // Muy lejos (no llega), muy atrás o hacia delante de más (al retroceder)
        // El brazo va casi recto: la mano tiene que estar a un brazo de distancia (si no, se hundiría en el suelo o flotaría)
        return Math.abs(dist - armLength()) > 0.07 || ahead < 0.06 || ahead > 0.75;
    }

    private void start(AbstractClientPlayer player, Hand h, boolean isRight) {
        Vec3 target = plant(player, isRight);
        if (h.anchor == null) {
            h.anchor = target;
            return;
        }
        h.from = h.anchor;
        h.to = target;
        h.stepTick = 0;
    }

    // El punto donde se posa: delante del hombro y algo hacia fuera, sobre el suelo real (rayo hacia abajo)
    private static Vec3 plant(AbstractClientPlayer player, boolean isRight) {
        Vec3 shoulder = shoulder(player, isRight, 1.0f);
        Vec3 fwd = forward(player, 1.0f);
        Vec3 rgt = new Vec3(-fwd.z, 0.0, fwd.x);
        // (a la distancia justa para que el brazo casi recto llegue al suelo: horizontal = raíz(largo^2 - altura^2))
        double h = Math.max(0.05, shoulder.y - groundBelow(player, shoulder));
        double flat = Math.sqrt(Math.max(0.02, armLength() * armLength() - h * h));
        double ahead = Math.max(0.12, flat - STEP_OUT * 0.3);
        Vec3 above = shoulder.add(fwd.scale(ahead)).add(rgt.scale(isRight ? STEP_OUT : -STEP_OUT)).add(0.0, 0.25, 0.0);
        BlockHitResult hit = player.level().clip(new ClipContext(above, above.add(0.0, -1.6, 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation().add(0.0, 0.02, 0.0);
        }
        return new Vec3(above.x, player.getY(), above.z);
    }

    // La altura del suelo bajo un punto
    private static double groundBelow(AbstractClientPlayer player, Vec3 at) {
        BlockHitResult hit = player.level().clip(new ClipContext(at.add(0.0, 0.1, 0.0), at.add(0.0, -1.5, 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().y : player.getY();
    }

    // El largo real del brazo dibujado (con el tamaño de las manos de los ajustes)
    private static double armLength() {
        return 11.5f * PX * com.comfyghoster.comfysfirstperson.Config.HAND_SIZE.get().floatValue();
    }

    // Dónde está ahora la mano (con el arco del paso)
    private static Vec3 handAt(Hand h, float tickDelta) {
        if (h.stepTick < 0 || h.from == null) {
            return h.anchor;
        }
        float t = Mth.clamp((h.stepTick + tickDelta) / STEP_TICKS, 0.0f, 1.0f);
        Vec3 p = h.from.lerp(h.to, t);
        return p.add(0.0, Mth.sin(t * Mth.PI) * 0.12, 0.0);
    }

    // Hacia dónde mira el cuerpo en esta pasada (sigue a la cabeza), en horizontal
    private static Vec3 forward(AbstractClientPlayer player, float tickDelta) {
        float yaw = Mth.lerp(tickDelta, player.yHeadRotO, player.yHeadRot) * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
    }

    // El hombro en el mundo: el modelo está de pie pero BAJADO a la altura de los ojos (PlayerRendererProneMixin)
    static Vec3 shoulder(AbstractClientPlayer player, boolean isRight, float tickDelta) {
        Vec3 feet = player.getPosition(tickDelta);
        Vec3 fwd = forward(player, tickDelta);
        Vec3 rgt = new Vec3(-fwd.z, 0.0, fwd.x);
        float drop = proneDrop(player, tickDelta);
        double up = 0.9375 * (1.501 - SHOULDER_Y / 16.0) - drop;
        return feet.add(0.0, up, 0.0).add(rgt.scale((isRight ? 1.0 : -1.0) * SHOULDER_X * PX)).add(fwd.scale(-SHOULDER_Z * PX));
    }

    // Cuánto se baja el modelo (de pie) en la pasada de primera persona tumbado: lo que bajaron los ojos MENOS un poco, para que los
    // hombros queden a la altura real de un cuerpo tumbado (~0,3 bloques del suelo) y no a ras de suelo (la cabeza del modelo no se dibuja)
    static final float PRONE_LIFT = 0.25f;

    public static float proneDrop(AbstractClientPlayer player, float tickDelta) {
        // (la altura de la cámara, no la del jugador: al levantarse de un deslizamiento o del gateo, la cámara sube poco a poco y el cuerpo tiene
        // que subir con ella; si no, durante unos instantes se ven las botas y los brazos pegados a los ojos)
        float eyes = player.getEyeHeight();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.getCameraEntity() == player && mc.gameRenderer.getMainCamera() instanceof com.comfyghoster.comfysfirstperson.mixin.CameraAccessor camera) {
            eyes = Mth.lerp(tickDelta, camera.comfysfirstperson$eyeHeightOld(), camera.comfysfirstperson$eyeHeight());
        }
        return Math.max(0.0f, player.getEyeHeight(net.minecraft.world.entity.Pose.STANDING) - eyes - PRONE_LIFT);
    }

    // La posición del hombro que se usa (píxeles del modelo): algo más adentro y adelantado que el de pie, para que el brazo baje recto
    private static final float SHOULDER_X = 3.2f;
    private static final float SHOULDER_Y = 2.5f;
    private static final float SHOULDER_Z = 1.0f;

    // La transformación del brazo para que la mano llegue a su punto de apoyo
    Vec3f arm(AbstractClientPlayer player, boolean isRight, TransformType type, float tickDelta) {
        Hand h = isRight ? right : left;
        if (h.anchor == null) {
            return null;
        }
        switch (type) {
            case POSITION -> {
                return new Vec3f(isRight ? -SHOULDER_X : SHOULDER_X, SHOULDER_Y, SHOULDER_Z);
            }
            case ROTATION, BEND -> {
                Vec3 shoulder = shoulder(player, isRight, tickDelta);
                Vec3 hand = handAt(h, tickDelta);
                Vec3 w = hand.subtract(shoulder);
                Vec3 fwd = forward(player, tickDelta);
                Vec3 rgt = new Vec3(-fwd.z, 0.0, fwd.x);
                // A espacio del modelo: +x = izquierda del jugador, +y = abajo, -z = delante
                double dx = -w.dot(rgt);
                double dy = -w.y;
                double dz = -w.dot(fwd);
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist < 1.0e-4) {
                    return null;
                }
                // El codo: cuánto se dobla para que el brazo (dos mitades iguales) cubra solo esa distancia
                // (codo casi recto: un leve doblez natural)
                float bend = 0.22f;
                if (type == TransformType.BEND) {
                    return new Vec3f(0.0f, -bend, 0.0f);
                }
                double nx = dx / dist;
                double ny = dy / dist;
                double nz = dz / dist;
                // Apuntar el brazo (que cuelga hacia +y) a la mano: pitch con el eje X, yaw con el Y
                float pitch = (float) -Math.acos(Mth.clamp(ny, -1.0, 1.0));
                float yaw = (float) Math.atan2(-nx, -nz);
                // Con el codo doblado el antebrazo vuelve hacia la línea: el brazo se adelanta la mitad del doblez (hacia delante = pitch más negativo
                // si el doblez es hacia delante; el signo se ajusta con BEND_SIGN)
                pitch = Mth.clamp(pitch, -2.9f, 0.4f);
                return new Vec3f(pitch, yaw, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // (Hacia dónde dobla el codo de Player Animator/bendy con un valor negativo: +1 si el antebrazo se va hacia delante)
    static float BEND_SIGN = -1.0f;
}
