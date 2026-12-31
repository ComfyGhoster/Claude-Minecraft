package com.comfyghoster.comfysreload.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.packs.CompositePackResources;
import net.minecraft.server.packs.PackResources;

// Un paquete con "overlays" (subcarpetas según la versión) es en realidad una pila de paquetes: aquí se ven todos
@Mixin(CompositePackResources.class)
public interface CompositePackResourcesAccessor {
    @Accessor("packResourcesStack")
    List<PackResources> comfysreload$getStack();
}
