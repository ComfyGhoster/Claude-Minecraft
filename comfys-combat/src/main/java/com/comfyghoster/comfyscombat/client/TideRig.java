package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

// EL ESQUELETO DE LAS ANIMACIONES DEL TRIDENTE. En vez de decir cuánto gira cada brazo (y que el asta caiga donde caiga, atravesando el cuerpo), cada
// pose dice DÓNDE ESTÁ EL ASTA: el punto por donde la coge la mano del arma y hacia dónde apuntan las puntas. De ahí salen los dos brazos (ArmIk), el
// giro del tridente en la mano, y una corrección: si el asta tocaría el pecho o la cabeza, se aparta lo justo.
// Entre pose y pose todo va por curvas suaves (sin frenazos ni rebotes raros) y se escribe un fotograma por tick.
//
// Medidas para un diestro, en píxeles del modelo (16 = un bloque), desde el cuello: r = hacia el lado del arma, u = hacia arriba, f = hacia delante.
// Los hombros están en (±5, -2, 0), la cadera en u = -12 y el suelo en u = -24. Los zurdos (m = -1) van en espejo
final class TideRig {
    // Del agarre a las puntas y al otro extremo del asta
    static final double TIP = 13.0;
    static final double BUTT = 18.0;
    // Lo que se separan las dos manos (lo que se prefiere, y entre qué límites)
    static final double GAP = 8.0;
    private static final double GAP_MIN = 4.0;
    private static final double GAP_MAX = 11.0;

    // El agarre puede llevar un cuarto número: cuánto ha RESBALADO el asta por las manos hacia las puntas (0 a 11). Es lo que hace posible barrer: cogida
    // por el extremo, la parte larga va por delante y no queda asta detrás que atraviese el cuerpo
    // Una pose: tick; cuerpo {giro a la izquierda +, inclinación adelante -, ladeo, altura en bloques}; agarre {r, u, f}; puntas {r, u, f} respecto a
    // hacia donde mira el jugador (o respecto a su pecho, con ofBody); piernas {la del arma: pitch, rodilla; la otra: pitch, rodilla}
    record Pose(double tick, double[] body, double[] grip, double[] tips, boolean ofBody, double[] legs) {
    }

    // Lo que sale de un instante (lo usan las pruebas)
    record Sample(Vector3f grip, Vector3f tips, double slide, double[] legs, double[] body) {
    }

    enum Hands { BOTH, MAIN_ONLY, OTHER_ON_HIP }

    private final List<Pose> poses = new ArrayList<>();
    private final int end;
    private final double m;
    private Hands hands = Hands.BOTH;
    private boolean wholeBody = true;

    TideRig(int end, double m) {
        this.end = end;
        this.m = m;
    }

    static double[] v(double... values) {
        return values;
    }

    TideRig at(double tick, double[] body, double[] grip, double[] tips, double[] legs) {
        poses.add(new Pose(tick, body, grip, tips, false, legs));
        return this;
    }

    // (las puntas, respecto al pecho: para las vueltas enteras)
    TideRig atBody(double tick, double[] body, double[] grip, double[] tips, double[] legs) {
        poses.add(new Pose(tick, body, grip, tips, true, legs));
        return this;
    }

    TideRig hands(Hands hands) {
        this.hands = hands;
        return this;
    }

    // Solo los brazos y el tridente (el cuerpo y las piernas, de otra animación)
    TideRig armsOnly() {
        wholeBody = false;
        return this;
    }

    // ---- Las curvas: pasan por todas las poses sin pasarse de ellas (Fritsch-Carlson)
    private interface Value {
        double of(Pose pose);
    }

    private double curve(double t, Value value) {
        int n = poses.size();
        if (n == 1 || t <= poses.get(0).tick) {
            return value.of(poses.get(0));
        }
        if (t >= poses.get(n - 1).tick) {
            return value.of(poses.get(n - 1));
        }
        int i = 0;
        while (poses.get(i + 1).tick < t) {
            i++;
        }
        double x0 = poses.get(i).tick;
        double h = poses.get(i + 1).tick - x0;
        double y0 = value.of(poses.get(i));
        double y1 = value.of(poses.get(i + 1));
        double m0 = slope(i, value) * h;
        double m1 = slope(i + 1, value) * h;
        double s = (t - x0) / h;
        double s2 = s * s;
        double s3 = s2 * s;
        return y0 * (2 * s3 - 3 * s2 + 1) + m0 * (s3 - 2 * s2 + s) + y1 * (-2 * s3 + 3 * s2) + m1 * (s3 - s2);
    }

    private double slope(int i, Value value) {
        if (i == 0 || i == poses.size() - 1) {
            return 0.0;
        }
        double h0 = poses.get(i).tick - poses.get(i - 1).tick;
        double h1 = poses.get(i + 1).tick - poses.get(i).tick;
        double d0 = (value.of(poses.get(i)) - value.of(poses.get(i - 1))) / h0;
        double d1 = (value.of(poses.get(i + 1)) - value.of(poses.get(i))) / h1;
        if (d0 * d1 <= 0.0) {
            return 0.0;
        }
        double w0 = 2 * h1 + h0;
        double w1 = h1 + 2 * h0;
        return (w0 + w1) / (w0 / d0 + w1 / d1);
    }

    // ---- Un instante, en el espacio del cuerpo (x+ = izquierda, y+ = abajo, z+ = atrás)
    private Vector3f tipsOf(Pose pose) {
        Vector3f d = new Vector3f((float) (-pose.tips[0] * m), (float) -pose.tips[1], (float) -pose.tips[2]).normalize();
        return pose.ofBody ? d : bodyTurn(pose.body).conjugate().transform(d);
    }

    // El giro del cuerpo, visto en el modelo (Player Animator lo gira en el mundo: ahí la X y la Y van al revés)
    static Quaternionf bodyTurn(double[] body, double m) {
        return new Quaternionf().rotationZYX((float) Math.toRadians(body[2] * m), (float) Math.toRadians(-body[0] * m), (float) Math.toRadians(-body[1]));
    }

    private Quaternionf bodyTurn(double[] body) {
        return bodyTurn(body, m);
    }

    Sample sample(double t) {
        double[] body = new double[4];
        double[] legs = new double[4];
        for (int i = 0; i < 4; i++) {
            int axis = i;
            body[i] = curve(t, p -> p.body[axis]);
            legs[i] = curve(t, p -> p.legs[axis]);
        }
        Vector3f tips = new Vector3f((float) curve(t, p -> tipsOf(p).x), (float) curve(t, p -> tipsOf(p).y), (float) curve(t, p -> tipsOf(p).z));
        if (tips.lengthSquared() < 1.0E-4f) {
            tips.set(0.0f, 0.0f, -1.0f);
        }
        tips.normalize();
        Vector3f grip = new Vector3f((float) (-curve(t, p -> p.grip[0]) * m), (float) -curve(t, p -> p.grip[1]), (float) -curve(t, p -> p.grip[2]));
        return new Sample(grip, tips, curve(t, p -> p.grip.length > 3 ? p.grip[3] : 0.0), legs, body);
    }

    // ---- El asta y el cuerpo
    // Cuánto se mete el asta (o la horquilla) en el pecho, la cabeza y los muslos, en píxeles (0 = nada). legs = pitch de la pierna del arma y de la otra
    static double overlap(Vector3f grip, Vector3f tips, double slide, double[] legs, double m) {
        double worst = 0.0;
        double mainSin = Math.sin(Math.toRadians(legs[0]));
        double mainCos = Math.cos(Math.toRadians(legs[0]));
        double otherSin = Math.sin(Math.toRadians(legs[2]));
        double otherCos = Math.cos(Math.toRadians(legs[2]));
        for (double s = slide - BUTT; s <= slide + TIP; s += 1.0) {
            double x = grip.x + tips.x * s;
            double y = grip.y + tips.y * s;
            double z = grip.z + tips.z * s;
            double radius = s > slide + TIP - 6.0 ? 2.2 : 0.9;
            worst = Math.max(worst, radius - box(x, y, z, 4.0, 0.0, 12.0, 2.0));
            worst = Math.max(worst, radius - box(x, y, z, 4.0, -8.0, 0.0, 4.0));
            worst = Math.max(worst, radius - thigh(x + 1.9 * m, y - 12.0, z, mainSin, mainCos));
            worst = Math.max(worst, radius - thigh(x - 1.9 * m, y - 12.0, z, otherSin, otherCos));
        }
        return worst;
    }

    private static double thigh(double x, double y, double z, double sin, double cos) {
        return box(x, y * cos + z * sin, z * cos - y * sin, 2.0, 0.5, 6.0, 2.0);
    }

    // Distancia a una caja centrada en x y z (negativa dentro)
    private static double box(double x, double y, double z, double halfX, double y0, double y1, double halfZ) {
        double dx = Math.abs(x) - halfX;
        double dy = Math.max(y0 - y, y - y1);
        double dz = Math.abs(z) - halfZ;
        double outside = Math.sqrt(sq(Math.max(dx, 0)) + sq(Math.max(dy, 0)) + sq(Math.max(dz, 0)));
        return outside + Math.min(0.0, Math.max(dx, Math.max(dy, dz)));
    }

    private static double sq(double v) {
        return v * v;
    }

    private Vector3f shoulder(boolean main) {
        return new Vector3f((float) ((main ? -5.0 : 5.0) * m), 2.0f, 0.0f);
    }

    // El agarre al alcance del brazo
    private Vector3f within(Vector3f grip) {
        Vector3f shoulder = shoulder(true);
        Vector3f arm = new Vector3f(grip).sub(shoulder);
        float limit = ArmIk.REACH * 0.99f;
        return arm.length() <= limit ? grip : arm.normalize(limit).add(shoulder);
    }

    // EL RECORRIDO LIMPIO: mueve el agarre lo justo para que el asta no toque el cuerpo en ningún momento (se mira cada medio tick). Como una cuerda
    // elástica: donde toca, se empuja hacia fuera, y cada punto tira de los de al lado, así el rodeo sale suave y no a tirones
    private Vector3f[] clearPath(Sample[] path) {
        int n = path.length;
        Vector3f[] offset = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            offset[i] = new Vector3f();
        }
        for (int round = 0; round < 90; round++) {
            boolean clean = true;
            for (int i = 0; i < n; i++) {
                double in = overlapAt(path[i], offset[i]);
                if (in > 0.0) {
                    clean = false;
                    Vector3f away = new Vector3f((float) (overlapAt(path[i], new Vector3f(offset[i]).add(0.4f, 0, 0)) - overlapAt(path[i], new Vector3f(offset[i]).add(-0.4f, 0, 0))),
                            (float) (overlapAt(path[i], new Vector3f(offset[i]).add(0, 0.4f, 0)) - overlapAt(path[i], new Vector3f(offset[i]).add(0, -0.4f, 0))),
                            (float) (overlapAt(path[i], new Vector3f(offset[i]).add(0, 0, 0.4f)) - overlapAt(path[i], new Vector3f(offset[i]).add(0, 0, -0.4f))));
                    if (away.lengthSquared() < 1.0E-6f) {
                        away.set(0.0f, 0.0f, 1.0f);
                    }
                    offset[i].sub(away.normalize().mul((float) Math.min(1.2, in * 0.7 + 0.1)));
                }
            }
            if (clean) {
                break;
            }
            if (round < 75) {
                Vector3f last = offset[0];
                for (int i = 1; i < n - 1; i++) {
                    Vector3f mean = new Vector3f(last).add(offset[i + 1]).mul(0.5f);
                    last = new Vector3f(offset[i]);
                    offset[i].lerp(mean, 0.35f);
                }
            }
        }
        Vector3f[] grips = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            grips[i] = within(new Vector3f(path[i].grip).add(offset[i]));
        }
        return grips;
    }

    private double overlapAt(Sample sample, Vector3f offset) {
        return overlap(within(new Vector3f(sample.grip).add(offset)), sample.tips, sample.slide, sample.legs, m);
    }

    // Dónde coge el asta la otra mano: a GAP de la del arma si llega y no cae dentro del pecho; si no, lo más cerca de eso
    static Vector3f otherGrip(Vector3f grip, Vector3f tips, Vector3f shoulder, double slide) {
        return otherGrip(grip, tips, shoulder, slide, GAP_MIN, GAP);
    }

    // (con las manos más juntas: al saltar con él)
    static Vector3f otherGrip(Vector3f grip, Vector3f tips, Vector3f shoulder, double slide, double closest, double wanted) {
        Vector3f best = null;
        double bestCost = Double.MAX_VALUE;
        for (double gap = closest; gap <= Math.max(closest, Math.min(GAP_MAX, BUTT - slide - 1.0)) + 1.0E-6; gap += 0.5) {
            Vector3f point = new Vector3f(tips).mul((float) -gap).add(grip);
            double far = Math.max(0.0, point.distance(shoulder) - ArmIk.REACH);
            double inside = Math.max(0.0, 1.5 - box(point.x, point.y, point.z, 4.0, 0.0, 12.0, 2.0));
            double cost = Math.abs(gap - wanted) + 20.0 * far + 20.0 * inside;
            if (cost < bestCost) {
                bestCost = cost;
                best = point;
            }
        }
        return best;
    }

    // ---- El giro completo del tridente: el más corto desde "apuntando al frente"
    static Quaternionf canonical(Vector3f tips) {
        Quaternionf forward = new Quaternionf().rotationTo(new Vector3f(0.0f, 1.0f, 0.0f), new Vector3f(0.0f, 0.0f, -1.0f));
        return new Quaternionf().rotationTo(new Vector3f(0.0f, 0.0f, -1.0f), tips).mul(forward);
    }

    // ---- Escribe los fotogramas
    void bake(AnimationBuilder a) {
        boolean left = m < 0.0;
        StateCollection main = left ? a.leftArm : a.rightArm;
        StateCollection other = left ? a.rightArm : a.leftArm;
        StateCollection item = left ? a.leftItem : a.rightItem;
        StateCollection mainLeg = left ? a.leftLeg : a.rightLeg;
        StateCollection otherLeg = left ? a.rightLeg : a.leftLeg;
        int n = end + 1;
        Vector3f[] grips = new Vector3f[n];
        Vector3f[] tips = new Vector3f[n];
        Sample[] samples = new Sample[n];
        Sample[] path = new Sample[end * 2 + 1];
        for (int i = 0; i < path.length; i++) {
            path[i] = sample(i * 0.5);
        }
        Vector3f[] clean = clearPath(path);
        for (int t = 0; t < n; t++) {
            samples[t] = path[t * 2];
            tips[t] = samples[t].tips;
            grips[t] = clean[t * 2];
        }
        // El giro del tridente sin que dé vueltas sobre sí mismo: de un tick al siguiente, el más corto; lo que se desvíe al final, repartido
        Quaternionf[] turns = new Quaternionf[n];
        turns[0] = canonical(tips[0]);
        for (int t = 1; t < n; t++) {
            turns[t] = new Quaternionf().rotationTo(tips[t - 1], tips[t]).mul(turns[t - 1]);
        }
        Quaternionf miss = new Quaternionf(turns[n - 1]).conjugate().mul(canonical(tips[n - 1]));
        float twist = 2.0f * (float) Math.atan2(miss.y, miss.w);
        if (twist > Math.PI) {
            twist -= (float) (Math.PI * 2.0);
        } else if (twist < -Math.PI) {
            twist += (float) (Math.PI * 2.0);
        }
        Vector3f mainLast = null;
        Vector3f otherLast = null;
        Vector3f itemLast = null;
        Vector3f mainFirst = null;
        Vector3f otherFirst = null;
        Vector3f itemFirst = null;
        for (int t = 0; t < n; t++) {
            ArmIk.Solution arm = ArmIk.solve(shoulder(true), grips[t], (float) -m, 0.0f);
            Vector3f mainRot = near(arm.rotation(), mainLast);
            mainLast = mainRot;
            write(main, t, mainRot);
            key(main.bend, t, Math.toDegrees(arm.bend()), Ease.LINEAR);
            // El tridente, respecto a la mano: brazo, codo y los giros fijos de Minecraft
            Quaternionf hand = new Quaternionf().rotationZYX(mainRot.z, mainRot.y, mainRot.x).rotateX(arm.bend()).rotateX((float) (-Math.PI / 2.0))
                    .rotateY((float) Math.PI);
            Quaternionf turn = new Quaternionf(turns[t]).rotateY(twist * t / Math.max(1, n - 1));
            Vector3f itemRot = near(ArmIk.euler(new Quaternionf(hand.conjugate()).mul(turn).get(new Matrix3f())), itemLast);
            itemLast = itemRot;
            write(item, t, itemRot);
            // (el asta resbalada: se corre a lo largo de sí misma, en el sistema de la mano)
            Vector3f along = hand.transform(new Vector3f(tips[t])).mul((float) samples[t].slide);
            key(item.x, t, along.x, Ease.LINEAR);
            key(item.y, t, along.y, Ease.LINEAR);
            key(item.z, t, along.z, Ease.LINEAR);
            Vector3f otherRot = null;
            if (hands != Hands.MAIN_ONLY) {
                Vector3f goal = hands == Hands.BOTH ? otherGrip(grips[t], tips[t], shoulder(false), samples[t].slide) : new Vector3f((float) (7.6 * m), 10.4f, -0.6f);
                if (hands == Hands.BOTH) {
                    // (si el asta le queda lejos, la mano la suelta y hace de contrapeso: la patada agarrado al asta)
                    double lost = Math.max(0.0, Math.min(1.0, (goal.distance(shoulder(false)) - ArmIk.REACH - 0.4) / 1.6));
                    goal.lerp(new Vector3f((float) (9.0 * m), 7.5f, 5.0f), (float) (lost * lost * (3.0 - 2.0 * lost)));
                }
                ArmIk.Solution second = ArmIk.solve(shoulder(false), goal, (float) m, 0.0f);
                otherRot = near(second.rotation(), otherLast);
                otherLast = otherRot;
                write(other, t, otherRot);
                key(other.bend, t, Math.toDegrees(second.bend()), Ease.LINEAR);
            }
            if (t == 0) {
                mainFirst = mainRot;
                itemFirst = itemRot;
                otherFirst = otherRot;
            }
            if (wholeBody) {
                double[] body = samples[t].body;
                double[] legs = samples[t].legs;
                key(a.body.yaw, t, body[0] * m, Ease.LINEAR);
                key(a.body.pitch, t, body[1], Ease.LINEAR);
                key(a.body.roll, t, body[2] * m, Ease.LINEAR);
                key(a.body.y, t, body[3], Ease.LINEAR);
                // La cabeza sigue mirando al frente aunque el cuerpo gire (en las vueltas enteras, gira con él) y los pies se quedan más plantados
                double turned = Math.abs(body[0]) > 180.0 ? body[0] - 360.0 * Math.signum(body[0]) : body[0];
                double back = Math.max(0.0, Math.min(1.0, (180.0 - Math.abs(turned)) / 90.0));
                key(a.head.yaw, t, Math.max(-75.0, Math.min(75.0, turned)) * back * m, Ease.LINEAR);
                key(a.head.pitch, t, Math.max(-35.0, Math.min(25.0, body[1] * 0.7)), Ease.LINEAR);
                double planted = Math.max(-70.0, Math.min(70.0, turned)) * 0.45 * back * m;
                key(mainLeg.pitch, t, legs[0], Ease.LINEAR);
                key(mainLeg.bend, t, legs[1], Ease.LINEAR);
                key(mainLeg.yaw, t, planted, Ease.LINEAR);
                key(otherLeg.pitch, t, legs[2], Ease.LINEAR);
                key(otherLeg.bend, t, legs[3], Ease.LINEAR);
                key(otherLeg.yaw, t, planted, Ease.LINEAR);
            }
        }
        // (si algún giro acabó una vuelta más allá, se cierra: el mismo ángulo, para no desgirar después)
        close(main, mainLast, ArmIk.solve(shoulder(true), grips[n - 1], (float) -m, 0.0f).rotation());
        close(item, itemLast, itemFirst);
        if (otherLast != null) {
            close(other, otherLast, otherFirst);
        }
        if (wholeBody && Math.abs(samples[n - 1].body[0]) > 180.0) {
            key(a.body.yaw, end, (samples[n - 1].body[0] - 360.0 * Math.signum(samples[n - 1].body[0])) * m, Ease.LINEAR);
        }
    }

    // Cierra las vueltas de más del final ("like" = un ángulo parecido al que tendría que tener)
    private void close(StateCollection part, Vector3f last, Vector3f like) {
        float turn = (float) (Math.PI * 2.0);
        Vector3f closed = new Vector3f(last.x - turn * Math.round((last.x - like.x) / turn), last.y - turn * Math.round((last.y - like.y) / turn),
                last.z - turn * Math.round((last.z - like.z) / turn));
        if (closed.distance(last) > 0.01f) {
            write(part, end, closed);
        }
    }

    private static void write(StateCollection part, int tick, Vector3f angles) {
        key(part.pitch, tick, Math.toDegrees(angles.x), Ease.LINEAR);
        key(part.yaw, tick, Math.toDegrees(angles.y), Ease.LINEAR);
        key(part.roll, tick, Math.toDegrees(angles.z), Ease.LINEAR);
    }

    // El mismo giro, escrito con los ángulos más cercanos a los de antes (cada giro se puede escribir de dos maneras, más vueltas enteras)
    static Vector3f near(Vector3f angles, Vector3f before) {
        Vector3f reference = before == null ? new Vector3f() : before;
        Vector3f one = closest(angles, reference);
        Vector3f two = closest(new Vector3f(angles.x + (float) Math.PI, (float) Math.PI - angles.y, angles.z + (float) Math.PI), reference);
        return one.distance(reference) <= two.distance(reference) ? one : two;
    }

    private static Vector3f closest(Vector3f angles, Vector3f reference) {
        float turn = (float) (Math.PI * 2.0);
        return new Vector3f(angles.x + turn * Math.round((reference.x - angles.x) / turn), angles.y + turn * Math.round((reference.y - angles.y) / turn),
                angles.z + turn * Math.round((reference.z - angles.z) / turn));
    }
}
