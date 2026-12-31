package com.comfyghoster.comfystales.mixin;

import java.util.Optional;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;

// Deja leer los datos de la pantalla de carga de Minecraft (qué se está cargando, qué hacer al acabar...), para poner la nuestra
// en su lugar con los mismos datos
@Mixin(LoadingOverlay.class)
public interface LoadingOverlayAccessor {
    @Accessor("reload")
    ReloadInstance comfystales$reload();

    @Accessor("onFinish")
    Consumer<Optional<Throwable>> comfystales$onFinish();

    @Accessor("fadeIn")
    boolean comfystales$fadeIn();
}
