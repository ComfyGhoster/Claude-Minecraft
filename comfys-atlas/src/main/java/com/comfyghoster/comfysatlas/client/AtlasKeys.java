package com.comfyghoster.comfysatlas.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

// Las teclas de Comfy's Atlas (se cambian en Opciones → Controles). M de serie, solo durante el juego (no en menús)
public final class AtlasKeys {
    public static final KeyMapping OPEN = new KeyMapping("key.comfysatlas.open", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M, "key.categories.comfysatlas");

    private AtlasKeys() {
    }
}
