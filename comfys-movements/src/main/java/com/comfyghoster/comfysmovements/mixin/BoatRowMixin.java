package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmovements.BoatRowing;
import com.comfyghoster.comfysmovements.RowingBoat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.Boat;

// REMO RÁPIDO en barca (mantener la tecla de correr, ver client/FastRow y BoatRowing):
// - controlBoat (solo lo hace el cliente que conduce: en Minecraft la barca la mueve su conductor) da un empujón hacia delante de 0,04
//   por tick al remar; aquí se le suma un poco más, solo flotando en el agua (en hielo las barcas ya van rapidísimo)
// - los remos avanzan PI/8 por tick (tick) y se dibujan entre esa posición y la anterior (getRowingTime): se cambia ese paso para que
//   giren más rápido. Los brazos que agarran los remos (Comfy's Animations) los siguen solos
@Mixin(Boat.class)
public abstract class BoatRowMixin implements RowingBoat {
    // El empujón de Minecraft al remar hacia delante (Boat.controlBoat)
    private static final float VANILLA_FORWARD_PUSH = 0.04f;

    @Shadow
    private boolean inputUp;
    @Shadow
    private Boat.Status status;

    @Override
    public boolean comfysmovements$rowingInWater() {
        return status == Boat.Status.IN_WATER;
    }

    @Inject(method = "controlBoat", at = @At("TAIL"))
    private void comfysmovements$fastRowPush(CallbackInfo ci) {
        Boat self = (Boat) (Object) this;
        if (!inputUp || status != Boat.Status.IN_WATER) {
            return;
        }
        double extra = BoatRowing.scale(self) - 1.0;
        if (extra <= 0.0) {
            return;
        }
        float push = (float) (VANILLA_FORWARD_PUSH * extra);
        float yaw = self.getYRot() * (float) (Math.PI / 180.0);
        self.setDeltaMovement(self.getDeltaMovement().add(Mth.sin(-yaw) * push, 0.0, Mth.cos(yaw) * push));
    }

    @ModifyConstant(method = { "tick", "getRowingTime" }, constant = @Constant(floatValue = (float) (Math.PI / 8)))
    private float comfysmovements$fastRowPaddles(float step) {
        return (float) (step * BoatRowing.scale((Boat) (Object) this));
    }
}
