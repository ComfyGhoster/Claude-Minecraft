package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.PlayerRaces;
import com.comfyghoster.comfystales.Races;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// Dibuja las orejas y el manto del Elfo sobre los jugadores de esa raza (el tuyo en tercera persona y los demás).
// Van pegados a la cabeza y al torso del modelo, así que siguen sus animaciones (también la de los saltitos).
public class ElfLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    // El faldón se mece como la capa de Minecraft, pero más pesado: menos ángulo y con tope (grados)
    private static final float SWING_REST = 4.0f;
    private static final float SWING_MAX = 55.0f;
    private static final float SWING_SPEED_FACTOR = 0.3f;
    private static final float SWING_VERTICAL_FACTOR = 0.5f;
    private static final float SWING_CROUCH = 15.0f;

    public ElfLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    // Se añade a los dos modelos de jugador (brazos anchos y finos)
    public static void register(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new ElfLayer(renderer));
            }
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible() || !PlayerRaces.is(player, Races.ELF)) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);

        // Orejas (con un casco puesto, no: atravesarían el casco)
        if (player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            pose.pushPose();
            model.head.translateAndRotate(pose);
            ElfCosmetics.renderEars(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkin().texture())), light, overlay);
            pose.popPose();
        }

        // Manto (con una pechera puesta, no: atravesaría la armadura; con élitros tampoco, que van en el mismo hueco)
        if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
            pose.pushPose();
            model.body.translateAndRotate(pose);
            // El faldón de atrás es una tela simulada (MantleCloth); si no se puede usar este fotograma, el rígido de siempre
            boolean cloth = MantleCloth.update(player, pose, partialTicks);
            var mantleBuffer = buffers.getBuffer(RenderType.entityCutout(ElfCosmetics.MANTLE_TEXTURE));
            ElfCosmetics.renderMantle(pose, mantleBuffer, light, overlay, backSwing(player, partialTicks), !cloth);
            if (cloth) {
                MantleCloth.draw(player, pose, mantleBuffer, light, overlay);
            }
            pose.popPose();
        }
    }

    // Lo mismo que hace Minecraft con su capa (CapeLayer): según cómo se mueve el jugador respecto a la "capa" que le
    // sigue con retraso (xCloak...), hacia delante y en vertical, y un poco al andar
    private static float backSwing(AbstractClientPlayer player, float partialTicks) {
        double dx = Mth.lerp(partialTicks, player.xCloakO, player.xCloak) - Mth.lerp(partialTicks, player.xo, player.getX());
        double dy = Mth.lerp(partialTicks, player.yCloakO, player.yCloak) - Mth.lerp(partialTicks, player.yo, player.getY());
        double dz = Mth.lerp(partialTicks, player.zCloakO, player.zCloak) - Mth.lerp(partialTicks, player.zo, player.getZ());
        float bodyYaw = Mth.rotLerp(partialTicks, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(bodyYaw);
        double cos = -Mth.cos(bodyYaw);
        float vertical = Mth.clamp((float) dy * 10.0f, -6.0f, 32.0f);
        float forward = Mth.clamp((float) (dx * sin + dz * cos) * 100.0f, 0.0f, 150.0f);
        float bob = Mth.lerp(partialTicks, player.oBob, player.bob);
        vertical += Mth.sin(Mth.lerp(partialTicks, player.walkDistO, player.walkDist) * 6.0f) * 32.0f * bob;
        float degrees = SWING_REST + forward * SWING_SPEED_FACTOR + vertical * SWING_VERTICAL_FACTOR;
        if (player.isCrouching()) {
            degrees += SWING_CROUCH;
        }
        return Mth.clamp(degrees, 0.0f, SWING_MAX) * Mth.DEG_TO_RAD;
    }
}
