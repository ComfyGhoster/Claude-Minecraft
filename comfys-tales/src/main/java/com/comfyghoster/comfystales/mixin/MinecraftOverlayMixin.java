package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.comfyghoster.comfystales.client.loading.TalesLoadingOverlay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Overlay;

// Cuando Minecraft (o NeoForge) pone su pantalla de carga, se cambia por la de Comfy's Tales
@Mixin(Minecraft.class)
public abstract class MinecraftOverlayMixin {
    @ModifyVariable(method = "setOverlay", at = @At("HEAD"), argsOnly = true)
    private Overlay comfystales$replaceOverlay(Overlay overlay) {
        return TalesLoadingOverlay.replace((Minecraft) (Object) this, overlay);
    }
}
