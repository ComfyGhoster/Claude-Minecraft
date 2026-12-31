package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.NetStats;

import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

// RED: los paquetes que llegan al cliente y los que salen de él. (En un mundo de un jugador, el servidor de dentro también usa esta
// clase para su lado de la conexión: solo se cuenta el lado del CLIENTE, para no contar todo dos veces)
@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Shadow
    @Final
    private PacketFlow receiving;

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void comfysmonitor$received(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers && receiving == PacketFlow.CLIENTBOUND) {
            NetStats.received(packet);
        }
    }

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;Z)V", at = @At("HEAD"))
    private void comfysmonitor$sent(Packet<?> packet, PacketSendListener listener, boolean flush, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers && receiving == PacketFlow.CLIENTBOUND) {
            NetStats.sent(packet);
        }
    }
}
