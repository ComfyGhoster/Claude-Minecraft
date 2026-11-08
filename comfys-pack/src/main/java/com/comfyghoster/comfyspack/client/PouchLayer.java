package com.comfyghoster.comfyspack.client;

import com.comfyghoster.comfyspack.Config;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

// Dibuja el saco en la cadera de cada jugador (el tuyo en tercera persona y el de los demás, si tienen el mod).
// Va pegado al cuerpo del modelo, así se mueve con él al andar, agacharse o con las animaciones de otros mods
public class PouchLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public PouchLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!Config.SHOW_POUCH.get() || player.isInvisible()) {
            return;
        }
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        Pouch.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(Pouch.TEXTURE)), light,
                LivingEntityRenderer.getOverlayCoords(player, 0.0f));
        pose.popPose();
    }
}
