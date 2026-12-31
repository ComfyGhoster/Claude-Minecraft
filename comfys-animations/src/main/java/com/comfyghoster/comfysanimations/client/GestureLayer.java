package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// LA CAPA DE LOS GESTOS DE ESPERA (IdleAnimations) Y DE LAS REACCIONES (Reactions). Un gesto toca SOLO las partes que mueve; el resto sigue con la pose viva que hubiera debajo (la
// postura, la respiración, el arma en la mano...):
//  - cabeza, tronco y piernas se SUMAN a lo que ya hay
//  - un brazo solo se toca si el gesto lo usa ("rightHand" / "leftHand" mayor que 0), y entonces el puño va a un sitio del cuerpo y el codo
//    se dobla lo justo para llegar (BowAim.reach)
//  - todo entra y sale en curva, y si se corta (al andar, golpear...) se deshace en un cuarto de segundo
final class GestureLayer implements IAnimation {
    // Hasta dónde puede quedar girada la cabeza respecto al cuerpo sumando el gesto (radianes): mirando ya de lado, el gesto no tuerce el cuello
    private static final float NECK_YAW = 1.25f;
    private static final float NECK_PITCH = 1.2f;
    private static final float CUT = 0.2f;

    // Un gesto: cuánto dura (segundos) y qué mueve en cada momento
    interface Gesture {
        float seconds();

        // ¿Usa las manos? (0 = no, 1 = la derecha, 2 = las dos)
        default int hands() {
            return 0;
        }

        // Rellena "m" (viene a cero) para el segundo "t"
        void move(float t, Move m);
    }

    // Lo que mueve un gesto (radianes y píxeles del modelo: x+ = la izquierda del personaje, y+ = abajo, z- = delante; el cuello en 0, 0, 0)
    static final class Move {
        final float[] head = new float[3];
        final float[] torso = new float[3];
        // El peso sobre una pierna: + la derecha, - la izquierda (la cadera se va a ese lado y la otra rodilla se afloja)
        float weight;
        // Cuánto manda el gesto en cada brazo (0 a 1), dónde va el puño y hacia dónde queda el codo
        float rightHand;
        float leftHand;
        final Vector3f rightFist = new Vector3f();
        final Vector3f leftFist = new Vector3f();
        final Vector3f rightElbow = new Vector3f();
        final Vector3f leftElbow = new Vector3f();
        // Lo de las reacciones: cuánto se agacha doblando las rodillas (radianes del muslo; solo quieto: corriendo las piernas siguen a lo suyo), cuánto
        // da un paso atrás el pie derecho (píxeles), cuánto encoge las piernas en el aire, y lo que sube el cuerpo entero (bloques)
        float crouch;
        float backStep;
        float tuck;
        float lift;
        // Hombros arriba (píxeles), y lo que se alzan los brazos que tienen un arma o una herramienta (conservan su postura; radianes)
        float shrug;
        float raise;
        // (dato para el gesto: hacia dónde está lo que le ha llamado la atención, respecto a la mirada; radianes)
        float look;
        // El puño va pegado al costado de la cabeza: se inclina y se ladea con ella. Si la cabeza GIRA, la mano se queda a su lado y solo se aparta lo
        // justo para no meterse dentro (siguiéndola, el brazo acababa detrás de la espalda)
        boolean onHead;

        private void clear() {
            java.util.Arrays.fill(head, 0.0f);
            java.util.Arrays.fill(torso, 0.0f);
            weight = rightHand = leftHand = 0.0f;
            crouch = backStep = tuck = lift = shrug = raise = 0.0f;
            onHead = false;
        }

        private void mirror() {
            head[1] = -head[1];
            head[2] = -head[2];
            torso[1] = -torso[1];
            torso[2] = -torso[2];
            weight = -weight;
            float w = rightHand;
            rightHand = leftHand;
            leftHand = w;
            swap(rightFist, leftFist);
            swap(rightElbow, leftElbow);
        }

        private static void swap(Vector3f a, Vector3f b) {
            Vector3f old = new Vector3f(a);
            a.set(-b.x, b.y, b.z);
            b.set(-old.x, old.y, old.z);
        }
    }

    private final AbstractClientPlayer player;
    private Gesture gesture;
    private boolean mirrored;
    private boolean cut;
    private int age;
    // Cuánto queda del gesto al cortarlo (1 = entero)
    private float keep;
    private float keepO;

    // Para las reacciones: lo quieto que está (0 corriendo, 1 parado) y lo libres que tiene las manos (derecha e izquierda)
    private float still = 1.0f;
    private float stillO = 1.0f;
    private final float[] free = { 1.0f, 1.0f };
    private final float[] freeO = { 1.0f, 1.0f };
    private boolean canRaise = true;

    // (de este dibujado)
    private float stand = 1.0f;
    private final float[] open = { 1.0f, 1.0f };
    private final Move move = new Move();
    private float w;
    private final Quaternionf headTurn = new Quaternionf();
    private float headWidth = 1.0f;
    private final Vector3f neck = new Vector3f();
    private final BowAim.Arm[] arms = new BowAim.Arm[2];
    // Lo que doblaba cada rodilla por debajo de esta capa (se pide después que el muslo: vale la del fotograma anterior), y lo que se le suma
    private final float[] knees = new float[2];
    private final float[] kneeAdd = new float[2];
    // Los ángulos del fotograma anterior de cada brazo (null = no lo movía)
    private final Vector3f[] last = new Vector3f[2];

    GestureLayer(AbstractClientPlayer player) {
        this.player = player;
    }

    void play(Gesture next, boolean mirror) {
        gesture = next;
        mirrored = mirror;
        cut = false;
        age = 0;
        keep = keepO = 1.0f;
    }

    // Una reacción: "look", hacia dónde está lo que la provoca (radianes respecto a la mirada)
    void play(Gesture next, boolean mirror, float look) {
        play(next, mirror);
        move.look = look;
    }

    // Cada tick, antes de advance(). "raise" = los brazos con las manos ocupadas pueden alzarse un poco
    void situation(boolean moving, boolean rightFree, boolean leftFree, boolean raise) {
        boolean idle = gesture == null;
        stillO = still;
        still = idle ? moving ? 0.0f : 1.0f : Mth.approach(still, moving ? 0.0f : 1.0f, 0.2f);
        for (int i = 0; i < 2; i++) {
            boolean f = i == 0 ? rightFree : leftFree;
            freeO[i] = free[i];
            free[i] = idle ? f ? 1.0f : 0.0f : Mth.approach(free[i], f ? 1.0f : 0.0f, 0.25f);
        }
        if (idle) {
            stillO = still;
            freeO[0] = free[0];
            freeO[1] = free[1];
        }
        canRaise = raise;
    }

    // Lo que se ve de esta capa ahora, y lo que mueve (lo usa la capa de primera persona de las reacciones)
    float shown(float tickDelta) {
        return gesture == null ? 0.0f : Pose.smooth(Mth.lerp(tickDelta, keepO, keep));
    }

    float seconds(float tickDelta) {
        return gesture == null ? 0.0f : Math.min((age + tickDelta) / 20.0f, gesture.seconds());
    }

    Gesture current() {
        return gesture;
    }

    void cancel() {
        cut = true;
    }

    // Un tick del juego. NO llamarlo tick(): Player Animator lo ejecutaría también por su cuenta
    void advance() {
        if (gesture == null) {
            return;
        }
        age++;
        keepO = keep;
        if (cut) {
            keep = Math.max(0.0f, keep - CUT);
        }
        if (keepO <= 0.0f || age > gesture.seconds() * 20.0f) {
            gesture = null;
        }
    }

    boolean playing() {
        return gesture != null;
    }

    @Override
    public boolean isActive() {
        return gesture != null;
    }

    @Override
    public void setupAnim(float tickDelta) {
        w = 0.0f;
        arms[0] = arms[1] = null;
        neck.set(0.0f);
        headTurn.identity();
        headWidth = 1.0f;
        if (gesture == null) {
            return;
        }
        w = Pose.smooth(Mth.lerp(tickDelta, keepO, keep));
        move.clear();
        gesture.move(Math.min((age + tickDelta) / 20.0f, gesture.seconds()), move);
        if (mirrored) {
            move.mirror();
        }
        stand = Mth.lerp(tickDelta, stillO, still);
        open[0] = Mth.lerp(tickDelta, freeO[0], free[0]);
        open[1] = Mth.lerp(tickDelta, freeO[1], free[1]);
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        if (w <= 0.0f || FirstPersonMode.isFirstPersonPass()) {
            return value0;
        }
        switch (modelName) {
            case "body" -> {
                if (type == TransformType.POSITION && (move.lift != 0.0f || move.crouch != 0.0f)) {
                    // (agachado, el cuerpo baja justo lo que acortan las piernas dobladas)
                    float drop = 12.0f * (1.0f - Mth.cos(move.crouch * stand * w)) * 0.9375f / 16.0f;
                    return new Vec3f(value0.getX(), value0.getY() + move.lift * w - drop, value0.getZ());
                }
            }
            case "head" -> {
                if (type == TransformType.POSITION) {
                    neck.set(value0.getX(), value0.getY(), value0.getZ());
                } else if (type == TransformType.ROTATION) {
                    Vec3f head = new Vec3f(upTo(value0.getX(), move.head[0] * w, NECK_PITCH), upTo(value0.getY(), move.head[1] * w, NECK_YAW),
                            value0.getZ() + move.head[2] * w);
                    headTurn.rotationZYX(head.getZ(), 0.0f, head.getX());
                    headWidth = 1.0f / Math.max(Math.abs(Mth.cos(head.getY())), Math.abs(Mth.sin(head.getY())));
                    return head;
                }
            }
            case "torso" -> {
                if (type == TransformType.ROTATION) {
                    return new Vec3f(value0.getX() + move.torso[0] * w, value0.getY() + move.torso[1] * w, value0.getZ() + move.torso[2] * w + hip());
                }
            }
            case "rightArm" -> {
                return arm(0, type, value0);
            }
            case "leftArm" -> {
                return arm(1, type, value0);
            }
            case "rightLeg" -> {
                return leg(true, Math.max(0.0f, -move.weight), type, value0);
            }
            case "leftLeg" -> {
                return leg(false, Math.max(0.0f, move.weight), type, value0);
            }
            default -> {
            }
        }
        return value0;
    }

    // Lo que se ladea el tronco (desde el cuello) para llevar la cadera al lado del peso
    private float hip() {
        return move.weight * w * 0.075f;
    }

    // La cadera se mueve con el tronco; las piernas la siguen y los pies se quedan donde estaban. La pierna libre dobla la rodilla
    private Vec3f leg(boolean right, float free, TransformType type, Vec3f value0) {
        float hip = hip();
        // (echarse adelante o atrás se hace desde la cadera: el tronco gira desde el cuello, así que las piernas van con su extremo de abajo)
        float lean = move.torso[0] * w;
        float drop = 12.0f * (1.0f - Mth.cos(move.crouch * stand * w));
        float tuck = move.tuck * w;
        float back = right ? move.backStep * stand * w : 0.0f;
        int index = right ? 0 : 1;
        if (type == TransformType.BEND) {
            knees[index] = value0.getY();
        }
        if (hip == 0.0f && lean == 0.0f && drop == 0.0f && tuck == 0.0f && back == 0.0f) {
            return value0;
        }
        return switch (type) {
            case POSITION -> new Vec3f(value0.getX() - 12.0f * Mth.sin(hip), value0.getY(), value0.getZ() + 12.0f * Mth.sin(lean));
            case ROTATION -> {
                // Cada pie se queda en el suelo donde estaba (o un paso atrás) aunque la cadera baje o se mueva: la rodilla dobla lo justo
                float thigh = value0.getX();
                float foot = 6.0f * (Mth.sin(thigh) + Mth.sin(thigh + knees[index]));
                float height = 6.0f * (Mth.cos(thigh) + Mth.cos(thigh + knees[index]));
                float z = foot - 12.0f * Mth.sin(lean) * stand + back;
                float y = height - drop;
                float knee = knee(z, y);
                kneeAdd[index] = knee - knee(foot, height);
                float turn = (float) (Mth.atan2(z, y) - Mth.atan2(foot, height)) - 0.5f * kneeAdd[index];
                yield new Vec3f(thigh + turn - 0.2f * free * w - 0.7f * tuck, value0.getY(), value0.getZ() - hip);
            }
            case BEND -> new Vec3f(value0.getX(), value0.getY() + kneeAdd[index] + 0.42f * free * w + 1.2f * tuck, value0.getZ());
            default -> value0;
        };
    }

    // Lo que dobla la rodilla con el pie a esa distancia de la cadera
    private static float knee(float z, float y) {
        return 2.0f * (float) Math.acos(Mth.clamp(Mth.sqrt(z * z + y * y) / 12.0f, 0.0f, 1.0f));
    }

    private Vec3f arm(int index, TransformType type, Vec3f value0) {
        float side = index == 0 ? -1.0f : 1.0f;
        float k = (index == 0 ? move.rightHand : move.leftHand) * w * open[index];
        if (type == TransformType.POSITION) {
            // (el hombro acompaña al giro del tronco)
            float turn = move.torso[1] * w;
            Vec3f shoulder = turn == 0.0f && move.shrug == 0.0f ? value0
                    : new Vec3f(value0.getX() * Mth.cos(turn) + value0.getZ() * Mth.sin(turn), value0.getY() - move.shrug * w,
                            value0.getZ() * Mth.cos(turn) - value0.getX() * Mth.sin(turn));
            if (k > 0.0f) {
                Vector3f fist = new Vector3f(index == 0 ? move.rightFist : move.leftFist);
                if (move.onHead) {
                    fist.x *= headWidth;
                    headTurn.transform(fist);
                }
                fist.add(neck);
                arms[index] = BowAim.reach(side, new Vector3f(shoulder.getX(), shoulder.getY(), shoulder.getZ()), fist,
                        index == 0 ? move.rightElbow : move.leftElbow, 0.0f);
            }
            return shoulder;
        }
        BowAim.Arm arm = arms[index];
        if (k <= 0.0f || arm == null) {
            last[index] = null;
            if (type == TransformType.ROTATION && move.raise != 0.0f && canRaise) {
                return new Vec3f(value0.getX() - move.raise * w, value0.getY(), value0.getZ());
            }
            return value0;
        }
        if (type == TransformType.ROTATION) {
            Vector3f near = last[index] == null ? new Vector3f(value0.getX(), value0.getY(), value0.getZ()) : last[index];
            Vector3f a = BowAim.anglesNear(BowAim.fromAngles(value0.getX(), value0.getY(), value0.getZ()).slerp(arm.turn, k), near);
            last[index] = a;
            return new Vec3f(a.x, a.y, a.z);
        }
        if (type == TransformType.BEND) {
            return new Vec3f(Mth.lerp(k, value0.getX(), 0.0f), Mth.lerp(k, value0.getY(), arm.bend), value0.getZ());
        }
        return value0;
    }

    // Suma sin pasar del límite (si ya venía pasado, se queda como estaba)
    private static float upTo(float value, float add, float limit) {
        return Mth.clamp(value + add, Math.min(value, -limit), Math.max(value, limit));
    }
}
