package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.PlayerRaces;
import com.comfyghoster.comfystales.Races;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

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
        if (player.isInvisible()) {
            return;
        }
        boolean elf = PlayerRaces.is(player, Races.ELF);
        // El Manto élfico es una prenda (se fabrica): se ve si la lleva puesta, sea de la raza que sea
        // (fuera de un mundo no se sabe qué lleva: sin capa. El menú principal la pinta aparte, con RacePreview)
        var level = net.minecraft.client.Minecraft.getInstance().level;
        boolean inWorld = level != null && level.getEntity(player.getId()) == player;
        boolean mantle = inWorld && ClientWardrobe.wears(player, com.comfyghoster.comfystales.Garments.ELF_MANTLE);
        if (!elf && !mantle) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);

        // Orejas y cuernos (con un casco o un sombrero puestos, no: los atravesarían; y si la cabeza no se dibuja, tampoco)
        if (elf && CharacterLayer.headShown(player, model) && !CharacterLayer.headCovered(player)) {
            pose.pushPose();
            model.head.translateAndRotate(pose);
            // (si eligió unas orejas en la pantalla de creación, van esas, las planas de CharacterLayer, y no estas)
            var look = ClientAppearance.of(player);
            if (look == null || !look.hasEars()) {
                ElfCosmetics.renderEars(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkin().texture())), light, overlay);
            }
            ElfDeer.renderAntlers(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(ElfDeer.TEXTURE)), light, overlay);
            pose.popPose();
        }

        // Medio ciervo: patas de ciervo (las piernas normales se esconden en onRenderPlayer), cola y el taparrabos (cinturón y dos paños
        // de tela simulada; si un fotograma no se puede simular, los paños rígidos)
        if (elf) {
            VertexConsumer deer = buffers.getBuffer(RenderType.entityCutoutNoCull(ElfDeer.TEXTURE));
            for (boolean left : new boolean[] { false, true }) {
                pose.pushPose();
                (left ? model.leftLeg : model.rightLeg).translateAndRotate(pose);
                ElfDeer.renderLeg(pose, deer, light, overlay, left, ElfDeer.bendOf(player, left ? "leftLeg" : "rightLeg"));
                pose.popPose();
            }
            pose.pushPose();
            model.body.translateAndRotate(pose);
            float moving = Math.min(1.0f, limbSwingAmount);
            // La cola larga, con física (ElfTail); si este fotograma no se puede simular, en su forma natural
            if (ElfTail.update(player, pose, partialTicks, ageInTicks, moving)) {
                ElfTail.draw(player, pose, deer, light, overlay);
            } else {
                ElfTail.drawRest(pose, deer, light, overlay, ageInTicks, moving);
            }
            ElfDeer.renderBelt(pose, deer, light, overlay);
            VertexConsumer cloth = buffers.getBuffer(RenderType.entityCutout(ElfDeer.TEXTURE));
            float swing = backSwing(player, partialTicks);
            // Cuánto se adelanta y se atrasa la pierna que más (el giro hacia delante de una pierna es negativo)
            float legForward = Math.max(0.0f, -Math.min(model.rightLeg.xRot, model.leftLeg.xRot));
            float legBack = Math.max(0.0f, Math.max(model.rightLeg.xRot, model.leftLeg.xRot));
            // (cada paño se mueve con las patas si estas se adelantan o se atrasan respecto al torso)
            pose.pushPose();
            pose.translate(0.0f, 0.0f, ElfDeer.frontShift(model.rightLeg, model.leftLeg));
            if (ElfDeer.FRONT_CLOTH.update(player, pose, partialTicks, legForward)) {
                ElfDeer.FRONT_CLOTH.draw(player, pose, cloth, light, overlay);
            } else {
                ElfDeer.FRONT_CLOTH.drawRest(pose, cloth, light, overlay, Math.max(0.05f, legForward));
            }
            pose.popPose();
            pose.pushPose();
            pose.translate(0.0f, 0.0f, ElfDeer.backShift(model.rightLeg, model.leftLeg));
            if (ElfDeer.BACK_CLOTH.update(player, pose, partialTicks, legBack)) {
                ElfDeer.BACK_CLOTH.draw(player, pose, cloth, light, overlay);
            } else {
                ElfDeer.BACK_CLOTH.drawRest(pose, cloth, light, overlay, Math.max(swing * 0.6f, legBack));
            }
            pose.popPose();
            pose.popPose();
        }

        // Manto (con una pechera puesta, no: atravesaría la armadura; con élitros tampoco, que van en el mismo hueco)
        if (mantle && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
            pose.pushPose();
            model.body.translateAndRotate(pose);
            // (cuelga de los hombros: si el torso se dobla por la cintura, va con el pecho)
            GarmentBend.followChest(pose, model.body);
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

    // Antes de dibujar a un elfo: fuera sus piernas (y las perneras de la skin): en su lugar van las patas de ciervo (ElfDeer)
    @net.neoforged.bus.api.SubscribeEvent
    public static void onRenderPlayer(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        if (event.getEntity() instanceof AbstractClientPlayer player && PlayerRaces.is(player, Races.ELF)) {
            PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
            model.rightLeg.visible = false;
            model.leftLeg.visible = false;
            model.rightPants.visible = false;
            model.leftPants.visible = false;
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
