package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Downed;
import com.comfyghoster.comfyscombat.Rush;
import com.comfyghoster.comfyscombat.RushAnimPayload;
import com.comfyghoster.comfyscombat.RushPayload;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LA EMBESTIDA CARGADA en tu ordenador (ver Rush). Corriendo rápido con espada, hacha, escudo o pala:
// - al pulsar el clic izquierdo, este mod se lo queda unos ticks (PENDING) para ver si es un clic corto o lo mantienes
// - clic corto (sueltas antes de HOLD_TICKS): se "vuelve a pulsar" el clic tal cual (KeyMapping.click) y sale el ataque o el combo normal
// - mantenido: CHARGING. Pose de carga corriendo, polvo de los pies, sonido de tensión y la barrita bajo la mira (RushHud). Mientras
//   carga, el clic no pica bloques ni golpea
// - al soltar (con lo mínimo cargado): te lanzas hacia delante (LUNGE: el impulso lo pones tú, como el dash de Movements) y el servidor
//   golpea lo que haya delante. Si golpea, te para en seco (aviso HIT). Luego, cooldown
// Sin correr rápido, o con otra cosa en la mano, nada cambia (minar, combos, giro cargado...)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class RushController {
    // Ticks manteniendo el clic para que cuente como carga (antes es un clic corto: el ataque normal)
    private static final int HOLD_TICKS = 4;
    // Ticks seguidos sin correr que se perdonan cargando (si no, se cancela)
    private static final int NO_SPRINT_GRACE = 6;
    // Cuánto se frena el impulso cada tick
    private static final double LUNGE_DECAY = 0.86;

    private enum State { IDLE, PENDING, CHARGING, LUNGE }

    private static State state = State.IDLE;
    private static long ticks;
    private static int pendingTicks;
    private static boolean pressedByUs;
    // Clics que se dejan pasar tal cual (el clic corto que se repite)
    private static int passThrough;
    // (si ese clic no llega enseguida, porque se abrió una pantalla por ejemplo, se olvida: si no, se colaba el siguiente clic de verdad)
    private static long passThroughUntil;
    private static final int PASS_THROUGH_TICKS = 3;
    private static boolean attackWasDown;
    private static long chargeStart;
    private static int kind = Rush.NONE;
    private static int noSprintTicks;
    private static boolean chimed;
    private static long cooldownUntil;
    private static long cooldownStart;
    // El impulso en marcha: hacia dónde, con cuánta velocidad y desde cuándo
    private static Vec3 lungeDir = Vec3.ZERO;
    private static double lungeSpeed;
    private static long lungeStart;
    private static LocalPlayer lastPlayer;

    private RushController() {
    }

    // ¿Puede embestir ahora? (correr rápido, el arma, poder moverse...)
    // (con el mazo alzado no: ese clic izquierdo es para lanzarlo. Con el tridente ya pasa solo, porque apuntar es usar un objeto)
    static boolean eligible(LocalPlayer player) {
        return Config.RUSH.get() && !MaceThrowClient.ownsLeftClick() && Rush.kindOf(player) != Rush.NONE && MovementsCompat.isFastSprinting(player) && canAct(player)
                && !SpinController.isBusy();
    }

    private static boolean canAct(LocalPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isUsingItem() && !player.isPassenger() && !player.isFallFlying()
                && !player.isSwimming() && !player.isInWater() && !player.isSleeping() && !Downed.isDowned(player)
                && !MovementsCompat.isStunned();
    }

    // ¿Se está ocupando de la embestida? (el giro cargado no empieza entonces; Comfy's Voice tampoco gruñe)
    public static boolean isBusy() {
        return state != State.IDLE;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            lastPlayer = null;
            state = State.IDLE;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        RushAnimator.tick();
        if (ticks > passThroughUntil) {
            passThrough = 0;
        }
        dust(mc.level);
        if (player != lastPlayer) {
            lastPlayer = player;
            state = State.IDLE;
        }
        boolean attackDown = mc.options.keyAttack.isDown() && mc.screen == null;
        boolean wasDown = attackWasDown;
        attackWasDown = attackDown;
        switch (state) {
            case IDLE -> {
                // (si ya mantenía el clic al empezar a correr rápido, también vale: ese clic ya golpeó, no se repite. Solo si ya estaba
                // pulsado el tick anterior: un clic recién pulsado lo recoge onInteraction, que sí puede repetirlo si es corto)
                if (attackDown && wasDown && ticks >= cooldownUntil && passThrough == 0 && eligible(player)) {
                    state = State.PENDING;
                    pendingTicks = 0;
                    pressedByUs = false;
                }
            }
            case PENDING -> {
                pendingTicks++;
                if (!attackDown) {
                    // Clic corto: el ataque normal, como si este mod no existiera
                    if (pressedByUs) {
                        passThrough++;
                        passThroughUntil = ticks + PASS_THROUGH_TICKS;
                        KeyMapping.click(mc.options.keyAttack.getKey());
                    }
                    state = State.IDLE;
                } else if (!eligible(player)) {
                    state = State.IDLE;
                } else if (pendingTicks >= HOLD_TICKS) {
                    startCharge(mc, player);
                }
            }
            case CHARGING -> {
                long charged = ticks - chargeStart;
                noSprintTicks = player.isSprinting() ? 0 : noSprintTicks + 1;
                if (Rush.kindOf(player) != kind || !canAct(player) || noSprintTicks > NO_SPRINT_GRACE
                        || MovementsCompat.isEvading(player)) {
                    cancel(player);
                } else if (!attackDown) {
                    if (charged >= Rush.minChargeTicks()) {
                        release(player, (int) charged);
                    } else {
                        cancel(player);
                    }
                } else if (!chimed && charged >= Rush.fullChargeTicks()) {
                    // Carga completa: un "ding" y un destello en el arma
                    chimed = true;
                    mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.PLAYERS, 1.0f, 1.5f, false);
                    Vec3 hand = player.position().add(0.0, 2.1, 0.0);
                    for (int i = 0; i < 6; i++) {
                        mc.level.addParticle(ParticleTypes.END_ROD, hand.x, hand.y, hand.z, (Math.random() - 0.5) * 0.15,
                                (Math.random() - 0.5) * 0.15, (Math.random() - 0.5) * 0.15);
                    }
                }
            }
            case LUNGE -> {
                long elapsed = ticks - lungeStart;
                if (elapsed >= Rush.LUNGE_TICKS || (elapsed >= 2 && player.horizontalCollision) || !canAct(player)) {
                    endLunge(player);
                } else {
                    double speed = lungeSpeed * Math.pow(LUNGE_DECAY, elapsed);
                    Vec3 motion = player.getDeltaMovement();
                    player.setDeltaMovement(lungeDir.x * speed, motion.y, lungeDir.z * speed);
                }
            }
        }
    }

    private static void startCharge(Minecraft mc, LocalPlayer player) {
        state = State.CHARGING;
        kind = Rush.kindOf(player);
        chargeStart = ticks;
        noSprintTicks = 0;
        chimed = false;
        if (mc.gameMode != null && mc.gameMode.isDestroying()) {
            mc.gameMode.stopDestroyBlock();
        }
        BetterCombatCompat.setAttacksDisabled(player, true);
        RushAnimator.charge(player, kind);
        ChargeSound.start(player, Rush.fullChargeTicks() / 20.0);
        send(Rush.CHARGE_START, 0);
    }

    private static void release(LocalPlayer player, int charged) {
        float power = Rush.power(charged);
        ChargeSound.stop(player);
        RushAnimator.release(player, kind);
        SwingTrails.rush(player, kind, power);
        send(Rush.RELEASE, charged);
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        lungeDir = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : Vec3.directionFromRotation(0.0f, player.getYRot());
        lungeSpeed = Rush.speed(kind, power);
        lungeStart = ticks;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(lungeDir.x * lungeSpeed, Math.max(motion.y, player.onGround() ? 0.12 : motion.y), lungeDir.z * lungeSpeed);
        cooldownStart = ticks;
        cooldownUntil = ticks + Config.toTicks(Config.RUSH_COOLDOWN_SECONDS.get());
        CameraShake.kick(1);
        state = State.LUNGE;
    }

    private static void cancel(LocalPlayer player) {
        if (state == State.CHARGING) {
            ChargeSound.stop(player);
            RushAnimator.stop(player);
            send(Rush.CHARGE_CANCEL, 0);
        }
        finish(player);
    }

    private static void endLunge(LocalPlayer player) {
        finish(player);
    }

    private static void finish(LocalPlayer player) {
        state = State.IDLE;
        kind = Rush.NONE;
        BetterCombatCompat.restore(player);
    }

    private static void send(int action, int charged) {
        PacketDistributor.sendToServer(new RushPayload(action, charged));
    }

    // El clic izquierdo: corriendo rápido con un arma de embestida, este mod se queda con él hasta saber si es un clic corto o mantenido;
    // cargando o embistiendo, ni pica ni golpea. (Prioridad alta: antes que los combos de este mismo mod)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) {
            return;
        }
        if (state != State.IDLE) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (passThrough > 0) {
            // El clic corto que se repite: pasa tal cual
            passThrough--;
            replayedClicks++;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player != null && ticks >= cooldownUntil && eligible(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            state = State.PENDING;
            pendingTicks = 0;
            pressedByUs = true;
        }
    }

    // ---- Lo que dice el servidor

    public static void onPayload(RushAnimPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(payload.entityId());
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        boolean self = player == mc.player;
        float power = payload.power() / 100.0f;
        switch (payload.action()) {
            case Rush.CHARGE_START -> {
                if (!self) {
                    RushAnimator.charge(player, payload.kind());
                    ChargeSound.start(player, Rush.fullChargeTicks() / 20.0);
                }
            }
            case Rush.CHARGE_CANCEL -> {
                ChargeSound.stop(player);
                RushAnimator.stop(player);
                if (self && mc.player != null && (state == State.CHARGING || state == State.LUNGE)) {
                    // El servidor no la aceptó (cooldown, arma...): se corta también aquí
                    finish(mc.player);
                }
            }
            case Rush.RELEASE -> {
                if (!self) {
                    ChargeSound.stop(player);
                    RushAnimator.release(player, payload.kind());
                    SwingTrails.rush(player, payload.kind(), power);
                }
            }
            case Rush.HIT -> {
                if (self && mc.player != null && state == State.LUNGE) {
                    // Acertó: se para en seco (con un poquito de inercia)
                    Vec3 motion = mc.player.getDeltaMovement();
                    mc.player.setDeltaMovement(lungeDir.x * 0.08, motion.y, lungeDir.z * 0.08);
                    finish(mc.player);
                }
                if (self) {
                    CameraShake.kick(payload.kind() == Rush.SHIELD || power > 0.8f ? 3 : 2);
                }
            }
            case Rush.SLAM -> {
                if (self) {
                    CameraShake.kick(3);
                }
            }
            default -> {
            }
        }
    }

    // Polvo y trozos del suelo que saltan de los pies de quien carga corriendo (tú y los demás)
    private static void dust(ClientLevel level) {
        for (AbstractClientPlayer player : level.players()) {
            if (!RushAnimator.isCharging(player) || !player.onGround()) {
                continue;
            }
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            if (dx * dx + dz * dz < 0.01) {
                continue;
            }
            BlockState state = level.getBlockState(player.getOnPos());
            if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
                continue;
            }
            BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, state);
            double speed = Math.sqrt(dx * dx + dz * dz);
            for (int i = 0; i < 2; i++) {
                double side = (level.random.nextDouble() - 0.5) * 0.5;
                level.addParticle(particle, player.getX() - dx * 1.5 + dz / speed * side, player.getY() + 0.05,
                        player.getZ() - dz * 1.5 - dx / speed * side, -dx * 0.6 + (level.random.nextDouble() - 0.5) * 0.06,
                        0.12 + level.random.nextDouble() * 0.12, -dz * 0.6 + (level.random.nextDouble() - 0.5) * 0.06);
            }
        }
    }

    // ---- Para la barrita de la mira (RushHud)

    static boolean isCharging() {
        return state == State.CHARGING;
    }

    static float chargedTicks(float partial) {
        return ticks + partial - chargeStart;
    }

    // Lo que queda de cooldown (1 = recién usada, 0 = lista)
    static float cooldownLeft(float partial) {
        long total = cooldownUntil - cooldownStart;
        if (total <= 0 || ticks >= cooldownUntil) {
            return 0.0f;
        }
        return Mth.clamp((cooldownUntil - ticks - partial) / total, 0.0f, 1.0f);
    }

    // Tu jugador es otro (reapareció o cambió de dimensión): la carga a medias se suelta
    static void onNewPlayer(LocalPlayer player) {
        if (state == State.CHARGING) {
            send(Rush.CHARGE_CANCEL, 0);
        }
        ChargeSound.stop(player);
        state = State.IDLE;
        kind = Rush.NONE;
        passThrough = 0;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        state = State.IDLE;
        passThrough = 0;
        cooldownUntil = 0;
    }

    // (para las pruebas de desarrollo)
    static int replayedClicks;

    static String debugState() {
        return state.name() + " clicsRepetidos=" + replayedClicks;
    }
}
