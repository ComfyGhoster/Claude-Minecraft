package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.loading.progress.ProgressMeter;
import net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay;

// La pantalla de carga de NeoForge tiene además la ventana de carga temprana (la de "cargando mods") y su barra de progreso: al
// sustituirla hay que cerrarlas igual que haría ella al acabar
@Mixin(value = NeoForgeLoadingOverlay.class, remap = false)
public interface NeoForgeLoadingOverlayAccessor {
    @Accessor("displayWindow")
    DisplayWindow comfystales$displayWindow();

    @Accessor("progressMeter")
    ProgressMeter comfystales$progressMeter();
}
