package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.Button;

// Deja leer qué hace un botón al pulsarlo. Sirve para saber de qué mod es un botón de la pausa: muchos mods usan el botón normal
// de Minecraft, pero lo que hace al pulsarlo es código de su mod
@Mixin(Button.class)
public interface ButtonAccessor {
    @Accessor("onPress")
    Button.OnPress comfystales$onPress();
}
