package com.comfyghoster.comfyshud.client.settings;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

// La TECLA de los ajustes de los mods Comfy's (por defecto la I): abre nuestra pantalla de ajustes estilo Bedrock desde la partida.
// Es un KeyMapping: sale en Opciones > Controles (en su propia categoría, "Comfy's") y cada jugador la puede cambiar allí.
// Solo funciona jugando (IN_GAME): no se dispara mientras escribes en el chat ni con otra pantalla abierta
public final class SettingsKey {
    public static final KeyMapping OPEN = new KeyMapping("key.comfyshud.settings", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "key.categories.comfyshud");

    // El editor del HUD: sin tecla de fábrica (para no chocar con otros mods); quien la quiera, la elige en Controles
    public static final KeyMapping HUD_EDITOR = new KeyMapping("key.comfyshud.hud_editor", KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN, "key.categories.comfyshud");

    private SettingsKey() {
    }

    // Al arrancar el juego: se le da a conocer la tecla a Minecraft (bus del mod)
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
        event.register(HUD_EDITOR);
    }

    // Cada tick: si se ha pulsado, se abre la pantalla de ajustes (al cerrarla se vuelve a la partida)
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                mc.setScreen(new SettingsScreen(null));
            }
        }
        while (HUD_EDITOR.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                mc.setScreen(new HudEditorScreen(null));
            }
        }
    }
}
