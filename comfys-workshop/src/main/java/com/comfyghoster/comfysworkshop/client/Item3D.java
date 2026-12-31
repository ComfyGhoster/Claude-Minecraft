package com.comfyghoster.comfysworkshop.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

// Dibujar un objeto "como se vería en el mundo": si es un bloque, su modelo de bloque (las puertas y las plantas altas, con sus dos
// mitades); si no tiene modelo de bloque (espadas, objetos...), su sprite. Lo usan el libro de recetas (en pantalla) y la mesa (en 3D,
// flotando sobre el tapete)
final class Item3D {
    private Item3D() {
    }

    // El estado del bloque a dibujar, o null si el objeto no es un bloque con modelo normal (cofres, camas, carteles... van como sprite)
    private static BlockState blockOf(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem blockItem) {
            BlockState state = blockItem.getBlock().defaultBlockState();
            if (state.getRenderShape() == RenderShape.MODEL) {
                return state;
            }
        }
        return null;
    }

    private static boolean isTall(BlockState state) {
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
    }

    // Un bloque centrado en el origen de "pose" (de 1 bloque de lado; las puertas, de 2 de alto)
    private static void drawBlock(PoseStack pose, MultiBufferSource buffers, BlockState state, int light) {
        Minecraft mc = Minecraft.getInstance();
        boolean tall = isTall(state);
        pose.pushPose();
        pose.translate(-0.5F, tall ? -1.0F : -0.5F, -0.5F);
        mc.getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        if (tall) {
            pose.translate(0.0F, 1.0F, 0.0F);
            mc.getBlockRenderer().renderSingleBlock(state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), pose,
                    buffers, light, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
    }

    // En pantalla (cx, cy = el centro; size = tamaño en píxeles; yaw y pitch = el giro)
    static void gui(GuiGraphics g, ItemStack stack, float cx, float cy, float size, float yaw, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        BlockState state = blockOf(stack);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 200.0F);
        if (state != null) {
            float s = size * (isTall(state) ? 0.75F : 0.9F);
            pose.scale(s, -s, s);
            pose.mulPose(Axis.XP.rotationDegrees(pitch + 18.0F));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            Lighting.setupFor3DItems();
            drawBlock(pose, g.bufferSource(), state, LightTexture.FULL_BRIGHT);
            g.flush();
            pose.popPose();
            return;
        }
        BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        pose.scale(size, -size, size);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        boolean flat = !model.usesBlockLight();
        if (flat) {
            Lighting.setupForFlatItems();
        }
        mc.getItemRenderer().render(stack, ItemDisplayContext.GUI, false, pose, g.bufferSource(), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, model);
        g.flush();
        if (flat) {
            Lighting.setupFor3DItems();
        }
        pose.popPose();
    }

    // En el mundo, en el origen de "pose" (ya movido y girado por quien llama). Va con la luz dada
    static void world(PoseStack pose, MultiBufferSource.BufferSource buffers, ItemStack stack, int light) {
        Minecraft mc = Minecraft.getInstance();
        BlockState state = blockOf(stack);
        if (state != null) {
            pose.pushPose();
            float s = isTall(state) ? 0.6F : 0.85F;
            pose.scale(s, s, s);
            drawBlock(pose, buffers, state, light);
            pose.popPose();
        } else {
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
        }
        buffers.endBatch();
    }
}
