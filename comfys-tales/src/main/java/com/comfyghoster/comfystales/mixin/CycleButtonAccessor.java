package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.components.CycleButton;

// Deja llamar al método privado de Minecraft que pasa un botón de valores al anterior (-1) o al siguiente (+1). Lo usan las flechas
// ◀ ▶ que la piel de Tales pone a los lados de esos botones (ver TalesSkin): así se cambia el valor exactamente como lo haría
// Minecraft (se guarda y se aplica igual)
@Mixin(CycleButton.class)
public interface CycleButtonAccessor {
    @Invoker("cycleValue")
    void comfystales$cycle(int delta);
}
