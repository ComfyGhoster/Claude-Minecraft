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
    // La última pérdida de carga por esquivar/dash: cuánta llevaba justo antes, cuándo fue, y lo que dura la bajada animada de la barra
    private static long lossFromCharged;
    private static long lossAt = Long.MIN_VALUE / 2;
    private static final int LOSS_TICKS = 16;
    // ¿Estaba esquivando o haciendo dash en el tick anterior? (para cobrar la pérdida de carga una sola vez por movimiento)
    private static boolean wasEvading;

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
        SpinAnimator.tick();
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
        boolean evading = MovementsCompat.isEvadePressed() || MovementsCompat.isAnimating(player);
        SpinAnimator.suspend(player, evading);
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
                holdTicks = attackDown && !evading && (sword || kickReady) && canCharge(player) ? holdTicks + 1 : 0;
                // Apuntando a un bloque se está picando (telarañas...), no cargando
                if (holdTicks >= HOLD_DELAY_TICKS && ticks >= cooldownUntil && !aimingAtBlock(mc)) {
                    state = State.WAIT;
                    kickMode = !sword;
                    if (!kickMode) {
                        BetterCombatCompat.setAttacksDisabled(player, true);
                    }
                }
            }
            case WAIT -> {
                boolean down = attackDown;
                boolean valid = kickMode ? kickReady : sword;
                if (!down || !valid || !canCharge(player)) {
                    finish(player);
                } else if (!evading && !BetterCombatCompat.isSwinging(mc) && FistController.readyForCharge()) {
                    state = State.CHARGING;
                    chargeStartedAt = ticks;
                    SpinAnimator.play(player, localAction(SpinAction.CHARGE_START));
                    ChargeFx.start(player);
                    send(SpinAction.CHARGE_START);
                }
            }
            case CHARGING -> {
                boolean down = attackDown;
                boolean valid = kickMode ? kickReady : sword;
                // Cargando no se puede correr
                player.setSprinting(false);
                if (!valid || !canCharge(player)) {
                    cancel(player);
                } else if (!down && !evading) {
                    // (si se suelta en pleno esquive o dash, el giro espera a que termine para no tapar su animación)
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
        return kickMode ? action.asKick() : action;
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
        SpinAction shown = localAction(action);
        SpinAnimator.play(player, shown);
        SpinTrail.start(player, shown);
        if (kickMode) {
            LegSweepEvents.fire(player);
        }
        send(action);
        cooldownUntil = ticks + Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get());
        finish(player);
    }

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
        // (En la patada no se toca a Better Combat: del combate a mano se ocupa FistController)
        if (!kickMode) {
            BetterCombatCompat.setAttacksDisabled(player, false);
        }
        kickMode = false;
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
                && !player.isSwimming() && !player.isSleeping();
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

    // Cargando se anda despacio, como al tensar un arco
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (state == State.CHARGING) {
            float speed = Config.CHARGE_WALK_SPEED.get().floatValue();
            event.getInput().forwardImpulse *= speed;
            event.getInput().leftImpulse *= speed;
        }
    }

    // Al salir del mundo se olvida todo
    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        state = State.IDLE;
        holdTicks = 0;
        ChargeFx.clear();
        SpinTrail.clear();
        SweepMarks.clear();
    }
}
