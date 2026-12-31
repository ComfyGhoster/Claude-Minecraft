package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfystales.client.ui.TalesSkin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;

// Lo mismo que AbstractButtonMixin, para los deslizadores (volumen, distancia de renderizado, campo de visión...)
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
    // La posición del deslizador, de 0 a 1
    @Shadow
    protected double value;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void comfystales$skin(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (TalesSkin.drawSlider((AbstractSliderButton) (Object) this, value, graphics)) {
            ci.cancel();
        }
    }
}
