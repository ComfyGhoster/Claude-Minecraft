package com.comfyghoster.comfysfirstperson.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

// QUE UN BRAZO NO SE META EN LOS BLOQUES (solo cuentas; no sabe de jugadores ni de capas: ver WallHands; el mismo de Comfy's Animations, para que cada mod funcione solo). Mira el GROSOR del puño y del antebrazo
// (45 puntos de la caja que se dibuja, no solo la punta) contra las formas de choque reales y, mientras algún punto quede dentro, coge el que
// más se mete y lo saca por el camino más corto hacia donde está el cuerpo: dobla el codo lo justo y gira el brazo desde el hombro. Así la mano
// queda apoyada en la superficie, venga de la animación que venga. Se resuelve en cada fotograma con la pose de ese fotograma, así que no llega
// tarde; y lo corregido se suelta poco a poco, sin tirones.
// El brazo de Minecraft, en píxeles del modelo (x+ = izquierda, y+ = abajo, z- = delante): el codo a 4 del hombro y la mano se acaba a 6 del codo
final class ArmGuard {
    // (con el brazo a su tamaño; ver "length")
    private static final float ELBOW = 4.0f;
    private static final float[] ALONG = { 0.5f, 1.75f, 3.0f, 4.5f, 6.0f };
    private static final int POINTS = 45;
    private static final int STEPS = 14;
    // Lo que se deja entre el brazo y la superficie (bloques): la manga abulta un cuarto de píxel
    static final double SKIN = 0.012;
    private static final float ENOUGH = 0.002f;
    private static final float MAX_FOLD = 2.2f;
    // Una caja más fina que esto se puede atravesar entera de lado a lado (cristales, puertas, vallas...)
    private static final double THIN = 0.4;
    // El hombro: cuánto se puede meter hacia dentro (píxeles)
    private static final float MAX_TUCK = 3.2f;

    // Lo corregido, para soltarlo poco a poco: el giro, el codo y el hombro
    private final Quaternionf turned = new Quaternionf();
    private float folded;
    private float left;
    private boolean stiff;
    // Lo largo que se dibuja el brazo (1 = lo normal; desde los ojos se alarga o se encoge)
    float length = 1.0f;
    private final Vector3f tucked = new Vector3f();
    // La última solución
    final Quaternionf turn = new Quaternionf();
    float bend;
    // Cuánto se ha apartado la mano (píxeles)
    float moved;

    // (de la cuenta en curso)
    private List<Box> boxes = List.of();
    private final List<Box> close = new ArrayList<>();
    private final Matrix4f toWorld = new Matrix4f();
    private final Matrix3f toModel = new Matrix3f();
    private final Vector3f shoulder = new Vector3f();
    private double freeX;
    private double freeY;
    private double freeZ;
    private final Vector3f push = new Vector3f();
    private final Vector3f point = new Vector3f();
    private final Vector3f elbow = new Vector3f();

    // Un trozo macizo, ya con el margen de la manga
    record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        static Box of(AABB b) {
            return new Box(b.minX - SKIN, b.minY - SKIN, b.minZ - SKIN, b.maxX + SKIN, b.maxY + SKIN, b.maxZ + SKIN);
        }

        boolean has(double x, double y, double z) {
            return x > minX && x < maxX && y > minY && y < maxY && z > minZ && z < maxZ;
        }

        double min(int axis) {
            return axis == 0 ? minX : axis == 1 ? minY : minZ;
        }

        double max(int axis) {
            return axis == 0 ? maxX : axis == 1 ? maxY : maxZ;
        }
    }

    void clear() {
        turned.identity();
        folded = 0.0f;
        tucked.zero();
        moved = 0.0f;
    }

    Vector3f tucked() {
        return tucked;
    }

    boolean idle() {
        return Math.abs(turned.w) > 0.99999f && Math.abs(folded) < 0.002f;
    }

    // Lo que hace falta saber del cuerpo en este fotograma: del modelo (píxeles) al mundo, lo macizo de alrededor (en el mismo mundo) y un punto
    // que seguro que está libre (el cuerpo, dentro de su caja de choque): hacia él se sale
    void begin(List<Box> boxes, Matrix4f toWorld, double freeX, double freeY, double freeZ) {
        this.boxes = boxes;
        this.toWorld.set(toWorld);
        toWorld.get3x3(toModel).invert();
        this.freeX = freeX;
        this.freeY = freeY;
        this.freeZ = freeZ;
    }

    // Cuánto queda de lo corregido antes (1 = todo): se suelta poco a poco
    void relax(float keep) {
        left = keep;
        tucked.mul(keep);
    }

    // EL HOMBRO: el brazo es más ancho que la caja de choque y de lado a una pared se mete en ella; va hacia dentro lo que haga falta. Devuelve
    // cuánto se mueve (píxeles)
    Vector3f tuck(float side, float out, float thick, Vector3f at) {
        shoulder.set(at);
        near(6.0f);
        if (close.isEmpty() && tucked.lengthSquared() < 1.0e-4f) {
            tucked.zero();
            return tucked;
        }
        for (int step = 0; step < 3; step++) {
            double worst = ENOUGH;
            Vector3f best = null;
            for (int i = 0; i < 12; i++) {
                point.set((i & 1) == 0 ? side * out : -side, i / 4 * 2.5f - 1.5f, (i & 2) == 0 ? thick : -thick);
                turn.transform(point).add(at).add(tucked);
                double d = depth(point, null, true);
                if (d > worst) {
                    worst = d;
                    best = new Vector3f(push);
                }
            }
            if (best == null) {
                break;
            }
            toModel.transform(best);
            tucked.add(best.x, 0.0f, best.z);
        }
        if (tucked.length() > MAX_TUCK) {
            tucked.normalize(MAX_TUCK);
        }
        return tucked;
    }

    // EL BRAZO: side = +1 el izquierdo, -1 el derecho; out y thick = hasta dónde llega hacia fuera y lo que abulta por delante y por detrás
    // (píxeles); at = el hombro; pull = lo que además se retira la mano (píxeles). Deja el giro en "turn" y el codo en "bend"
    // straight = 0..1, el brazo va recto a propósito: el codo no se dobla y lo único que gira es el hombro
    void solve(float side, float out, float thick, Vector3f at, Quaternionf from, float bendFrom, Vector3f pull, float straight) {
        shoulder.set(at);
        turn.set(from);
        bend = Mth.lerp(straight, bendFrom, 0.0f);
        stiff = straight > 0.5f;
        if (pull.lengthSquared() > 1.0e-4f) {
            move(5.0f * length, 0.0f, 0.0f, pull);
        }
        Quaternionf in = new Quaternionf(turn);
        float bendIn = bend;
        bend = Mth.clamp(bend, -MAX_FOLD, Math.max(0.0f, bendIn));
        near(14.0f * Math.max(1.0f, length));
        boolean free = close.isEmpty() || clean(side, out, thick);
        if (!free && pull.lengthSquared() > 1.0e-4f) {
            // (retirar lo que lleva la ha dejado donde no cabe: primero, el brazo; y ya no se retira más)
            turn.set(from);
            bend = Mth.clamp(Mth.lerp(straight, bendFrom, 0.0f), -MAX_FOLD, Math.max(0.0f, bendIn));
            free = clean(side, out, thick);
        }
        Quaternionf best = new Quaternionf(turn);
        float bestBend = bend;
        // Lo corregido antes que ya no hace falta se suelta poco a poco. Siempre se parte de la pose limpia y se va hacia ella: partiendo de la
        // corrección anterior, el brazo se quedaba atrapado en posturas retorcidas
        if (left > 0.01f && !idle()) {
            turn.slerp(new Quaternionf(turned).mul(in).normalize(), left);
            bend = Mth.clamp(Mth.lerp(stiff ? left * 0.9f : left, bend, bendIn + folded), -MAX_FOLD, Math.max(0.0f, bendIn));
            if (!close.isEmpty() && !clean(side, out, thick) && free) {
                turn.set(best);
                bend = bestBend;
            }
        }
        folded = bend - Mth.clamp(bendIn, -MAX_FOLD, Math.max(0.0f, bendIn));
        turned.set(turn).mul(new Quaternionf(in).conjugate()).normalize();
        if (turned.w < 0.0f) {
            turned.set(-turned.x, -turned.y, -turned.z, -turned.w);
        }
        moved = 10.0f * (2.0f * (float) Math.acos(Mth.clamp(turned.w, -1.0f, 1.0f)) + 0.6f * Math.abs(folded));
    }

    // Mientras algún punto del antebrazo o del puño quede dentro de algo, fuera el que más. ¿Ha quedado libre?
    private boolean clean(float side, float out, float thick) {
        for (int step = 0; step < STEPS; step++) {
            float cos = Mth.cos(bend);
            float sin = Mth.sin(bend);
            turn.transform(elbow.set(0.0f, ELBOW * length, 0.0f)).add(shoulder);
            toWorld.transformPosition(elbow);
            double worst = ENOUGH;
            int which = -1;
            float px = 0.0f;
            float py = 0.0f;
            float pz = 0.0f;
            for (int i = 0; i < POINTS; i++) {
                float l = ALONG[i / 9] * length;
                float z = (i / 3 % 3 - 1) * thick;
                turn.transform(point.set(across(i, side, out), ELBOW * length + l * cos - z * sin, l * sin + z * cos)).add(shoulder);
                // (la punta, por su centro: por si ha atravesado algo fino de lado a lado)
                double d = depth(point, i == 40 ? elbow : null, false);
                if (d > worst) {
                    worst = d;
                    which = i;
                    px = push.x;
                    py = push.y;
                    pz = push.z;
                }
            }
            if (which < 0) {
                return true;
            }
            move(ALONG[which / 9] * length, across(which, side, out), (which / 3 % 3 - 1) * thick, toModel.transform(new Vector3f(px, py, pz)));
        }
        return false;
    }

    private static float across(int i, float side, float out) {
        int k = i % 3;
        return side * (k == 0 ? -1.0f : k == 1 ? (out - 1.0f) * 0.5f : out);
    }

    // Lleva un punto del antebrazo (a "l" del codo, "x" y "z" de grosor) lo que dice "by" (píxeles del modelo): primero el codo, para que quede a la
    // distancia justa del hombro, y luego el brazo entero
    private void move(float l, float x, float z, Vector3f by) {
        Vector3f from = spot(l, x, z);
        if (stiff) {
            Vector3f to = new Vector3f(from).add(by);
            if (to.lengthSquared() > 0.01f) {
                turn.premul(new Quaternionf().rotationTo(from, to)).normalize();
            }
            return;
        }
        if (l < 2.0f * length && swing(from, by)) {
            return;
        }
        Vector3f to = new Vector3f(from).add(by);
        float span = Mth.sqrt(l * l + z * z);
        float wanted = angle(to.lengthSquared(), x, span);
        float now = angle(from.lengthSquared(), x, span);
        bend = Mth.clamp(bend + now - wanted, -MAX_FOLD, Math.max(0.0f, bend));
        from = spot(l, x, z);
        if (from.lengthSquared() > 0.01f && to.lengthSquared() > 0.01f) {
            turn.premul(new Quaternionf().rotationTo(from, to)).normalize();
        }
    }

    // Lo que choca es el CODO: el brazo gira sobre la línea del hombro al puño (el codo se aparta y la mano se queda donde está), si así sale
    private boolean swing(Vector3f from, Vector3f by) {
        Vector3f axis = spot(5.5f * length, 0.0f, 0.0f);
        if (axis.lengthSquared() < 1.0f) {
            return false;
        }
        axis.normalize();
        Vector3f way = new Vector3f(axis).cross(from);
        float radius = way.length();
        if (radius < 1.0f) {
            return false;
        }
        float ahead = by.dot(way) / radius;
        if (Math.abs(ahead) < 0.5f * by.length()) {
            return false;
        }
        // (lo que falta para que, además, avance todo lo que hace falta en esa dirección)
        float angle = Mth.clamp(by.lengthSquared() / ahead / radius, -0.7f, 0.7f);
        turn.premul(new Quaternionf().rotationAxis(angle, axis)).normalize();
        return true;
    }

    // Lo que se dobla el codo para que un punto quede a esa distancia (al cuadrado) del hombro
    private float angle(float squared, float x, float span) {
        float arm = ELBOW * length;
        return (float) Math.acos(Mth.clamp((squared - x * x - arm * arm - span * span) / (2.0f * arm * span), -1.0f, 1.0f));
    }

    private Vector3f spot(float l, float x, float z) {
        float cos = Mth.cos(bend);
        float sin = Mth.sin(bend);
        return turn.transform(new Vector3f(x, ELBOW * length + l * cos - z * sin, l * sin + z * cos));
    }

    // Solo las cajas a las que llega el brazo (radio en píxeles)
    private void near(float radius) {
        close.clear();
        Vector3f s = toWorld.transformPosition(shoulder, point);
        double r = radius * Mth.sqrt(toWorld.m00() * toWorld.m00() + toWorld.m01() * toWorld.m01() + toWorld.m02() * toWorld.m02());
        for (Box b : boxes) {
            double dx = Math.max(0.0, Math.max(b.minX - s.x, s.x - b.maxX));
            double dy = Math.max(0.0, Math.max(b.minY - s.y, s.y - b.maxY));
            double dz = Math.max(0.0, Math.max(b.minZ - s.z, s.z - b.maxZ));
            if (dx * dx + dy * dy + dz * dz < r * r) {
                close.add(b);
            }
        }
    }

    private Box at(double x, double y, double z) {
        for (int i = 0; i < close.size(); i++) {
            if (close.get(i).has(x, y, z)) {
                return close.get(i);
            }
        }
        return null;
    }

    // Lo que hay que mover un punto del modelo para sacarlo de lo macizo, en bloques, y hacia dónde (en "push", en el mundo). Solo por una cara que
    // dé al cuerpo: una mano nunca sale por el otro lado de la pared. 0 = está fuera
    private double depth(Vector3f model, Vector3f from, boolean flat) {
        Vector3f p = toWorld.transformPosition(model);
        if (at(p.x, p.y, p.z) == null) {
            return from == null ? 0.0 : through(from, p);
        }
        double best = 9.0;
        for (int d = 0; d < 6; d++) {
            int axis = d >> 1;
            if (flat && axis == 1) {
                continue;
            }
            boolean up = (d & 1) == 0;
            double x = p.x;
            double y = p.y;
            double z = p.z;
            double exit = axis == 0 ? x : axis == 1 ? y : z;
            double start = exit;
            for (int i = 0; i < 5; i++) {
                Box in = at(x, y, z);
                if (in == null) {
                    break;
                }
                exit = up ? in.max(axis) + 1.0e-4 : in.min(axis) - 1.0e-4;
                if (axis == 0) {
                    x = exit;
                } else if (axis == 1) {
                    y = exit;
                } else {
                    z = exit;
                }
            }
            double free = axis == 0 ? freeX : axis == 1 ? freeY : freeZ;
            double way = Math.abs(exit - start);
            if (way < best && (up ? free > exit - 0.05 : free < exit + 0.05)) {
                best = way;
                float v = (float) (exit - start);
                push.set(axis == 0 ? v : 0.0f, axis == 1 ? v : 0.0f, axis == 2 ? v : 0.0f);
            }
        }
        return best > 8.0 ? 0.0 : best;
    }

    // Qué parte de un objeto que va de un punto a otro (del modelo) queda dentro de algo (0 = nada, 1 = todo)
    float blocked(Vector3f from, Vector3f to) {
        toWorld.transformPosition(from, elbow);
        toWorld.transformPosition(to, point);
        float first = 1.0f;
        for (Box b : boxes) {
            first = (float) Math.min(first, cross(b, elbow, point));
        }
        return 1.0f - first;
    }

    private int face;

    // En qué parte del camino entra en una caja (1 = no entra), y por qué eje (en "face")
    private double cross(Box b, Vector3f from, Vector3f to) {
        double enter = 0.0;
        double leave = 1.0;
        face = -1;
        for (int axis = 0; axis < 3; axis++) {
            double o = from.get(axis);
            double d = to.get(axis) - o;
            if (Math.abs(d) < 1.0e-6) {
                if (o <= b.min(axis) || o >= b.max(axis)) {
                    return 1.0;
                }
                continue;
            }
            double t0 = ((d > 0.0 ? b.min(axis) : b.max(axis)) - o) / d;
            if (t0 > enter) {
                enter = t0;
                face = axis;
            }
            leave = Math.min(leave, ((d > 0.0 ? b.max(axis) : b.min(axis)) - o) / d);
        }
        return face >= 0 && enter < leave ? enter : 1.0;
    }

    // ¿Ha atravesado algo fino de lado a lado, del codo a la punta? Entonces, de vuelta por la cara por la que entró
    private double through(Vector3f from, Vector3f to) {
        for (int i = 0; i < close.size(); i++) {
            Box b = close.get(i);
            if (cross(b, from, to) < 1.0 && b.max(face) - b.min(face) < THIN) {
                float v = (float) ((to.get(face) > from.get(face) ? b.min(face) : b.max(face)) - to.get(face));
                push.set(face == 0 ? v : 0.0f, face == 1 ? v : 0.0f, face == 2 ? v : 0.0f);
                return Math.abs(v);
            }
        }
        return 0.0;
    }
}
