package com.comfyghoster.comfyscompat.client;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.BlockAndTintGetter;

// Lo que SodiumRenderContextAccess añade al dibujante de bloques de Sodium (para no tener que nombrar clases de Sodium al compilar)
public interface SodiumBlockContext {
    BlockAndTintGetter comfyscompat$level();

    void comfyscompat$setType(RenderType renderType);
}
