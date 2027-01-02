package com.comfyghoster.comfyscombat.client;

import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.StabAim;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.StrikeShape;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// EL BRAZO APUNTA AL ENEMIGO en las estocadas (StabAim dice a cuál). La animación pincha hacia el frente; aquí, encima de ella, se gira lo que falte para
// que la punta vaya a él: una parte la pone el torso y el resto los dos brazos juntos (así el arma no se suelta de las manos). En las que pinchan varias
// veces, entre pinchazo y pinchazo se pasa de un enemigo al siguiente. También en primera persona, contando desde la mirada
final class StabGuide {
    // Lo que se gira como mucho (grados)
    private static final double MAX_YAW = 80.0;
    private static final double MAX_PITCH = 42.0;
    // Lo que pone el torso del giro a un lado
    private static final double SHOULDER_SIDE = 0.34;
    private static final double TRIDENT_SIDE = -0.28;
    private static final double BODY_SHARE = 0.55;

    private static final class Guide {
        Strike strike;
        int hint;
        double start;
        // El enemigo de cada pinchazo (se elige al llegarle el turno; 0 = aún no, -1 = nadie)
        int[] targets;
    }

    private static final Map<AbstractClientPlayer, Guide> ACTIVE = ByIdentity.map();

    private StabGuide() {
    }

    // Empieza un golpe. Devuelve si es una estocada con alguien a quien apuntar (la ráfaga, entonces, no sale en abanico)
    static boolean begin(AbstractClientPlayer player, Strike strike, int hint) {
        if (!StabAim.directed(strike)) {
            ACTIVE.remove(player);
            return false;
        }
        Guide guide = new Guide();
        guide.strike = strike;
        guide.hint = hint;
        guide.start = HitStop.localTime(player.getId(), FxClock.now());
        guide.targets = new int[strike.impactCount()];
        ACTIVE.put(player, guide);
        return target(player, 0) != null;
    }

    // ¿Está dando una estocada dirigida? (la puntería de siempre de los golpes rectos, entonces, no se suma)
    static boolean isGuiding(AbstractClientPlayer player, Strike strike) {
        Guide guide = ACTIVE.get(player);
        return guide != null && guide.strike == strike;
    }

    // (pruebas) Ticks que lleva la estocada
    static double elapsed(AbstractClientPlayer player) {
        Guide guide = ACTIVE.get(player);
        return guide == null ? -1.0 : HitStop.localTime(player.getId(), FxClock.now()) - guide.start;
    }

    // El enemigo del pinchazo "index", o null
    static LivingEntity target(AbstractClientPlayer player, int index) {
        Guide guide = ACTIVE.get(player);
        if (guide == null || index < 0 || index >= guide.targets.length) {
            return null;
        }
        if (guide.targets[index] == 0) {
            LivingEntity found = StabAim.target(player, guide.strike, index, guide.hint);
            guide.targets[index] = found == null ? -1 : found.getId();
        }
        return guide.targets[index] > 0 && player.level().getEntity(guide.targets[index]) instanceof LivingEntity living ? living : null;
    }

    // El punto del enemigo al que va la punta
    static Vec3 point(Strike strike, LivingEntity target, float partialTick) {
        return target.getPosition(partialTick).add(0.0, target.getBbHeight() * StabAim.heightOn(strike), 0.0);
    }

    // ---- Hacia dónde pincha la animación sola: {grados a la izquierda, grados hacia arriba}
    private static double[] animated(Strike strike, int index) {
        return switch (strike) {
            case TIDE_STAB_LOW -> new double[] { 0.0, -18.0 };
            case TIDE_STAB_HIGH -> new double[] { 0.0, 27.0 };
            case TIDE_STAB_DOUBLE -> new double[] { index == 0 ? 6.0 : -4.0, 0.0 };
            default -> new double[] { 0.0, 0.0 };
        };
    }

    // Lo que hay que girar para el pinchazo "index": {izquierda, arriba}
    private static double[] turnFor(AbstractClientPlayer player, Guide guide, int index, float partialTick, boolean firstPerson) {
        LivingEntity target = target(player, index);
        if (target == null) {
            return new double[] { 0.0, 0.0 };
        }
        Vec3 to = point(guide.strike, target, partialTick).subtract(player.getPosition(partialTick).add(0.0, StrikeShape.SHOULDER, 0.0));
        double yaw = Math.toDegrees(Math.atan2(-to.x, to.z));
        // (el brazo sale del hombro, a un lado: se cierra lo justo para que sea la punta la que llegue a él)
        // (con el tridente va de perfil: la mano ya queda delante del pecho, algo pasada al otro lado)
        double side = guide.strike.isTide() ? TRIDENT_SIDE : SHOULDER_SIDE;
        double shoulder = Math.toDegrees(Math.asin(Mth.clamp(side / Math.max(0.8, to.horizontalDistance()), -0.5, 0.5)));
        yaw -= player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -shoulder : shoulder;
        double facing = firstPerson ? player.getViewYRot(partialTick) : Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        double up = Math.toDegrees(Math.atan2(to.y, Math.max(0.6, to.horizontalDistance())));
        // (en primera persona los brazos ya suben y bajan con la mirada)
        double lifted = firstPerson ? -player.getViewXRot(partialTick) : 0.0;
        double[] own = animated(guide.strike, index);
        return new double[] { Mth.clamp(Mth.wrapDegrees(facing - yaw), -MAX_YAW, MAX_YAW) - own[0],
                Mth.clamp(up - lifted, -MAX_PITCH, MAX_PITCH) - own[1] };
    }

    // Lo que hay que girar AHORA, pasando suavemente de un pinchazo al siguiente. null = nada
    private static double[] turn(AbstractClientPlayer player, float partialTick, boolean firstPerson) {
        Guide guide = ACTIVE.get(player);
        if (guide == null || FistAnimator.strikeOf(player) != guide.strike) {
            return null;
        }
        Strike strike = guide.strike;
        double t = HitStop.localTime(player.getId(), FxClock.now()) - guide.start;
        int last = strike.impactCount() - 1;
        int next = 0;
        while (next < last && strike.impactTick(next) < t) {
            next++;
        }
        double to = strike.impactTick(next);
        double[] aim = turnFor(player, guide, next, partialTick, firstPerson);
        if (t > to) {
            // (tras el último: aguanta un instante clavado y vuelve)
            double back = smooth((t - to - 1.5) / Math.max(1.0, strike.length - to - 1.5));
            return new double[] { aim[0] * (1.0 - back), aim[1] * (1.0 - back) };
        }
        double from = next == 0 ? 0.0 : strike.impactTick(next - 1);
        double[] before = next == 0 ? new double[2] : turnFor(player, guide, next - 1, partialTick, firstPerson);
        double k = smooth((t - from) / Math.max(0.5, (to - from) * 0.55));
        return new double[] { Mth.lerp(k, before[0], aim[0]), Mth.lerp(k, before[1], aim[1]) };
    }

    private static double smooth(double x) {
        x = Mth.clamp(x, 0.0, 1.0);
        return x * x * (3.0 - 2.0 * x);
    }

    // ================================================================================================================ El giro, sobre la animación
    static final class Modifier extends AbstractModifier {
        private final AbstractClientPlayer player;

        Modifier(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String part, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(part, type, tickDelta, value0);
            boolean arm = part.equals("rightArm") || part.equals("leftArm");
            boolean turns = type == TransformType.ROTATION && (arm || part.equals("body") || part.equals("head")) || type == TransformType.POSITION && arm;
            if (!turns || !ACTIVE.containsKey(player)) {
                return value;
            }
            double[] turn = turn(player, tickDelta, FirstPersonMode.isFirstPersonPass());
            if (turn == null) {
                return value;
            }
            float torso = (float) Math.toRadians(turn[0] * BODY_SHARE);
            if (part.equals("body")) {
                return new Vec3f(value.getX(), value.getY() + torso, value.getZ());
            }
            if (part.equals("head")) {
                // (la cabeza no gira con el torso: sigue mirando adonde miraba)
                return new Vec3f(value.getX(), value.getY() + torso, value.getZ());
            }
            // Los dos brazos, como una sola pieza alrededor del cuello: del cuerpo de la animación al mundo, el giro, y de vuelta al cuerpo ya girado
            Vec3f body = super.get3DTransform("body", TransformType.ROTATION, tickDelta, Vec3f.ZERO);
            Quaternionf before = new Quaternionf().rotationZYX(body.getZ(), -body.getY(), -body.getX());
            Quaternionf after = new Quaternionf().rotationZYX(body.getZ(), -body.getY() - torso, -body.getX());
            Quaternionf world = new Quaternionf().rotationY((float) Math.toRadians(-turn[0])).rotateX((float) Math.toRadians(-turn[1]));
            Quaternionf q = after.conjugate().mul(world).mul(before);
            if (type == TransformType.POSITION) {
                Vector3f moved = q.transform(new Vector3f(value.getX(), value.getY(), value.getZ()));
                return new Vec3f(moved.x, moved.y, moved.z);
            }
            q.mul(new Quaternionf().rotationZYX(value.getZ(), value.getY(), value.getX()));
            Vector3f angles = TideRig.near(ArmIk.euler(q.get(new Matrix3f())), new Vector3f(value.getX(), value.getY(), value.getZ()));
            return new Vec3f(angles.x, angles.y, angles.z);
        }
    }
}
