package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.HungerSync;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

// CORRER CON HAMBRE. En Minecraft, con 3 muslos o menos no se puede correr; aquí sí (LocalPlayerHungrySprintMixin), pero:
// - algo más despacio (hungrySprintMultiplier; sigue siendo más rápido que andar) y sin "correr rápido" (FastSprint)
// - cojeando (lo dibuja HungerLimp de Comfy's Animations)
// - con una probabilidad muy baja de TROPEZAR (hungryTripChance, por segundo corriendo): cae de bruces y se levanta, sin daño
// Todo lo decide el cliente, que es quien mueve al jugador; el servidor solo avisa a los demás del tropiezo
public final class HungrySprint {
    private static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "hungry_sprint");
    // Hay que llevar este rato corriendo para poder tropezar (ticks), y tras un tropiezo no hay otro en un buen rato
    private static final int RUN_BEFORE_TRIP = 30;
    private static final int TRIP_REST = 200;
    // Lo que se está en el suelo sin control (ticks; la animación dura un poco más) y el empujón hacia delante al caer
    public static final int TRIP_LOCK = 26;
    private static final double TRIP_PUSH = 0.3;

    private static int running;
    private static long restUntil;

    private HungrySprint() {
    }

    // Con hambre (en creativo o volando no cuenta: Minecraft ya deja correr)
    static boolean isHungry(LocalPlayer player) {
        return player.getFoodData().getFoodLevel() <= HungerSync.HUNGRY_FOOD && !player.getAbilities().mayfly;
    }

    // ¿Le dejamos correr aunque tenga hambre? En el agua no: nadar rápido sigue pidiendo comida, como siempre
    public static boolean allows(LocalPlayer player) {
        return Config.HUNGRY_SPRINT.get() && !player.isInWater();
    }

    static void tick(Minecraft mc, LocalPlayer player) {
        boolean limping = Config.HUNGRY_SPRINT.get() && player.isSprinting() && isHungry(player) && !player.isPassenger() && !player.isInWater();
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            double amount = Config.HUNGRY_SPRINT_MULTIPLIER.get() - 1.0;
            AttributeModifier current = speed.getModifier(MODIFIER_ID);
            if (limping && amount < 0.0) {
                // (como en FastSprint: se repone si el servidor, al mandar los atributos, lo borra)
                if (current == null || current.amount() != amount) {
                    speed.removeModifier(MODIFIER_ID);
                    speed.addTransientModifier(new AttributeModifier(MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
            } else if (current != null) {
                speed.removeModifier(MODIFIER_ID);
            }
        }
        running = limping ? running + 1 : 0;
        if (running < RUN_BEFORE_TRIP || MovementController.now() < restUntil || !player.onGround() || !MovementController.canMove(player)
                || MovementController.isSliding() || MoveAnimator.isActing(player) || player.swinging || player.isUsingItem()
                || mc.options.keyAttack.isDown()) {
            return;
        }
        // (la probabilidad es por segundo: repartida entre sus 20 ticks)
        if (player.getRandom().nextDouble() < Config.HUNGRY_TRIP_CHANCE.get() / 20.0) {
            trip(player);
        }
    }

    static void trip(LocalPlayer player) {
        running = 0;
        restUntil = MovementController.now() + TRIP_REST;
        MovementController.lockFor(player, TRIP_LOCK);
        Vec3 forward = MovementController.forward(player);
        player.setDeltaMovement(forward.x * TRIP_PUSH, player.getDeltaMovement().y, forward.z * TRIP_PUSH);
        MovementController.perform(player, Move.TRIP);
    }

    static void reset() {
        running = 0;
        restUntil = 0;
    }
}
