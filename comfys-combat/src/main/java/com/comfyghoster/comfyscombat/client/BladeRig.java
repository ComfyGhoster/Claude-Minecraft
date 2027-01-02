package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.util.Mth;

// LA HOJA VA HACIA DONDE VA EL TAJO (2027-01-01). Antes cada golpe llevaba escritos a mano los giros del arma en la mano, con el signo al revés: en el
// impacto la punta miraba hacia atrás, al hombro, o hacia arriba. Ahora se calcula del propio golpe: se mira por dónde pasa el brazo (con el giro del
// cuerpo entero) y de ahí sale cómo va el arma en cada tick:
//  - al coger impulso, la hoja se queda ATRÁS (arrastrada por el brazo); llega al impacto en línea con él, apuntando al enemigo; y luego se adelanta y se
//    pasa un poco, con la inercia
//  - el FILO (o la cabeza del hacha, el pico, la azada) va por delante, hacia donde se mueve; la pala, de plano
//  - empieza y acaba como estaba el arma en la postura de antes y de después del golpe
// Las estocadas, el pomo, el mango, el mazo y el tridente llevan lo suyo
final class BladeRig {
    // Lo que se queda atrás la hoja respecto al brazo (grados) al coger impulso, un tick antes del impacto, en él, y lo que se pasa después
    private static final float WIND_LAG = 42.0f;
    private static final float BEFORE_LAG = 26.0f;
    private static final float HIT_LAG = 4.0f;
    private static final float FOLLOW_LEAD = -22.0f;
    // A qué distancia del puño se mira la velocidad (píxeles)
    private static final float TIP = 12.0f;

    private BladeRig() {
    }

    static boolean handles(Strike strike) {
        return switch (strike) {
            case SLASH_R, SLASH_L, OVERHEAD, RISING_SLASH, X_SLASH, SKY_SLASH, GROUND_SLASH, AIR_SLASH, DASH_SLASH, AIR_RISING, GUARD_BREAKER, LOW_CUT,
                    TWO_HAND_DIAGONAL, TWO_HAND_SWEEP, TWO_HAND_CLEAVE, TWO_HAND_RISING, QUICK_CUT_IN, QUICK_CUT_OUT, QUICK_RISE, RUNNING_CUT,
                    AXE_SWING_R, AXE_SWING_L, AXE_CHOP, AXE_RISING, AXE_WHIRL, AXE_SMASH, AXE_AIR, AXE_LEAP, HAFT_BASH, PICK_PECK, PICK_PECK_BACK, PICK_OVERHEAD,
                    PICK_IMPALE, SHOVEL_SLAP, SHOVEL_SWEEP, SHOVEL_THRUST, SHOVEL_SCOOP, HOE_REAP, HOE_REAP_BACK, HOE_HOOK, HOE_SPIN,
                    AXE_GROUND_CHOP, PICK_GROUND_STRIKE, HOE_GROUND_STRIKE, SHOVEL_GROUND_SCOOP, PICK_UPPER, SHOVEL_UPPER, HOE_UPPER,
                    SHAKE_SWORD, SHAKE_AXE, SHAKE_MACE, SHAKE_TRIDENT, SHAKE_PICK, SHAKE_SHOVEL, SHAKE_HOE -> true;
            default -> false;
        };
    }

    private static boolean flat(Strike strike) {
        return strike == Strike.SHOVEL_SLAP || strike == Strike.SHOVEL_SWEEP || strike == Strike.SHOVEL_SCOOP
                || strike == Strike.SHAKE_SHOVEL || strike == Strike.SHOVEL_GROUND_SCOOP || strike == Strike.SHOVEL_UPPER;
    }

    // Lo último al definir el golpe (con el brazo y el cuerpo ya como van a quedar): reescribe los giros del arma
    static void apply(AnimationBuilder a, Strike strike, boolean left) {
        if (!handles(strike)) {
            return;
        }
        int end = strike.length;
        String arm = left ? "leftArm" : "rightArm";
        StateCollection item = left ? a.leftItem : a.rightItem;
        a.beginTick = 0;
        a.endTick = end;
        a.stopTick = end;
        KeyframeAnimationPlayer player = new KeyframeAnimationPlayer(a.build());
        Quaternionf[] hand = new Quaternionf[end + 1];
        // (cada medio tick: hacia dónde va el antebrazo y dónde queda un punto de la hoja, en el mundo)
        Vector3f[] along = new Vector3f[end * 2 + 2];
        Vector3f[] tip = new Vector3f[end * 2 + 2];
        Quaternionf restStart = null;
        Quaternionf restEnd = null;
        for (int t = 0; t <= end; t++) {
            for (int half = 0; half < 2; half++) {
                float delta = half * 0.5f;
                Quaternionf body = body(player, delta);
                Quaternionf upper = new Quaternionf(body).mul(turn(get(player, arm, TransformType.ROTATION, delta, Vec3f.ZERO)));
                Vec3f bend = get(player, arm, TransformType.BEND, delta, Vec3f.ZERO);
                Quaternionf lower = new Quaternionf(upper).rotateAxis(bend.getY(), Mth.cos(bend.getX()), 0.0f, Mth.sin(bend.getX()));
                Vec3f at = get(player, arm, TransformType.POSITION, delta, new Vec3f(left ? 5.0f : -5.0f, 2.0f, 0.0f));
                Vector3f f = lower.transform(new Vector3f(0.0f, 1.0f, 0.0f));
                along[t * 2 + half] = f;
                tip[t * 2 + half] = body.transform(new Vector3f(at.getX(), at.getY(), at.getZ())).add(upper.transform(new Vector3f(0.0f, 4.0f, 0.0f)))
                        .add(new Vector3f(f).mul(6.0f + TIP));
                if (half == 0) {
                    hand[t] = new Quaternionf(lower).rotateX(-Mth.HALF_PI).rotateY(Mth.PI);
                }
            }
            Quaternionf held = turn(get(player, left ? "leftItem" : "rightItem", TransformType.ROTATION, 0.0f, Vec3f.ZERO));
            restStart = t == 0 ? held : restStart;
            restEnd = held;
            player.tick();
        }
        // (arrancar lo clavado es un tirón hacia atrás: el arma sigue como la clavó)
        int hits = strike == Strike.PICK_IMPALE ? 1 : strike.impactCount();
        int first = strike.impactTick(0);
        int last = strike.impactTick(hits - 1);
        int wind = Math.max(1, first - 2);
        int follow = Math.min(end - 1, strike == Strike.PICK_IMPALE ? strike.impactTick(1) : last + 2);
        item.pitch.getKeyFrames().clear();
        item.yaw.getKeyFrames().clear();
        item.roll.getKeyFrames().clear();
        Vector3f written = angles(restStart, new Vector3f());
        for (int t = 0; t <= end; t++) {
            // El impacto que toca (entre dos, se pasa de la mano de uno a la del otro)
            int next = 0;
            while (next < hits - 1 && t > strike.impactTick(next)) {
                next++;
            }
            Quaternionf world = blade(strike, along, tip, t, strike.impactTick(next));
            if (next > 0) {
                int before = strike.impactTick(next - 1);
                float k = smooth((t - before - 1.0f) / Math.max(1.0f, strike.impactTick(next) - before - 2.0f));
                world = blade(strike, along, tip, t, before).slerp(world, k);
            }
            Quaternionf turn = new Quaternionf(hand[t]).conjugate().mul(world);
            if (t < wind) {
                turn = new Quaternionf(restStart).slerp(turn, smooth((float) t / wind));
            } else if (t > follow) {
                turn = turn.slerp(restEnd, smooth((float) (t - follow) / (end - follow)));
            }
            written = angles(turn, written);
            key(item.pitch, t, Math.toDegrees(written.x), Ease.LINEAR);
            key(item.yaw, t, Math.toDegrees(written.y), Ease.LINEAR);
            key(item.roll, t, Math.toDegrees(written.z), Ease.LINEAR);
        }
    }

    // Cómo va el arma en el mundo en el tick t, para el golpe que da en "hit"
    private static Quaternionf blade(Strike strike, Vector3f[] along, Vector3f[] tip, int t, int hit) {
        Vector3f f = along[t * 2];
        // El eje del tajo: alrededor de qué gira el brazo al pasar por el impacto
        int from = Math.max(0, hit * 2 - 2);
        int to = Math.min(tip.length - 1, hit * 2 + 1);
        Vector3f axis = new Vector3f(along[hit * 2]).cross(new Vector3f(tip[to]).sub(tip[from]));
        boolean thrust = strike == Strike.SHOVEL_THRUST || strike == Strike.SHAKE_TRIDENT || axis.length() < 1.0f;
        if (thrust) {
            axis.set(1.0f, 0.0f, 0.0f);
        }
        axis.normalize();
        float lag = thrust ? 0.0f : t <= hit - 2 ? WIND_LAG : t == hit - 1 ? BEFORE_LAG : t == hit ? HIT_LAG : t == hit + 1 ? FOLLOW_LEAD * 0.6f : FOLLOW_LEAD;
        Vector3f point = new Quaternionf().rotationAxis(-lag * Mth.DEG_TO_RAD, axis.x, axis.y, axis.z).transform(new Vector3f(f)).normalize();
        // Hacia dónde va el filo: de cara al movimiento y a escuadra con la hoja
        Vector3f edge = new Vector3f(axis).cross(point);
        if (edge.lengthSquared() < 0.01f) {
            edge.set(0.0f, 1.0f, 0.0f).sub(new Vector3f(point).mul(point.y));
        }
        edge.normalize();
        // En el objeto: la punta es +Y, y el filo (la cabeza del hacha) mira a -Z
        Vector3f z = new Vector3f(edge).negate();
        Vector3f x = new Vector3f(point).cross(z);
        Quaternionf q = new Matrix3f(x, point, z).getNormalizedRotation(new Quaternionf());
        return flat(strike) ? q.rotateY(Mth.HALF_PI) : q;
    }

    // (el cuerpo entero: Player Animator lo gira en el mundo; en el modelo, boca abajo, X e Y cambian de signo)
    private static Quaternionf body(KeyframeAnimationPlayer player, float delta) {
        Vec3f r = get(player, "body", TransformType.ROTATION, delta, Vec3f.ZERO);
        return new Quaternionf().rotationZYX(r.getZ(), -r.getY(), -r.getX());
    }

    private static Vec3f get(KeyframeAnimationPlayer player, String part, TransformType type, float delta, Vec3f rest) {
        return player.get3DTransform(part, type, delta, rest);
    }

    private static Quaternionf turn(Vec3f v) {
        return new Quaternionf().rotationZYX(v.getZ(), v.getY(), v.getX());
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    // Los ángulos de ese giro más parecidos a los del tick anterior (el mismo giro se puede escribir de dos maneras)
    private static Vector3f angles(Quaternionf q, Vector3f near) {
        Vector3f one = ArmIk.euler(q.get(new Matrix3f()));
        Vector3f two = new Vector3f(one.x + Mth.PI, Mth.PI - one.y, one.z + Mth.PI);
        for (Vector3f v : new Vector3f[] { one, two }) {
            v.set(unwind(v.x, near.x), unwind(v.y, near.y), unwind(v.z, near.z));
        }
        return one.distanceSquared(near) <= two.distanceSquared(near) ? one : two;
    }

    private static float unwind(float v, float to) {
        return v - Mth.TWO_PI * Math.round((v - to) / Mth.TWO_PI);
    }
}
