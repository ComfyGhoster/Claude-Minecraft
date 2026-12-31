package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.network.chat.Component;

// Deja leer el título, la fase y el porcentaje de las pantallas de progreso de Minecraft
@Mixin(ProgressScreen.class)
public interface ProgressScreenAccessor {
    @Accessor("header")
    Component comfystales$header();

    @Accessor("stage")
    Component comfystales$stage();

    @Accessor("progress")
    int comfystales$progress();
}
