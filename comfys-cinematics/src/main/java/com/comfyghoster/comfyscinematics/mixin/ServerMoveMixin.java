package com.comfyghoster.comfyscinematics.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscinematics.CinematicDirector;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

// El servidor mueve a tu personaje (teletransporte) mientras duermes en la cinemática. Un "/tp ~ ~10 ~" llega como "10 más arriba de donde estés",
// y en tu pantalla no estás donde el servidor cree: antes de hacerle caso hay que volver al sitio de verdad
@Mixin(ClientPacketListener.class)
public abstract class ServerMoveMixin {
    // (después de "ensureRunningOnSameThread": antes de eso se ejecuta en el hilo de la red)
    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V",
            shift = At.Shift.AFTER))
    private void comfyscinematics$beforeServerMove(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        CinematicDirector.beforeServerMove();
    }
}
