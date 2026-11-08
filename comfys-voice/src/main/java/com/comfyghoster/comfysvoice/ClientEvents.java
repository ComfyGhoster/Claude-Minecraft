package com.comfyghoster.comfysvoice;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Eventos que solo existen en el cliente (el juego con ventana).
// Detectamos la pulsación del botón de atacar directamente en el teclado/ratón, en vez de usar el evento
// InteractionKeyMappingTriggered, porque mods como Better Combat cancelan el ataque de Minecraft antes de
// que ese evento se dispare y entonces no nos enteraríamos del clic.
@EventBusSubscriber(modid = ComfysVoice.MODID, value = Dist.CLIENT)
public class ClientEvents {
    // Cuándo (en milisegundos reales) se envió el último aviso de ataque al servidor
    private static long lastSentMs = 0;

    @SubscribeEvent
    static void onMouseButton(InputEvent.MouseButton.Post event) {
        // Al pulsar el botón suena al instante; mientras se mantiene, se encarga onClientTick
        if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyAttack.matchesMouse(event.getButton())) {
            onAttackPressed();
        }
    }

    // Por si el jugador ha asignado el ataque a una tecla en vez de al ratón
    @SubscribeEvent
    static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyAttack.matches(event.getKey(), event.getScanCode())) {
            onAttackPressed();
        }
    }

    // Mientras se mantiene pulsado el botón de atacar, repetimos el sonido cada cierto tiempo
    // (más espaciado que el tiempo de espera normal para que no resulte pesado). No si se está cargando el giro de
    // Comfy's Combat: mantenerlo es parte de la carga, no golpes seguidos. Tampoco peleando a puñetazos (mano vacía o, con
    // Comfy's Combat, algo que no es un arma): así no se encadenan golpes (un golpe por clic, y cada clic ya suena al pulsar)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.keyAttack.isDown() && mc.player != null && !CombatCompat.fightsWithFists(mc)
                && System.currentTimeMillis() - lastSentMs >= Config.HOLD_ATTACK_INTERVAL_MS.get()
                && !CombatCompat.isChargingSpin()) {
            onAttackPressed();
        }
    }

    private static void onAttackPressed() {
        Minecraft mc = Minecraft.getInstance();
        // Nada de sonido en menús, ni sin mundo cargado
        if (mc.player == null || mc.level == null || mc.screen != null) {
            return;
        }
        // Si el cursor apunta a un bloque, el jugador está picando, no atacando: sin sonido
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            return;
        }
        lastSentMs = System.currentTimeMillis();
        // Si Comfy's Thoughts dice ahora un grito de combate, el gruñido de ataque se omite (no suenan dos voces a la vez)
        if (ThoughtsCompat.thoughtsHandlesAttack()) {
            return;
        }
        PacketDistributor.sendToServer(new AttackPayload());
    }
}
