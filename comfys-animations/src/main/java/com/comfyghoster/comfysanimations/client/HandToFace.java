package com.comfyghoster.comfysanimations.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.util.Mth;

// LA MANO A LA CARA: el brazo que lleva la comida a la boca o la mano a la frente, esté como esté girada la cabeza (con la cuenta de BowAim: se dice
// dónde va la mano y de ahí salen el hombro y el codo). Los puntos de la cara, en píxeles del modelo desde el cuello: la cara está en z = -4, la
// boca en y = -1,5 y las cejas en y = -5. side: 1 el brazo izquierdo, -1 el derecho
final class HandToFace {
    private static final float ELBOW = 4.0f;
    // Dónde queda el CENTRO de la comida respecto al codo, a lo largo del antebrazo y por delante de la mano
    private static final float FOOD_ALONG = 5.0f;
    private static final float FOOD_FRONT = -5.0f;
    private static final Vector3f MOUTH = new Vector3f(0.0f, -1.3f, -5.0f);
    private static final Vector3f BOTTLE = new Vector3f(0.0f, 0.2f, -6.4f);
    private static final Vector3f BROW = new Vector3f(1.2f, -5.0f, -6.6f);
    // Lo que sube y se adelanta el hombro en la visera: así el antebrazo pasa por delante de la frente y no por dentro de la cabeza
    private static final Vector3f BROW_SHOULDER = new Vector3f(0.0f, -2.5f, -2.0f);
    private static final float SHOULDER_RISE = 2.0f;

    // Lo último visto de la cabeza y del hombro (se pide antes o después que el brazo, según la pieza)
    final Vector3f head = new Vector3f();
    final Vector3f neck = new Vector3f();
    final Vector3f[] shoulder = { new Vector3f(-5.0f, 2.0f, 0.0f), new Vector3f(5.0f, 2.0f, 0.0f) };

    static void set(Vector3f to, Vec3f v) {
        to.set(v.getX(), v.getY(), v.getZ());
    }

    // La comida, en la boca. drink = cuánto es beber (0 a 1), tilt = lo empinada que va la botella, chew = el mordisco (-1 a 1)
    BowAim.Arm eat(boolean right, float drink, float tilt, float chew) {
        float side = right ? -1.0f : 1.0f;
        Vector3f want = onFace(new Vector3f(MOUTH).add(0.0f, 0.35f * chew, -0.5f * Math.max(0.0f, chew)).lerp(new Vector3f(BOTTLE).add(0.0f, -1.2f * tilt, 0.0f), drink));
        Vector3f from = shoulder[right ? 0 : 1];
        // (el codo, hacia abajo y hacia fuera)
        Vector3f pole = new Vector3f(side * 0.7f, 1.0f, 0.1f);
        Vector3f fist = new Vector3f(want).add(side * 2.0f, 3.0f, -2.0f);
        BowAim.Arm arm = null;
        // (la comida va por delante de la mano: se corrige la mano hasta que lo que cae en la boca es la comida)
        for (int i = 0; i < 12; i++) {
            arm = BowAim.reach(side, from, fist, pole, SHOULDER_RISE);
            Vector3f food = new Quaternionf().rotationX(arm.bend).transform(new Vector3f(side, FOOD_ALONG, FOOD_FRONT)).add(0.0f, ELBOW, 0.0f);
            arm.turn.transform(food).add(from).add(arm.shift);
            fist.add(food.sub(want).mul(-0.7f));
        }
        return arm;
    }

    // La visera: la mano de canto sobre la ceja de su lado y el codo hacia fuera
    BowAim.Arm visor(boolean right) {
        float side = right ? -1.0f : 1.0f;
        Vector3f from = new Vector3f(shoulder[right ? 0 : 1]).add(BROW_SHOULDER);
        BowAim.Arm arm = BowAim.reach(side, from, onFace(new Vector3f(BROW).mul(side, 1.0f, 1.0f)), new Vector3f(side, 0.15f, -0.9f), SHOULDER_RISE);
        arm.shift.add(BROW_SHOULDER);
        return arm;
    }

    private Vector3f onFace(Vector3f point) {
        return new Quaternionf().rotationZYX(head.z, head.y, Mth.clamp(head.x, -1.4f, 1.2f)).transform(point).add(neck);
    }
}
