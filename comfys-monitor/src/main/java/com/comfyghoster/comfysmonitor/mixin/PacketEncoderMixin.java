package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.NetStats;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;

// RED (bytes que salen): cuánto ocupa cada paquete que mandamos, sin comprimir (solo en una conexión de verdad)
@Mixin(PacketEncoder.class)
public abstract class PacketEncoderMixin {
    @Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V",
            at = @At("RETURN"))
    private void comfysmonitor$end(ChannelHandlerContext context, Packet<?> packet, ByteBuf out, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers) {
            try {
                NetStats.sentBytes(packet, out.readableBytes());
            } catch (Throwable ignored) {
                // (medir nunca debe romper la conexión)
            }
        }
    }
}
