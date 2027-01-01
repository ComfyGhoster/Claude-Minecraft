package com.comfyghoster.comfysmovements.client;

import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.MovePayload;
import com.comfyghoster.comfysmovements.PlayerMaps;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

// CORRER RÁPIDO, con la misma tecla de correr:
// - pulsar o mantener correr = correr (lo de siempre de Minecraft)
// - ya corriendo, y tras SOLTAR la tecla, volver a MANTENERLA = correr rápido mientras la sostengas; al soltarla, vuelve a correr normal
// Se lee la tecla "de verdad" (si está físicamente pulsada), así funciona también con la opción de Minecraft de correr "alternando".
// La velocidad: un modificador del atributo de velocidad (como las pociones), solo en este ordenador: en Minecraft el movimiento del jugador
// lo calcula su propio cliente. Al servidor se le avisa (FAST_SPRINT_START/END) solo para que los demás vean los brazos de dibujo animado
// (StepAnimator los dibuja con isFast)
public final class FastSprint {
    private static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "fast_sprint");

    // Corriendo y con la tecla ya soltada desde que empezó a correr (la siguiente vez que la mantenga, corre rápido)
    private static boolean armed;
    private static boolean fast;
    private static boolean notified;
    // Los demás jugadores que corren rápido (lo avisa el servidor)
    private static final Map<Player, Boolean> REMOTE = PlayerMaps.create();

    private FastSprint() {
    }

    // Cada tick, para el jugador de este ordenador (lo llama MovementController)
    static void tick(Minecraft mc, LocalPlayer player) {
        boolean held = held(mc);
        boolean flying = FlyMoves.isFlying(player);
        if (!player.isSprinting()) {
            armed = false;
        } else if (!held) {
            armed = true;
        }
        boolean can = Config.FAST_SPRINT.get() && player.isSprinting() && player.input.hasForwardImpulse() && !player.isInWater()
                && !player.isSwimming() && !player.isFallFlying() && !player.isPassenger() && (flying || !player.getAbilities().flying)
                && !player.isCrouching() && !MovementController.isStunned()
                // (con hambre se corre, pero a duras penas: HungrySprint)
                && (flying || !HungrySprint.isHungry(player));
        fast = can && armed && held;
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            double amount = Config.FAST_SPRINT_MULTIPLIER.get() - 1.0;
            AttributeModifier current = speed.getModifier(MODIFIER_ID);
            if (fast && amount > 0.0) {
                // (se vuelve a poner si falta: cuando el servidor manda los atributos del jugador, Minecraft borra los que solo tenía el cliente)
                if (current == null || current.amount() != amount) {
                    speed.removeModifier(MODIFIER_ID);
                    speed.addTransientModifier(new AttributeModifier(MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
            } else if (current != null) {
                speed.removeModifier(MODIFIER_ID);
            }
        }
        if (fast != notified) {
            notified = fast;
            PacketDistributor.sendToServer(new MovePayload((fast ? Move.FAST_SPRINT_START : Move.FAST_SPRINT_END).ordinal()));
        }
    }

    // ¿Mantiene la tecla de correr? (con un menú abierto, no)
    static boolean held(Minecraft mc) {
        return devHeld != null ? devHeld : mc.screen == null && physicallyDown(mc);
    }

    // ¿Está la tecla de correr físicamente pulsada? (teclado o botón del ratón)
    static boolean physicallyDown(Minecraft mc) {
        InputConstants.Key key = mc.options.keySprint.getKey();
        long window = mc.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() != InputConstants.UNKNOWN.getValue()
                && InputConstants.isKeyDown(window, key.getValue());
    }

    // ¿Corre rápido este jugador? (el de este ordenador, o uno de los demás según avisó el servidor; si ya no corre, no)
    public static boolean isFast(AbstractClientPlayer player) {
        if (player == Minecraft.getInstance().player) {
            return fast;
        }
        return player.isSprinting() && REMOTE.getOrDefault(player, false);
    }

    // El servidor avisa de que otro jugador empieza o deja de correr rápido
    static void onRemote(AbstractClientPlayer player, boolean on) {
        if (on) {
            REMOTE.put(player, true);
        } else {
            REMOTE.remove(player);
        }
    }

    // Para las pruebas: la tecla de correr "pulsada" (true/false) en vez de la de verdad; null = la de verdad
    static Boolean devHeld;

    static void reset() {
        HungrySprint.reset();
        armed = false;
        fast = false;
        notified = false;
    }
}
