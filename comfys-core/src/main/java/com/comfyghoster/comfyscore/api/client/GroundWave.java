package com.comfyghoster.comfyscore.api.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfyscore.ComfysCore;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

// LA ONDA DE BLOQUES de los golpes contra el suelo (el mazo de Comfy's Combat, el "trasero al suelo" de Comfy's Movements): los bloques de alrededor
// saltan en una onda que se abre desde el centro y vuelven a su sitio. Es SOLO UN DIBUJO (copias de los bloques): los de verdad no se mueven nunca.
// API PÚBLICA de Comfy's Core (nombres estables: no renombrar). Solo en el cliente
@EventBusSubscriber(modid = ComfysCore.MODID, value = Dist.CLIENT)
public final class GroundWave {
    // Velocidad de la onda (bloques por tick), lo que dura el salto de cada bloque y cuántos bloques como mucho
    private static final double WAVE_SPEED = 1.1;
    private static final double JUMP_TICKS = 9.0;
    private static final int MAX_BLOCKS = 520;

    private record JumpingBlock(BlockPos pos, BlockState state, double start, double height, float tiltX, float tiltZ) {
    }

    private static final List<JumpingBlock> BLOCKS = new ArrayList<>();
    private static ClientLevel world;
    private static long ticks;

    private GroundWave() {
    }

    // radius: hasta dónde llega (bloques); inner: el hueco del centro donde no salta nada; peak: lo que sube como mucho (bloques)
    public static void add(ClientLevel level, Vec3 center, double radius, double inner, double peak) {
        double now = now();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int r = (int) Math.ceil(radius);
        int baseY = Mth.floor(center.y);
        List<JumpingBlock> added = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > radius || dist < inner) {
                    continue;
                }
                BlockPos top = surface(level, Mth.floor(center.x) + dx, baseY, Mth.floor(center.z) + dz);
                if (top == null) {
                    continue;
                }
                double near = 1.0 - dist / radius;
                double height = peak * (0.45 + 0.55 * near) + random.nextDouble() * 0.15 * peak;
                added.add(new JumpingBlock(top, level.getBlockState(top), now + dist / WAVE_SPEED, height,
                        (float) ((random.nextDouble() - 0.5) * 26.0 * peak), (float) ((random.nextDouble() - 0.5) * 26.0 * peak)));
            }
        }
        // (con un radio enorme, solo una parte: los más cercanos al centro siempre)
        if (added.size() > MAX_BLOCKS) {
            added.sort((a, b) -> Double.compare(a.start(), b.start()));
            added = added.subList(0, MAX_BLOCKS);
        }
        BLOCKS.addAll(added);
    }

    // Cuántos bloques están saltando (para las pruebas)
    public static int count() {
        return BLOCKS.size();
    }

    public static void clear() {
        BLOCKS.clear();
    }

    private static double now() {
        return ticks + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    // El bloque de arriba de esa columna, cerca de la altura del golpe (con aire encima), o null
    private static BlockPos surface(ClientLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy >= -3; dy--) {
            pos.set(x, y + dy - 1, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getRenderShape() != RenderShape.MODEL || !state.getFluidState().isEmpty()) {
                continue;
            }
            BlockState above = level.getBlockState(pos.above());
            if (above.isAir() || !above.isSolidRender(level, pos.above())) {
                return pos.immutable();
            }
            return null;
        }
        return null;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            BLOCKS.clear();
        }
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        ticks++;
        double now = now();
        BLOCKS.removeIf(b -> now - b.start() > JUMP_TICKS);
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || BLOCKS.isEmpty() || level == null) {
            return;
        }
        double now = now();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (JumpingBlock block : BLOCKS) {
            double t = (now - block.start()) / JUMP_TICKS;
            if (t <= 0.0 || t >= 1.0) {
                continue;
            }
            // (sube rápido y cae algo más despacio)
            double lift = Math.sin(Math.PI * Math.pow(t, 0.8)) * block.height();
            float tilt = (float) Math.sin(Math.PI * t);
            BlockPos pos = block.pos();
            pose.pushPose();
            pose.translate(pos.getX() + 0.5 - camera.x, pos.getY() + 0.015 + lift - camera.y, pos.getZ() + 0.5 - camera.z);
            pose.mulPose(Axis.XP.rotationDegrees(block.tiltX() * tilt));
            pose.mulPose(Axis.ZP.rotationDegrees(block.tiltZ() * tilt));
            pose.scale(1.01f, 1.01f, 1.01f);
            pose.translate(-0.5, 0.0, -0.5);
            int light = LevelRenderer.getLightColor(level, pos.above());
            // (con el color que tiene en ese bioma: la hierba alzada, del mismo verde que la del suelo)
            int color = mc.getBlockColors().getColor(block.state(), level, pos, 0);
            mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(ItemBlockRenderTypes.getRenderType(block.state(), false)),
                    block.state(), mc.getBlockRenderer().getBlockModel(block.state()), (color >> 16 & 255) / 255.0f, (color >> 8 & 255) / 255.0f,
                    (color & 255) / 255.0f, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
