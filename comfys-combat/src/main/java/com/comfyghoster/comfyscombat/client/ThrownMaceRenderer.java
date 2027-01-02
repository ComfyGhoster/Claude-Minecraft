package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ThrownMace;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

// Cómo se dibuja el MAZO LANZADO: el mazo de verdad (con su brillo de encantamiento) girando de cabeza mientras vuela; en el suelo, tumbado
// de lado con la cabeza apoyada, como si se hubiera caído ahí
public class ThrownMaceRenderer extends EntityRenderer<ThrownMace> {
    private final ItemRenderer items;

    public ThrownMaceRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.items = context.getItemRenderer();
        this.shadowRadius = 0.25f;
        this.shadowStrength = 0.7f;
    }

    @Override
    public void render(ThrownMace mace, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack stack = mace.getItem();
        if (stack.isEmpty()) {
            return;
        }
        pose.pushPose();
        if (mace.isResting()) {
            // Tumbado: el mango en el suelo y la cabeza algo levantada
            pose.translate(0.0, 0.08, 0.0);
            pose.mulPose(Axis.YP.rotationDegrees(-mace.getYRot() + (mace.getId() % 7) * 23.0f));
            // (el libro, sobre su tapa)
            pose.mulPose(Axis.XP.rotationDegrees(mace.isBook() ? 15.0f : 90.0f));
            pose.mulPose(Axis.ZP.rotationDegrees(-15.0f));
        } else {
            pose.translate(0.0, 0.25, 0.0);
            pose.mulPose(Axis.YP.rotationDegrees(-mace.getYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partialTick, mace.spinO, mace.spin)));
        }
        pose.scale(1.1f, 1.1f, 1.1f);
        // (el libro, en 3D y cerrado: lo dibuja Comfy's Atlas)
        items.renderStatic(stack, mace.isBook() ? ItemDisplayContext.NONE : ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, mace.level(), mace.getId());
        pose.popPose();
        super.render(mace, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownMace mace) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
