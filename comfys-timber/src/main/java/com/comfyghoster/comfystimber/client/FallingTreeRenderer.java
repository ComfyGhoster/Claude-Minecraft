package com.comfyghoster.comfystimber.client;

import org.joml.Quaternionf;

import com.comfyghoster.comfystimber.FallingTreeEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// El dibujo del árbol cayendo: cada bloque del árbol con su modelo y su luz, todos girados juntos alrededor de la base
public class FallingTreeRenderer extends EntityRenderer<FallingTreeEntity> {
    private final BlockRenderDispatcher blocks;

    public FallingTreeRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks = context.getBlockRenderDispatcher();
        shadowRadius = 0.0f;
    }

    @Override
    public void render(FallingTreeEntity tree, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        float angle = Mth.lerp(partialTick, tree.angleO, tree.angle());
        int dx = tree.dir().getStepX();
        int dz = tree.dir().getStepZ();
        // Girar "angle" alrededor del eje (dz, 0, -dx): lleva lo de arriba hacia la dirección de caída
        Quaternionf rotation = new Quaternionf().rotationAxis(angle, dz, 0.0f, -dx);
        Vec3 pivot = tree.position();
        BlockPos origin = tree.origin();
        var level = Minecraft.getInstance().level;
        pose.pushPose();
        pose.mulPose(rotation);
        for (FallingTreeEntity.Part part : tree.parts()) {
            pose.pushPose();
            pose.translate(origin.getX() + part.offset().getX() - pivot.x, origin.getY() + part.offset().getY() + tree.shift() - pivot.y,
                    origin.getZ() + part.offset().getZ() - pivot.z);
            int light = level == null ? packedLight : LevelRenderer.getLightColor(level, BlockPos.containing(tree.rotated(part, angle)));
            blocks.renderSingleBlock(part.state(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
        super.render(tree, yaw, partialTick, pose, buffers, packedLight);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(FallingTreeEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
