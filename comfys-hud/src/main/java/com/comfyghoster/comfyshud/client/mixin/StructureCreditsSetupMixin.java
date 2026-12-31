package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

import com.comfyghoster.comfyshud.ComfysHud;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

// ARREGLO DE UN CIERRE del modpack (2026-11-20): Structure Credits (opcional: @Pseudo no falla si no está instalado) se apunta al
// tick del cliente de Architectury durante FMLClientSetupEvent. Ese evento corre en hilos paralelos mientras el juego carga, y a la
// vez el hilo principal ya está recorriendo esa misma lista de Architectury (que no está preparada para varios hilos): si coinciden
// en el mismo instante, ConcurrentModificationException y Minecraft se cierra en la pantalla de carga. Depende de milésimas, por
// eso unas veces arranca y otras no.
// La solución: su preparación se hace igual, pero con enqueueWork, que la deja para el hilo principal en un momento seguro (es lo
// que NeoForge recomienda para cualquier cosa que no sea segura entre hilos). "require = 0": si otra versión cambia el método, no
// pasa nada
@Pseudo
@Mixin(targets = "com.eccarrascon.structurecredits.neoforge.StructureCreditsClientForge", remap = false)
public abstract class StructureCreditsSetupMixin {
    @WrapMethod(method = "onClientSetup", require = 0)
    private static void comfyshud$onMainThread(FMLClientSetupEvent event, Operation<Void> original) {
        event.enqueueWork(() -> {
            ComfysHud.LOGGER.debug("Setting up Structure Credits on the main thread ({})", Thread.currentThread().getName());
            original.call(event);
        });
    }
}
