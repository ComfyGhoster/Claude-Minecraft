package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.Garments;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

// El cuerpo en ropa interior (NakedSkins) sobre todos los jugadores: se dibuja con las piezas de la "segunda capa" de su
// modelo (chaqueta, mangas y perneras, que son algo más grandes que el cuerpo y tapan la ropa pintada en la skin). La segunda
// capa de su skin se esconde antes de dibujarle; la cabeza y el pelo siguen siendo los suyos. Las prendas del guardarropa van
// encima (GarmentLayer). En primera persona, tu brazo también va así (con la manga de la camisa, si la llevas)
public class NakedLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    // La camisa para el brazo en primera persona (el modelo de la prenda, guardado al registrar la capa)
    private static HumanoidModel<LivingEntity> shirt;

    public NakedLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    // Se añade a los dos modelos de jugador. Va ANTES que las prendas (GarmentLayer), que se dibujan encima
    public static void register(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                NakedLayer layer = new NakedLayer(renderer);
                renderer.addLayer(layer);
                FirstPersonBody.NAKED.put(renderer, layer);
            }
        }
        shirt = GarmentModels.<LivingEntity>bake(event.getEntityModels()).get(Garments.LINEN_SHIRT.id());
    }

    // Antes de dibujar a un jugador: fuera la segunda capa de su skin (chaqueta, mangas y perneras)
    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (!TalesClientConfig.underwearBody()) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
        model.jacket.visible = false;
        model.leftSleeve.visible = false;
        model.rightSleeve.visible = false;
        model.leftPants.visible = false;
        model.rightPants.visible = false;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!TalesClientConfig.underwearBody() || player.isInvisible()) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(NakedSkins.textureFor(player)));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);
        // (el elfo no tiene piernas humanas: lleva patas de ciervo, ElfDeer, y su cuerpo va sin bóxer, con el taparrabos)
        boolean elf = com.comfyghoster.comfystales.PlayerRaces.is(player, com.comfyghoster.comfystales.Races.ELF);
        ModelPart[] parts = elf ? new ModelPart[] { model.jacket, model.leftSleeve, model.rightSleeve }
                : new ModelPart[] { model.jacket, model.leftSleeve, model.rightSleeve, model.leftPants, model.rightPants };
        for (ModelPart part : parts) {
            boolean visible = part.visible;
            part.visible = true;
            part.render(pose, buffer, light, overlay);
            part.visible = visible;
        }
    }

    // Primera persona de Comfy's First Person: solo las mangas y perneras de las piezas que se ven (brazos; piernas en las patadas)
    void renderLimbs(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player) {
        if (!TalesClientConfig.underwearBody() || player.isInvisible()) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(NakedSkins.textureFor(player)));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);
        boolean elf = com.comfyghoster.comfystales.PlayerRaces.is(player, com.comfyghoster.comfystales.Races.ELF);
        // (el pecho también, con el cuerpo entero de Comfy's First Person: antes al mirar abajo se veía la skin en el torso)
        ModelPart[][] pairs = { { model.rightArm, model.rightSleeve }, { model.leftArm, model.leftSleeve }, { model.rightLeg, model.rightPants },
                { model.leftLeg, model.leftPants }, { model.body, model.jacket } };
        for (int i = 0; i < pairs.length; i++) {
            if (!pairs[i][0].visible || (elf && (i == 2 || i == 3))) {
                continue;
            }
            ModelPart layer = pairs[i][1];
            boolean visible = layer.visible;
            layer.visible = true;
            layer.render(pose, buffer, light, overlay);
            layer.visible = visible;
        }
    }

    // Tu brazo en primera persona: el de la skin, la manga en ropa interior encima (la piel de tu tono) y, si llevas la camisa
    // puesta, su manga
    @SubscribeEvent
    public static void onRenderArm(RenderArmEvent event) {
        if (!TalesClientConfig.underwearBody()) {
            return;
        }
        AbstractClientPlayer player = event.getPlayer();
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        event.setCanceled(true);
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        // Lo mismo que hace Minecraft (PlayerRenderer.renderHand), con nuestras texturas
        model.attackTime = 0.0f;
        model.crouching = false;
        model.swimAmount = 0.0f;
        model.setupAnim(player, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        arm.visible = true;
        arm.xRot = 0.0f;
        arm.render(pose, buffers.getBuffer(RenderType.entitySolid(player.getSkin().texture())), light, OverlayTexture.NO_OVERLAY);
        boolean visible = sleeve.visible;
        sleeve.visible = true;
        sleeve.xRot = 0.0f;
        sleeve.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(NakedSkins.textureFor(player))), light,
                OverlayTexture.NO_OVERLAY);
        sleeve.visible = visible;
        if (shirt != null && ClientWardrobe.wears(player, Garments.LINEN_SHIRT)
                && !GarmentLayer.coveredByArmor(player, Garments.LINEN_SHIRT)) {
            ModelPart shirtArm = right ? shirt.rightArm : shirt.leftArm;
            shirtArm.copyFrom(arm);
            shirtArm.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(GarmentModels.texture(Garments.LINEN_SHIRT))),
                    light, OverlayTexture.NO_OVERLAY);
        }
    }
}
