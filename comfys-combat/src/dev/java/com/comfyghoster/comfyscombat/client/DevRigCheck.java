package com.comfyghoster.comfyscombat.client;

import java.util.LinkedHashMap;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;

// COMPROBACIÓN del tridente sin abrir el juego (java ... DevRigCheck): por cada animación, leyendo los fotogramas ya escritos y también a medio camino
// entre tick y tick (como los mezcla Player Animator): cuánto se mete el asta en el pecho, la cabeza o los muslos, lo que le falta a la otra mano para
// llegar, y el giro más brusco de un tick a otro
public final class DevRigCheck {
    private DevRigCheck() {
    }

    public static void main(String[] args) {
        Map<String, KeyframeAnimation> all = new LinkedHashMap<>();
        for (Strike strike : Strike.values()) {
            if (strike.isTide()) {
                all.put(strike.name(), TideAnimations.strike(strike, false));
            }
        }
        all.put("calm", TideAnimations.calm(false));
        all.put("ready", TideAnimations.ready(false));
        all.put("carry", TideAnimations.carry(false));
        all.put("cover", TideAnimations.cover(false));
        all.put("block", TideAnimations.block(false));
        all.put("parry", TideAnimations.parry(false));
        all.put("ride", TideAnimations.ride(true, false));
        all.put("zurdo TIDE_SWEEP_R", TideAnimations.strike(Strike.TIDE_SWEEP_R, true));
        all.forEach(DevRigCheck::check);
    }

    private static float at(StateCollection.State axis, double t) {
        var frames = axis.getKeyFrames();
        if (frames.isEmpty()) {
            return 0.0f;
        }
        var before = frames.get(0);
        for (var frame : frames) {
            if (frame.tick > t) {
                float k = frame.tick == before.tick ? 1.0f : (float) ((t - before.tick) / (frame.tick - before.tick));
                return before.value + (frame.value - before.value) * Math.max(0.0f, k);
            }
            before = frame;
        }
        return before.value;
    }

    private static void check(String name, KeyframeAnimation animation) {
        boolean left = name.startsWith("zurdo");
        float side = left ? 1.0f : -1.0f;
        StateCollection arm = animation.getBodyParts().get(left ? "leftArm" : "rightArm");
        StateCollection item = animation.getBodyParts().get(left ? "leftItem" : "rightItem");
        double worst = -9.0;
        double worstAt = 0.0;
        double legWorst = -9.0;
        double legAt = 0.0;
        double miss = 0.0;
        double missAt = 0.0;
        double fast = 0.0;
        double fastAt = 0.0;
        Vector3f last = null;
        for (double t = 0.0; t <= animation.endTick; t += 0.5) {
            Quaternionf turn = new Quaternionf().rotationZYX(at(arm.roll, t), at(arm.yaw, t), at(arm.pitch, t));
            Quaternionf elbow = new Quaternionf().rotationX(at(arm.bend, t));
            Vector3f hand = elbow.transform(new Vector3f(side, 6.0f, -2.0f)).add(0.0f, 4.0f, 0.0f);
            turn.transform(hand).add(side * 5.0f, 2.0f, 0.0f);
            Vector3f tips = new Quaternionf(turn).mul(elbow).rotateX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI)
                    .mul(new Quaternionf().rotationZYX(at(item.roll, t), at(item.yaw, t), at(item.pitch, t))).transform(new Vector3f(0.0f, 1.0f, 0.0f));
            double slide = Math.sqrt(Math.pow(at(item.x, t), 2) + Math.pow(at(item.y, t), 2) + Math.pow(at(item.z, t), 2));
            double[] none = { 0, 0, 0, 0 };
            double in = TideRig.overlap(hand, tips, slide, none, 1.0);
            if (in > worst) {
                worst = in;
                worstAt = t;
            }
            for (String leg : new String[] { "rightLeg", "leftLeg" }) {
                StateCollection part = animation.getBodyParts().get(leg);
                Quaternionf back = new Quaternionf().rotationZYX(at(part.roll, t), at(part.yaw, t), at(part.pitch, t)).conjugate();
                for (double s = slide - 18.0; s <= slide + 13.0; s += 0.5) {
                    Vector3f p = new Vector3f(tips).mul((float) s).add(hand).sub(leg.equals("rightLeg") ? -1.9f : 1.9f, 12.0f, 0.0f);
                    back.transform(p);
                    double dx = Math.max(0.0, Math.abs(p.x) - 2.0);
                    double dy = Math.max(0.0, Math.max(-p.y, p.y - 6.0));
                    double dz = Math.max(0.0, Math.abs(p.z) - 2.0);
                    double leak = 0.9 - Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (leak > legWorst) {
                        legWorst = leak;
                        legAt = t;
                    }
                }
            }
            Vector3f shoulder = new Vector3f(-side * 5.0f, 2.0f, 0.0f);
            double far = TideRig.otherGrip(hand, tips, shoulder, slide).distance(shoulder) - ArmIk.REACH;
            if (far > miss) {
                miss = far;
                missAt = t;
            }
            if (last != null) {
                double angle = Math.toDegrees(last.angle(tips)) * 2.0;
                if (angle > fast) {
                    fast = angle;
                    fastAt = t;
                }
            }
            last = tips;
        }
        System.out.printf("%-20s cuerpo %5.2f px (t %4.1f) | muslos %5.2f (t %4.1f) | otra mano %5.2f (t %4.1f) | giro max %4.0f grados/tick (t %4.1f)%n", name, worst, worstAt,
                legWorst, legAt, miss, missAt, fast, fastAt);
    }
}
