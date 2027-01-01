package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Quaternionf;

import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;

// EL COMBATE DESDE ABAJO: cubrirse, bloquear, desviar (parry) y atacar AGACHADO y GATEANDO. Solo cambia lo que se ve: el daño, el alcance y los
// tiempos son los de siempre. Como cada cliente mira la pose del jugador al recibir el golpe, los demás también lo ven.
// - AGACHADO: una rodilla casi en el suelo y la otra pierna delante. La guardia, el bloqueo y el desvío son propios; los ataques conservan sus
//   brazos y se les cambia el cuerpo (crouched), con las piernas calculadas para que los pies no se despeguen del suelo ni lo atraviesen
// - GATEANDO: se apoya en una mano y las rodillas, y con la otra se cubre, desvía o golpea. El resto del cuerpo lo sigue moviendo el gateo de
//   Comfy's Movements (los ejes sin fotogramas dejan pasar lo de debajo)
public final class LowStance {
    enum Mode {
        NONE, CROUCH, CRAWL
    }

    private static final double AB = Taijutsu.ARM_BEND;

    // ---- Agachado (bloques y grados)
    // Lo que Minecraft ya baja al jugador agachado, aparte de la animación
    private static final double SNEAK_DROP = 0.125;
    // Cuánto baja la cadera en total, y cuánto se inclina el cuerpo (negativo = adelante)
    private static final double HIP_DROP = 0.25;
    private static final double LEAN = -14;
    // Media pierna (muslo o espinilla) y media anchura del pie
    private static final double HALF_LEG = 0.375;
    private static final double HALF_FOOT = 0.125;
    // Delante, la espinilla casi vertical; detrás, el muslo casi vertical y la rodilla cerca del suelo
    private static final double FRONT_SHIN = 18;
    private static final double BACK_THIGH = 8;

    // ---- Gateando: lo que inclina el cuerpo el gateo (CrawlAnimator de Comfy's Movements) y cómo deja los brazos apoyados
    private static final double CRAWL_PITCH = 84;
    private static final double[] PLANTED = { -70, 8, 50 };
    // El giro del arma que la alinea con el brazo, la punta al enemigo (con el signo contrario apunta hacia atrás: ver WeaponAnimations)
    private static final double BLADE_FORWARD = -80;

    private static final Map<KeyframeAnimation, KeyframeAnimation> CROUCHED = new IdentityHashMap<>();
    private static final Map<String, KeyframeAnimation> CACHE = new HashMap<>();

    private LowStance() {
    }

    static Mode of(AbstractClientPlayer player) {
        if (player.isVisuallyCrawling()) {
            return Mode.CRAWL;
        }
        return player.isCrouching() && !player.isPassenger() && !player.onClimbable() && !player.isInWater() && !player.getAbilities().flying
                ? Mode.CROUCH : Mode.NONE;
    }

    // La pose para este golpe: los que llevan todo el cuerpo (saltos, picados, barridas) se quedan como están, y las patadas agachado también
    static Mode forStrike(AbstractClientPlayer player, Strike strike) {
        Mode mode = of(player);
        boolean normal = switch (strike.power) {
            case NORMAL, FINISHER, SLASH, HEAVY, STAB, FLURRY -> true;
            // (gateando no se puede dar una patada alta: sale un puñetazo)
            case KICK -> mode == Mode.CRAWL;
            default -> false;
        };
        if (!normal || strike == Strike.SLIDE_KICK) {
            return Mode.NONE;
        }
        return mode == Mode.CROUCH && (WaterCombat.isKick(strike) || !player.onGround()) ? Mode.NONE : mode;
    }

    // Cuánto más abajo sale la estela del golpe (bloques): del hombro de verdad
    static double trailDrop(net.minecraft.world.entity.LivingEntity entity) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return 0.0;
        }
        return switch (of(player)) {
            case CROUCH -> 0.3;
            case CRAWL -> 0.75;
            default -> 0.0;
        };
    }

    // Con qué brazos golpea o se cubre ahora gateando (1 = derecho, 2 = izquierdo; se suman; 0 = ninguno, los dos apoyados). Lo pregunta
    // Comfy's First Person por reflexión: ese brazo deja de verse apoyado en el suelo
    public static int crawlArms(AbstractClientPlayer player) {
        return FistAnimator.crawlArmsOf(player) | ShieldPose.crawlArmOf(player);
    }

    static int bit(boolean leftArm) {
        return leftArm ? 2 : 1;
    }

    private static boolean leftHanded(AbstractClientPlayer player) {
        return player.getMainArm() == HumanoidArm.LEFT;
    }

    private static boolean sword(AbstractClientPlayer player) {
        return Fists.kindOf(player.getMainHandItem()) == Strike.Kind.SWORD;
    }

    // ==== LO QUE PIDEN FistAnimator, FencingClient y ShieldPose

    static KeyframeAnimation guard(AbstractClientPlayer player, Mode mode) {
        boolean left = leftHanded(player);
        boolean sword = sword(player);
        String name = "low_guard_" + mode + sword + left;
        return CACHE.computeIfAbsent(name, k -> mode == Mode.CRAWL ? crawlGuard(k, sword, left) : crouchGuard(k, sword, left));
    }

    // Lo que pasa en un choque (bloqueo, desvío, tambaleo, hojas trabadas), en su versión de abajo
    static KeyframeAnimation clash(AbstractClientPlayer player, KeyframeAnimation standing, Mode mode) {
        // (gateando con el escudo por delante, para el golpe el brazo del escudo)
        int shield = mode == Mode.CRAWL ? ShieldPose.crawlArmOf(player) : 0;
        boolean left = shield == 0 ? leftHanded(player) : shield == bit(true);
        boolean sword = shield == 0 && sword(player);
        String who = "" + sword + left;
        if (standing == BladeAnimations.block()) {
            return CACHE.computeIfAbsent("low_block_" + mode + who, k -> mode == Mode.CRAWL ? crawlBlock(k, sword, left) : crouchBlock(k, sword, left));
        }
        if (standing == BladeAnimations.deflect()) {
            return CACHE.computeIfAbsent("low_deflect_" + mode + who,
                    k -> mode == Mode.CRAWL ? crawlDeflect(k, sword, left) : crouchDeflect(k, sword, left));
        }
        if (mode == Mode.CROUCH) {
            return crouched(standing);
        }
        if (standing.isInfinite()) {
            return guard(player, mode);
        }
        return CACHE.computeIfAbsent("low_flinch_" + who + standing.stopTick, k -> crawlFlinch(k, standing.stopTick, left));
    }

    // Qué brazos quedan en el aire en lo anterior
    static int clashArms(AbstractClientPlayer player) {
        int shield = ShieldPose.crawlArmOf(player);
        return shield == 0 ? bit(leftHanded(player)) : shield;
    }

    static KeyframeAnimation strike(AbstractClientPlayer player, Strike strike, KeyframeAnimation standing, Mode mode) {
        if (mode == Mode.CROUCH) {
            return crouched(standing);
        }
        boolean left = strikesLeft(player, strike);
        return CACHE.computeIfAbsent("crawl_" + strike + left, k -> crawlStrike(k, strike, left));
    }

    // ¿Golpea con el brazo izquierdo? Con arma, el que la lleva (los golpes de escudo, el otro); a puñetazos, el directo y el gancho son de izquierda
    static boolean strikesLeft(AbstractClientPlayer player, Strike strike) {
        if (strike.isShield()) {
            return !leftHanded(player);
        }
        return strike.kind == Strike.Kind.SWORD ? leftHanded(player) : strike == Strike.JAB || strike == Strike.HOOK || strike == Strike.BODY_SHOT;
    }

    static KeyframeAnimation shield(KeyframeAnimation standing, boolean left, Mode mode) {
        if (mode == Mode.CROUCH) {
            return crouched(standing);
        }
        return CACHE.computeIfAbsent("crawl_shield_" + left, k -> SpinAnimations.buildLoop(k, 6, a -> {
            Arm arm = new Arm(left);
            for (int tick = 0; tick <= 6; tick += 3) {
                double shake = tick == 3 ? 2.0 : 0.0;
                arm.at(tick, -74 + shake, -24 + shake, 0, 35, Ease.INOUTSINE);
                key(a.body.roll, tick, lean(left, 3 + shake * 0.3), Ease.INOUTSINE);
            }
            arm.bake(a, 6);
        }));
    }

    static KeyframeAnimation bash(boolean left, Mode mode) {
        if (mode == Mode.CROUCH) {
            return crouched(FistAnimations.bash(left));
        }
        int n = FistAnimations.BASH_LENGTH;
        return CACHE.computeIfAbsent("crawl_bash_" + left, k -> SpinAnimations.build(k, n, false, a -> {
            Arm arm = new Arm(left);
            arm.planted(0);
            arm.at(2, -70, -50, 0, 60, Ease.OUTCUBIC);
            arm.at(5, -88, 55, 0, 10, Ease.OUTQUAD);
            arm.at(8, -84, 62, 0, 14, Ease.INOUTSINE);
            arm.planted(n);
            arm.bake(a, n);
            twist(a, left, 2, 5, n, -10, 14);
        }));
    }

    // ==== AGACHADO

    // Cualquier animación de pie, pasada a la postura agachada: los brazos y el giro son los suyos; la inclinación se modera, la cadera baja y las
    // piernas se calculan tick a tick para que los pies queden apoyados
    static KeyframeAnimation crouched(KeyframeAnimation standing) {
        KeyframeAnimation cached = CROUCHED.get(standing);
        if (cached != null) {
            return cached;
        }
        AnimationBuilder a = standing.mutableCopy();
        int n = standing.endTick;
        double[] pitch = new double[n + 1];
        double[] height = new double[n + 1];
        for (int tick = 0; tick <= n; tick++) {
            pitch[tick] = Math.max(-32, Math.min(2, LEAN + 0.5 * Math.toDegrees(sample(a.body.pitch, tick))));
            height[tick] = Math.max(-0.05, Math.min(0.1, 0.35 * sample(a.body.y, tick)));
        }
        forward(a.rightItem.pitch);
        forward(a.leftItem.pitch);
        clear(a.body.pitch);
        clear(a.body.y);
        clear(a.rightLeg);
        clear(a.leftLeg);
        for (int tick = 0; tick <= n; tick++) {
            hips(a, tick, pitch[tick], height[tick], Ease.LINEAR);
        }
        KeyframeAnimation result = a.build();
        CROUCHED.put(standing, result);
        return result;
    }

    // Algunos golpes llevan el giro del arma al revés y la hoja acaba apuntando hacia atrás: agachado se ve mucho, así que se le da la vuelta
    private static void forward(StateCollection.State item) {
        double most = 0;
        for (KeyFrame frame : item.getKeyFrames()) {
            most = Math.abs(frame.value) > Math.abs(most) ? frame.value : most;
        }
        if (!item.isEnabled() || most <= Math.toRadians(40)) {
            return;
        }
        List<KeyFrame> frames = new java.util.ArrayList<>(item.getKeyFrames());
        clear(item);
        for (KeyFrame frame : frames) {
            item.addKeyFrame(frame.tick, -frame.value, frame.ease);
        }
    }

    // La cadera (rise = cuánto sube respecto a la postura) y las dos piernas, con los pies en el suelo
    private static void hips(AnimationBuilder a, int tick, double pitch, double rise, Ease ease) {
        double drop = HIP_DROP - rise;
        key(a.body.pitch, tick, pitch, ease);
        key(a.body.y, tick, SNEAK_DROP - drop, ease);
        double length = 2 * HALF_LEG - drop;
        // Delante: la espinilla fija y el muslo lo que haga falta
        double shin = Math.toRadians(FRONT_SHIN);
        double thigh = Math.toDegrees(Math.acos(Math.max(0.0, Math.min(1.0,
                (length - HALF_LEG * Math.cos(shin) - HALF_FOOT * Math.sin(shin)) / HALF_LEG))));
        leg(a.leftLeg, tick, pitch, thigh, thigh + FRONT_SHIN, -4, ease);
        // Detrás: el muslo fijo y la espinilla lo que haga falta (se busca partiendo en dos: cuanto más tumbada, más corta la pierna)
        double low = 20;
        double high = 90;
        double rest = length - HALF_LEG * Math.cos(Math.toRadians(BACK_THIGH));
        for (int i = 0; i < 20; i++) {
            double mid = Math.toRadians((low + high) / 2);
            if (HALF_LEG * Math.cos(mid) + HALF_FOOT * Math.sin(mid) > rest) {
                low = Math.toDegrees(mid);
            } else {
                high = Math.toDegrees(mid);
            }
        }
        leg(a.rightLeg, tick, pitch, -BACK_THIGH, high - BACK_THIGH, 6, ease);
    }

    // Una pierna: "forward" = el ángulo del muslo que se ve (hacia delante); a la pieza se le descuenta la inclinación del cuerpo
    private static void leg(StateCollection leg, int tick, double bodyPitch, double forward, double knee, double roll, Ease ease) {
        key(leg.pitch, tick, bodyPitch - forward, ease);
        key(leg.bend, tick, knee, ease);
        key(leg.roll, tick, roll, ease);
        key(leg.yaw, tick, 0, ease);
    }

    private static void arm(StateCollection arm, int tick, double m, double pitch, double yaw, double roll, double elbow, Ease ease) {
        key(arm.pitch, tick, pitch, ease);
        key(arm.yaw, tick, yaw * m, ease);
        key(arm.roll, tick, roll * m, ease);
        key(arm.bend, tick, elbow * AB, ease);
    }

    // Los brazos de la guardia agachado. Con espada: la hoja atravesada delante de la cara y la otra mano sobre la rodilla de delante. A puños: los
    // antebrazos juntos y altos, tapando la cara
    private static void crouchGuardArms(AnimationBuilder a, int tick, boolean sword, double m, Ease ease) {
        var main = m > 0 ? a.rightArm : a.leftArm;
        var other = m > 0 ? a.leftArm : a.rightArm;
        if (sword) {
            arm(main, tick, m, -72, -30, 24, 62, ease);
            arm(other, tick, m, -38, 4, -10, 22, ease);
        } else {
            arm(main, tick, m, -66, -22, 0, 112, ease);
            arm(other, tick, m, -78, 18, 0, 104, ease);
        }
        key(a.body.yaw, tick, (sword ? 14 : -12) * m, ease);
    }

    private static KeyframeAnimation crouchGuard(String name, boolean sword, boolean left) {
        double m = left ? -1.0 : 1.0;
        return SpinAnimations.build(name, 3, true, a -> {
            for (int tick = 0; tick <= 3; tick += 3) {
                crouchGuardArms(a, tick, sword, m, Ease.LINEAR);
                hips(a, tick, LEAN - (sword ? 2 : 8), 0, Ease.LINEAR);
            }
        });
    }

    // Bloquear agachado: la hoja sube a parar el golpe por encima de la cabeza, el golpe lo hunde y vuelve a la guardia
    private static KeyframeAnimation crouchBlock(String name, boolean sword, boolean left) {
        double m = left ? -1.0 : 1.0;
        int n = BladeAnimations.BLOCK_LENGTH;
        return SpinAnimations.build(name, n, false, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            crouchGuardArms(a, 0, sword, m, Ease.OUTCUBIC);
            if (sword) {
                arm(main, 2, m, -118, -38, 30, 44, Ease.OUTQUAD);
                arm(main, 4, m, -104, -40, 26, 68, Ease.INOUTSINE);
                arm(other, 2, m, -52, 2, -26, 30, Ease.OUTQUAD);
                arm(other, 4, m, -34, 2, -30, 18, Ease.INOUTSINE);
            } else {
                arm(main, 2, m, -96, -26, 0, 108, Ease.OUTQUAD);
                arm(main, 4, m, -82, -24, 0, 122, Ease.INOUTSINE);
                arm(other, 2, m, -104, 24, 0, 100, Ease.OUTQUAD);
                arm(other, 4, m, -90, 22, 0, 116, Ease.INOUTSINE);
            }
            key(a.body.yaw, 3, (sword ? 4 : -4) * m, Ease.INOUTSINE);
            hips(a, 0, LEAN - 2, 0, Ease.OUTCUBIC);
            hips(a, 2, LEAN + 8, 0.03, Ease.OUTQUAD);
            hips(a, 4, LEAN - 4, -0.05, Ease.INOUTSINE);
            hips(a, n, LEAN - 2, 0, Ease.LINEAR);
            crouchGuardArms(a, n, sword, m, Ease.LINEAR);
        });
    }

    // El parry agachado: se levanta de golpe desde la rodilla y barre de dentro abajo hacia fuera arriba, llevándose el golpe del enemigo
    private static KeyframeAnimation crouchDeflect(String name, boolean sword, boolean left) {
        double m = left ? -1.0 : 1.0;
        int n = BladeAnimations.DEFLECT_LENGTH;
        return SpinAnimations.build(name, n, false, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            crouchGuardArms(a, 0, sword, m, Ease.OUTCUBIC);
            arm(main, 1, m, -48, -52, 18, 70, Ease.OUTCUBIC);
            arm(main, 3, m, -138, 40, 34, 14, Ease.OUTQUAD);
            arm(main, 7, m, -130, 50, 36, 20, Ease.INOUTSINE);
            arm(other, 3, m, sword ? 18 : -60, 0, -44, sword ? 34 : 100, Ease.OUTQUAD);
            arm(other, 7, m, sword ? 12 : -64, 0, -38, sword ? 38 : 104, Ease.INOUTSINE);
            key(a.body.yaw, 1, 26 * m, Ease.OUTCUBIC);
            key(a.body.yaw, 3, -26 * m, Ease.OUTQUAD);
            key(a.body.yaw, 7, -22 * m, Ease.INOUTSINE);
            hips(a, 0, LEAN - 2, 0, Ease.OUTCUBIC);
            hips(a, 1, LEAN - 8, -0.05, Ease.OUTCUBIC);
            hips(a, 3, LEAN + 12, 0.12, Ease.OUTQUAD);
            hips(a, 7, LEAN + 8, 0.09, Ease.INOUTSINE);
            hips(a, n, LEAN - 2, 0, Ease.LINEAR);
            crouchGuardArms(a, n, sword, m, Ease.LINEAR);
        });
    }

    // ==== GATEANDO

    // Un brazo descrito como SE VE en el mundo (pitch 0 = colgando, -90 = recto al frente; yaw y roll positivos = hacia fuera). El cuerpo va casi
    // tumbado y el brazo va pegado a él, así que "bake" deshace la inclinación del cuerpo en cada tick. Entre dos poses se va por el arco más corto
    private static final class Arm {
        private final boolean left;
        private final java.util.TreeMap<Integer, Quaternionf> turns = new java.util.TreeMap<>();
        private final java.util.TreeMap<Integer, Double> elbows = new java.util.TreeMap<>();
        private final Map<Integer, Ease> eases = new HashMap<>();

        Arm(boolean left) {
            this.left = left;
        }

        // Los fotogramas van en orden; "ease" es cómo se sale de esta pose hacia la siguiente
        void at(int tick, double pitch, double yaw, double roll, double elbow, Ease ease) {
            put(tick, new Quaternionf().rotationX((float) -Math.toRadians(CRAWL_PITCH)).mul(turn(pitch, yaw, roll)), elbow, ease);
        }

        // Apoyado en el suelo, como lo deja el gateo
        void planted(int tick) {
            put(tick, turn(PLANTED[0], PLANTED[1], 0), PLANTED[2], Ease.OUTCUBIC);
        }

        private void put(int tick, Quaternionf turn, double elbow, Ease ease) {
            turns.put(tick, turn);
            elbows.put(tick, elbow);
            eases.put(tick, ease);
        }

        private Quaternionf turn(double pitch, double yaw, double roll) {
            double m = left ? -1.0 : 1.0;
            return new Quaternionf().rotationZYX((float) Math.toRadians(roll * m), (float) Math.toRadians(yaw * m), (float) Math.toRadians(pitch));
        }

        void bake(AnimationBuilder a, int length) {
            StateCollection arm = left ? a.leftArm : a.rightArm;
            double[] last = null;
            for (int tick = 0; tick <= length; tick++) {
                int from = turns.floorKey(tick);
                Integer to = turns.higherKey(tick);
                float t = to == null ? 0.0f : eases.get(from).invoke((float) (tick - from) / (to - from));
                Quaternionf q = new Quaternionf(turns.get(from));
                double elbow = elbows.get(from);
                if (to != null) {
                    q.slerp(turns.get(to), t);
                    elbow += (elbows.get(to) - elbow) * t;
                }
                double[] e = near(euler(q), last);
                last = e;
                key(arm.pitch, tick, e[0], Ease.LINEAR);
                key(arm.yaw, tick, e[1], Ease.LINEAR);
                key(arm.roll, tick, e[2], Ease.LINEAR);
                key(arm.bend, tick, elbow * AB, Ease.LINEAR);
            }
        }
    }

    // Los ángulos (grados) que, puestos en orden Z, Y, X, dan ese giro (getEulerAnglesZYX de JOML falla con giros grandes)
    private static double[] euler(Quaternionf q) {
        Matrix3f r = q.get(new Matrix3f());
        return new double[] { Math.toDegrees(Math.atan2(r.m12, r.m22)), Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, -r.m02)))),
                Math.toDegrees(Math.atan2(r.m01, r.m00)) };
    }

    // El mismo giro se puede escribir de varias maneras: la más parecida a la del tick anterior, para que no dé vueltas entre dos fotogramas
    private static double[] near(double[] e, double[] last) {
        double[] ref = last == null ? new double[] { -90, 0, 0 } : last;
        double[] other = { e[0] + 180, 180 - e[1], e[2] + 180 };
        double best = 0;
        double alt = 0;
        for (int i = 0; i < 3; i++) {
            e[i] = ref[i] + net.minecraft.util.Mth.wrapDegrees(e[i] - ref[i]);
            other[i] = ref[i] + net.minecraft.util.Mth.wrapDegrees(other[i] - ref[i]);
            best += Math.abs(e[i] - ref[i]);
            alt += Math.abs(other[i] - ref[i]);
        }
        return alt < best ? other : e;
    }

    // El peso pasa al brazo que se queda apoyado
    private static double lean(boolean leftArm, double degrees) {
        return leftArm ? degrees : -degrees;
    }

    // Los hombros acompañan el golpe: se cargan a un lado y giran con él (grados; positivo = hacia el lado del brazo que golpea)
    private static void twist(AnimationBuilder a, boolean left, int wind, int impact, int end, double load, double hit) {
        double s = left ? 1.0 : -1.0;
        key(a.body.yaw, 0, 0, Ease.OUTCUBIC);
        key(a.body.yaw, wind, load * s, Ease.INQUAD);
        key(a.body.yaw, impact, hit * s, Ease.OUTQUAD);
        key(a.body.yaw, end, 0, Ease.LINEAR);
        key(a.body.roll, 0, 0, Ease.OUTCUBIC);
        key(a.body.roll, impact, lean(left, 5), Ease.INOUTSINE);
        key(a.body.roll, end, 0, Ease.LINEAR);
    }

    private static void blade(AnimationBuilder a, boolean left, int tick, double pitch, Ease ease) {
        key(left ? a.leftItem.pitch : a.rightItem.pitch, tick, pitch, ease);
    }

    // La guardia gateando: con espada, el brazo adelantado y la hoja cruzada delante de la cabeza; a puños, el antebrazo delante de la cara
    private static void crawlGuardArm(Arm arm, int tick, boolean sword, Ease ease) {
        if (sword) {
            arm.at(tick, -72, -12, 22, 48, ease);
        } else {
            arm.at(tick, -66, -30, 0, 96, ease);
        }
    }

    private static KeyframeAnimation crawlGuard(String name, boolean sword, boolean left) {
        return SpinAnimations.build(name, 3, true, a -> {
            Arm arm = new Arm(left);
            crawlGuardArm(arm, 0, sword, Ease.LINEAR);
            arm.bake(a, 3);
            key(a.body.roll, 0, lean(left, 4), Ease.LINEAR);
            key(a.body.roll, 3, lean(left, 4), Ease.LINEAR);
        });
    }

    private static KeyframeAnimation crawlBlock(String name, boolean sword, boolean left) {
        int n = BladeAnimations.BLOCK_LENGTH;
        return SpinAnimations.build(name, n, false, a -> {
            Arm arm = new Arm(left);
            crawlGuardArm(arm, 0, sword, Ease.OUTCUBIC);
            arm.at(2, sword ? -104 : -92, -22, sword ? 30 : 0, sword ? 34 : 88, Ease.OUTQUAD);
            arm.at(4, sword ? -84 : -72, -28, sword ? 24 : 0, sword ? 66 : 112, Ease.INOUTSINE);
            crawlGuardArm(arm, n, sword, Ease.LINEAR);
            arm.bake(a, n);
            key(a.body.roll, 0, lean(left, 4), Ease.OUTCUBIC);
            key(a.body.roll, 3, lean(left, 10), Ease.INOUTSINE);
            key(a.body.roll, n, lean(left, 4), Ease.LINEAR);
        });
    }

    // El parry gateando: el brazo barre de dentro hacia fuera y arriba, y los hombros giran con él
    private static KeyframeAnimation crawlDeflect(String name, boolean sword, boolean left) {
        int n = BladeAnimations.DEFLECT_LENGTH;
        return SpinAnimations.build(name, n, false, a -> {
            Arm arm = new Arm(left);
            crawlGuardArm(arm, 0, sword, Ease.OUTCUBIC);
            arm.at(1, -66, -46, 10, 70, Ease.OUTCUBIC);
            arm.at(3, -112, 52, 20, 8, Ease.OUTQUAD);
            arm.at(7, -106, 60, 22, 16, Ease.INOUTSINE);
            crawlGuardArm(arm, n, sword, Ease.LINEAR);
            arm.bake(a, n);
            twist(a, left, 1, 3, n, -10, 16);
        });
    }

    // Parado o desequilibrado gateando: el brazo sale rebotado hacia fuera y vuelve al suelo
    private static KeyframeAnimation crawlFlinch(String name, int length, boolean left) {
        int n = Math.max(6, length);
        return SpinAnimations.build(name, n, false, a -> {
            Arm arm = new Arm(left);
            arm.at(0, -80, -5, 0, 20, Ease.OUTCUBIC);
            arm.at(2, -100, 58, 10, 40, Ease.OUTQUAD);
            arm.at(n / 2, -70, 50, 10, 50, Ease.INOUTSINE);
            arm.planted(n);
            arm.bake(a, n);
            twist(a, left, 1, 2, n, 4, 14);
        });
    }

    private enum Shape {
        THRUST, SWEEP_IN, SWEEP_OUT, CHOP, RISE
    }

    // Qué movimiento le toca a cada golpe, para que la estela y lo que se ve vayan parecidos
    private static Shape shapeOf(Strike strike) {
        String name = strike.name();
        if (strike.isShield()) {
            return Shape.SWEEP_OUT;
        }
        if (name.contains("UPPER") || name.contains("RISING") || name.contains("RISE") || name.contains("SKY") || name.contains("SCOOP")
                || strike == Strike.GUARD_BREAKER || strike == Strike.RISING_KICK) {
            return Shape.RISE;
        }
        if (strike.kind != Strike.Kind.SWORD) {
            return name.contains("HOOK") || name.contains("ELBOW") || name.contains("HOUSE") || strike.isLegSweep() ? Shape.SWEEP_IN
                    : name.contains("HAMMER") || name.contains("STOMP") || name.contains("POUND") ? Shape.CHOP : Shape.THRUST;
        }
        if (strike.power == Strike.Power.STAB || strike.power == Strike.Power.FLURRY || strike == Strike.RIPOSTE || strike == Strike.POMMEL_STRIKE
                || strike == Strike.HAFT_BASH) {
            return Shape.THRUST;
        }
        if (name.endsWith("_L") || name.endsWith("_BACK") || name.endsWith("_OUT") || strike == Strike.TWO_HAND_SWEEP || strike == Strike.LOW_CUT
                || strike == Strike.DASH_SLASH) {
            return Shape.SWEEP_OUT;
        }
        return strike.wide && strike != Strike.GROUND_SLASH ? Shape.SWEEP_IN : Shape.CHOP;
    }

    private static KeyframeAnimation crawlStrike(String name, Strike strike, boolean left) {
        int end = strike.length;
        boolean fist = strike.kind != Strike.Kind.SWORD;
        boolean blade = !fist && !strike.isShield();
        Shape first = shapeOf(strike);
        double m = left ? -1.0 : 1.0;
        return SpinAnimations.build(name, end, false, a -> {
            Arm arm = new Arm(left);
            arm.planted(0);
            if (blade) {
                blade(a, left, 0, 0, Ease.OUTQUAD);
            }
            int before = 0;
            for (int i = 0; i < strike.impactCount(); i++) {
                int hit = Math.max(before + 1, strike.impactTick(i));
                int wind = i == 0 ? Math.max(1, hit - 2) : (before + hit + 1) / 2;
                // (en los golpes de varios tajos, el siguiente vuelve por donde vino)
                Shape shape = i % 2 == 0 ? first : first == Shape.SWEEP_IN ? Shape.SWEEP_OUT : first == Shape.SWEEP_OUT ? Shape.SWEEP_IN : first;
                // (la ráfaga: cada estocada a su lado; impactAngle va hacia la izquierda)
                double aside = -0.5 * strike.impactAngle(i) * m;
                if (wind > before && wind < hit) {
                    wind(arm, shape, wind, aside, fist);
                }
                hit(arm, shape, hit, aside, fist);
                if (blade) {
                    if (wind > before && wind < hit) {
                        blade(a, left, wind, shape == Shape.CHOP ? 0 : BLADE_FORWARD * 0.6, Ease.INQUAD);
                    }
                    blade(a, left, hit, BLADE_FORWARD, Ease.OUTQUAD);
                }
                before = hit;
            }
            int follow = Math.min(end - 2, before + 2);
            if (follow > before) {
                follow(arm, first, follow, fist);
                if (blade) {
                    blade(a, left, follow, BLADE_FORWARD, Ease.INOUTSINE);
                }
            }
            if (blade) {
                blade(a, left, end, 0, Ease.LINEAR);
            }
            arm.planted(end);
            arm.bake(a, end);
            int impact = Math.max(2, strike.impactTick(0));
            boolean out = first == Shape.SWEEP_OUT;
            twist(a, left, Math.max(1, impact - 2), impact, end, out ? -10 : 9, out ? 12 : -12);
        });
    }

    private static void wind(Arm arm, Shape shape, int tick, double aside, boolean fist) {
        switch (shape) {
            case THRUST -> arm.at(tick, -58, 12 + aside, 0, 105, Ease.INQUAD);
            case SWEEP_IN -> arm.at(tick, -78, 64, 0, fist ? 60 : 34, Ease.INQUAD);
            case SWEEP_OUT -> arm.at(tick, -76, -52, 0, 70, Ease.INQUAD);
            case CHOP -> arm.at(tick, -148, 6, 0, 55, Ease.INQUAD);
            case RISE -> arm.at(tick, -40, 26, 0, fist ? 90 : 45, Ease.INQUAD);
        }
    }

    private static void hit(Arm arm, Shape shape, int tick, double aside, boolean fist) {
        switch (shape) {
            case THRUST -> arm.at(tick, -89, -4 + aside, 0, 2, Ease.OUTQUAD);
            case SWEEP_IN -> arm.at(tick, -86, -4, 0, fist ? 62 : 6, Ease.OUTQUAD);
            case SWEEP_OUT -> arm.at(tick, -86, 6, 0, 12, Ease.OUTQUAD);
            case CHOP -> arm.at(tick, -84, -4, 0, 6, Ease.OUTQUAD);
            case RISE -> arm.at(tick, -108, -6, 0, fist ? 46 : 8, Ease.OUTQUAD);
        }
    }

    private static void follow(Arm arm, Shape shape, int tick, boolean fist) {
        switch (shape) {
            case THRUST -> arm.at(tick, -86, -4, 0, 10, Ease.INOUTSINE);
            case SWEEP_IN -> arm.at(tick, -80, -50, 0, fist ? 70 : 26, Ease.INOUTSINE);
            case SWEEP_OUT -> arm.at(tick, -82, 60, 0, 10, Ease.INOUTSINE);
            case CHOP -> arm.at(tick, -74, -8, 0, 8, Ease.INOUTSINE);
            case RISE -> arm.at(tick, -132, -16, 0, fist ? 40 : 16, Ease.INOUTSINE);
        }
    }

    // ==== Herramientas sobre los fotogramas clave

    // El valor de un eje en un tick, en línea recta entre sus fotogramas (en las unidades de Player Animator: radianes o bloques)
    private static double sample(StateCollection.State axis, int tick) {
        List<KeyFrame> frames = axis.getKeyFrames();
        if (!axis.isEnabled() || frames.isEmpty()) {
            return 0.0;
        }
        KeyFrame before = frames.get(0);
        for (KeyFrame frame : frames) {
            if (frame.tick > tick) {
                return frame.tick <= before.tick ? before.value
                        : before.value + (frame.value - before.value) * Math.max(0, tick - before.tick) / (double) (frame.tick - before.tick);
            }
            before = frame;
        }
        return before.value;
    }

    private static void clear(StateCollection.State axis) {
        axis.getKeyFrames().clear();
    }

    private static void clear(StateCollection part) {
        for (StateCollection.State axis : new StateCollection.State[] { part.pitch, part.yaw, part.roll, part.bend }) {
            clear(axis);
        }
    }
}
