package com.comfyghoster.comfysmonitor.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.NetStats;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketDecoder;

// RED (bytes que llegan): cuánto ocupa cada paquete, sin comprimir. Solo en una conexión de verdad (en un mundo de un jugador los
// paquetes no se convierten en bytes)
@Mixin(PacketDecoder.class)
public abstract class PacketDecoderMixin {
    // (los bytes que había antes de leer el paquete; cada conexión tiene su propio lector, siempre en el mismo hilo)
    @Unique
    private int comfysmonitor$before;

    @Inject(method = "decode", at = @At("HEAD"))
    private void comfysmonitor$start(ChannelHandlerContext context, ByteBuf in, List<Object> out, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers) {
            comfysmonitor$before = in.readableBytes();
        } else {
            comfysmonitor$before = 0;
        }
    }

    @Inject(method = "decode", at = @At("RETURN"))
    private void comfysmonitor$end(ChannelHandlerContext context, ByteBuf in, List<Object> out, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers && !out.isEmpty()) {
            try {
                NetStats.receivedBytes(out.get(out.size() - 1), comfysmonitor$before - in.readableBytes());
            } catch (Throwable ignored) {
                // (medir nunca debe romper la conexión)
            }
        }
    }
}
