package com.comfyghoster.comfystales.client;

import org.joml.Matrix4f;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Face;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// LA CARA ANIMADA sobre la cabeza del modelo (jugadores y compañeros de Comfy's Companions): los píxeles de FacePainter dibujados como
// cuadraditos pegados a la cara de la cabeza (un pelín por delante, para que no parpadeen con ella), con la luz y el tinte rojo de daño
// del personaje. Sigue a la cabeza aunque la muevan las animaciones (Player Animator, bendy-lib), porque usa su misma posición
public class FaceLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "textures/misc/face_white.png");
    // La cara de la cabeza está en z = -4 píxeles; se dibuja un poco por delante
    private static final float FRONT = -4.06f / 16.0f;

    public FaceLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void register(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new FaceLayer(renderer));
            }
        }
        // Los compañeros de Comfy's Companions (si está)
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if ("comfyscompanions".equals(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace())) {
                try {
                    var renderer = event.getRenderer((EntityType) type);
                    if (renderer instanceof LivingEntityRenderer living && living.getModel() instanceof HumanoidModel) {
                        living.addLayer(new FaceLayer(living));
                    }
                } catch (RuntimeException ignored) {
                    // (un tipo sin renderizador propio)
                }
            }
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!TalesClientConfig.FACES.get() || entity.isInvisible() || !CharacterLayer.headShown(entity, getParentModel())) {
            return;
        }
        Face face = entity instanceof AbstractClientPlayer player ? ClientFaces.of(player) : Face.DEFAULT;
        ClientFaces.MouthPose mouth = ClientFaces.mouth(entity);
        boolean blink = ClientFaces.blinking(entity);
        com.comfyghoster.comfystales.Tattoos tattoos = entity instanceof AbstractClientPlayer tattooed ? ClientTattoos.of(tattooed) : null;
        if (!face.custom() && !blink && mouth.shape() == ClientFaces.Mouth.CLOSED && !TattooPainter.hasFaceTattoo(tattoos)) {
            return;
        }
        ClientFaces.Expression expression = face.custom() ? ClientFaces.expression(entity) : ClientFaces.Expression.NEUTRAL;
        int tone;
        int brow = 0x3A281C;
        Appearance look = entity instanceof AbstractClientPlayer player ? ClientAppearance.of(player) : null;
        if (look != null && look.skinRgb() >= 0) {
            tone = look.skinRgb();
        } else {
            ResourceLocation texture = entity instanceof AbstractClientPlayer player ? player.getSkin().texture() : getTextureLocation(entity);
            tone = NakedSkins.skinToneOf(texture);
        }
        if (look != null && !look.ownHair()) {
            brow = FacePainter.shade(0xFF000000 | look.hairRgb(), 0.8) & 0xFFFFFF;
        }
        int[] pixels = FacePainter.paint(face, tone & 0xFFFFFF, brow, expression, blink, mouth);
        // (el tatuaje de la mejilla, encima)
        TattooPainter.paintFace(pixels, tattoos);
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0f);
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        PoseStack.Pose last = pose.last();
        Matrix4f matrix = last.pose();
        for (int y = 0; y < 8; y++) {
            int x = 0;
            while (x < 8) {
                int argb = pixels[y * 8 + x];
                if (argb == 0) {
                    x++;
                    continue;
                }
                // (los píxeles seguidos del mismo color, en un solo cuadrado)
                int end = x + 1;
                while (end < 8 && pixels[y * 8 + end] == argb) {
                    end++;
                }
                quad(buffer, last, matrix, x, end, y, argb, light, overlay);
                x = end;
            }
        }
        pose.popPose();
    }

    // Un rectángulo de la fila y, de la columna x0 a x1 (sin incluir). La columna 0 de la textura está en el lado x = -4 del modelo
    private static void quad(VertexConsumer buffer, PoseStack.Pose last, Matrix4f matrix, int x0, int x1, int y, int argb, int light,
            int overlay) {
        float left = (-4.0f + x0) / 16.0f;
        float right = (-4.0f + x1) / 16.0f;
        float top = (-8.0f + y) / 16.0f;
        float bottom = (-7.0f + y) / 16.0f;
        vertex(buffer, last, matrix, left, top, argb, light, overlay);
        vertex(buffer, last, matrix, left, bottom, argb, light, overlay);
        vertex(buffer, last, matrix, right, bottom, argb, light, overlay);
        vertex(buffer, last, matrix, right, top, argb, light, overlay);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose last, Matrix4f matrix, float x, float y, int argb, int light, int overlay) {
        buffer.addVertex(matrix, x, y, FRONT).setColor(argb).setUv(0.5f, 0.5f).setOverlay(overlay).setLight(light).setNormal(last, 0.0f, 0.0f, -1.0f);
    }
}
