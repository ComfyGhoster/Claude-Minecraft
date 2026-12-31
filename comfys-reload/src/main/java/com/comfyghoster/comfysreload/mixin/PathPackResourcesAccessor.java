package com.comfyghoster.comfysreload.mixin;

import java.nio.file.Path;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.packs.PathPackResources;

// La carpeta de un paquete de recursos "suelto" (no comprimido), para listar todos sus archivos
@Mixin(PathPackResources.class)
public interface PathPackResourcesAccessor {
    @Accessor("root")
    Path comfysreload$getRoot();
}
