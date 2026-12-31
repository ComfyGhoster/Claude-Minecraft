package com.comfyghoster.comfystales.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfystales.client.TalesPause;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

// Parche OPCIONAL para el mod Tips (de Darkhax): mueve sus consejos ("Dato: ...") en el menú de pausa de Tales para que la barra
// de cine no los corte (ver TalesPause.beginTip). @Pseudo y require = 0: si Tips no está instalado o cambia por dentro, este
// parche simplemente no se aplica y no pasa nada.
@Pseudo
@Mixin(targets = "net.darkhax.tipsmod.common.impl.client.TipRenderer", remap = false)
public class TipRendererMixin {
    @Inject(method = "drawTip", at = @At("HEAD"), require = 0, remap = false)
    private void comfystales$moveTip(GuiGraphics graphics, Screen screen, CallbackInfo ci) {
        TalesPause.beginTip(graphics, screen);
    }

    @Inject(method = "drawTip", at = @At("RETURN"), require = 0, remap = false)
    private void comfystales$restoreTip(GuiGraphics graphics, Screen screen, CallbackInfo ci) {
        TalesPause.endTip(graphics);
    }
}
