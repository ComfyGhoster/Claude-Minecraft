package com.comfyghoster.comfystimber.client;

import com.comfyghoster.comfystimber.StumpBlock;
import com.comfyghoster.comfystimber.StumpBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Direction;

// El tocón: el tronco que era (con su madera, de cualquier mod) dibujado más bajo, siempre de pie
public class StumpRenderer implements BlockEntityRenderer<StumpBlockEntity> {
    private final BlockRenderDispatcher blocks;

    public StumpRenderer(BlockEntityRendererProvider.Context context) {
        blocks = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(StumpBlockEntity stump, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = stump.log();
        if (state.hasProperty(BlockStateProperties.AXIS)) {
            state = state.setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        }
        pose.pushPose();
        pose.scale(1.0f, StumpBlock.HEIGHT, 1.0f);
        blocks.renderSingleBlock(state, pose, buffers, light, overlay);
        pose.popPose();
    }
}
