package com.comfyghoster.comfysreload.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.ReloadableResourceManager;

// Deja leer y cambiar el "gestor interno" del gestor de recursos (la lista de paquetes que se usa para leer archivos),
// sin ejecutar los oyentes de recarga (texturas, modelos, sonidos...) como haría createReload
@Mixin(ReloadableResourceManager.class)
public interface ReloadableResourceManagerAccessor {
    @Accessor("resources")
    CloseableResourceManager comfysreload$getResources();

    @Accessor("resources")
    void comfysreload$setResources(CloseableResourceManager resources);
}
