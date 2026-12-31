package com.comfyghoster.comfysanimations.client;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.Mth;

// LAS CUENTAS DE TENSAR UN ARCO CON LAS DOS MANOS (solo matemáticas: no sabe de jugadores ni de capas; ver BowDraw). Sirve para cualquier
// cuerpo con la forma del jugador (también zombis y esqueletos).
//  - Espacio del modelo, en píxeles: x+ = izquierda del personaje, y+ = abajo, z- = delante. El cuello está en (0, 0, 0)
//  - Se elige DÓNDE va cada puño (el del arco, en la línea de la mirada; el de la cuerda, a la distancia a la que el dibujo del arco tiene la
//    cuerda) y cada brazo dobla el codo lo justo para llegar. Luego el arco se gira y se coloca DENTRO del puño: así la mano coge de verdad
//    la empuñadura y la otra la cuerda, mire a donde mire
public final class BowAim {
    // El brazo de Minecraft: el hombro, el codo a 4 píxeles y el centro del puño a 5,5 del codo, 1 píxel hacia fuera
    private static final float ELBOW = 4.0f;
    private static final float FOREARM = 5.5f;
    private static final float ARM_SIDE = 1.0f;
    private static final float MAX_FOLD = 2.5f;
    // El dibujo del arco (16x16): la empuñadura está a 3,5 píxeles del centro, en la diagonal; la cuerda, al otro lado
    private static final float GRIP = 3.54f;
    // Cuánto se inclina el arco hacia el lado de la cuerda (radianes): nadie lo coge a plomo
    private static final float CANT = 0.16f;

    private BowAim() {
    }

    // Un brazo resuelto: cuánto se mueve el hombro (píxeles), cómo gira y cuánto dobla el codo (negativo = hacia delante)
    public static final class Arm {
        public final Vector3f shift = new Vector3f();
        public final Quaternionf turn = new Quaternionf();
        public float bend;
    }

    // El objeto en la mano: lo que pide Player Animator para "rightItem" y "leftItem" (desplazamiento en píxeles y giro)
    public static final class Item {
        public final Vector3f offset = new Vector3f();
        public final Quaternionf turn = new Quaternionf();
    }

    // De la empuñadura a la cuerda (píxeles, en el tamaño del objeto en la mano), según lo tensado que está (0 a 1). El dibujo del arco cambia a
    // saltos (a 0,65 y a 0,9): la mano va seguida, pasando por la cuerda de cada dibujo
    public static float stringGap(float pull, float itemScale) {
        float gap;
        if (pull < 0.5f) {
            gap = Mth.lerp(pull / 0.5f, 5.3f, 6.2f);
        } else if (pull < 0.78f) {
            gap = Mth.lerp((pull - 0.5f) / 0.28f, 6.2f, 7.4f);
        } else {
            gap = Mth.lerp(Mth.clamp((pull - 0.78f) / 0.17f, 0.0f, 1.0f), 7.4f, 9.2f);
        }
        return gap * itemScale;
    }

    // La cuerda sin tensar
    public static float restGap(float itemScale) {
        return (GRIP + 0.7f) * itemScale;
    }

    // Hacia dónde mira (giro y cabeceo de la cabeza respecto al cuerpo, radianes, como en ModelPart)
    public static Quaternionf look(float yaw, float pitch) {
        return new Quaternionf().rotationZYX(0.0f, yaw, pitch);
    }

    // El brazo que lleva el puño a "target". side: +1 el izquierdo, -1 el derecho. pole: hacia dónde va el codo. maxShift: cuánto puede
    // adelantarse el hombro si no llega
    public static Arm reach(float side, Vector3f shoulder, Vector3f target, Vector3f pole, float maxShift) {
        Arm arm = new Arm();
        Vector3f to = new Vector3f(target).sub(shoulder);
        float reach = Mth.sqrt(ARM_SIDE * ARM_SIDE + (ELBOW + FOREARM) * (ELBOW + FOREARM)) - 0.02f;
        float distance = Math.max(0.01f, to.length());
        if (distance > reach) {
            float push = Math.min(distance - reach, maxShift);
            arm.shift.set(to).mul(push / distance);
            to.sub(arm.shift);
            distance = Math.max(0.01f, to.length());
        }
        float cos = (distance * distance - ARM_SIDE * ARM_SIDE - ELBOW * ELBOW - FOREARM * FOREARM) / (2.0f * ELBOW * FOREARM);
        arm.bend = Math.max(-MAX_FOLD, -(float) Math.acos(Mth.clamp(cos, -1.0f, 1.0f)));
        Vector3f fist = new Vector3f(side * ARM_SIDE, ELBOW + FOREARM * Mth.cos(arm.bend), FOREARM * Mth.sin(arm.bend)).normalize();
        // (el codo se dobla hacia delante: su punta queda hacia atrás, en z+)
        arm.turn.set(frame(to.normalize(), pole).mul(frame(fist, new Vector3f(0.0f, 0.0f, 1.0f)).transpose()).getNormalizedRotation(new Quaternionf()));
        return arm;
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

    // Cómo tiene que ir el arco EN LA MANO de un brazo (con su hombro, su giro y su codo de este fotograma) para que la empuñadura quede en
    // "grip" y la flecha apunte a donde mira. bowSide: el lado de la mano que lo sujeta (para inclinarlo). leftHand: en qué mano se dibuja
    public static Item hold(boolean leftHand, Vector3f shoulder, Quaternionf turn, float bend, Vector3f grip, Quaternionf look, float bowSide,
            ItemTransform display) {
        float side = leftHand ? 1.0f : -1.0f;
        // Del dibujo al mundo: la flecha va en la diagonal (-1, 1) y los brazos del arco en la (1, 1)
        Quaternionf canted = new Quaternionf(look).rotateZ(-bowSide * CANT);
        Vector3f arrow = canted.transform(new Vector3f(0.0f, 0.0f, -1.0f));
        Vector3f limbs = canted.transform(new Vector3f(0.0f, -1.0f, 0.0f));
        Quaternionf world = frame(arrow, limbs).mul(frame(new Vector3f(-1.0f, 1.0f, 0.0f).normalize(), new Vector3f(1.0f, 1.0f, 0.0f)).transpose())
                .getNormalizedRotation(new Quaternionf());
        Item item = new Item();
        item.turn.set(inHand(leftHand, turn, bend, world, display));
        // Dónde cae la empuñadura con ese giro, y lo que hay que mover el objeto para que caiga en su sitio
        Vector3f gripPoint = gripPoint(leftHand, display);
        item.turn.transform(gripPoint);
        Vector3f elbow = turn.transform(new Vector3f(0.0f, ELBOW, 0.0f)).add(shoulder);
        Vector3f wanted = new Quaternionf(turn).rotateX(bend).conjugate().transform(new Vector3f(grip).sub(elbow)).add(0.0f, ELBOW, 0.0f);
        new Quaternionf().rotationX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI).conjugate().transform(wanted);
        // (el punto de la mano de Minecraft: ItemInHandLayer)
        wanted.sub(-side, 2.0f, -10.0f);
        item.offset.set(wanted.sub(gripPoint));
        return item;
    }

    private static float side(boolean leftHand) {
        return leftHand ? -1.0f : 1.0f;
    }

    // ---- Para ENTRAR y SALIR de la postura: el puño y el arco van por el sitio más corto por delante del cuerpo, vengan de donde vengan los brazos
    // Dónde está el puño de un brazo
    public static Vector3f fist(float side, Vector3f shoulder, Quaternionf turn, float bend) {
        return turn.transform(new Vector3f(side * ARM_SIDE, ELBOW + FOREARM * Mth.cos(bend), FOREARM * Mth.sin(bend))).add(shoulder);
    }

    // Cómo está girado en el mundo un objeto que lleva esa mano ("item" = el giro que ya le daba Player Animator)
    public static Quaternionf carried(boolean leftHand, Quaternionf turn, float bend, Quaternionf item, ItemTransform display) {
        return hand(turn, bend).mul(item).mul(shown(leftHand, display));
    }

    // Lo contrario: el giro que hay que darle en la mano para que quede así en el mundo
    public static Quaternionf inHand(boolean leftHand, Quaternionf turn, float bend, Quaternionf world, ItemTransform display) {
        return hand(turn, bend).conjugate().mul(world).mul(shown(leftHand, display).conjugate()).normalize();
    }

    // La empuñadura del arco, desde el punto de la mano (píxeles, antes del giro que se le da en la mano)
    public static Vector3f gripPoint(boolean leftHand, ItemTransform display) {
        float d = Mth.DEG_TO_RAD;
        float s = side(leftHand);
        Vector3f grip = new Vector3f(-GRIP * Mth.sqrt(0.5f), GRIP * Mth.sqrt(0.5f), 0.0f);
        new Quaternionf().rotationXYZ(display.rightRotation.x() * d, s * display.rightRotation.y() * d, s * display.rightRotation.z() * d).transform(grip);
        grip.mul(display.scale.x(), display.scale.y(), display.scale.z());
        new Quaternionf().rotationXYZ(display.rotation.x() * d, s * display.rotation.y() * d, s * display.rotation.z() * d).transform(grip);
        return grip.add(s * display.translation.x() * 16.0f, display.translation.y() * 16.0f, display.translation.z() * 16.0f);
    }

    // (hasta la mano: el hombro, el codo y el giro fijo de Minecraft)
    private static Quaternionf hand(Quaternionf turn, float bend) {
        return new Quaternionf(turn).rotateX(bend).rotateX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI);
    }

    // (el giro con el que Minecraft pone el objeto en esa mano: ItemTransform.apply)
    private static Quaternionf shown(boolean leftHand, ItemTransform display) {
        float d = Mth.DEG_TO_RAD;
        float s = side(leftHand);
        return new Quaternionf().rotationXYZ(display.rotation.x() * d, s * display.rotation.y() * d, s * display.rotation.z() * d)
                .mul(new Quaternionf().rotationXYZ(display.rightRotation.x() * d, s * display.rightRotation.y() * d, s * display.rightRotation.z() * d));
    }

    // De "from" a "to" pasando cerca de "by" (0 a 1)
    public static Quaternionf through(Quaternionf from, Quaternionf by, Quaternionf to, float k) {
        return new Quaternionf(from).slerp(by, k).slerp(new Quaternionf(by).slerp(to, k), k);
    }

    // Un arco que quedaría apuntando por encima de la línea de mira ("aimed" = cómo queda al apuntar hacia "line") baja hasta ella; "k", cuánto (0 a 1)
    public static Quaternionf notAbove(Quaternionf bow, Quaternionf aimed, Vector3f line, float k) {
        Vector3f points = bow.transform(new Quaternionf(aimed).conjugate().transform(new Vector3f(line)));
        // (y+ es abajo)
        if (points.y >= line.y) {
            return bow;
        }
        float flat = Mth.sqrt(points.x * points.x + points.z * points.z);
        float across = Mth.sqrt(Math.max(0.0f, 1.0f - line.y * line.y));
        Vector3f lowered = flat < 0.05f ? new Vector3f(line) : new Vector3f(points.x / flat * across, line.y, points.z / flat * across);
        return new Quaternionf().slerp(new Quaternionf().rotationTo(points, lowered), k).mul(bow);
    }

    // Un giro en los ángulos de ModelPart (x, y, z de rotationZYX), sacados de la matriz (getEulerAnglesZYX de JOML 1.10.5 falla con giros grandes)
    public static Vector3f angles(Quaternionf turn) {
        Matrix3f r = turn.get(new Matrix3f());
        return new Vector3f((float) Math.atan2(r.m12, r.m22), (float) Math.asin(Mth.clamp(-r.m02, -1.0f, 1.0f)), (float) Math.atan2(r.m01, r.m00));
    }

    // Lo mismo, pero de las dos formas de escribir ese giro (y sus vueltas enteras), la más parecida a "near": así los ángulos no saltan de un
    // fotograma a otro aunque el brazo pase por la vertical o la horizontal (los muelles de SpringLayer siguen cada ángulo por separado)
    public static Vector3f anglesNear(Quaternionf turn, Vector3f near) {
        Vector3f a = angles(turn);
        float pi = (float) Math.PI;
        Vector3f b = new Vector3f(a.x + pi, pi - a.y, a.z + pi);
        for (Vector3f v : new Vector3f[] { a, b }) {
            v.set(around(v.x, near.x), around(v.y, near.y), around(v.z, near.z));
        }
        return a.distanceSquared(near) <= b.distanceSquared(near) ? a : b;
    }

    private static float around(float angle, float near) {
        return near + Mth.wrapDegrees((angle - near) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
    }

    public static Quaternionf fromAngles(float x, float y, float z) {
        return new Quaternionf().rotationZYX(z, y, x);
    }
}
