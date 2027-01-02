package com.comfyghoster.comfyscombat.client;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Weapons;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

// EL TRIDENTE DESDE LOS OJOS. Las animaciones (TideRig) están hechas para verse desde fuera: desde los ojos, los mismos brazos taparían media pantalla o
// el asta quedaría por debajo de la vista. Aquí se lee dónde va el asta en la animación y se lleva a un sitio donde se ve entera (algo más lejos y más
// arriba; cubriéndose, cruzada en medio), y los dos brazos entran desde las esquinas de abajo agarrándola. El movimiento es el mismo
final class TideFirstPerson {
    private static final float BLEND_TICKS = 3.0f;
    private static final float DRAW_TICKS = 7.0f;
    // Los ojos, en el modelo (píxeles desde el cuello: y+ = abajo)
    private static final float EYE = -4.0f;
    // De la mano al hombro: hacia fuera, abajo y atrás (de ahí entran los brazos en la pantalla)
    private static final Vector3f TO_SHOULDER = new Vector3f(0.34f, 0.66f, 0.67f).normalize(ArmIk.REACH * 0.97f);

    private final AbstractClientPlayer player;
    private float weight;
    private float weightO;
    private float cover;
    private float coverO;
    // A una mano (en reposo, de pie a su lado): la otra es de Comfy's First Person. Girando: el cuerpo ya lo sigue la cámara. Saltando con él.
    // Y lo que ha subido al cogerlo (1 = en su sitio)
    private final float[] single = new float[2];
    private final float[] carry = new float[2];
    private final float[] spin = new float[2];
    private final float[] jump = new float[2];
    private final float[] drawn = { 1.0f, 1.0f };
    private boolean had;
    private float[] lastJump;
    // Lo de este fotograma
    private float frameDelta = Float.NaN;
    private int frameTick = Integer.MIN_VALUE;
    private final Vector3f[] shoulders = { new Vector3f(), new Vector3f() };
    private final ArmIk.Solution[] arms = new ArmIk.Solution[2];
    private Vec3f itemTurn = Vec3f.ZERO;
    private Vec3f itemShift = Vec3f.ZERO;
    private boolean solved;

    TideFirstPerson(AbstractClientPlayer player) {
        this.player = player;
    }

    void update() {
        weightO = weight;
        coverO = cover;
        boolean trident = Weapons.isTridentWeapon(player.getMainHandItem()) && !player.isVisuallyCrawling() && !player.isSwimming();
        Strike strike = FistAnimator.strikeOf(player);
        boolean guarding = trident && strike == null && FistAnimator.isGuarding(player);
        boolean spinning = trident && strike == null && !guarding && SpinAnimator.isAnimating(player);
        boolean jumping = trident && MovementsCompat.tridentJump(player, true) != null;
        boolean stance = trident && SwordStance.tridentStance(player);
        boolean wanted = trident && !TridentAim.isAiming(player) && (strike != null && strike.isTide() || strike == null && (guarding || spinning || jumping || stance));
        follow(single, stance && strike == null && !guarding && !spinning && !jumping && SwordStance.tridentOneHand(player) ? 1.0f : 0.0f, 5.0f);
        follow(carry, stance && strike == null && !guarding && !spinning && SwordStance.tridentCarried(player) ? 1.0f : 0.0f, 5.0f);
        follow(spin, spinning && !SpinAnimator.isTideRiding(player) ? 1.0f : 0.0f, BLEND_TICKS);
        follow(jump, jumping ? 1.0f : 0.0f, BLEND_TICKS);
        follow(drawn, 1.0f, DRAW_TICKS);
        if (trident && !had) {
            // Recién cogido: sube desde abajo ya en su postura
            drawn[0] = drawn[1] = 0.0f;
            weight = weightO = wanted ? 1.0f : 0.0f;
            single[0] = single[1] = stance && SwordStance.tridentOneHand(player) ? 1.0f : 0.0f;
            carry[0] = carry[1] = stance && SwordStance.tridentCarried(player) ? 1.0f : 0.0f;
        }
        had = trident;
        weight = approach(weight, wanted ? 1.0f : 0.0f);
        cover = approach(cover, guarding ? 1.0f : 0.0f);
    }

    // { ahora, antes }
    private static void follow(float[] value, float target, float ticks) {
        value[1] = value[0];
        value[0] = target > value[0] ? Math.min(target, value[0] + 1.0f / ticks) : Math.max(target, value[0] - 1.0f / ticks);
    }

    private static float smooth(float[] value, float tickDelta) {
        float t = Mth.lerp(tickDelta, value[1], value[0]);
        return t * t * (3.0f - 2.0f * t);
    }

    boolean bothHands() {
        return single[0] < 0.5f;
    }

    // Lo que dan las capas del tridente, una encima de otra (la postura, los golpes y los giros), con sus fundidos
    private Vec3f pose(String part, TransformType type, float tickDelta) {
        Vec3f value = Vec3f.ZERO;
        for (IAnimation layer : new IAnimation[] { SwordStance.stanceLayer(player), FistAnimator.strikeLayer(player), SpinAnimator.spinLayer(player) }) {
            if (layer != null && layer.isActive()) {
                value = layer.get3DTransform(part, type, tickDelta, value);
            }
        }
        return value;
    }

    private static float approach(float value, float target) {
        return target > value ? Math.min(target, value + 1.0f / BLEND_TICKS) : Math.max(target, value - 1.0f / BLEND_TICKS);
    }

    boolean isActive() {
        return weight > 0.0f || weightO > 0.0f;
    }

    Vec3f transform(String part, TransformType type, float tickDelta, Vec3f value) {
        boolean leftHanded = player.getMainArm() == HumanoidArm.LEFT;
        boolean left = part.startsWith("left");
        boolean arm = part.equals("leftArm") || part.equals("rightArm");
        boolean item = part.equals(leftHanded ? "leftItem" : "rightItem");
        if (!arm && !item) {
            return value;
        }
        float w = Mth.lerp(tickDelta, weightO, weight);
        w = w * w * (3.0f - 2.0f * w);
        if (w <= 0.0f) {
            return value;
        }
        if (frameDelta != tickDelta || frameTick != player.tickCount) {
            frameDelta = tickDelta;
            frameTick = player.tickCount;
            solved = solve(leftHanded, tickDelta);
        }
        if (!solved) {
            return value;
        }
        if (item) {
            return switch (type) {
                case ROTATION -> turn(value, itemTurn, w);
                case POSITION -> mix(value, itemShift, w);
                default -> value;
            };
        }
        if (left != leftHanded) {
            w *= 1.0f - smooth(single, tickDelta);
            if (w <= 0.0f) {
                return value;
            }
        }
        ArmIk.Solution solution = arms[left ? 1 : 0];
        Vector3f shoulder = shoulders[left ? 1 : 0];
        return switch (type) {
            case POSITION -> mix(value, new Vec3f(shoulder.x, shoulder.y, shoulder.z), w);
            case ROTATION -> turn(value, new Vec3f(solution.rotation().x, solution.rotation().y, solution.rotation().z), w);
            case BEND -> mix(value, new Vec3f(0.0f, solution.bend(), 0.0f), w);
            case SCALE -> mix(value, new Vec3f(1.0f, 1.0f, 1.0f), w);
            default -> value;
        };
    }

    private boolean solve(boolean leftHanded, float tickDelta) {
        float side = leftHanded ? 1.0f : -1.0f;
        String armName = leftHanded ? "leftArm" : "rightArm";
        String itemName = leftHanded ? "leftItem" : "rightItem";
        // ---- Dónde está el asta en la animación, respecto al cuerpo
        Vec3f armTurn = pose(armName, TransformType.ROTATION, tickDelta);
        Vec3f elbow = pose(armName, TransformType.BEND, tickDelta);
        Vec3f held = pose(itemName, TransformType.ROTATION, tickDelta);
        Vec3f shift = pose(itemName, TransformType.POSITION, tickDelta);
        Quaternionf turned = new Quaternionf().rotationZYX(armTurn.getZ(), armTurn.getY(), armTurn.getX());
        Quaternionf bend = new Quaternionf().rotationX(elbow.getY());
        Vector3f grip = bend.transform(new Vector3f(side * ArmIk.HAND_X, ArmIk.HAND_Y - ArmIk.ELBOW, ArmIk.HAND_Z)).add(0.0f, ArmIk.ELBOW, 0.0f);
        turned.transform(grip).add(side * 5.0f, 2.0f, 0.0f);
        Vector3f tips = hand(turned, elbow.getY()).mul(new Quaternionf().rotationZYX(held.getZ(), held.getY(), held.getX())).transform(new Vector3f(0.0f, 1.0f, 0.0f));
        float slide = (float) Math.sqrt(shift.getX() * shift.getX() + shift.getY() * shift.getY() + shift.getZ() * shift.getZ());
        // ---- Con el giro y la inclinación del cuerpo (en los giros cargados la cámara ya gira con él: no se suma)
        float still = 1.0f - smooth(spin, tickDelta);
        if (still > 0.0f) {
            Vec3f body = pose("body", TransformType.ROTATION, tickDelta);
            Quaternionf turn = new Quaternionf().slerp(new Quaternionf().rotationZYX(body.getZ(), -body.getY(), -body.getX()), still);
            turn.transform(grip);
            turn.transform(tips);
        }
        // ---- A un sitio que se vea: más lejos, y la altura aplastada hacia el tercio de abajo de la pantalla (cubriéndose, casi al centro)
        float guard = Mth.lerp(tickDelta, coverO, cover);
        float height = -grip.y;
        Vector3f seen = new Vector3f(Mth.clamp(grip.x * 0.85f, -9.0f, 9.0f), -(-1.9f + 0.5f * (height + 5.0f) + 0.9f * guard), -(10.5f + 0.35f * Math.max(0.0f, -grip.z)));
        // ---- Moviéndose: cruzado en el centro, más tumbado que visto desde fuera, para que se vean las dos manos
        float across0 = smooth(carry, tickDelta);
        if (across0 > 0.0f) {
            tips = new Quaternionf().slerp(new Quaternionf().rotationTo(tips, new Vector3f(side * 0.9f, -0.3f, -0.32f).normalize()), across0).transform(tips);
            seen.lerp(new Vector3f(side * 2.4f, -0.1f, -12.5f), across0);
        }
        // ---- Saltando con él: clavado delante, las dos manos una encima de otra; en el doble salto barre de un lado al otro
        float[] now = MovementsCompat.tridentJump(player, true);
        if (now != null) {
            lastJump = now;
        }
        float leap = lastJump == null ? 0.0f : smooth(jump, tickDelta);
        float drop = now == null ? 0.0f : now[7];
        if (leap > 0.0f) {
            boolean sweep = lastJump[5] > 0.5f;
            float t = Mth.clamp((lastJump[6] - 1.5f) / 5.0f, 0.0f, 1.0f);
            float across = 1.0f - 2.0f * t * t * (3.0f - 2.0f * t);
            Vector3f leapTips = (sweep ? new Vector3f(side * 0.92f * across, 0.12f, -0.5f) : new Vector3f(0.0f, 0.95f, -0.3f)).normalize();
            Vector3f leapSeen = sweep ? new Vector3f(side * (1.0f + 2.5f * across), 2.0f, -11.5f) : new Vector3f(side * 0.3f, 2.8f, -11.0f);
            tips = new Quaternionf().slerp(new Quaternionf().rotationTo(tips, leapTips), leap).transform(tips);
            seen.lerp(leapSeen, leap);
            slide *= 1.0f - leap;
        }
        // ---- El vaivén de los pasos, poquito, y la subida al cogerlo
        float steps = Mth.lerp(tickDelta, player.oBob, player.bob);
        float walk = -(player.walkDist + (player.walkDist - player.walkDistO) * tickDelta) * Mth.PI;
        seen.add(Mth.sin(walk) * steps * 4.0f, Math.abs(Mth.cos(walk)) * steps * 5.0f, 0.0f);
        float below = 1.0f - smooth(drawn, tickDelta);
        seen.add(side * 2.0f * below, 24.0f * below, 3.0f * below);
        // (todo gira con la mirada, alrededor de los ojos)
        Quaternionf look = new Quaternionf().rotationX((player.getViewXRot(tickDelta) + drop) * Mth.DEG_TO_RAD);
        look.transform(tips);
        Vector3f main = around(look, seen);
        // ---- Las dos manos en el asta y los brazos hacia las esquinas de abajo
        // (clavado en el suelo, el asta va hacia donde la orienta Comfy's Movements al dibujarla)
        Vector3f shaft = new Vector3f(tips);
        float slid = slide;
        if (now != null) {
            TideRig.canonical(tips).mul(new Quaternionf(now[0], now[1], now[2], now[3])).transform(shaft.set(0.0f, 1.0f, 0.0f));
            slid += now[4];
        }
        double gap = Math.max(3.0, Math.min(Mth.lerp(leap, (float) TideRig.GAP + 1.5f * guard, lastJump != null && lastJump[5] > 0.5f ? 5.5f : 3.0f), TideRig.BUTT - slid - 1.0));
        Vector3f other = new Vector3f(shaft).mul((float) -gap).add(main);
        int mainIndex = leftHanded ? 1 : 0;
        arms[mainIndex] = arm(mainIndex, main, side, look);
        arms[1 - mainIndex] = arm(1 - mainIndex, other, -side, look);
        if (arms[0] == null || arms[1] == null) {
            return false;
        }
        // ---- El tridente en la mano
        Vector3f r = arms[mainIndex].rotation();
        Quaternionf back = hand(new Quaternionf().rotationZYX(r.z, r.y, r.x), arms[mainIndex].bend()).conjugate();
        Vector3f angles = ArmIk.euler(new Quaternionf(back).mul(TideRig.canonical(tips)).get(new Matrix3f()));
        itemTurn = new Vec3f(angles.x, angles.y, angles.z);
        Vector3f along = back.transform(new Vector3f(tips)).mul(slide);
        itemShift = new Vec3f(along.x, along.y, along.z);
        return true;
    }

    private ArmIk.Solution arm(int index, Vector3f hand, float side, Quaternionf look) {
        Vector3f away = look.transform(new Vector3f(TO_SHOULDER.x * side, TO_SHOULDER.y, TO_SHOULDER.z));
        shoulders[index].set(hand).add(away);
        return ArmIk.solve(shoulders[index], hand, side, 0.0f);
    }

    private static Vector3f around(Quaternionf look, Vector3f point) {
        return look.transform(new Vector3f(point).sub(0.0f, EYE, 0.0f)).add(0.0f, EYE, 0.0f);
    }

    // El sistema del objeto en la mano: brazo, codo y los giros fijos de Minecraft
    private static Quaternionf hand(Quaternionf arm, float bend) {
        return new Quaternionf(arm).rotateX(bend).rotateX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI);
    }

    private static Vec3f mix(Vec3f a, Vec3f b, float w) {
        return new Vec3f(Mth.lerp(w, a.getX(), b.getX()), Mth.lerp(w, a.getY(), b.getY()), Mth.lerp(w, a.getZ(), b.getZ()));
    }

    // Mezcla dos giros por el camino corto (en 3D: los ángulos sueltos darían rodeos)
    private static Vec3f turn(Vec3f a, Vec3f b, float w) {
        if (w >= 1.0f) {
            return b;
        }
        Quaternionf from = new Quaternionf().rotationZYX(a.getZ(), a.getY(), a.getX());
        from.slerp(new Quaternionf().rotationZYX(b.getZ(), b.getY(), b.getX()), w);
        Vector3f angles = ArmIk.euler(from.get(new Matrix3f()));
        return new Vec3f(angles.x, angles.y, angles.z);
    }
}
