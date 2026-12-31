package com.comfyghoster.comfystales.client;

import org.joml.Quaternionf;

import com.comfyghoster.comfystales.Appearance;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Una cabeza en miniatura con un peinado, para el muestrario de la pantalla de creación: la de su skin, con el cuero cabelludo pintado y el
// pelo encima (con los mismos HairRenderer y CharacterTextures que el personaje, así que se ve igual)
final class CharacterThumbnail {
    private static ModelPart skinHead;

    private CharacterThumbnail() {
    }

    // (x, y): dónde va el centro de la cabeza; size: lo que mide de alto; turn: cuánto está girada (grados)
    static void draw(GuiGraphics g, float x, float y, float size, float turn, ResourceLocation skin, Appearance look, int tone) {
        PoseStack pose = g.pose();
        // (lo pendiente, antes de cambiar la luz)
        g.flush();
        pose.pushPose();
        pose.translate(x, y - size * 0.5f, 60.0f);
        // De medidas de modelo (la cabeza mide medio bloque) a píxeles de pantalla
        float scale = size * 2.0f;
        pose.scale(scale, scale, -scale);
        pose.mulPose(new Quaternionf().rotateX(14.0f * Mth.DEG_TO_RAD).rotateY(turn * Mth.DEG_TO_RAD));
        // (de la nuca al centro de la cabeza)
        pose.translate(0.0f, 0.25f, 0.0f);
        Lighting.setupForEntityInInventory();
        var buffers = g.bufferSource();
        head(look.ownHair()).render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        if (!look.ownHair()) {
            CharacterModels.head().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CharacterTextures.of(look, tone, skin))),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
        if (look.hair3d()) {
            HairRenderer.hair(pose, buffers.getBuffer(HairRenderer.renderType()), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    look.hairStyle(), look.hairRgb(), false, HairRenderer.Cover.NONE, HairRenderer.Body.still());
        }
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    // La cabeza de la skin; con su propio pelo, también la segunda capa
    private static ModelPart head(boolean hat) {
        if (skinHead == null) {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8), PartPose.ZERO);
            mesh.getRoot().addOrReplaceChild("hat", CubeListBuilder.create().texOffs(32, 0).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(0.5f)),
                    PartPose.ZERO);
            skinHead = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
        skinHead.getChild("hat").visible = hat;
        return skinHead;
    }
}
