package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysscarymonsters.client.CrawlClient;
import com.comfyghoster.comfysscarymonsters.client.MobAnimClient;
import com.comfyghoster.comfysscarymonsters.client.PlayerEmfBridge;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// Un Mixin "engancha" código nuestro dentro de un método de Minecraft. LivingEntityRenderer.render dibuja a cualquier ser
// vivo; le enganchamos dos cosas para los mobs humanoides (zombis...) que gatean o hacen una animación nuestra:
// 1) justo antes de que Minecraft gire el modelo hacia donde mira el mob → movemos el cuerpo entero (tumbarlo al gatear,
//    inclinarlo al rugir, abalanzarse, agarrar...)
// 2) justo después de que se coloquen las piezas (setupAnim) → ponemos brazos, piernas y cabeza a nuestra manera
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>> {
    @Shadow
    protected M model;

    // Del mob que se está dibujando ahora (se calcula en 1 y se usa en 2):
    // progreso de la caída al gatear (0 = de pie), animación en curso (rugir, abalanzarse...) y ticks desde que empezó
    // (-1 = ninguna)
    @Unique
    private float comfysscarymonsters$crawl;
    @Unique
    private int comfysscarymonsters$anim;
    @Unique
    private float comfysscarymonsters$animTime = -1.0F;

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V"))
    private void comfysscarymonsters$moveBody(LivingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        boolean humanoid = this.model instanceof HumanoidModel<?>;
        // Gatear: solo mobs. Animaciones: también jugadores (el jugador agarrado levanta los brazos)
        comfysscarymonsters$crawl = humanoid && !(entity instanceof Player) ? CrawlClient.progress(entity, partialTick) : 0.0F;
        comfysscarymonsters$animTime = humanoid ? MobAnimClient.elapsed(entity, partialTick) : -1.0F;
        comfysscarymonsters$anim = comfysscarymonsters$animTime >= 0.0F ? MobAnimClient.anim(entity) : 0;
        if (comfysscarymonsters$crawl > 0.0F) {
            CrawlClient.tiltBody(entity, poseStack, partialTick, comfysscarymonsters$crawl);
        }
        // Tumbado no se inclina (al rugir solo mueve la cabeza)
        if (comfysscarymonsters$animTime >= 0.0F) {
            MobAnimClient.leanBody(entity, poseStack, partialTick, comfysscarymonsters$anim, comfysscarymonsters$animTime,
                    comfysscarymonsters$crawl >= 0.5F);
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void comfysscarymonsters$poseParts(LivingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (!(this.model instanceof HumanoidModel<?> humanoid)) {
            return;
        }
        if (comfysscarymonsters$crawl > 0.0F) {
            CrawlClient.poseModel(humanoid, entity, partialTick, comfysscarymonsters$crawl);
        }
        if (comfysscarymonsters$animTime >= 0.0F) {
            MobAnimClient.poseModel(humanoid, entity, partialTick, comfysscarymonsters$anim, comfysscarymonsters$animTime,
                    comfysscarymonsters$crawl >= 0.5F);
        }
        // Jugadores: compartir (o dejar de compartir) nuestra postura con EMF Compat
        if (humanoid instanceof PlayerModel<?> playerModel && entity instanceof AbstractClientPlayer player) {
            PlayerEmfBridge.afterPose(playerModel, player, comfysscarymonsters$animTime >= 0.0F);
        }
    }
}
