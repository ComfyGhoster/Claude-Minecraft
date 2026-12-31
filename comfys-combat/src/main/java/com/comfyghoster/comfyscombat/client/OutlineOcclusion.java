package com.comfyghoster.comfyscombat.client;

import java.util.function.Function;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// El contorno blanco de los enemigos a tu alcance (ReachHighlight) es el del efecto Brillo de Minecraft: se prepara en una capa aparte
// y se pega ENCIMA de toda la imagen al final del fotograma. Si el enemigo estaba detrás de tu personaje, sus líneas cruzaban tu
// cuerpo como si fueras transparente.
// Antes de pegarla, se "borra" de esa capa la silueta de tu personaje: se dibuja tu cuerpo (con la misma pose y animación, armadura y
// objetos incluidos) en la capa del contorno con color totalmente transparente. Así el contorno solo se ve alrededor del enemigo, no
// por encima de ti. Solo en tercera persona y mientras hay algún enemigo marcado
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class OutlineOcclusion {
    private OutlineOcclusion() {
    }

    @SubscribeEvent
    static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !ReachHighlight.anyHighlighted()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        // (con otra cámara, como la de perfil del forcejeo, Minecraft dibujaría también tu nombre encima, y el borrador no admite letras)
        if (player == null || mc.level == null || mc.options.getCameraType().isFirstPerson() || player.isInvisible() || mc.getCameraEntity() != player
                || !mc.levelRenderer.shouldShowEntityOutlines()) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        double x = Mth.lerp(partial, player.xOld, player.getX()) - cam.x;
        double y = Mth.lerp(partial, player.yOld, player.getY()) - cam.y;
        double z = Mth.lerp(partial, player.zOld, player.getZ()) - cam.z;
        EntityRenderer<? super LocalPlayer> renderer = mc.getEntityRenderDispatcher().getRenderer(player);
        Vec3 offset = renderer.getRenderOffset(player, partial);
        // (en esta fase Minecraft no da pila de poses: se monta una con la rotación de la cámara)
        PoseStack pose = new PoseStack();
        pose.mulPose(event.getModelViewMatrix());
        pose.pushPose();
        pose.translate(x + offset.x, y + offset.y, z + offset.z);
        MultiBufferSource.BufferSource real = mc.renderBuffers().bufferSource();
        RenderType eraser = Eraser.of(player.getSkin().texture());
        // Todo lo que pida el personaje (piel, armadura, objetos...) va al mismo "borrador", con color transparente
        MultiBufferSource erase = type -> new Clear(real.getBuffer(eraser));
        renderer.render(player, Mth.lerp(partial, player.yRotO, player.getYRot()), partial, pose, erase, 0xF000F0);
        real.endBatch(eraser);
        pose.popPose();
        mc.getMainRenderTarget().bindWrite(false);
    }

    // Un vértice igual, pero de color negro transparente (alpha 0): en la capa del contorno, borra
    private record Clear(VertexConsumer delegate) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            delegate.setColor(0, 0, 0, 0);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }

    // Forma de dibujar que escribe en la capa del contorno, sin mezclar (reemplaza el color) y sin prueba de profundidad
    private static final class Eraser extends RenderType {
        private static final Function<ResourceLocation, RenderType> CACHE = Util.memoize(texture -> create("comfyscombat_outline_eraser",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_SOLID_SHADER)
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setLightmapState(LIGHTMAP)
                        .setOverlayState(OVERLAY)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .setOutputState(OUTLINE_TARGET)
                        .createCompositeState(false)));

        private Eraser(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }

        static RenderType of(ResourceLocation texture) {
            return CACHE.apply(texture);
        }
    }
}
