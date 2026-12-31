package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La estocada del salto con espada (como Link en Ocarina of Time):
// 1. Corriendo con una espada en la mano, SALTAR deja la estocada "preparada" durante ese salto (no pasa nada a la vista)
// 2. En el aire, el CLIC IZQUIERDO hace que el personaje agarre la espada con las dos manos y se lance hacia delante casi acostado,
//    con la espada recta al frente (pose en el aire, JumpStabAnimations), con un impulso hacia delante y el grito del gran giro
//    (lo pide el servidor, ServerFists)
// 3. Al caer, la punta de la espada golpea el suelo en una estocada recta, más larga que una normal, que golpea a todo lo que esté
//    en línea (la resuelve el servidor con Strike.JUMP_STAB), y el personaje se queda tumbado un instante, sin poder moverse
//    (jumpStabRecoverySeconds), por lo pesado del golpe
// Sin clic en el aire no hay estocada: el salto es un salto normal (y el clic es el golpe normal de la espada). Ir al agua, trepar,
// montar, volar o soltar la espada lo cancela.
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class JumpStabController {
    // Ticks máximos en el aire antes de darlo por perdido
    private static final int MAX_AIR_TICKS = 100;

    // armed = saltó corriendo con espada y aún no ha aterrizado; active = ya lanzó la espada (con el clic) y espera caer
    private static boolean armed;
    private static boolean active;
    private static long ticks;
    private static long startedAt;
    private static long cooldownUntil;
    // Hasta cuándo está tumbado en el suelo tras la estocada, sin poder moverse
    private static long lockUntil;
    private static boolean wasOnGround = true;
    // Ticks seguidos corriendo
    private static int sprintTicks;

    private JumpStabController() {
    }

    static boolean isActive() {
        return active;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            armed = false;
            active = false;
            wasOnGround = true;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        // (con hacha no hay estocada del salto: su golpe tras correr es el hachazo con salto)
        boolean sword = com.comfyghoster.comfyscombat.Weapons.of(player.getMainHandItem()) == com.comfyghoster.comfyscombat.Weapons.Weapon.SWORD;
        boolean onGround = player.onGround();
        // Cuánto lleva corriendo sin parar (cuenta también el salto: en el aire se sigue corriendo)
        sprintTicks = player.isSprinting() ? sprintTicks + 1 : 0;

        if (active) {
            if (!sword || !canKeep(player) || ticks - startedAt > MAX_AIR_TICKS) {
                cancel(player);
            } else if (onGround) {
                land(player);
            }
        } else if (armed) {
            // La preparación vale hasta aterrizar (o hasta que algo la anule)
            if (onGround || !sword || !canKeep(player)) {
                armed = false;
            }
        } else if (Config.JUMP_STAB.get() && sword && wasOnGround && !onGround && player.getDeltaMovement().y > 0.2
                && player.isSprinting() && sprintTicks >= Config.toTicks(Config.SPRINT_ATTACK_SECONDS.get())
                && ticks >= cooldownUntil && canArm(mc, player)) {
            // Despegó este tick tras correr lo suficiente (sprintAttackSeconds) y con la espada en la mano: queda lista para el
            // clic. Con menos carrera, el clic en el aire es el tajo en diagonal
            armed = true;
        }
        wasOnGround = onGround;
    }

    // ¿Se puede preparar? Nada de otras acciones del combate o de Comfy's Movements en marcha
    private static boolean canArm(Minecraft mc, LocalPlayer player) {
        return mc.screen == null && canKeep(player) && !player.isUsingItem() && !FistController.isBusy() && !SpinController.isBusy()
                && !MovementsCompat.isBusyInAir();
    }

    // ¿Sigue valiendo en el aire?
    private static boolean canKeep(LocalPlayer player) {
        return player.isAlive() && !player.isInWater() && !player.isSwimming() && !player.onClimbable() && !player.isPassenger()
                && !player.isFallFlying() && !player.getAbilities().flying && !player.isSleeping()
                && !com.comfyghoster.comfyscombat.Downed.isDowned(player);
    }

    // El clic en el aire: lanza la espada
    private static void start(LocalPlayer player) {
        armed = false;
        active = true;
        startedAt = ticks;
        FistAnimator.playJumpStabAir(player);
        send(FistAction.JUMP_STAB_START);
        // Se impulsa hacia delante al lanzarse, con la espada por delante: el salto llega más lejos
        push(player, Config.JUMP_STAB_IMPULSE.get());
    }

    private static void land(LocalPlayer player) {
        active = false;
        // Tumbado en el suelo, sin poder moverse, mientras dura el golpe pesado (jumpStabRecoverySeconds); el tiempo de espera
        // para otra estocada cuenta desde que se levanta
        lockUntil = ticks + Config.toTicks(Config.JUMP_STAB_RECOVERY_SECONDS.get());
        cooldownUntil = lockUntil + Config.toTicks(Config.JUMP_STAB_COOLDOWN_SECONDS.get());
        player.setSprinting(false);
        FistAnimator.playJumpStabLand(player);
        send(FistAction.JUMP_STAB_LAND);
        // Se desliza hacia delante con la estocada: llega aún más lejos
        push(player, Config.JUMP_STAB_LUNGE.get());
    }

    // Mientras está tumbado tras el golpe no se puede andar, correr ni saltar
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (ticks < lockUntil) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().jumping = false;
        }
    }

    // Se cancela: la pose se quita (y los demás dejan de verla). Sin estocada al caer
    private static void cancel(LocalPlayer player) {
        if (!active) {
            return;
        }
        active = false;
        FistAnimator.stop(player);
        send(FistAction.GUARD_STOP);
    }

    private static void push(LocalPlayer player, double amount) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (amount > 0.0 && flat.lengthSqr() > 1.0E-4) {
            Vec3 push = flat.normalize().scale(amount);
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x + push.x, motion.y, motion.z + push.z);
        }
    }

    private static void send(FistAction action) {
        PacketDistributor.sendToServer(new FistPayload(action.ordinal(), 0, 0, -1));
    }

    // El clic izquierdo en el aire, tras saltar corriendo con la espada: lanza la espada (y ese clic ya no es un golpe normal).
    // Con la espada ya lanzada, los clics hasta caer no hacen nada. Prioridad alta para quitarle el clic al combo de espada
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !event.isAttack()) {
            return;
        }
        if (active || ticks < lockUntil) {
            // (también tumbado en el suelo tras el golpe: nada de atacar hasta levantarse)
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (armed && !player.onGround() && Config.JUMP_STAB.get() && canKeep(player)
                && com.comfyghoster.comfyscombat.Weapons.of(player.getMainHandItem()) == com.comfyghoster.comfyscombat.Weapons.Weapon.SWORD
                && !PlungeController.wants(player) && !AirRisingController.wants(player)) {
            // (mirando bastante hacia abajo, gana la estocada en picado; mirando bastante arriba, el barrido al cielo)
            event.setCanceled(true);
            event.setSwingHand(false);
            start(player);
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        armed = false;
        active = false;
        lockUntil = 0;
        sprintTicks = 0;
        wasOnGround = true;
    }
}
