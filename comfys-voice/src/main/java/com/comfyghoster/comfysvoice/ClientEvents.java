package com.comfyghoster.comfysvoice;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

// Eventos que solo existen en el cliente (el juego con ventana).
// Detectamos la pulsación del botón de atacar directamente en el teclado/ratón, en vez de usar el evento
// InteractionKeyMappingTriggered, porque mods como Better Combat cancelan el ataque de Minecraft antes de
// que ese evento se dispare y entonces no nos enteraríamos del clic.
@EventBusSubscriber(modid = ComfysVoice.MODID, value = Dist.CLIENT)
public class ClientEvents {
    // Cuándo (VoiceState.now) se envió el último aviso de ataque al servidor
    private static long lastSentMs = 0;
    // Ticks de cliente desde que se cerró la última pantalla (menú de pausa, inventario...). Empieza "lejos" para no bloquear nada
    private static int ticksSinceScreen = 100;
    // ¿El clic que está en curso empezó con una pantalla abierta? (p. ej. el clic en "Volver al juego"). Ese clic es del menú,
    // no un golpe: ni suena al pulsar ni, si se mantiene el botón, se repite. Se olvida al soltar el botón
    private static boolean pressFromScreen = false;
    // Ticks que se ignoran tras cerrar una pantalla (por si la tecla o el clic que la cerró llega un instante después)
    private static final int SCREEN_GRACE_TICKS = 2;

    // ANTES de que la pantalla abierta reciba el clic: el botón "Volver al juego" del menú de pausa cierra el menú en cuanto se
    // pulsa, así que en el evento Post (después) ya no hay pantalla y el clic parecía un golpe. Aquí todavía se ve el menú abierto
    @SubscribeEvent
    static void onMouseButtonPre(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getAction() == GLFW.GLFW_PRESS && mc.options.keyAttack.matchesMouse(event.getButton())) {
            pressFromScreen = mc.screen != null;
        }
    }

    @SubscribeEvent
    static void onMouseButton(InputEvent.MouseButton.Post event) {
        // Al pulsar el botón suena al instante; mientras se mantiene, se encarga onClientTick
        if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyAttack.matchesMouse(event.getButton())) {
            if (pressFromScreen) {
                ComfysVoice.LOGGER.debug("Click ignored: it was a click on a menu, not an attack");
                return;
            }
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

    // Al empezar cada tick: cuenta el tiempo desde que hubo una pantalla abierta, y olvida el clic del menú al soltar el botón
    @SubscribeEvent
    static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            ticksSinceScreen = 0;
        } else if (ticksSinceScreen < 100) {
            ticksSinceScreen++;
        }
        if (pressFromScreen && mc.screen == null && !mc.options.keyAttack.isDown()
                && GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            pressFromScreen = false;
        }
    }

    // Mientras se mantiene pulsado el botón de atacar, repetimos el sonido cada cierto tiempo
    // (más espaciado que el tiempo de espera normal para que no resulte pesado). No si se está cargando el giro de
    // Comfy's Combat: mantenerlo es parte de la carga, no golpes seguidos. Tampoco peleando a puñetazos (mano vacía o, con
    // Comfy's Combat, algo que no es un arma): así no se encadenan golpes (un golpe por clic, y cada clic ya suena al pulsar)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.keyAttack.isDown() && mc.player != null && !pressFromScreen && !CombatCompat.fightsWithFists(mc)
                && VoiceState.now() - lastSentMs >= Config.HOLD_ATTACK_INTERVAL_MS.get()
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
        // Justo después de cerrar un menú (el mismo clic o tecla que lo cerró): tampoco es un golpe
        if (ticksSinceScreen < SCREEN_GRACE_TICKS) {
            ComfysVoice.LOGGER.debug("Attack ignored: a screen was closed {} ticks ago", ticksSinceScreen);
            return;
        }
        // Si el cursor apunta a un bloque, el jugador está picando, no atacando: sin sonido
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            return;
        }
        // Montado a mano limpia no se puede golpear (Comfy's Combat): sin gruñido
        if (CombatCompat.cannotHitMounted(mc)) {
            return;
        }
        // Con Comfy's Combat la voz la pide cada golpe cuando sale de verdad (ClientVoiceApi.strike), no el clic
        if (CombatCompat.strikesSpeak()) {
            return;
        }
        lastSentMs = VoiceState.now();
        // Si Comfy's Thoughts dice ahora un grito de combate, el gruñido de ataque se omite (no suenan dos voces a la vez)
        if (ThoughtsCompat.thoughtsHandlesAttack()) {
            return;
        }
        if (ClientVoiceApi.send(new AttackPayload())) {
            sentCount++;
        }
    }

    // Cuántos avisos de ataque se han enviado (solo lo mira la prueba automática DevVoiceTest)
    static int sentCount = 0;
}
