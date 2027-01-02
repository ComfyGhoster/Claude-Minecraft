package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;
import com.comfyghoster.comfyscombat.SpinAction;
import com.comfyghoster.comfyscombat.SpinPayload;
import com.comfyghoster.comfyscombat.Swords;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El giro en tu ordenador: mira si mantienes el botón de atacar con una espada.
// - clic corto: ataque normal (de Better Combat o de Minecraft); este mod no hace nada
// - mantenerlo un momento (WAIT): se le pide a Better Combat que deje de encadenar golpes y se espera a que termine el que
//   estaba dando
// - después (CHARGING): pose de carga, andando despacio. Al cumplirse el tiempo, el giro queda listo; más tarde, el gran giro
// - al soltar: si está listo, gira (el servidor decide los golpes); si no, se cancela sin más
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class SpinController {
    // Ticks manteniendo el botón antes de empezar a cargar (más corto, y sería solo un clic largo)
    private static final int HOLD_DELAY_TICKS = 7;

    private enum State { IDLE, WAIT, CHARGING }

    private static State state = State.IDLE;
    private static long ticks;
    private static int holdTicks;
    private static long chargeStartedAt;
    private static long cooldownUntil;
    private static LocalPlayer lastPlayer;
    // Patada del estilo ágil (a mano) en vez de giro de espada; las dos se cargan con el clic izquierdo
    private static boolean kickMode;
    // Con hacha: lo que se carga es el hachazo hacia delante (no el giro)
    private static boolean axeMode;
    // Apuntando hacia arriba con la patada cargada (pose y lanzamiento distintos)
    private static boolean chargeUp;
    // La última pérdida de carga por esquivar/dash: cuánta llevaba justo antes, cuándo fue, y lo que dura la bajada animada de la barra
    private static long lossFromCharged;
    private static long lossAt = Long.MIN_VALUE / 2;
    private static final int LOSS_TICKS = 16;
    // ¿Estaba esquivando o haciendo dash en el tick anterior? (para cobrar la pérdida de carga una sola vez por movimiento)
    private static boolean wasEvading;
    // Soltó el giro en pleno salto, dash o esquive: hasta que ese movimiento acabe, manda el giro
    private static boolean releasedMoving;

    private SpinController() {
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
        if (player.isSprinting() && player.input.hasForwardImpulse()) {
            lastRunAt = ticks;
        }
        airTicks = player.onGround() || player.isInWater() || player.onClimbable() ? 0 : airTicks + 1;
        SpinAnimator.tick();
        tickFlurryJump(player);
        tickRunSlashPlant(player);
        TideRideClient.tick(player);
        ChargeFx.tick(mc.level);
        // Al reaparecer el jugador es otro objeto: se empieza de cero
        if (player != lastPlayer) {
            lastPlayer = player;
            state = State.IDLE;
            holdTicks = 0;
        }

        // El esquive y el dash de Comfy's Movements se pueden hacer DURANTE la carga: la carga NO se corta, sigue contando; solo se
        // oculta la animación de carga mientras dura el movimiento (si no, nuestra capa, que va por encima, taparía su animación) y
        // vuelve al terminar. El desplazamiento lo pone Movements por su cuenta. No se empieza a cargar mientras dura, y si se suelta el
        // botón en pleno movimiento, el giro sale al terminar
        // (un salto no es un esquive: se ve su animación, pero ni quita carga ni retrasa el giro. Antes sí, y soltar el giro al saltar tardaba lo
        // que durara la animación del salto)
        boolean moving = MovementsCompat.isEvading(player);
        boolean evading = MovementsCompat.isEvadePressed() || moving && !MovementsCompat.isJumping(player);
        if (!moving && !evading) {
            releasedMoving = false;
        }
        SpinAnimator.suspend(player, (moving || evading) && !releasedMoving);
        // Usarlos cargando cuesta parte de la carga que ya llevabas (evadeChargeLoss, un 30 %): para que no sea una ventaja. Una sola
        // vez por movimiento: al empezar (el cambio de no esquivar a esquivar)
        if (evading && !wasEvading && state == State.CHARGING) {
            long charged = ticks - chargeStartedAt;
            chargeStartedAt = ticks - Math.round(charged * (1.0 - Config.EVADE_CHARGE_LOSS.get()));
            // La barra baja despacio hasta el valor nuevo y destella en rojo (ver ChargeHud): se guarda desde dónde y cuándo
            if (charged > 0L && chargeStartedAt > ticks - charged) {
                lossFromCharged = charged;
                lossAt = ticks;
            }
        }
        wasEvading = evading;

        boolean attackDown = mc.options.keyAttack.isDown() && mc.screen == null;
        boolean sword = Swords.canSpin(player.getMainHandItem());
        boolean kickReady = kickAvailable(player);
        switch (state) {
            case IDLE -> {
                // Giro de espada o patada del estilo ágil (a mano): los dos se cargan manteniendo el clic IZQUIERDO
                // (el derecho es la guardia)
                // (corriendo rápido con un arma de embestida, el clic mantenido es la embestida cargada: RushController)
                holdTicks = attackDown && !evading && (sword || kickReady) && canCharge(player) && !RushController.isBusy()
                        && !RushController.eligible(player) ? holdTicks + 1 : 0;
                // Apuntando a un bloque se está picando (telarañas...), no cargando
                if (holdTicks >= HOLD_DELAY_TICKS && ticks >= cooldownUntil && !aimingAtBlock(mc)) {
                    state = State.WAIT;
                    kickMode = !sword;
                    axeMode = sword && Swords.chargesCleave(player.getMainHandItem());
                    if (!kickMode) {
                        BetterCombatCompat.setAttacksDisabled(player, true);
                    }
                }
            }
            case WAIT -> {
                boolean down = attackDown;
                boolean valid = kickMode ? kickReady : sword && Swords.chargesCleave(player.getMainHandItem()) == axeMode;
                if (!down || !valid || !canCharge(player)) {
                    finish(player);
                } else if (!evading && !BetterCombatCompat.isSwinging(mc) && FistController.readyForCharge()) {
                    state = State.CHARGING;
                    chargeUp = false;
                    chargeStartedAt = ticks;
                    SpinAnimator.play(player, localAction(SpinAction.CHARGE_START));
                    ChargeFx.start(player);
                    send(SpinAction.CHARGE_START);
                }
            }
            case CHARGING -> {
                boolean down = attackDown;
                boolean valid = kickMode ? kickReady : sword && Swords.chargesCleave(player.getMainHandItem()) == axeMode;
                // Cargando se puede correr (chargeRun): al soltar corriendo sale el tajazo (release)
                if (!Config.CHARGE_RUN.get()) {
                    player.setSprinting(false);
                }
                // La patada apuntando hacia arriba: otra pose de carga (y al soltar saldrá disparada hacia arriba). Con un margen
                // para que no parpadee entre las dos poses al estar justo en el ángulo
                if (kickMode && !evading) {
                    double limit = Config.UP_ATTACK_DEGREES.get() - (chargeUp ? 8.0 : 0.0);
                    boolean wantsUp = player.getXRot() <= -limit;
                    if (wantsUp != chargeUp) {
                        chargeUp = wantsUp;
                        SpinAction pose = chargeUp ? SpinAction.KICK_CHARGE_UP : SpinAction.KICK_CHARGE_START;
                        SpinAnimator.play(player, pose);
                        send(pose);
                    }
                }
                if (!valid || !canCharge(player)) {
                    cancel(player);
                } else if (!down && (!evading || !player.onGround() && !MovementsCompat.isBodySlamming(player)
                        || MovementsCompat.peekBackflip())) {
                    // (si se suelta en pleno esquive o dash por el SUELO, el giro espera a que termine para no tapar su animación. En el aire
                    // sale siempre en el acto)
                    releasedMoving = moving || evading;
                    release(player);
                }
            }
        }
    }

    // ¿Pelea con el estilo ágil (el elfo de Comfy's Tales) y a mano? Entonces el clic izquierdo mantenido carga una patada
    // giratoria (la guardia del clic derecho se conserva). Sin Comfy's Tales, o con otra raza, el estilo es el normal y esto
    // nunca vale
    static boolean kickAvailable(LocalPlayer player) {
        return Config.KICK_SPIN.get() && Styles.local() == Strike.Style.AGILE && !Swords.canSpin(player.getMainHandItem())
                && Fists.fightsWith(player.getMainHandItem());
    }

    // La acción tal como se anima aquí: patada o giro de espada
    private static SpinAction localAction(SpinAction action) {
        return kickMode ? action.asKick() : axeMode ? action.asAxe() : action;
    }

    // Al soltar: giro, gran giro o nada, según lo que haya cargado
    private static void release(LocalPlayer player) {
        long charged = ticks - chargeStartedAt;
        SpinAction action = null;
        if (Config.GREAT_SPIN.get() && charged >= Config.greatSpinChargeTicks()) {
            action = SpinAction.GREAT_SPIN;
        } else if (charged >= Config.spinChargeTicks()) {
            action = SpinAction.SPIN;
        }
        if (action == null) {
            cancel(player);
            return;
        }
        ChargeFx.stop(player);
        ChargeFx.releaseBurst(player, action == SpinAction.GREAT_SPIN);
        SpinAction shown = localAction(action);
        boolean great = action == SpinAction.GREAT_SPIN;
        // Con hacha: el hachazo hacia delante, con un paso largo (impulso) hacia donde miras; el golpe lo da el servidor
        if (axeMode) {
            SpinAnimator.play(player, shown);
            AxeCleaveFx.start(player, shown);
            if (player.onGround()) {
                Vec3 look = player.getLookAngle();
                Vec3 flat = new Vec3(look.x, 0.0, look.z);
                if (flat.lengthSqr() > 1.0E-4) {
                    flat = flat.normalize().scale(great ? GREAT_CLEAVE_LUNGE : CLEAVE_LUNGE);
                    Vec3 motion = player.getDeltaMovement();
                    player.setDeltaMovement(motion.x + flat.x, motion.y, motion.z + flat.z);
                }
            }
            send(action);
            cooldownUntil = ticks + Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get());
            finish(player);
            return;
        }
        // Con ESPADA apuntando hacia arriba: la RÁFAGA ASCENDENTE (tres tajos hacia arriba, el último con un saltito) en vez del giro.
        // El servidor da los golpes (UpFlurry); aquí la animación, sus estelas y el salto
        if (!kickMode && Config.UP_FLURRY.get() && player.getXRot() <= -Config.UP_ATTACK_DEGREES.get()) {
            SpinAction flurry = great ? SpinAction.UP_GREAT_FLURRY : SpinAction.UP_FLURRY;
            SpinAnimator.play(player, flurry);
            SwingTrails.upFlurry(player, great);
            flurryJumpPending = true;
            send(great ? SpinAction.UP_GREAT_SPIN : SpinAction.UP_SPIN);
            cooldownUntil = ticks + Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get());
            finish(player);
            return;
        }
        // Con ESPADA y EN EL AIRE: el mismo giro con su animación ladeada (también si saltó corriendo: el tajazo necesita el suelo)
        if (!kickMode && airTicks >= AIR_SPIN_TICKS) {
            SpinAction air = great ? SpinAction.AIR_GREAT_SPIN : SpinAction.AIR_SPIN;
            SpinAnimator.play(player, air);
            SpinTrail.start(player, air);
            send(air);
            cooldownUntil = ticks + Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get());
            finish(player);
            return;
        }
        // Con el TRIDENTE y en movimiento: la OLA MONTADA (TideRide): una gran ola que lo lleva un trecho y derriba a quien pille
        if (!kickMode && TideRideClient.wants(player, ticks - lastRunAt <= RUN_GRACE_TICKS)) {
            SpinAnimator.play(player, TideRideClient.start(player, great));
            send(great ? SpinAction.RUN_GREAT_SPIN : SpinAction.RUN_SPIN);
            cooldownUntil = ticks + Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get());
            finish(player);
            return;
        }
        // Con ESPADA y CORRIENDO: el TAJAZO A LA CARRERA, un tajo enorme hacia delante con una zancada larga, en vez del giro. El golpe lo da
        // el servidor (RunSlash)
        if (!kickMode && Config.CHARGE_RUN.get() && Config.RUN_SLASH.get() && ticks - lastRunAt <= RUN_GRACE_TICKS) {
            SpinAnimator.play(player, great ? SpinAction.RUN_GREAT_SLASH : SpinAction.RUN_SLASH);
            SwingTrails.runSlash(player, great);
            if (player.onGround()) {
                double yaw = Math.toRadians(player.getYRot());
                double push = great ? GREAT_RUN_SLASH_LUNGE : RUN_SLASH_LUNGE;
                Vec3 motion = player.getDeltaMovement();
                player.setDeltaMovement(motion.x - Math.sin(yaw) * push, motion.y, motion.z + Math.cos(yaw) * push);
            }
            runSlashPlantPending = true;
            send(great ? SpinAction.RUN_GREAT_SPIN : SpinAction.RUN_SPIN);
            cooldownUntil = ticks + Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get());
            finish(player);
            return;
        }
        // Apuntando hacia arriba: la patada sale disparada hacia arriba como un trompo (sin estela circular)
        boolean up = kickMode && player.getXRot() <= -Config.UP_ATTACK_DEGREES.get();
        // Soltándola saltando hacia atrás (atrás + saltar): el ataque sale igual pero con un mortal hacia atrás con un pequeño impulso
        boolean backJump = kickMode && !up && player.input.forwardImpulse < -0.1f && Minecraft.getInstance().options.keyJump.isDown();
        if (up) {
            shown = great ? SpinAction.KICK_GREAT_SPIN_UP : SpinAction.KICK_SPIN_UP;
            SpinAnimator.play(player, shown);
            Vec3 look = player.getLookAngle();
            player.resetFallDistance();
            player.setDeltaMovement(look.scale(great ? UP_SPIN_GREAT_SPEED : UP_SPIN_SPEED));
        } else if (MovementsCompat.peekBackflip()) {
            // Ya está en el mortal hacia atrás (doble salto hacia atrás de Movements): el giro sale mientras tanto
            SpinAnimator.play(player, shown);
            SpinTrail.start(player, shown);
        } else if (backJump && MovementsCompat.startBackflip(BACKFLIP_BACK, BACKFLIP_UP)) {
            // (el giro se ve encima del mortal mientras dura; el golpe lo da el servidor igual)
            SpinAnimator.play(player, shown);
            SpinTrail.start(player, shown);
        } else {
            SpinAnimator.play(player, shown);
            SpinTrail.start(player, shown);
        }
        if (kickMode) {
            LegSweepEvents.fire(player);
        }
        send(up ? (great ? SpinAction.UP_GREAT_SPIN : SpinAction.UP_SPIN) : action);
        cooldownUntil = ticks + Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get());
        finish(player);
    }

    // Ticks seguidos en el aire, y los que hacen falta para el giro aéreo (bajar un escalón no cuenta)
    private static int airTicks;
    private static final int AIR_SPIN_TICKS = 3;
    // Cuándo corría por última vez, y los ticks que se perdonan: si deja de correr justo al soltar el botón, cuenta igual
    private static long lastRunAt = Long.MIN_VALUE / 2;
    private static final int RUN_GRACE_TICKS = 3;
    // La zancada del tajazo a la carrera (bloques por tick que se suman a la carrera)
    private static final double RUN_SLASH_LUNGE = 0.3;
    private static final double GREAT_RUN_SLASH_LUNGE = 0.5;
    // Al llegar el tajo la zancada SE CLAVA: se frena casi en seco y durante unos ticks apenas se anda (si no, seguía corriendo y acababa
    // dentro del enemigo al que acababa de golpear)
    private static boolean runSlashPlantPending;
    private static final double RUN_SLASH_PLANT = 0.25;
    private static final float RUN_SLASH_WALK = 0.15f;
    private static final int RUN_SLASH_PLANT_TICKS = 6;
    // A qué distancia (bloques, hasta el borde del enemigo) se clava, y en qué tick del tajazo se clavó
    private static final double RUN_SLASH_STOP = 1.3;
    private static int runSlashPlantAt;

    private static void tickRunSlashPlant(LocalPlayer player) {
        if (!runSlashPlantPending) {
            return;
        }
        int elapsed = SpinAnimator.runSlashElapsed(player);
        // (antes si ya tiene a alguien justo delante: que no se le meta dentro)
        if (elapsed >= 0 && elapsed < com.comfyghoster.comfyscombat.RunSlash.impactTick(SpinAnimator.runSlashGreat(player)) - 1
                && !enemyAhead(player)) {
            return;
        }
        runSlashPlantPending = false;
        runSlashPlantAt = elapsed;
        if (elapsed >= 0 && player.onGround()) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x * RUN_SLASH_PLANT, motion.y, motion.z * RUN_SLASH_PLANT);
            player.setSprinting(false);
        }
    }

    // ¿Está clavado tras el golpe del tajazo?
    private static boolean planted(LocalPlayer player) {
        int elapsed = SpinAnimator.runSlashElapsed(player);
        return elapsed >= 0 && !runSlashPlantPending && elapsed <= runSlashPlantAt + RUN_SLASH_PLANT_TICKS;
    }

    // ¿Hay alguien pegado delante, contando lo que avanzará en este tick?
    private static boolean enemyAhead(LocalPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double reach = RUN_SLASH_STOP + player.getDeltaMovement().horizontalDistance();
        return !player.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, player.getBoundingBox().inflate(reach + 1.0, 0.5, reach + 1.0),
                e -> e != player && e.isAlive() && !e.isSpectator() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)).stream()
                .filter(e -> {
                    double dx = e.getX() - player.getX();
                    double dz = e.getZ() - player.getZ();
                    double ahead = dx * fx + dz * fz;
                    return ahead > 0.0 && ahead - e.getBbWidth() * 0.5 < reach && Math.abs(dx * fz - dz * fx) < 0.6 + e.getBbWidth() * 0.5;
                }).toList().isEmpty();
    }

    // ¿Iba hacia delante en el tick anterior? (para dejar pasar la doble pulsación de correr)
    private static boolean wasForward;

    // El saltito del último tajo de la ráfaga ascendente: pendiente hasta que la animación llega a ese tajo (contando las pausas de
    // impacto, que la retrasan), y su fuerza (bloques por tick hacia arriba; un salto normal es 0,42)
    private static boolean flurryJumpPending;
    private static final double FLURRY_JUMP = 0.36;
    private static final double GREAT_FLURRY_JUMP = 0.46;

    private static void tickFlurryJump(LocalPlayer player) {
        if (!flurryJumpPending) {
            return;
        }
        int elapsed = SpinAnimator.flurryElapsed(player);
        if (elapsed < 0) {
            flurryJumpPending = false;
            return;
        }
        boolean great = SpinAnimator.flurryGreat(player);
        // (un tick antes del tajo: el impulso se nota justo cuando el cuerpo se estira)
        if (elapsed >= com.comfyghoster.comfyscombat.UpFlurry.slashTicks(great)[2] - 1) {
            flurryJumpPending = false;
            if (player.onGround() && !player.isInWater()) {
                Vec3 motion = player.getDeltaMovement();
                player.setDeltaMovement(motion.x * 0.5, great ? GREAT_FLURRY_JUMP : FLURRY_JUMP, motion.z * 0.5);
                player.hasImpulse = true;
            }
        }
    }

    // Velocidad con la que sale disparada hacia donde se apunta (bloques por tick) y el mortal hacia atrás: un pequeño impulso
    private static final double UP_SPIN_SPEED = 0.9;
    private static final double UP_SPIN_GREAT_SPEED = 1.1;
    private static final double BACKFLIP_BACK = 0.3;
    private static final double BACKFLIP_UP = 0.5;
    // El paso hacia delante del hachazo (bloques por tick al soltar)
    private static final double CLEAVE_LUNGE = 0.45;
    private static final double GREAT_CLEAVE_LUNGE = 0.7;

    private static void cancel(LocalPlayer player) {
        if (state == State.CHARGING) {
            ChargeFx.stop(player);
            SpinAnimator.play(player, SpinAction.CHARGE_CANCEL);
            send(SpinAction.CHARGE_CANCEL);
        }
        finish(player);
    }

    // Vuelve a dejar atacar a Better Combat y espera al próximo clic mantenido
    private static void finish(LocalPlayer player) {
        state = State.IDLE;
        holdTicks = 0;
        chargeUp = false;
        // (En la patada no se toca a Better Combat: del combate a mano se ocupa FistController)
        if (!kickMode) {
            BetterCombatCompat.restore(player);
        }
        kickMode = false;
        axeMode = false;
    }

    // ¿Está esperando para cargar o cargando el giro? (Comfy's Voice lo pregunta para no repetir el gruñido de ataque)
    public static boolean isBusy() {
        return state != State.IDLE;
    }

    // Para la barra de carga: si está cargando y cuántos ticks lleva (con la fracción del fotograma, para que se mueva suave)
    static boolean isCharging() {
        return state == State.CHARGING;
    }

    static float chargedTicks(float partialTick) {
        return ticks + partialTick - chargeStartedAt;
    }

    // Lo que enseña la barra: tras perder carga por esquivar o hacer dash, baja DESPACIO (LOSS_TICKS) desde lo que llevaba hasta lo que
    // queda de verdad; el resto del tiempo es la carga real
    static float shownChargedTicks(float partialTick) {
        float actual = chargedTicks(partialTick);
        float progress = lossProgress(partialTick);
        if (progress < 0.0f) {
            return actual;
        }
        float eased = progress * progress * (3.0f - 2.0f * progress);
        // (la carga sigue subiendo mientras baja el dibujo: se parte de lo que había + lo que ha pasado)
        float from = lossFromCharged + (ticks + partialTick - lossAt);
        return Mth.lerp(eased, Math.max(actual, from), actual);
    }

    // 0 al perder carga, subiendo a 1 en LOSS_TICKS; -1 si no hay una pérdida reciente
    static float lossProgress(float partialTick) {
        float since = ticks + partialTick - lossAt;
        return since < 0.0f || since >= LOSS_TICKS ? -1.0f : since / LOSS_TICKS;
    }

    private static boolean canCharge(LocalPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isUsingItem() && !player.isPassenger() && !player.isFallFlying()
                && !player.isSwimming() && !player.isSleeping() && !com.comfyghoster.comfyscombat.Downed.isDowned(player)
                // (con el mazo alzado para lanzarlo, o recién lanzado, el clic izquierdo no carga: ver MaceThrowClient)
                && !MaceThrowClient.blocksCharge(player);
    }

    private static boolean aimingAtBlock(Minecraft mc) {
        return mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
    }

    private static void send(SpinAction action) {
        PacketDistributor.sendToServer(new SpinPayload(action.ordinal()));
    }

    // Mientras se carga, el botón de atacar no pica bloques ni da golpes (seguirlo manteniendo es parte de la carga)
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (state != State.IDLE && event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    // Cargando se anda despacio, como al tensar un arco; pero corriendo (o con la tecla de correr) se va a velocidad normal. El primer tick de
    // pulsar "adelante" tampoco se frena: Minecraft necesita verlo entero para reconocer la doble pulsación que echa a correr
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        boolean forward = event.getInput().forwardImpulse >= 0.8f;
        boolean pressed = forward && !wasForward;
        wasForward = forward;
        if (event.getEntity() instanceof LocalPlayer local && planted(local)) {
            event.getInput().forwardImpulse *= RUN_SLASH_WALK;
            event.getInput().leftImpulse *= RUN_SLASH_WALK;
            return;
        }
        if (state == State.CHARGING) {
            if (Config.CHARGE_RUN.get() && forward && event.getEntity() instanceof LocalPlayer player
                    && (player.isSprinting() || pressed || Minecraft.getInstance().options.keySprint.isDown() && canRun(player))) {
                return;
            }
            float speed = Config.CHARGE_WALK_SPEED.get().floatValue();
            event.getInput().forwardImpulse *= speed;
            event.getInput().leftImpulse *= speed;
        }
    }

    // ¿Le dejaría correr Minecraft? (si no, con hambre o ciego y la tecla pulsada, cargaría andando sin frenarse)
    private static boolean canRun(LocalPlayer player) {
        return (player.getFoodData().getFoodLevel() > 6 || player.getAbilities().mayfly || MovementsCompat.canSprintHungry(player))
                && !player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
    }

    // En primera persona, la cámara da la vuelta con el giro (con su misma velocidad: SpinAnimator.cameraYawOffset). Solo se
    // gira lo que se ve: hacia dónde mira de verdad el jugador no cambia, y al acabar la vuelta queda mirando igual que antes
    @SubscribeEvent
    static void onCameraAngles(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.SPIN_CAMERA.get() || mc.player == null || !mc.options.getCameraType().isFirstPerson()
                || event.getCamera().getEntity() != mc.player) {
            leanDown = leanRight = 0.0f;
            return;
        }
        float offset = SpinAnimator.cameraYawOffset(mc.player, (float) event.getPartialTick());
        if (offset != 0.0f) {
            event.setYaw(event.getYaw() + offset);
        }
        // Y se ladea con el cuerpo, que gira en diagonal (entra y sale con suavidad)
        float[] lean = SpinAnimator.cameraLean(mc.player, offset, (float) event.getPartialTick());
        long now = System.nanoTime();
        float follow = mc.isPaused() ? 0.0f : 1.0f - (float) Math.exp(-LEAN_SPEED * Mth.clamp((now - leanNanos) / 1.0e9f, 0.0f, 0.1f));
        leanNanos = now;
        leanDown += (lean[0] - leanDown) * follow;
        leanRight += (lean[1] - leanRight) * follow;
        if (Math.abs(leanDown) > 0.02f || Math.abs(leanRight) > 0.02f) {
            event.setPitch(Mth.clamp(event.getPitch() + leanDown, -90.0f, 90.0f));
            event.setRoll(event.getRoll() + leanRight);
        }
    }

    private static final float LEAN_SPEED = 20.0f;
    private static float leanDown;
    private static float leanRight;
    private static long leanNanos;

    // Al salir del mundo se olvida todo
    // Tu jugador es otro (reapareció o cambió de dimensión): la carga a medias se suelta sin golpe y los demás dejan de verla
    static void onNewPlayer(LocalPlayer player) {
        if (state == State.CHARGING) {
            send(SpinAction.CHARGE_CANCEL);
        }
        ChargeFx.stop(player);
        state = State.IDLE;
        holdTicks = 0;
        chargeUp = false;
        wasEvading = false;
        flurryJumpPending = false;
        runSlashPlantPending = false;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        state = State.IDLE;
        holdTicks = 0;
        chargeUp = false;
        wasEvading = false;
        flurryJumpPending = false;
        runSlashPlantPending = false;
        lossAt = Long.MIN_VALUE / 2;
        ChargeFx.clear();
        SpinTrail.clear();
        SweepMarks.clear();
    }
}
