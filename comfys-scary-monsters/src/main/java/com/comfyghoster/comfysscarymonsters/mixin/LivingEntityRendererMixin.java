package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysscarymonsters.client.Bends;
import com.comfyghoster.comfysscarymonsters.client.CrawlClient;
import com.comfyghoster.comfysscarymonsters.client.MobAnimClient;
import com.comfyghoster.comfysscarymonsters.client.MobDoubles;
import com.comfyghoster.comfysscarymonsters.client.EmfCompat;
import com.comfyghoster.comfysscarymonsters.client.ReactionClient;
import com.comfyghoster.comfysscarymonsters.client.ShambleClient;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.CreeperModel;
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
    // ¿Lleva el caminar de muerto viviente este fotograma? (ShambleClient)
    @Unique
    private boolean comfysscarymonsters$shamble;
    // Cuánto lleva las animaciones del jugador este fotograma (0 a 1; MobDoubles)
    @Unique
    private float comfysscarymonsters$player;

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V"))
    private void comfysscarymonsters$moveBody(LivingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        boolean humanoid = this.model instanceof HumanoidModel<?>;
        // Gatear: solo mobs. Animaciones: también jugadores (el jugador agarrado levanta los brazos)
        comfysscarymonsters$crawl = humanoid && !(entity instanceof Player) ? CrawlClient.progress(entity, partialTick) : 0.0F;
        comfysscarymonsters$animTime = humanoid || this.model instanceof CreeperModel<?> ? MobAnimClient.elapsed(entity, partialTick) : -1.0F;
        comfysscarymonsters$anim = comfysscarymonsters$animTime >= 0.0F ? MobAnimClient.anim(entity) : 0;
        if (comfysscarymonsters$crawl > 0.0F) {
            CrawlClient.tiltBody(entity, poseStack, partialTick, comfysscarymonsters$crawl);
        }
        // Los zombis que te persiguen y los esqueletos se mueven y golpean como el jugador (MobDoubles)
        comfysscarymonsters$player = humanoid ? MobDoubles.weight(entity, partialTick) : 0.0F;
        // Sin gatear ni otra animación: el caminar cojo de muerto viviente (encorvado, ladeándose y hundiéndose en cada paso)
        comfysscarymonsters$shamble = humanoid && comfysscarymonsters$crawl <= 0.0F && comfysscarymonsters$animTime < 0.0F
                && ShambleClient.applies(entity) && comfysscarymonsters$player < 1.0F;
        if (comfysscarymonsters$shamble) {
            ShambleClient.leanBody(entity, poseStack, partialTick, 1.0F - comfysscarymonsters$player);
        }
        // Tumbado no se inclina (al rugir solo mueve la cabeza)
        if (comfysscarymonsters$animTime >= 0.0F) {
            MobAnimClient.leanBody(entity, poseStack, partialTick, comfysscarymonsters$anim, comfysscarymonsters$animTime,
                    comfysscarymonsters$crawl >= 0.5F);
        }
        // Reacciones a los golpes y muertes animadas (todas las criaturas: el cuerpo entero)
        ReactionClient.moveBody(entity, poseStack, partialTick, ReactionClient.familyOf(this.model));
    }

    // Justo después de que Minecraft gire el modelo: lo que las animaciones del jugador inclinan y botan el cuerpo entero (es donde lo hace
    // Player Animator con un jugador)
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
                    shift = At.Shift.AFTER))
    private void comfysscarymonsters$movePlayerBody(LivingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (comfysscarymonsters$player > 0.0F) {
            MobDoubles.moveBody(entity, poseStack, partialTick, comfysscarymonsters$player);
        }
    }

    // Antes de que Minecraft coloque las piezas: el modelo, como nuevo (lo comparten todos los zombis; ver Bends)
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;prepareMobModel(Lnet/minecraft/world/entity/Entity;FFF)V"))
    private void comfysscarymonsters$resetModel(LivingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (this.model instanceof HumanoidModel<?> humanoid && !(entity instanceof Player)) {
            Bends.begin(humanoid, entity);
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void comfysscarymonsters$poseParts(LivingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        // Creepers (modelo propio, no humanoide): patas tiradas hacia delante al correr / abalanzarse
        if (this.model instanceof CreeperModel<?> creeperModel) {
            if (comfysscarymonsters$animTime >= 0.0F) {
                MobAnimClient.poseCreeper(creeperModel, comfysscarymonsters$anim, comfysscarymonsters$animTime);
            }
            ReactionClient.poseOther(this.model, entity, partialTick);
            return;
        }
        if (!(this.model instanceof HumanoidModel<?> humanoid)) {
            // (los demás: cuadrúpedos, aldeanos, illagers, gólems... sus reacciones a los golpes)
            ReactionClient.poseOther(this.model, entity, partialTick);
            return;
        }
        if (comfysscarymonsters$crawl > 0.0F) {
            CrawlClient.poseModel(humanoid, entity, partialTick, comfysscarymonsters$crawl);
        }
        if (comfysscarymonsters$shamble) {
            ShambleClient.pose(humanoid, entity, partialTick);
        }
        if (comfysscarymonsters$animTime >= 0.0F) {
            MobAnimClient.poseModel(humanoid, entity, partialTick, comfysscarymonsters$anim, comfysscarymonsters$animTime,
                    comfysscarymonsters$crawl >= 0.5F);
        }
        if (comfysscarymonsters$player > 0.0F) {
            MobDoubles.pose(humanoid, entity, partialTick, comfysscarymonsters$player);
        }
        // Reacciones a los golpes y muertes animadas: brazos, cabeza y piernas (se suma a la postura que ya tenga)
        ReactionClient.poseLimbs(humanoid, entity, partialTick);
        // Y al final, los codos y las rodillas de todo lo anterior
        if (!(entity instanceof Player)) {
            Bends.apply(humanoid, comfysscarymonsters$player > 0.0F);
            if (comfysscarymonsters$player > 0.0F) {
                MobDoubles.copyOverlays(humanoid);
            }
        }
        // Jugadores: compartir (o dejar de compartir) nuestra postura con EMF Compat
        if (humanoid instanceof PlayerModel<?> playerModel && entity instanceof AbstractClientPlayer player) {
            EmfCompat.afterPlayerPose(playerModel, player, comfysscarymonsters$animTime >= 0.0F);
        }
    }

    // 4) La textura con la que se dibuja: con la cara cambiada si toca (ojos apretados tras un golpe, en X al morir: FaceExpressions)
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "getRenderType", at = @At("STORE"), ordinal = 0)
    private net.minecraft.resources.ResourceLocation comfysscarymonsters$face(net.minecraft.resources.ResourceLocation texture, T entity,
            boolean bodyVisible, boolean translucent, boolean glowing) {
        return com.comfyghoster.comfysscarymonsters.client.FaceExpressions.swap(entity, texture);
    }

    // 3) Al morir, Minecraft voltea al mob de lado (getFlipDegrees, en setupRotations). Si la muerte es nuestra (ReactionClient), no voltea:
    // la caída la ponemos nosotros en 1)
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "setupRotations",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getFlipDegrees(Lnet/minecraft/world/entity/LivingEntity;)F"))
    @SuppressWarnings({ "rawtypes", "unchecked" })
    private float comfysscarymonsters$deathFlip(LivingEntityRenderer instance, LivingEntity entity,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Float> original) {
        if (ReactionClient.replacesDeath(entity)) {
            return 0.0F;
        }
        return original.call(instance, entity);
    }
}
