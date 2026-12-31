package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.FrameTimer;
import com.comfyghoster.comfysmonitor.core.Monitor;

import net.minecraft.client.multiplayer.ClientLevel;

// El TPS de un servidor de OTRA persona no se puede medir desde aquí (sus ticks pasan en su ordenador). Pero el servidor manda la "hora
// del mundo" cada 20 ticks suyos: si llega cada segundo, va a 20 TPS; si llega cada 2 segundos, a 10. Aquí se apunta cada vez que llega
// (la hora del mundo y la hora real), y con eso se estima su TPS.
// La hora llega por dos caminos (el paquete normal de Minecraft, o el de NeoForge si el servidor también es NeoForge) y los dos acaban en
// ClientLevel.setGameTime(). Ese método también lo usa el propio cliente en cada tick (para adelantar la hora él solo): esas veces no
// cuentan, por eso se marca cuándo estamos dentro de su tick
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "tickTime", at = @At("HEAD"))
    private void comfysmonitor$tickTimeStart(CallbackInfo ci) {
        FrameTimer.inClientTimeTick = true;
    }

    @Inject(method = "tickTime", at = @At("RETURN"))
    private void comfysmonitor$tickTimeEnd(CallbackInfo ci) {
        FrameTimer.inClientTimeTick = false;
    }

    @Inject(method = "setGameTime", at = @At("RETURN"))
    private void comfysmonitor$serverTime(long time, CallbackInfo ci) {
        if (!Monitor.on || FrameTimer.inClientTimeTick) {
            return;
        }
        try {
            FrameTimer.clientGameTime(time, System.nanoTime());
        } catch (Throwable ignored) {
            // (nunca debe romper el juego)
        }
    }
}
