package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.world.entity.monster.Zombie;

// En el juego base, Zombie.aiStep pregunta "isSunSensitive()" y, si es verdad y le da el sol, lo prende fuego. Aquí
// respondemos que NO para los zombis de la lista del mod: así no se queman de día (más apocalíptico). Si la opción
// zombiesSunImmune está apagada, no tocamos nada y todo sigue como en vanilla
@Mixin(Zombie.class)
public abstract class ZombieSunMixin {
    @Inject(method = "isSunSensitive()Z", at = @At("HEAD"), cancellable = true)
    private void comfysscarymonsters$noSunBurn(CallbackInfoReturnable<Boolean> cir) {
        if (Config.ZOMBIES_SUN_IMMUNE.get() && Config.isScaryZombie(((Zombie) (Object) this).getType())) {
            cir.setReturnValue(false);
        }
    }
}
