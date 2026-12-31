package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.monster.Creeper;

// Un "accessor" es un Mixin que nos abre campos y métodos privados de Minecraft. Lo usamos para que el abalanzamiento del
// creeper pueda: cambiar lo que dura su mecha (maxSwell, 30 ticks por defecto) para que explote justo al llegar a ti, y
// hacerlo explotar YA (explodeCreeper es privado) si te alcanza antes de que acabe la mecha
@Mixin(Creeper.class)
public interface CreeperAccessor {
    @Accessor("maxSwell")
    int comfysscarymonsters$getMaxSwell();

    @Accessor("maxSwell")
    void comfysscarymonsters$setMaxSwell(int ticks);

    @Invoker("explodeCreeper")
    void comfysscarymonsters$explodeNow();
}
