package com.comfyghoster.comfysworkshop.client;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Eventos del juego que usa la mesa: esconder la mano mientras la cámara está en la mesa y dibujar en 3D, encima del tapete,
// el objeto de la receta elegida
@EventBusSubscriber(modid = ComfysWorkshop.MODID, value = Dist.CLIENT)
public final class WorkshopClientEvents {
    private WorkshopClientEvents() {
    }

    // La mano del jugador seguiría pegada a la pantalla aunque la cámara esté en otro sitio
    @SubscribeEvent
    static void onRenderHand(RenderHandEvent event) {
        if (WorkshopCamera.active()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !WorkshopCamera.active()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        WorkshopCamera.tickPreview();
        if (WorkshopCamera.preview.isEmpty() || !WorkshopCamera.isOpen()) {
            return;
        }
        float seconds = (System.nanoTime() - WorkshopCamera.previewStartNanos) / 1.0E9F;
        // Aparece con un pequeño "pop": crece pasándose un poco de tamaño y se asienta
        float appear = Mth.clamp(seconds / 0.35F, 0, 1);
        float pop = appear < 1 ? (float) (Math.sin(appear * Math.PI * 0.5) * (1 + 0.25 * Math.sin(appear * Math.PI))) : 1;
        Vec3 mat = WorkshopCamera.mat();
        Vec3 cam = event.getCamera().getPosition();
        float bob = (float) Math.sin(seconds * 2.0) * 0.015F;

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        float inspect = WorkshopCamera.inspectEased();
        pose.translate(mat.x - cam.x, mat.y - cam.y + 0.38 + bob, mat.z - cam.z);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(WorkshopCamera.previewPitch));
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(WorkshopCamera.previewYaw));
        float scale = Mth.lerp(inspect, 0.6F, 0.95F) * pop;
        pose.scale(scale, scale, scale);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        mc.getItemRenderer().renderStatic(WorkshopCamera.preview, ItemDisplayContext.FIXED,
                LightTexture.pack(15, 15), OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
        buffers.endBatch();
        pose.popPose();
    }
}
