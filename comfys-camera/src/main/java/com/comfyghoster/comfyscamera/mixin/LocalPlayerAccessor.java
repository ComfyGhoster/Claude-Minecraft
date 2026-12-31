package com.comfyghoster.comfyscamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.player.LocalPlayer;

// La última dirección que se le dijo al servidor: cambiándola, el juego vuelve a mandar la de verdad en su siguiente aviso normal
@Mixin(LocalPlayer.class)
public interface LocalPlayerAccessor {
    @Accessor("yRotLast")
    void comfyscamera$setYRotLast(float yaw);
}
