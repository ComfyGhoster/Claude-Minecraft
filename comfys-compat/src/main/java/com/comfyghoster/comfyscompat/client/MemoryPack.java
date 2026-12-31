package com.comfyghoster.comfyscompat.client;

import com.comfyghoster.comfyscompat.ComfysCompat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;

// Un paquete de recursos INTERNO de Comfy's Compat, siempre activo y encima de los demás (resources/resourcepacks/menos_memoria).
// Corrige archivos de otros mods que gastan memoria de la gráfica sin necesidad:
//  - Falling Leaves: su atlas de hojas metía TODAS las texturas de partículas de todos los mods (la carpeta "particle"): una copia
//    entera del atlas de partículas, 8192 x 8192 (~256 MB), para usar solo sus 15 hojas. Un "filtro" de atlas (de Minecraft) quita
//    del suyo todo lo que no es de Falling Leaves. (Ningún otro mod ni paquete del modpack le añade tipos de hoja con partículas.)
public final class MemoryPack {
    private MemoryPack() {
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath(ComfysCompat.MODID, "resourcepacks/menos_memoria"),
                PackType.CLIENT_RESOURCES, Component.literal("Comfy's Compat: menos memoria"), PackSource.BUILT_IN, true,
                Pack.Position.TOP);
    }
}
