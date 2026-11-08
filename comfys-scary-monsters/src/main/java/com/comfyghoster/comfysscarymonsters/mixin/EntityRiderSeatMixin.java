package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// positionRider coloca a un "jinete" sobre su montura en cada tick (en el cliente y en el servidor). Cuando un zombi de
// este mod va montado sobre un JUGADOR (lo ha agarrado), lo sentamos encima de su cabeza: las caderas del zombi sobre la
// coronilla, un pelín hacia atrás. Así va pegado a ti sin tirones y no os empujáis el uno al otro
@Mixin(Entity.class)
public abstract class EntityRiderSeatMixin {
    // Las caderas del zombi están a 0,75 bloques de sus pies; restándolo a la altura del jugador quedan sobre su cabeza
    @Unique
    private static final double HIP_HEIGHT = 0.75;
    @Unique
    // Un pelín por debajo de la coronilla: así sus manos quedan justo delante de tus ojos
    private static final double SEAT_ABOVE_HEAD = -0.05;
    // Un poco hacia atrás, para que el cuerpo (inclinado hacia delante) quede sobre la cabeza y no delante de la cara
    @Unique
    private static final double SEAT_BACK = 0.12;

    @Inject(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At("HEAD"), cancellable = true)
    private void comfysscarymonsters$seatOnHead(Entity passenger, Entity.MoveFunction callback, CallbackInfo ci) {
        if (!((Object) this instanceof Player player) || !(passenger instanceof Mob mob) || !Config.isScaryZombie(mob.getType())) {
            return;
        }
        Vec3 facing = Vec3.directionFromRotation(0.0F, player.yBodyRot);
        double y = player.getY() + player.getBbHeight() - HIP_HEIGHT + SEAT_ABOVE_HEAD;
        callback.accept(passenger, player.getX() - facing.x * SEAT_BACK, y, player.getZ() - facing.z * SEAT_BACK);
        // Mira hacia donde mira el jugador (como quien va a caballito)
        mob.setYRot(player.getYRot());
        mob.setYBodyRot(player.yBodyRot);
        mob.setYHeadRot(player.getYHeadRot());
        ci.cancel();
    }
}
