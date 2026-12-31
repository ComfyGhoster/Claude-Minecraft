package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyscombat.HorseBow;

import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// ARCO A CABALLO: tensar el arco (o cargar la ballesta) necesita las dos manos, así que se sueltan las riendas: el caballo deja de
// obedecer. No gira hacia donde miras (puedes apuntar a cualquier lado) y sigue recto con el impulso que llevaba al empezar a tensar
// (si ibas al galope, sigue galopando recto; si estabas parado, se queda parado). Al disparar o dejar de tensar, vuelves a dirigirlo
@Mixin(AbstractHorse.class)
public abstract class HorseBowSteerMixin {
    // No gira con la mirada del jinete: al terminar su movimiento de cada tick, vuelve al rumbo que llevaba al soltar las riendas
    // (así da igual quién más cambie el giro del caballo, p. ej. la cámara libre de Icy's Better Horses)
    @Inject(method = "tickRidden", at = @At("HEAD"))
    private void comfyscombat$rememberHeading(Player rider, Vec3 input, CallbackInfo ci) {
        AbstractHorse self = (AbstractHorse) (Object) this;
        if (HorseBow.drawing(rider)) {
            HorseBow.lockedYaw(self, self.getYRot());
        }
    }

    @Inject(method = "tickRidden", at = @At("TAIL"))
    private void comfyscombat$keepHeading(Player rider, Vec3 input, CallbackInfo ci) {
        AbstractHorse self = (AbstractHorse) (Object) this;
        if (HorseBow.drawing(rider)) {
            float yaw = HorseBow.lockedYaw(self, self.getYRot());
            self.setYRot(yaw);
            self.yRotO = yaw;
            self.yBodyRot = yaw;
            self.yHeadRot = yaw;
        }
    }

    // Ni de lado ni cambiar el paso: el avance que llevaba al empezar a tensar
    @Inject(method = "getRiddenInput", at = @At("HEAD"), cancellable = true)
    private void comfyscombat$noReins(Player rider, Vec3 input, CallbackInfoReturnable<Vec3> cir) {
        AbstractHorse self = (AbstractHorse) (Object) this;
        if (!HorseBow.drawing(rider)) {
            HorseBow.release(self);
            return;
        }
        cir.setReturnValue(new Vec3(0.0, 0.0, HorseBow.lockedForward(self, rider.zza)));
    }
}
