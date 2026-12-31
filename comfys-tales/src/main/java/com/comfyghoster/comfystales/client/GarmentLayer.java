package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfystales.GarmentItem;
import com.comfyghoster.comfystales.Garments;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// Dibuja las prendas puestas: en los jugadores, las de su guardarropa (ClientWardrobe); en los zombis, las que llevan en su
// equipo (las que soltarán al morir). Cada prenda copia la postura del cuerpo (como la armadura), así que sigue todas sus
// animaciones. Un jugador con armadura en ese hueco no la enseña (se atravesarían)
public class GarmentLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final EquipmentSlot[] ZOMBIE_SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET };
    private final Map<String, HumanoidModel<T>> models;

    public GarmentLayer(RenderLayerParent<T, M> parent, EntityModelSet modelSet) {
        super(parent);
        this.models = GarmentModels.bake(modelSet);
        // (que Player Animator no gire la capa entera con el pecho: se gira solo lo de arriba, ver GarmentBend.upperBody)
        ((dev.kosmx.playerAnim.impl.IUpperPartHelper) this).setUpperPart(false);
    }

    // Se añade a los dos modelos de jugador y a los zombis (normal, momificado, ahogado y aldeano)
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void register(EntityRenderersEvent.AddLayers event) {
        FirstPersonBody.GARMENTS.clear();
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                GarmentLayer layer = new GarmentLayer<>(renderer, event.getEntityModels());
                renderer.addLayer(layer);
                FirstPersonBody.GARMENTS.put(renderer, layer);
            }
        }
        for (EntityType<?> type : List.of(EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER)) {
            EntityRenderer<?> renderer = event.getRenderer(type);
            if (renderer instanceof LivingEntityRenderer living && living.getModel() instanceof HumanoidModel) {
                living.addLayer(new GarmentLayer(living, event.getEntityModels()));
            }
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0f);
        for (Garments.Garment garment : worn(entity)) {
            HumanoidModel<T> model = models.get(garment.id());
            if (model == null || (entity instanceof Player && coveredByArmor(entity, garment))) {
                continue;
            }
            getParentModel().copyPropertiesTo(model);
            // Los sombreros de ala ancha de antes eran demasiado grandes para la cabeza: se estrechan (solo a lo ancho, sin hundirlos)
            float narrow = HAT_WIDTH.getOrDefault(garment.id(), 1.0f);
            model.head.xScale = narrow;
            model.head.zScale = narrow;
            net.minecraft.resources.ResourceLocation texture = GarmentModels.texture(garment);
            com.mojang.blaze3d.vertex.VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
            // Los sombreros, y el resto del cuerpo con su relieve (doblándose con las rodillas, los codos y la cintura)
            model.renderToBuffer(pose, buffer, light, overlay, -1);
            GarmentMesh.render(garment.id(), texture, getParentModel(), model, pose, buffer, light, overlay);
            // La bufanda: sus dos puntas son tela simulada (si este fotograma no se puede simular, o en un zombi, cuelgan rígidas)
            if (garment == Garments.WOOL_SCARF) {
                renderScarfTails(entity, model, pose, buffer, light, overlay, partialTicks, limbSwingAmount);
            }
        }
    }

    // Primera persona de Comfy's First Person: la ropa solo en los brazos (y las piernas, si se ven): sin cabeza ni torso, que quedarían
    // delante de la cámara
    void renderLimbs(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity) {
        if (entity.isInvisible()) {
            return;
        }
        @SuppressWarnings("unchecked")
        T living = (T) entity;
        M parent = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(living, 0.0f);
        for (Garments.Garment garment : worn(living)) {
            HumanoidModel<T> model = models.get(garment.id());
            if (model == null || coveredByArmor(living, garment)) {
                continue;
            }
            parent.copyPropertiesTo(model);
            model.head.visible = false;
            model.hat.visible = false;
            // (el torso de la prenda solo con el cuerpo entero de primera persona, cuando el pecho se ve)
            model.body.visible = parent.body.visible;
            model.rightArm.visible = parent.rightArm.visible;
            model.leftArm.visible = parent.leftArm.visible;
            model.rightLeg.visible = parent.rightLeg.visible;
            model.leftLeg.visible = parent.leftLeg.visible;
            net.minecraft.resources.ResourceLocation texture = GarmentModels.texture(garment);
            com.mojang.blaze3d.vertex.VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
            GarmentMesh.render(garment.id(), texture, parent, model, pose, buffer, light, overlay);
            model.setAllVisible(true);
        }
    }

    private static final java.util.Map<String, Float> HAT_WIDTH = java.util.Map.of("straw_hat", 0.84f, "cowboy_hat", 0.84f, "wizard_hat", 0.86f,
            "bard_beret", 0.9f);

    // Las puntas de la bufanda: una por delante (cae sobre el pecho, algo a la izquierda) y otra por la espalda (algo a la derecha), con
    // la física de la tela del Elfo. Su dibujo está en la textura de la bufanda, en (32, 0) y (40, 0)
    private static final Cloth SCARF_FRONT = new Cloth(new Cloth.Spec(3, 6, 1.6f, 10.0f, 1.4f, 3.0f, -1, 2.9f, 6.0f, -2.0f, 30.0f,
            32.0f, 0.0f, 4.0f, 14.0f));
    private static final Cloth SCARF_BACK = new Cloth(new Cloth.Spec(3, 5, 1.6f, 8.0f, 1.0f, 3.0f, 1, 2.9f, 6.0f, -2.0f, 30.0f,
            40.0f, 0.0f, 4.0f, 12.0f));

    private void renderScarfTails(T entity, HumanoidModel<T> model, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer buffer,
            int light, int overlay, float partialTicks, float limbSwingAmount) {
        pose.pushPose();
        // (en un bebé, el cuerpo encogido como lo dibuja Minecraft)
        if (model.young) {
            GarmentMesh.babyScale(pose, false);
        }
        model.body.translateAndRotate(pose);
        GarmentBend.followChest(pose, getParentModel().body);
        for (int i = 0; i < 2; i++) {
            Cloth cloth = i == 0 ? SCARF_FRONT : SCARF_BACK;
            pose.pushPose();
            pose.translate((i == 0 ? 1.8f : -1.4f) / 16.0f, 0.0f, 0.0f);
            if (entity instanceof net.minecraft.client.player.AbstractClientPlayer player && cloth.update(player, pose, partialTicks, 0.0f)) {
                cloth.draw(player, pose, buffer, light, overlay);
            } else {
                // Rígida, un poco levantada al andar (la de la espalda, más)
                cloth.drawRest(pose, buffer, light, overlay, Math.min(0.6f, limbSwingAmount * (i == 0 ? 0.25f : 0.6f)));
            }
            pose.popPose();
        }
        pose.popPose();
    }

    // Lo que lleva puesto: un jugador, lo de su guardarropa; un zombi, las prendas de su equipo
    static List<Garments.Garment> worn(LivingEntity entity) {
        List<Garments.Garment> result = new ArrayList<>();
        if (entity instanceof Player player) {
            // (el elfo tiene patas de ciervo: pantalones y botas no se le dibujan)
            boolean deerLegs = com.comfyghoster.comfystales.PlayerRaces.is(player, com.comfyghoster.comfystales.Races.ELF);
            for (String id : ClientWardrobe.wornBy(player)) {
                Garments.Garment garment = Garments.byId(id);
                if (garment != null && !(deerLegs && (garment.slot() == Garments.Slot.LEGS || garment.slot() == Garments.Slot.FEET))) {
                    result.add(garment);
                }
            }
            return result;
        }
        for (EquipmentSlot slot : ZOMBIE_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.getItem() instanceof GarmentItem item) {
                Garments.Garment garment = Garments.byId(item.garmentId());
                if (garment != null) {
                    result.add(garment);
                }
            }
        }
        return result;
    }

    // ¿Lleva una pieza de armadura justo donde va esta prenda?
    static boolean coveredByArmor(LivingEntity entity, Garments.Garment garment) {
        EquipmentSlot slot = switch (garment.slot()) {
            case HEAD -> EquipmentSlot.HEAD;
            case NECK, TORSO, BACK -> EquipmentSlot.CHEST;
            case LEGS -> EquipmentSlot.LEGS;
            case FEET -> EquipmentSlot.FEET;
        };
        ItemStack stack = entity.getItemBySlot(slot);
        return slot == EquipmentSlot.HEAD ? !stack.isEmpty() : stack.getItem() instanceof ArmorItem;
    }
}
