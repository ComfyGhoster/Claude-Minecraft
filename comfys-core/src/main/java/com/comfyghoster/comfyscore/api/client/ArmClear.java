package com.comfyghoster.comfyscore.api.client;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// QUE EL ANTEBRAZO NO ATRAVIESE LA CABEZA NI EL PECHO: la cuenta (sin nada del juego: también la usa herramientas/RevisarAnimaciones). Mira por dónde
// pasa el antebrazo y, si entra en la cabeza o el pecho, gira el brazo desde el hombro lo justo para sacarlo, hacia delante y hacia su lado.
// Va entrando poco a poco, así no da tirones. Espacio del modelo, en píxeles: x+ = su izquierda, y+ = abajo, z+ = atrás
public final class ArmClear {
    private static final float ELBOW = 4.0f;
    private static final float WRIST = 6.0f;
    // A cuánto de la superficie se queda el centro del antebrazo (mide 4 de ancho: a 2 la rozaría)
    private static final float HEAD_GAP = 1.2f;
    private static final float CHEST_GAP = 0.6f;
    // Lo que tarda en entrar del todo al meterse por arriba o por abajo (píxeles), y lo más que gira el brazo (radianes)
    private static final float EDGE = 2.5f;
    private static final float MAX_TURN = 1.1f;

    private ArmClear() {
    }

    // arm = los giros del brazo (x, y, z en radianes); bendAxis y bend = el doblez del codo; side = 1 el izquierdo, -1 el derecho.
    // Devuelve los giros nuevos, o null si no hace falta tocar nada
    public static Vector3f clear(Vector3f shoulder, Vector3f arm, float bendAxis, float bend, float side, Vector3f headAt, Vector3f head, Vector3f torso) {
        Quaternionf start = new Quaternionf().rotationZYX(arm.z, arm.y, arm.x);
        Quaternionf q = new Quaternionf(start);
        Quaternionf elbow = new Quaternionf().rotateAxis(bend, (float) Math.cos(bendAxis), 0.0f, (float) Math.sin(bendAxis));
        Quaternionf headTurn = new Quaternionf().rotationZYX(head.z, head.y, head.x);
        Quaternionf torsoTurn = new Quaternionf().rotationZYX(torso.z, torso.y, torso.x);
        boolean moved = false;
        for (int i = 0; i < 4; i++) {
            Vector3f worst = null;
            Vector3f from = null;
            float most = 0.04f;
            for (float s = 2.0f; s <= WRIST; s += 1.0f) {
                Vector3f p = q.transform(elbow.transform(new Vector3f(side, s, 0.0f)).add(0.0f, ELBOW, 0.0f)).add(shoulder);
                Vector3f a = push(new Vector3f(p).sub(headAt), headTurn, side, 4.0f + HEAD_GAP, -8.0f, 0.0f, 4.0f + HEAD_GAP);
                Vector3f b = push(new Vector3f(p), torsoTurn, side, 4.0f + CHEST_GAP, 0.0f, 12.0f, 2.0f + CHEST_GAP);
                for (Vector3f v : new Vector3f[] { a, b }) {
                    if (v != null && v.length() > most) {
                        most = v.length();
                        worst = v;
                        from = p;
                    }
                }
            }
            if (worst == null) {
                break;
            }
            Vector3f before = new Vector3f(from).sub(shoulder);
            Vector3f after = new Vector3f(before).add(worst);
            q = new Quaternionf().rotationTo(before, after).mul(q);
            moved = true;
        }
        if (!moved) {
            return null;
        }
        float angle = new Quaternionf(start).conjugate().premul(q).angle();
        angle = angle > (float) Math.PI ? 2.0f * (float) Math.PI - angle : angle;
        if (angle > MAX_TURN) {
            q = start.slerp(q, MAX_TURN / angle);
        }
        return near(q.get(new Matrix3f()), arm);
    }

    // Lo que hay que mover un punto para sacarlo de una caja (en el espacio del cuerpo); null = está fuera
    private static Vector3f push(Vector3f p, Quaternionf turn, float side, float hx, float top, float bottom, float hz) {
        Vector3f v = new Quaternionf(turn).conjugate().transform(p);
        float in = Math.min(v.y - top, bottom - v.y);
        if (in <= 0.0f || Math.abs(v.x) >= hx || Math.abs(v.z) >= hz) {
            return null;
        }
        // (sale en la dirección en la que ya está, contando desde un punto algo atrás y hacia el otro lado: así nunca cruza por dentro)
        float dx = v.x + side * 2.0f;
        float dz = v.z - 2.0f;
        float length = (float) Math.sqrt(dx * dx + dz * dz);
        if (length < 0.01f) {
            dx = side;
            length = 1.0f;
        }
        dx /= length;
        dz /= length;
        float tx = Math.abs(dx) < 1.0e-4f ? 99.0f : (Math.copySign(hx, dx) - v.x) / dx;
        float tz = Math.abs(dz) < 1.0e-4f ? 99.0f : (Math.copySign(hz, dz) - v.z) / dz;
        float k = Math.min(1.0f, in / EDGE);
        float t = Math.min(tx, tz) * k * k * (3.0f - 2.0f * k);
        return turn.transform(new Vector3f(dx * t, 0.0f, dz * t));
    }

    // Los ángulos (x, y, z) de ese giro más parecidos a los de antes (el mismo giro se puede escribir de dos maneras)
    private static Vector3f near(Matrix3f r, Vector3f arm) {
        Vector3f one = new Vector3f((float) Math.atan2(r.m12, r.m22), (float) Math.asin(Math.max(-1.0f, Math.min(1.0f, -r.m02))), (float) Math.atan2(r.m01, r.m00));
        float pi = (float) Math.PI;
        Vector3f two = new Vector3f(one.x + pi, pi - one.y, one.z + pi);
        unwind(one, arm);
        unwind(two, arm);
        return one.distanceSquared(arm) <= two.distanceSquared(arm) ? one : two;
    }

    private static void unwind(Vector3f v, Vector3f to) {
        v.set(unwind(v.x, to.x), unwind(v.y, to.y), unwind(v.z, to.z));
    }

    private static float unwind(float v, float to) {
        float turn = 2.0f * (float) Math.PI;
        return v - turn * Math.round((v - to) / turn);
    }
}
