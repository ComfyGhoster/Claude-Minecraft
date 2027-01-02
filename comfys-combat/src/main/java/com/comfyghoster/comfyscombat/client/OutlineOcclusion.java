package com.comfyghoster.comfyscombat.client;

import java.util.function.Function;

import org.lwjgl.opengl.GL14;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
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
// por encima de ti. Solo en tercera persona y mientras hay algún enemigo marcado.
// Y LA REGLA GENERAL, para cualquier cosa (de este mod, de otro o de Minecraft) sin tener que apuntarla aquí: LO QUE ESTÁ DELANTE TAPA EL CONTORNO. Se
// compara la profundidad de cada píxel (outline_mask) dos veces: con el mundo ya dibujado, lo que esté más cerca que el enemigo marcado más próximo
// (bloques, plantas, otras criaturas, tu cuerpo), y tras dibujar las manos (behindHands), todo lo que lleves en ellas
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class OutlineOcclusion {
    private OutlineOcclusion() {
    }

    private static ShaderInstance mask;

    public static void registerShader(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "outline_mask"),
                    DefaultVertexFormat.BLIT_SCREEN), shader -> mask = shader);
        } catch (java.io.IOException e) {
            mask = null;
            ComfysCombat.LOGGER.error("Comfy's Combat: could not load the outline mask shader (the outline will show over your hands)", e);
        }
    }

    // Las manos se dibujan con la profundidad recién vaciada: donde haya algo escrito, hay mano u objeto
    public static void behindHands() {
        erase(1.0f);
    }

    // Lo que queda por delante del enemigo marcado más cercano. Antes de dibujar el agua: dentro de ella el contorno se sigue viendo
    private static void behindWorld(Minecraft mc, RenderLevelStageEvent event) {
        Vec3 cam = event.getCamera().getPosition();
        org.joml.Vector3f corner = new org.joml.Vector3f();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float nearest = Float.MAX_VALUE;
        for (int id : ReachHighlight.highlightedIds()) {
            net.minecraft.world.entity.Entity enemy = mc.level == null ? null : mc.level.getEntity(id);
            if (enemy == null) {
                continue;
            }
            // (con margen: los brazos se salen de su caja)
            net.minecraft.world.phys.AABB box = enemy.getBoundingBox().move(enemy.getPosition(partial).subtract(enemy.position())).inflate(0.3, 0.0, 0.3);
            for (int i = 0; i < 8; i++) {
                corner.set((float) (((i & 1) == 0 ? box.minX : box.maxX) - cam.x), (float) (((i & 2) == 0 ? box.minY : box.maxY) - cam.y),
                        (float) (((i & 4) == 0 ? box.minZ : box.maxZ) - cam.z));
                nearest = Math.min(nearest, -event.getModelViewMatrix().transformPosition(corner).z);
            }
        }
        // (encima de ti no hay nada que tape)
        if (nearest == Float.MAX_VALUE || nearest < 0.1f) {
            return;
        }
        org.joml.Vector4f clip = event.getProjectionMatrix().transform(new org.joml.Vector4f(0.0f, 0.0f, -nearest, 1.0f));
        erase(clip.z / clip.w * 0.5f + 0.5f);
    }

    // Borra de la capa del contorno los píxeles con algo más cerca que "limit" (profundidad de la imagen, de 0 a 1)
    private static void erase(float limit) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget layer = mc.levelRenderer.entityTarget();
        if (mask == null || layer == null || !mc.levelRenderer.shouldShowEntityOutlines()) {
            return;
        }
        layer.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        mask.setSampler("DepthSampler", mc.getMainRenderTarget().getDepthTextureId());
        mask.safeGetUniform("Limit").set(limit);
        mask.apply();
        BufferBuilder quad = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLIT_SCREEN);
        quad.addVertex(0.0f, 0.0f, 0.0f);
        quad.addVertex(1.0f, 0.0f, 0.0f);
        quad.addVertex(1.0f, 1.0f, 0.0f);
        quad.addVertex(0.0f, 1.0f, 0.0f);
        BufferUploader.draw(quad.buildOrThrow());
        mask.clear();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        mc.getMainRenderTarget().bindWrite(true);
    }

    @SubscribeEvent
    static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && ReachHighlight.anyHighlighted()) {
            behindWorld(Minecraft.getInstance(), event);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !ReachHighlight.anyHighlighted()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        fade(mc);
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
        MultiBufferSource erase = type -> type.mode() == VertexFormat.Mode.QUADS ? new Clear(real.getBuffer(eraser)) : NOTHING;
        renderer.render(player, Mth.lerp(partial, player.yRotO, player.getYRot()), partial, pose, erase, 0xF000F0);
        real.endBatch(eraser);
        pose.popPose();
        mc.getMainRenderTarget().bindWrite(false);
    }

    // A oscuras, más transparente: la capa del contorno ya está terminada y falta pegarla; aquí se multiplica solo su opacidad, con un
    // rectángulo del tamaño de la pantalla que no pinta nada (mezcla "constante"). Si además hay algo con el efecto Brillo de verdad, no se toca
    private static void fade(Minecraft mc) {
        boolean realGlow = ReachHighlight.takeRealGlow();
        float opacity = OutlineLight.outline();
        RenderTarget layer = mc.levelRenderer.entityTarget();
        ShaderInstance blit = mc.gameRenderer.blitShader;
        if (realGlow || opacity > 0.99f || layer == null || blit == null || !mc.levelRenderer.shouldShowEntityOutlines()) {
            return;
        }
        layer.bindWrite(false);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ZERO,
                GlStateManager.DestFactor.CONSTANT_ALPHA);
        GL14.glBlendColor(0.0f, 0.0f, 0.0f, opacity);
        blit.setSampler("DiffuseSampler", mc.getMainRenderTarget().getColorTextureId());
        blit.apply();
        BufferBuilder quad = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLIT_SCREEN);
        quad.addVertex(0.0f, 0.0f, 0.0f);
        quad.addVertex(1.0f, 0.0f, 0.0f);
        quad.addVertex(1.0f, 1.0f, 0.0f);
        quad.addVertex(0.0f, 1.0f, 0.0f);
        BufferUploader.draw(quad.buildOrThrow());
        blit.clear();
        GL14.glBlendColor(0.0f, 0.0f, 0.0f, 0.0f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        mc.getMainRenderTarget().bindWrite(false);
    }

    // Un vértice en el mismo sitio, pero de color negro transparente (alpha 0): en la capa del contorno, borra. Solo importa DÓNDE está: lo demás se rellena aquí
    // con cualquier cosa y se ignora lo que mande quien dibuja. Cada cosa manda unos datos distintos (la página del mapa del Atlas, como un texto, no lleva ni
    // normal ni daño), y si al borrador le faltaba uno, el juego se cerraba
    private record Clear(VertexConsumer delegate) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z).setColor(0, 0, 0, 0).setUv(0.0f, 0.0f).setUv1(0, 10).setUv2(240, 240).setNormal(0.0f, 1.0f, 0.0f);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    // (lo que no va en cuadrados, como las líneas, no se puede borrar así: no se dibuja)
    private static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };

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
