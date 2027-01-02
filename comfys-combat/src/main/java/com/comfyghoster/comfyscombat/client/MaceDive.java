package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.FistController.airFinal;
import static com.comfyghoster.comfyscombat.client.FistController.airLocked;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;
import com.comfyghoster.comfyscombat.FistTargets;
import com.comfyghoster.comfyscombat.MaceBounce;
import com.comfyghoster.comfyscombat.Weapons;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El mazazo en picado: en el aire, mirando hacia abajo (plungeAngle), el clic alza el mazo por encima de la cabeza; se sigue cayendo y
// dirigiendo con las teclas, y al llegar a un enemigo el mazo cae solo sobre él. El golpe es el aplastante de Minecraft (más daño cuanto más
// alto se cae) y, si acierta, el servidor (MaceBounce) manda el rebote: hacia arriba, con el mortal hacia atrás. Sin encantamientos.
// Si no hay nadie debajo, cae cada vez más deprisa hasta el suelo y el mazo lo golpea, sin rebote (y la caída duele como siempre). Vale desde
// cualquier altura, también en un salto normal; una vez lanzado, cae hasta el final aunque se deje de mirar abajo.
// DESDE MUY ALTO (maceDiveCushion): se va poniendo cabeza abajo, con el mazo por delante y las piernas al aire. Si le da tiempo a acabar de
// girarse antes de llegar (unos 11 bloques desde el clic), el mazo amortigua la caída entera: sin daño (MaceBounce.onFall), los bloques saltan
// y se queda un momento aturdido. Si no le da tiempo, es el golpe de siempre y la caída duele
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class MaceDive {
    private static final double RADIUS = 0.6;
    // El mazo empieza a bajar estos ticks antes de llegar, para que el golpe coincida con el contacto
    private static final int SWING_TICKS = 3;
    private static final double MAX_DEPTH = 2.2;
    // Hasta dónde busca a quién dirigirse (bloques, además de lo que mide) y lo deprisa que se desvía
    private static final double STEER_RADIUS = 2.5;
    private static final double STEER_DEPTH = 10.0;
    private static final double STEER_SPEED = 0.4;
    private static final int MAX_TICKS = 200;
    private static final int HIT_LENGTH = 12;
    // Sin nadie debajo: se deja ver el mazo alzándose estos ticks y luego cae acelerando (bloques por tick, cada tick) hasta esta velocidad
    private static final int RAISE_TICKS = 4;
    private static final double SINK = 0.22;
    private static final double SINK_SPEED = 1.2;
    // El golpe contra el suelo: lo que dura el gesto y los ticks sin poder andar ni saltar (el mazo pesa)
    private static final int LAND_LENGTH = 15;
    private static final int LAND_LOCK = 5;
    // Lo que se espera el rebote del servidor tras golpear
    private static final int BOUNCE_WAIT = 40;
    // Solo empieza a ponerse cabeza abajo si le quedan al menos estos bloques hasta el suelo (en un salto normal, no)
    private static final double TURN_DEPTH = 6.0;
    // Al amortiguar: los ticks aturdido clavado sobre el mazo (y los de una caída enorme) y lo que tarda luego en levantarse
    private static final int CUSHION_STUN = 24;
    private static final int CUSHION_STUN_GREAT = 34;
    private static final int CUSHION_RISE = 9;

    private static boolean active;
    private static boolean swinging;
    private static long ticks;
    private static int bounces;
    private static long startedAt;
    private static long hitAt = Long.MIN_VALUE / 2;
    private static long lockUntil;
    // Cuándo empezó a ponerse cabeza abajo (-1 = no), desde qué altura cae y hasta cuándo sigue aturdido
    private static long turnedAt = -1;
    private static double startY;
    private static long stunUntil;

    private static final Map<Boolean, KeyframeAnimation> AIR = new HashMap<>();
    private static final Map<Boolean, KeyframeAnimation> HIT = new HashMap<>();
    private static final Map<Boolean, KeyframeAnimation> LAND = new HashMap<>();
    private static final Map<Boolean, KeyframeAnimation> TURN = new HashMap<>();
    private static final Map<Integer, KeyframeAnimation> CUSHION = new HashMap<>();
    // Quién está cabeza abajo y desde qué tick (para la primera persona)
    private static final Map<AbstractClientPlayer, Long> TURNED = ByIdentity.map();

    private MaceDive() {
    }

    static boolean isActive() {
        return active;
    }

    // Cayendo, o aturdido en el suelo tras amortiguar la caída: ni golpes, ni cargas, ni alzar el mazo
    static boolean isBusy() {
        return active || ticks < stunUntil;
    }

    // ¿Este clic es un mazazo en picado? En el aire y mirando abajo, desde cualquier altura
    static boolean wants(LocalPlayer player) {
        return Config.MACE_DIVE.get() && !active && !player.onGround() && player.getXRot() >= Config.PLUNGE_DEGREES.get() && canKeep(player);
    }

    // ¿Hay al menos estos bloques de aire debajo?
    private static boolean highAbove(LocalPlayer player, double depth) {
        return player.level().noCollision(player, player.getBoundingBox().expandTowards(0.0, -depth, 0.0));
    }

    // ¿Llega al suelo en lo que tarda en bajar el mazo?
    private static boolean groundNear(LocalPlayer player, double speed) {
        AABB box = player.getBoundingBox().expandTowards(0.0, -speed * SWING_TICKS, 0.0);
        return !player.level().noCollision(player, box);
    }

    private static boolean canKeep(LocalPlayer player) {
        return Weapons.isMaceWeapon(player.getMainHandItem()) && player.isAlive() && !player.isInWater() && !player.isSwimming()
                && !player.onClimbable() && !player.isPassenger() && !player.isFallFlying() && !player.getAbilities().flying
                && !player.isSleeping() && !MovementsCompat.isBusyInAir() && !MaceThrowClient.isRaised()
                && !com.comfyghoster.comfyscombat.Downed.isDowned(player);
    }

    static void start(LocalPlayer player) {
        AirMoves.dropCombo();
        active = true;
        swinging = false;
        startedAt = ticks;
        turnedAt = -1;
        startY = player.getY();
        playAir(player);
        StrikeVoice.play();
        send(FistAction.MACE_DIVE);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            active = false;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        if (player.onGround() || player.isInWater() || player.onClimbable()) {
            bounces = 0;
        }
        // Con Ráfaga de viento no llega el rebote del servidor: lo da el encantamiento, y también cuenta
        if (ticks - hitAt <= BOUNCE_WAIT && player.getDeltaMovement().y > 0.3) {
            hitAt = Long.MIN_VALUE / 2;
            countBounce();
            // (si ya se había vuelto a alzar el mazo, sigue; salvo que ese fuera el último rebote)
            if (!active || airLocked) {
                active = false;
                FistAnimator.stop(player);
            }
        }
        if (!active) {
            return;
        }
        if (!canKeep(player) || ticks - startedAt > MAX_TICKS) {
            active = false;
            FistAnimator.stop(player);
            send(FistAction.GUARD_STOP);
            return;
        }
        if (player.onGround()) {
            active = false;
            if (turnedAt >= 0 && ticks - turnedAt >= MaceBounce.TURN_TICKS) {
                boolean great = startY - player.getY() >= MaceBounce.GREAT_FALL;
                stunUntil = ticks + (great ? CUSHION_STUN_GREAT : CUSHION_STUN);
                lockUntil = stunUntil;
                player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
                player.setSprinting(false);
                playCushion(player, great);
            } else {
                lockUntil = ticks + LAND_LOCK;
                playLand(player);
            }
            send(FistAction.MACE_DIVE_LAND);
            return;
        }
        if (turnedAt < 0 && !swinging && ticks - startedAt >= RAISE_TICKS && Config.MACE_DIVE_CUSHION.get() && highAbove(player, TURN_DEPTH)) {
            turnedAt = ticks;
            playTurn(player);
            send(FistAction.MACE_DIVE_TURN);
        }
        if (ticks - startedAt >= RAISE_TICKS && MaceBounce.below(player, STEER_RADIUS, STEER_DEPTH).isEmpty()) {
            Vec3 motion = player.getDeltaMovement();
            if (motion.y > -SINK_SPEED) {
                player.setDeltaMovement(motion.x, Math.max(-SINK_SPEED, Math.min(motion.y, 0.0) - SINK), motion.z);
            }
        }
        double speed = Math.max(0.0, -player.getDeltaMovement().y);
        if (speed <= 0.0) {
            return;
        }
        steer(player);
        // (cabeza abajo el mazo ya va por delante: no hay que bajarlo)
        if (turnedAt < 0 && !swinging && (groundNear(player, speed) || !below(player, 0.4 + speed * SWING_TICKS).isEmpty())) {
            swinging = true;
            playHit(player);
            send(FistAction.MACE_DIVE_SWING);
        }
        if (player.fallDistance > MaceBounce.MIN_FALL && !below(player, Math.min(MAX_DEPTH, 0.3 + speed)).isEmpty()) {
            active = false;
            hitAt = ticks;
            // (con Ráfaga de viento no llega el rebote, que la pondría a cero)
            player.resetFallDistance();
            if (turnedAt >= 0) {
                playHit(player, 3);
                send(FistAction.MACE_DIVE_SWING);
            }
            send(FistAction.MACE_DIVE_HIT);
        }
    }

    // Recién golpeado el suelo no se anda ni se salta
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (ticks < lockUntil) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().jumping = false;
        }
    }

    // Tira con suavidad hacia el enemigo más cercano de debajo (el golpe anterior suele apartarlo y en el aire casi no se corrige el rumbo)
    private static void steer(LocalPlayer player) {
        List<LivingEntity> near = MaceBounce.below(player, STEER_RADIUS, STEER_DEPTH);
        if (near.isEmpty()) {
            return;
        }
        Vec3 to = near.get(0).position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
        double distance = to.length();
        if (distance < 0.05) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        Vec3 wanted = to.scale(Math.min(STEER_SPEED, distance * 0.35) / distance);
        player.setDeltaMovement(Mth.lerp(0.35, motion.x, wanted.x), motion.y, Mth.lerp(0.35, motion.z, wanted.z));
    }

    private static List<LivingEntity> below(LocalPlayer player, double depth) {
        return MaceBounce.below(player, RADIUS, depth);
    }

    // ¿El rebote que llega es el del mazo? (AirMoves.onBounce)
    static boolean takeBounce() {
        boolean mine = ticks - hitAt <= BOUNCE_WAIT;
        hitAt = Long.MIN_VALUE / 2;
        if (mine) {
            countBounce();
        }
        return mine;
    }

    // Tras el último rebote seguido: no se ataca más hasta tocar el suelo y el personaje parpadea (AirLockBlink)
    private static void countBounce() {
        if (++bounces >= Config.MACE_DIVE_MAX_BOUNCES.get()) {
            airLocked = true;
            airFinal = true;
        }
    }

    private static void send(FistAction action) {
        PacketDistributor.sendToServer(new FistPayload(action.ordinal(), 0, 0, -1));
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        active = false;
        swinging = false;
        bounces = 0;
        hitAt = Long.MIN_VALUE / 2;
        lockUntil = 0;
        stunUntil = 0;
        turnedAt = -1;
        TURNED.clear();
    }

    // ================================================================================================================
    // Las animaciones (la misma en primera persona, que copia los brazos)
    static void playAir(AbstractClientPlayer player) {
        FistAnimator.playCustom(player, AIR.computeIfAbsent(player.getMainArm() == HumanoidArm.LEFT, MaceDive::air), 3);
        TURNED.remove(player);
    }

    static void playHit(AbstractClientPlayer player) {
        playHit(player, 1);
    }

    private static void playHit(AbstractClientPlayer player, int fade) {
        TURNED.remove(player);
        FistAnimator.playCustom(player, HIT.computeIfAbsent(player.getMainArm() == HumanoidArm.LEFT, MaceDive::hit), fade);
    }

    static void playLand(AbstractClientPlayer player) {
        // (a medio ponerse cabeza abajo, el cuerpo se endereza un poco más despacio)
        int fade = TURNED.remove(player) != null ? 3 : 1;
        FistAnimator.playCustom(player, LAND.computeIfAbsent(player.getMainArm() == HumanoidArm.LEFT, MaceDive::land), fade);
    }

    static void playTurn(AbstractClientPlayer player) {
        // (sin fundido: empieza en la pose del mazo alzado)
        FistAnimator.playCustom(player, TURN.computeIfAbsent(player.getMainArm() == HumanoidArm.LEFT, MaceDive::turn), 0);
        TURNED.put(player, ticks);
    }

    static void playCushion(AbstractClientPlayer player, boolean great) {
        TURNED.remove(player);
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        FistAnimator.playCustom(player, CUSHION.computeIfAbsent((left ? 1 : 0) + (great ? 2 : 0), key -> cushion(left, great)), 1);
    }

    // Cabeza abajo: del mazo alzado a caer como un cohete, los dos brazos estirados con el mazo apuntando al suelo, el cuerpo recto y las
    // piernas arriba. Se queda así hasta llegar. El último ángulo del mazo (-80) lo pone recto con el brazo (WeaponAnimations.BLADE_ALIGNED)
    private static KeyframeAnimation turn(boolean left) {
        double m = left ? -1.0 : 1.0;
        int end = MaceBounce.TURN_TICKS;
        return build("mace_dive_turn" + (left ? "_left" : "_right"), end, true, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            var mainLeg = left ? a.leftLeg : a.rightLeg;
            var otherLeg = left ? a.rightLeg : a.leftLeg;
            swing(main.pitch, -190, -180, end);
            swing(main.yaw, -6 * m, -9 * m, end);
            swing(main.roll, 0, 0, end);
            swing(main.bend, -42, -4, end);
            swing(other.pitch, -182, -178, end);
            swing(other.yaw, 12 * m, 14 * m, end);
            swing(other.roll, 0, 0, end);
            swing(other.bend, -48, -8, end);
            swing(item.pitch, -45, -80, end);
            swing(a.body.pitch, 14, -168, end);
            swing(a.body.yaw, 0, 0, end);
            swing(a.body.roll, 0, 0, end);
            swing(a.body.y, 0, 0, end);
            // (la cabeza, hacia donde va: atrás, entre los brazos)
            swing(a.head.pitch, 30, -38, end);
            // Las piernas se estiran a destiempo y quedan algo separadas
            swing(mainLeg.pitch, -18, 6, end);
            swing(mainLeg.bend, 75, 8, end);
            swing(otherLeg.pitch, -48, -8, end);
            swing(otherLeg.bend, 85, 16, end);
            swing(mainLeg.roll, 0, 3 * m, end);
            swing(otherLeg.roll, 0, -3 * m, end);
            swing(mainLeg.yaw, 0, 0, end);
            swing(otherLeg.yaw, 0, 0, end);
        });
    }

    // Un eje de una pose a la otra, arrancando y acabando con suavidad
    private static void swing(State axis, double from, double to, int end) {
        key(axis, 0, from, Ease.INOUTSINE);
        key(axis, end, to, Ease.LINEAR);
    }

    // El mazo amortigua la caída: clavado en el suelo con el cuerpo encima, cabeza abajo; los brazos ceden con el peso y empujan, las piernas
    // caen hacia delante hasta quedar de rodillas sobre el mazo, se queda aturdido (se mece, la cabeza colgando) y se levanta
    private static KeyframeAnimation cushion(boolean left, boolean great) {
        double m = left ? -1.0 : 1.0;
        int down = 13;
        int stun = great ? CUSHION_STUN_GREAT : CUSHION_STUN;
        int end = stun + CUSHION_RISE;
        return build("mace_dive_cushion" + (left ? "_left" : "_right") + (great ? "_great" : ""), end, false, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            var mainLeg = left ? a.leftLeg : a.rightLeg;
            var otherLeg = left ? a.rightLeg : a.leftLeg;
            absorb(main.pitch, -180, -166, -176, -26, -30, down, stun, end);
            absorb(main.yaw, -9 * m, -12 * m, -9 * m, -12 * m, -12 * m, down, stun, end);
            absorb(main.bend, -4, -58, -20, -12, -20, down, stun, end);
            absorb(other.pitch, -178, -164, -174, -30, -34, down, stun, end);
            absorb(other.yaw, 14 * m, 18 * m, 14 * m, 16 * m, 16 * m, down, stun, end);
            absorb(other.bend, -8, -62, -24, -14, -22, down, stun, end);
            absorb(item.pitch, -80, -92, -82, -108, -104, down, stun, end);
            absorb(a.body.pitch, -168, -174, -160, -45, -49, down, stun, end);
            absorb(a.body.y, 1.15, 0.72, 1.0, -0.34, -0.38, down, stun, end);
            absorb(a.body.yaw, 0, 0, 0, 0, 0, down, stun, end);
            absorb(a.body.roll, 0, 3 * m, -2 * m, 2 * m, -2 * m, down, stun, end);
            absorb(a.head.pitch, -38, -20, -30, 34, 40, down, stun, end);
            absorb(mainLeg.pitch, 6, -22, 4, 30, 30, down, stun, end);
            absorb(mainLeg.bend, 8, 62, 20, 82, 82, down, stun, end);
            absorb(otherLeg.pitch, -8, -38, -14, -50, -50, down, stun, end);
            absorb(otherLeg.bend, 16, 78, 30, 68, 68, down, stun, end);
        });
    }

    // Un eje al amortiguar: impacto, lo que cede con el peso (tick 3), el empujón (tick 7), de rodillas (down), meciéndose aturdido hasta "stun",
    // y de pie
    private static void absorb(State axis, double impact, double give, double push, double kneel, double sway, int down, int stun, int end) {
        key(axis, 0, impact, Ease.OUTQUAD);
        key(axis, 3, give, Ease.INOUTSINE);
        key(axis, 7, push, Ease.INOUTQUAD);
        key(axis, down, kneel, Ease.INOUTSINE);
        int middle = (down + stun) / 2;
        key(axis, middle, sway, Ease.INOUTSINE);
        key(axis, stun, kneel, Ease.INOUTSINE);
        key(axis, end, 0, Ease.LINEAR);
    }

    // PRIMERA PERSONA: cabeza abajo, los brazos de tercera persona van por encima de la cabeza y, con la mirada sumada (como en los golpes), se
    // salían de la vista. Aquí se ponen al frente, hacia donde se mira: el mazo por delante, hacia el suelo que se acerca
    static final class FirstPersonDive extends AbstractModifier {
        private static final float AHEAD = -1.75f;
        private final AbstractClientPlayer player;

        FirstPersonDive(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            Long since = TURNED.get(player);
            if (since == null || type != TransformType.ROTATION || !FirstPersonMode.isFirstPersonPass()) {
                return value;
            }
            float k = Mth.clamp((ticks - since + tickDelta) / MaceBounce.TURN_TICKS, 0.0f, 1.0f);
            k = k * k * (3.0f - 2.0f * k);
            if ("body".equals(modelName)) {
                return value.scale(1.0f - k);
            }
            if ("rightArm".equals(modelName) || "leftArm".equals(modelName)) {
                return new Vec3f(Mth.lerp(k, value.getX(), AHEAD), value.getY(), value.getZ());
            }
            return value;
        }
    }

    // El mazo contra el suelo: el cuerpo doblado sobre él con una rodilla abajo (como Strike.MACE_SLAM), un instante quieto por el peso, un
    // pequeño rebote del golpe en los brazos, y se levanta. (El ease de cada fotograma es el del tramo que sale de él)
    private static KeyframeAnimation land(boolean left) {
        double m = left ? -1.0 : 1.0;
        int end = LAND_LENGTH;
        return build("mace_dive_land" + (left ? "_left" : "_right"), end, false, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            var mainLeg = left ? a.leftLeg : a.rightLeg;
            var otherLeg = left ? a.rightLeg : a.leftLeg;
            settle(main.pitch, -22, -34, -26, end);
            settle(main.yaw, -12 * m, -12 * m, -12 * m, end);
            settle(main.bend, -8, -16, -12, end);
            settle(other.pitch, -26, -38, -30, end);
            settle(other.yaw, 16 * m, 16 * m, 16 * m, end);
            settle(other.bend, -10, -18, -14, end);
            settle(a.body.pitch, -48, -44, -45, end);
            settle(a.body.y, -0.36, -0.34, -0.34, end);
            settle(mainLeg.pitch, 30, 30, 30, end);
            settle(mainLeg.bend, 85, 82, 82, end);
            settle(otherLeg.pitch, -50, -50, -50, end);
            settle(otherLeg.bend, 70, 68, 68, end);
            settle(item.pitch, -110, -102, -108, end);
        });
    }

    // Un eje del golpe contra el suelo: el impacto, el rebote (tick 2), lo que se queda (ticks 4 a 7) y de vuelta a 0
    private static void settle(State axis, double impact, double recoil,
            double rest, int end) {
        key(axis, 0, impact, Ease.OUTQUAD);
        key(axis, 2, recoil, Ease.INOUTSINE);
        key(axis, 4, rest, Ease.LINEAR);
        key(axis, 7, rest, Ease.INOUTSINE);
        key(axis, end, 0, Ease.LINEAR);
    }

    // Cayendo: el mazo alzado a dos manos por detrás de la cabeza, el cuerpo arqueado hacia atrás y las rodillas recogidas (una más que otra)
    private static KeyframeAnimation air(boolean left) {
        double m = left ? -1.0 : 1.0;
        return build("mace_dive_air" + (left ? "_left" : "_right"), 5, true, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            var mainLeg = left ? a.leftLeg : a.rightLeg;
            var otherLeg = left ? a.rightLeg : a.leftLeg;
            key(main.pitch, 0, -60, Ease.LINEAR);
            key(main.pitch, 5, -190, Ease.OUTQUAD);
            key(main.yaw, 5, -6 * m, Ease.OUTQUAD);
            key(main.bend, 0, -20, Ease.LINEAR);
            key(main.bend, 5, -42, Ease.OUTQUAD);
            key(other.pitch, 0, -60, Ease.LINEAR);
            key(other.pitch, 5, -182, Ease.OUTQUAD);
            key(other.yaw, 5, 12 * m, Ease.OUTQUAD);
            key(other.bend, 0, -20, Ease.LINEAR);
            key(other.bend, 5, -48, Ease.OUTQUAD);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, 14, Ease.OUTQUAD);
            key(mainLeg.pitch, 0, 0, Ease.LINEAR);
            key(mainLeg.pitch, 5, -18, Ease.OUTQUAD);
            key(mainLeg.bend, 0, 0, Ease.LINEAR);
            key(mainLeg.bend, 5, 75, Ease.OUTQUAD);
            key(otherLeg.pitch, 0, 0, Ease.LINEAR);
            key(otherLeg.pitch, 5, -48, Ease.OUTQUAD);
            key(otherLeg.bend, 0, 0, Ease.LINEAR);
            key(otherLeg.bend, 5, 85, Ease.OUTQUAD);
            key(item.pitch, 0, 0, Ease.LINEAR);
            key(item.pitch, 5, -45, Ease.OUTQUAD);
        });
    }

    // El golpe: el mazo cae entero en SWING_TICKS y arrastra al cuerpo, que se dobla sobre él; luego se recoge
    private static KeyframeAnimation hit(boolean left) {
        double m = left ? -1.0 : 1.0;
        int hit = SWING_TICKS;
        int end = HIT_LENGTH;
        return build("mace_dive_hit" + (left ? "_left" : "_right"), end, false, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            var mainLeg = left ? a.leftLeg : a.rightLeg;
            var otherLeg = left ? a.rightLeg : a.leftLeg;
            key(main.pitch, 0, -192, Ease.LINEAR);
            key(main.pitch, hit, -28, Ease.INQUAD);
            key(main.pitch, hit + 4, -24, Ease.LINEAR);
            key(main.yaw, 0, -6 * m, Ease.LINEAR);
            key(main.yaw, hit, -12 * m, Ease.LINEAR);
            key(main.bend, 0, -42, Ease.LINEAR);
            key(main.bend, hit, -8, Ease.INQUAD);
            key(main.bend, end, -20, Ease.INOUTSINE);
            key(other.pitch, 0, -184, Ease.LINEAR);
            key(other.pitch, hit, -32, Ease.INQUAD);
            key(other.pitch, hit + 4, -28, Ease.LINEAR);
            key(other.yaw, 0, 12 * m, Ease.LINEAR);
            key(other.yaw, hit, 16 * m, Ease.LINEAR);
            key(other.bend, 0, -48, Ease.LINEAR);
            key(other.bend, hit, -10, Ease.INQUAD);
            key(other.bend, end, -20, Ease.INOUTSINE);
            key(a.body.pitch, 0, 14, Ease.LINEAR);
            key(a.body.pitch, hit, -40, Ease.INQUAD);
            key(a.body.pitch, end, 0, Ease.INOUTSINE);
            key(mainLeg.pitch, 0, -18, Ease.LINEAR);
            key(mainLeg.pitch, hit, 14, Ease.INQUAD);
            key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
            key(mainLeg.bend, 0, 75, Ease.LINEAR);
            key(mainLeg.bend, hit, 60, Ease.INQUAD);
            key(mainLeg.bend, end, 0, Ease.INOUTSINE);
            key(otherLeg.pitch, 0, -48, Ease.LINEAR);
            key(otherLeg.pitch, hit, -30, Ease.INQUAD);
            key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
            key(otherLeg.bend, 0, 85, Ease.LINEAR);
            key(otherLeg.bend, hit, 70, Ease.INQUAD);
            key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            key(item.pitch, 0, -45, Ease.LINEAR);
            key(item.pitch, hit, -105, Ease.INQUAD);
            key(item.pitch, hit + 4, -100, Ease.LINEAR);
            key(item.pitch, end, 0, Ease.INOUTSINE);
        });
    }
}
