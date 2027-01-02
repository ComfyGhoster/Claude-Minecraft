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
    // Los ojos, en el modelo (píxeles desde el cuello: y+ = abajo)
    private static final float EYE = -4.0f;
    // De la mano al hombro: hacia fuera, abajo y atrás (de ahí entran los brazos en la pantalla)
    private static final Vector3f TO_SHOULDER = new Vector3f(0.34f, 0.66f, 0.67f).normalize(ArmIk.REACH * 0.97f);

    private final AbstractClientPlayer player;
    private float weight;
    private float weightO;
    private float cover;
    private float coverO;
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
        boolean wanted = trident && (strike != null && strike.isTide() || guarding || SpinAnimator.isAnimating(player));
        weight = approach(weight, wanted ? 1.0f : 0.0f);
        cover = approach(cover, guarding ? 1.0f : 0.0f);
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
        boolean spinning = FistAnimator.strikeOf(player) == null && !FistAnimator.isGuarding(player) && SpinAnimator.isAnimating(player);
        IAnimation layer = spinning ? SpinAnimator.spinLayer(player) : FistAnimator.strikeLayer(player);
        if (layer == null) {
            return false;
        }
        float side = leftHanded ? 1.0f : -1.0f;
        String armName = leftHanded ? "leftArm" : "rightArm";
        String itemName = leftHanded ? "leftItem" : "rightItem";
        // ---- Dónde está el asta en la animación, respecto al cuerpo
        Vec3f armTurn = layer.get3DTransform(armName, TransformType.ROTATION, tickDelta, Vec3f.ZERO);
        Vec3f elbow = layer.get3DTransform(armName, TransformType.BEND, tickDelta, Vec3f.ZERO);
        Vec3f held = layer.get3DTransform(itemName, TransformType.ROTATION, tickDelta, Vec3f.ZERO);
        Vec3f shift = layer.get3DTransform(itemName, TransformType.POSITION, tickDelta, Vec3f.ZERO);
        Quaternionf turned = new Quaternionf().rotationZYX(armTurn.getZ(), armTurn.getY(), armTurn.getX());
        Quaternionf bend = new Quaternionf().rotationX(elbow.getY());
        Vector3f grip = bend.transform(new Vector3f(side * ArmIk.HAND_X, ArmIk.HAND_Y - ArmIk.ELBOW, ArmIk.HAND_Z)).add(0.0f, ArmIk.ELBOW, 0.0f);
        turned.transform(grip).add(side * 5.0f, 2.0f, 0.0f);
        Vector3f tips = hand(turned, elbow.getY()).mul(new Quaternionf().rotationZYX(held.getZ(), held.getY(), held.getX())).transform(new Vector3f(0.0f, 1.0f, 0.0f));
        float slide = (float) Math.sqrt(shift.getX() * shift.getX() + shift.getY() * shift.getY() + shift.getZ() * shift.getZ());
        // ---- Con el giro y la inclinación del cuerpo (en los giros cargados la cámara ya gira con él: no se suma)
        if (!spinning || SpinAnimator.isTideRiding(player)) {
            Vec3f body = layer.get3DTransform("body", TransformType.ROTATION, tickDelta, Vec3f.ZERO);
            Quaternionf turn = new Quaternionf().rotationZYX(body.getZ(), -body.getY(), -body.getX());
            turn.transform(grip);
            turn.transform(tips);
        }
        // ---- A un sitio que se vea: más lejos, y la altura aplastada hacia el tercio de abajo de la pantalla (cubriéndose, casi al centro)
        float guard = Mth.lerp(tickDelta, coverO, cover);
        float height = -grip.y;
        Vector3f seen = new Vector3f(Mth.clamp(grip.x * 0.85f, -9.0f, 9.0f), -(-1.9f + 0.5f * (height + 5.0f) + 0.9f * guard), -(10.5f + 0.35f * Math.max(0.0f, -grip.z)));
        // (todo gira con la mirada, alrededor de los ojos)
        Quaternionf look = new Quaternionf().rotationX(player.getViewXRot(tickDelta) * Mth.DEG_TO_RAD);
        look.transform(tips);
        Vector3f main = around(look, seen);
        // ---- Las dos manos en el asta y los brazos hacia las esquinas de abajo
        double gap = Math.min(TideRig.GAP + 1.5 * guard, TideRig.BUTT - slide - 1.0);
        Vector3f other = new Vector3f(tips).mul((float) -gap).add(main);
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
