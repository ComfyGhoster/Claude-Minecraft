package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.EditBox;

// Deja saber qué trozo de una caja de texto está elegido: la galería pinta la selección en verde (la de Minecraft es azul)
@Mixin(EditBox.class)
public interface EditBoxAccessor {
    @Accessor("displayPos")
    int comfystales$displayPos();

    @Accessor("highlightPos")
    int comfystales$highlightPos();

    @Accessor("highlightPos")
    void comfystales$highlightPos(int pos);
}
