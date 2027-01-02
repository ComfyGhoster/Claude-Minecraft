package com.comfyghoster.comfyscombat.client;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.util.Mth;

// EL BRAZO QUE LLEGA A UN PUNTO (IK de dos huesos: hombro y codo, con el doblez de bendy-lib). Dado dónde tiene que ir la mano, calcula el giro del
// brazo y el doblez del codo. Lo usan TwoHandGrip (la otra mano, al mango) y TideRig (las dos manos, al asta del tridente).
// Todo en el espacio del cuerpo del modelo, en píxeles: x+ = su izquierda, y+ = abajo, z+ = atrás. side = 1 el brazo izquierdo, -1 el derecho
final class ArmIk {
    // Geometría del brazo (en el sistema del brazo): el codo y el punto donde Minecraft pone el objeto en la mano
    static final float ELBOW = 4.0f;
    static final float HAND_X = 1.0f;
    static final float HAND_Y = 10.0f;
    static final float HAND_Z = -2.0f;
    // Hacia dónde apunta el codo: hacia abajo, algo hacia fuera y un poco atrás
    private static final float POLE_OUT = 0.5f;
    private static final float POLE_DOWN = 1.0f;
    private static final float POLE_BACK = 0.3f;
    // Cuánto puede doblarse el codo (radianes; negativo = hacia delante)
    private static final float MAX_FOLD = (float) Math.toRadians(-150.0);

    private static final float FOREARM_Y = HAND_Y - ELBOW;
    private static final float AMP = (float) Math.sqrt(FOREARM_Y * FOREARM_Y + HAND_Z * HAND_Z);
    private static final float PHASE = (float) Math.atan2(-HAND_Z, FOREARM_Y);
    // El brazo estirado del todo: lo más lejos que llega la mano
    static final float REACH = hand(1.0f, PHASE).length() - 0.05f;

    // rotation = giros x, y, z del brazo (radianes); bend = doblez del codo; push = lo que tiene que adelantarse el hombro para llegar
    record Solution(Vector3f rotation, float bend, Vector3f push, float error) {
    }

    private ArmIk() {
    }

    // Dónde queda la mano con el codo doblado "bend" (en el sistema del brazo, sin girar)
    private static Vector3f hand(float side, float bend) {
        return new Quaternionf().rotationX(bend).transform(new Vector3f(side * HAND_X, FOREARM_Y, HAND_Z)).add(0.0f, ELBOW, 0.0f);
    }

    // null si el punto cae en el propio hombro. maxPush = cuántos píxeles puede adelantarse el hombro
    static Solution solve(Vector3f shoulder, Vector3f target, float side, float maxPush) {
        Vector3f toTarget = new Vector3f(target).sub(shoulder);
        float distance = toTarget.length();
        if (distance < 1.0E-3f) {
            return null;
        }
        float push = Mth.clamp(distance - REACH, 0.0f, maxPush);
        Vector3f shift = new Vector3f(toTarget).mul(push / distance);
        toTarget.sub(shift);
        distance -= push;
        float k = (distance * distance - ELBOW * ELBOW - (HAND_X * HAND_X + FOREARM_Y * FOREARM_Y + HAND_Z * HAND_Z)) / (2.0f * ELBOW);
        float c = Mth.clamp(k / AMP, -1.0f, 1.0f);
        float bend = Mth.clamp(PHASE - (float) Math.acos(c), MAX_FOLD, PHASE);
        Vector3f reached = hand(side, bend);
        Vector3f h = new Vector3f(reached).normalize();
        Vector3f elbowArm = new Vector3f(0.0f, ELBOW, 0.0f);
        Vector3f e = new Vector3f(elbowArm).sub(new Vector3f(h).mul(elbowArm.dot(h)));
        if (e.lengthSquared() < 1.0E-6f) {
            e.set(0.0f, 0.0f, 1.0f);
        }
        e.normalize();
        Vector3f d = new Vector3f(toTarget).normalize();
        Vector3f pole = new Vector3f(side * POLE_OUT, POLE_DOWN, POLE_BACK);
        Vector3f p = new Vector3f(pole).sub(new Vector3f(d).mul(pole.dot(d)));
        if (p.lengthSquared() < 1.0E-6f) {
            p.set(pole.x, 0.0f, 0.0f);
        }
        p.normalize();
        Matrix3f want = new Matrix3f(d, p, new Vector3f(d).cross(p));
        Matrix3f model = new Matrix3f(h, e, new Vector3f(h).cross(e));
        return new Solution(euler(want.mul(model.transpose())), bend, shift, Math.max(0.0f, distance - reached.length()));
    }

    // Los ángulos (x, y, z) que, puestos con rotationZYX(z, y, x), dan ese giro (getEulerAnglesZYX de JOML 1.10.5 falla en giros grandes)
    static Vector3f euler(Matrix3f r) {
        return new Vector3f((float) Math.atan2(r.m12, r.m22), (float) Math.asin(Mth.clamp(-r.m02, -1.0f, 1.0f)), (float) Math.atan2(r.m01, r.m00));
    }
}
