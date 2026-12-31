package com.comfyghoster.comfyscompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

import com.comfyghoster.comfyscompat.client.SodiumBlockContext;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.BlockAndTintGetter;

// Acceso a dos campos del "contexto de dibujo de bloques" de Sodium: el mundo que se está construyendo y la capa (render type) con la
// que se dibujan las caras del bloque actual. Lo usa SodiumLeafLayerMixin. @Pseudo: si Sodium no está, no se aplica (y no hace falta
// Sodium para compilar: los dos campos son de tipos de Minecraft)
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.frapi.render.AbstractBlockRenderContext")
public abstract class SodiumRenderContextAccess implements SodiumBlockContext {
    @Shadow
    protected BlockAndTintGetter level;
    @Shadow
    protected RenderType type;

    @Override
    public BlockAndTintGetter comfyscompat$level() {
        return this.level;
    }

    @Override
    public void comfyscompat$setType(RenderType renderType) {
        this.type = renderType;
    }
}
