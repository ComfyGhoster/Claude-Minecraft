package com.comfyghoster.comfystales.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfystales.client.CharacterBody;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

// Minecraft elige el modelo de cada jugador (brazos finos de Alex o normales de Steve) según su skin. Con el personaje creado se elige
// según lo que se escogió en la pantalla de creación (CharacterBody.armsOf). Vale para todo: el personaje, su brazo en primera persona...
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Shadow
    private Map<PlayerSkin.Model, EntityRenderer<? extends Player>> playerRenderers;

    @SuppressWarnings("unchecked")
    @Inject(method = "getRenderer", at = @At("HEAD"), cancellable = true)
    private <T extends Entity> void comfystales$characterArms(T entity, CallbackInfoReturnable<EntityRenderer<? super T>> cir) {
        if (entity instanceof AbstractClientPlayer player) {
            PlayerSkin.Model arms = CharacterBody.armsOf(player);
            if (arms != null) {
                EntityRenderer<? extends Player> renderer = playerRenderers.get(arms);
                if (renderer != null) {
                    cir.setReturnValue((EntityRenderer<? super T>) renderer);
                }
            }
        }
    }
}
