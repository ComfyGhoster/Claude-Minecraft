package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfystales.client.ui.TalesSkin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;

// Antes de que Minecraft dibuje un botón, pregunta a la piel de Comfy's Tales: si es un botón de una pantalla de Tales, lo dibuja
// ella con nuestro estilo y Minecraft se salta el suyo. En el resto de pantallas no cambia nada.
// También: en los botones de varios valores que llevan las flechas ◀ ▶ de la piel, un clic en la flecha de la izquierda (o la tecla
// izquierda con el botón elegido) pasa al valor ANTERIOR, y la de la derecha al siguiente
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void comfystales$skin(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (TalesSkin.drawButton((AbstractButton) (Object) this, graphics, mouseX, mouseY)) {
            ci.cancel();
        }
    }

    @Inject(method = "onClick", at = @At("HEAD"), cancellable = true)
    private void comfystales$arrowClick(double mouseX, double mouseY, CallbackInfo ci) {
        if (TalesSkin.clickArrow((AbstractButton) (Object) this, mouseX)) {
            ci.cancel();
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void comfystales$arrowKey(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (TalesSkin.arrowKey((AbstractButton) (Object) this, keyCode)) {
            cir.setReturnValue(true);
        }
    }
}
