package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

// Mejora de la escalada de Minecraft (escaleras de mano, enredaderas, andamios...: todo lo que cumple onClimbable()), al estilo
// del mod Better Climbing. Solo en el cliente y solo para el jugador local (LocalPlayer), que es quien mueve al jugador.
// No toca la escalada propia del mod (ClimbController, paredes): esa no usa onClimbable(). Sí afecta a las vallas, bambú y cadenas
// que el mod deja trepar (LivingEntityClimbMixin), porque para Minecraft también son "escalera".
//
// Dos puntos de Minecraft:
//  - handleOnClimbable(Vec3): limita la velocidad al estar en una escalera (±0,15 de lado, mínimo -0,15 vertical). Aquí
//    ampliamos la BAJADA según cuánto se mira hacia abajo y suavizamos el movimiento horizontal.
//  - handleRelativeFrictionAndCalculateMovement(Vec3, float): después de moverse, si se choca o se salta en una escalera pone
//    la velocidad vertical a 0,2 ("subir"). Aquí aceleramos la SUBIDA, permitimos saltar de verdad desde el suelo y no
//    contamos como "quiero subir" un choque sin empujar.
@Mixin(LivingEntity.class)
public abstract class LivingEntityBetterClimbMixin {
    // Ticks seguidos subiendo y bajando (se reinician al dejar de hacerlo). @Unique = campo solo nuestro dentro de LivingEntity
    @Unique
    private int comfysmovements$upTicks;
    @Unique
    private int comfysmovements$downTicks;

    // Si el mod original better_climbing está instalado no aplicamos lo nuestro, para no sumar el efecto dos veces
    @Unique
    private static Boolean comfysmovements$originalLoaded;

    @Unique
    private LocalPlayer comfysmovements$activePlayer() {
        if (!((Object) this instanceof LocalPlayer player) || !Config.BETTER_CLIMBING.get()) {
            return null;
        }
        if (comfysmovements$originalLoaded == null) {
            comfysmovements$originalLoaded = ModList.get().isLoaded("better_climbing");
        }
        return comfysmovements$originalLoaded ? null : player;
    }

    // Bajada y horizontal. 'movement' es la velocidad que entró; 'cir' trae la que calculó Minecraft con sus límites
    @Inject(method = "handleOnClimbable", at = @At("RETURN"), cancellable = true)
    private void comfysmovements$climbLimits(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
        LocalPlayer player = comfysmovements$activePlayer();
        if (player == null) {
            return;
        }
        if (!player.onClimbable()) {
            comfysmovements$downTicks = 0;
            return;
        }
        Vec3 vanilla = cir.getReturnValue();
        double x = vanilla.x;
        double y = vanilla.y;
        double z = vanilla.z;

        // Horizontal: Minecraft recorta a ±0,15; aquí algo más holgado para no sentirse pegado a la escalera
        // (agachado en una escalera sin pisar suelo, se queda quieto como en Minecraft: lo decide el propio Minecraft arriba)
        if (!player.isShiftKeyDown()) {
            x = Mth.clamp(movement.x, -0.2, 0.2);
            z = Mth.clamp(movement.z, -0.2, 0.2);
        }

        // Bajada: si se mira hacia abajo y se está cayendo por la escalera (y < 0), baja más rápido cuanto más se mira abajo
        // y cuanto más tiempo se lleva bajando. Agacharse (frenar) lo sigue impidiendo: ahí y ya vale 0
        double angle = Config.BETTER_CLIMBING_LOOK_ANGLE.get();
        if (y < 0.0 && player.getXRot() > angle) {
            double speed = Mth.clampedMap(player.getXRot(), angle, 90.0, 0.15, Config.BETTER_CLIMBING_MAX_DOWN.get());
            speed *= Mth.clampedMap(comfysmovements$downTicks, 0.0, 60.0, 1.0, 1.5);
            y = -speed;
            comfysmovements$downTicks++;
        } else {
            comfysmovements$downTicks = 0;
        }
        cir.setReturnValue(new Vec3(x, y, z));
    }

    // Subida, salto y colisión no deliberada. Al llegar aquí, Minecraft ya movió al jugador y getDeltaMovement() aún guarda la
    // velocidad ANTES de poner el 0,2 de subir; 'cir' trae el resultado (con 0,2 si tocaba subir)
    @Inject(method = "handleRelativeFrictionAndCalculateMovement", at = @At("RETURN"), cancellable = true)
    private void comfysmovements$climbUp(Vec3 deltaMovement, float friction, CallbackInfoReturnable<Vec3> cir) {
        LocalPlayer player = comfysmovements$activePlayer();
        if (player == null) {
            return;
        }
        if (!player.onClimbable()) {
            comfysmovements$upTicks = 0;
            return;
        }
        Vec3 result = cir.getReturnValue();
        Vec3 before = player.getDeltaMovement();
        boolean jumping = player.input.jumping;
        // ¿Empuja de verdad? (si no, rozar una escalera con el viento, el empuje de otra entidad... no cuenta como querer subir)
        boolean pushing = player.input.getMoveVector().length() > 0.0F;
        // ¿Minecraft puso aquí el "subir"? (choque o salto; el 0,2 solo lo pone él)
        boolean climbing = player.horizontalCollision || jumping;

        if (!climbing) {
            comfysmovements$upTicks = 0;
            return;
        }
        if (!jumping && !pushing) {
            // Choque sin empujar: no sube, se queda con la velocidad que tenía
            comfysmovements$upTicks = 0;
            cir.setReturnValue(new Vec3(result.x, before.y, result.z));
            return;
        }
        if (jumping && player.onGround()) {
            // Saltar desde el suelo al pie de una escalera: salto normal en vez de quedarse en 0,2
            comfysmovements$upTicks = 0;
            cir.setReturnValue(before);
            return;
        }
        // Subida que acelera cuanto más tiempo se sube sin parar: x1,25 la base y hasta x(boost) a los 3 s
        double boost = Config.BETTER_CLIMBING_UP_BOOST.get();
        double speed = 0.2 * 1.25 * Mth.clampedMap(comfysmovements$upTicks, 0.0, 60.0, 1.0, boost);
        comfysmovements$upTicks++;
        cir.setReturnValue(new Vec3(result.x, speed, result.z));
    }
}
