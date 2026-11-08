package com.comfyghoster.comfysscarymonsters.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.BowStatePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// El arco de los esqueletos A LA ESPALDA (lado del cliente). El servidor avisa con BowStatePayload; aquí:
// - se quita el arco de la mano SOLO en este cliente (así el esqueleto se dibuja con la mano vacía y pega con los puños)
//   y se guarda para dibujarlo a la espalda; al volver a sacarlo, se le devuelve a la mano
// - una capa extra en los mobs humanoides dibuja ese arco cruzado en la espalda
public final class BowClient {
    // Esqueletos con el arco a la espalda → su arco
    private static final Map<LivingEntity, ItemStack> ON_BACK = new WeakHashMap<>();

    private BowClient() {
    }

    public static void onBowState(BowStatePayload payload) {
        if (Minecraft.getInstance().level == null) {
            return;
        }
        Entity entity = Minecraft.getInstance().level.getEntity(payload.entityId());
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        if (payload.onBack()) {
            ItemStack bow = living.getMainHandItem();
            if (!ON_BACK.containsKey(living) && !bow.isEmpty()) {
                ON_BACK.put(living, bow.copy());
                living.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            }
        } else {
            ItemStack bow = ON_BACK.remove(living);
            if (bow != null && living.getMainHandItem().isEmpty()) {
                living.setItemSlot(EquipmentSlot.MAINHAND, bow);
            }
        }
    }

    public static void clear() {
        ON_BACK.clear();
    }

    // ---- La capa que dibuja el arco a la espalda

    // Se añade a todos los mobs humanoides (solo dibuja algo si ese mob tiene un arco guardado aquí)
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        ItemInHandRenderer itemRenderer = event.getContext().getItemInHandRenderer();
        for (EntityType<?> type : event.getEntityTypes()) {
            EntityRenderer<?> renderer = event.getRenderer((EntityType) type);
            if (renderer instanceof LivingEntityRenderer living && living.getModel() instanceof HumanoidModel) {
                living.addLayer(new BowOnBackLayer(living, itemRenderer));
            }
        }
    }

    private static final class BowOnBackLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
        private final ItemInHandRenderer itemRenderer;

        BowOnBackLayer(RenderLayerParent<T, M> parent, ItemInHandRenderer itemRenderer) {
            super(parent);
            this.itemRenderer = itemRenderer;
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing,
                float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            ItemStack bow = ON_BACK.get(entity);
            if (bow == null || !(getParentModel() instanceof HumanoidModel<?> model)) {
                return;
            }
            poseStack.pushPose();
            // Sigue al cuerpo (si se inclina, el arco también). Aquí las medidas van en bloques, con la Y hacia abajo
            // y la Z hacia la espalda: media espalda, pegado a ella
            model.body.translateAndRotate(poseStack);
            poseStack.translate(0.0F, 0.35F, 0.17F);
            // Dado la vuelta (la Y del modelo va hacia abajo); el dibujo del arco ya es diagonal. Un poco más pequeño
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            poseStack.scale(0.8F, 0.8F, 0.8F);
            itemRenderer.renderItem(entity, bow, ItemDisplayContext.FIXED, false, poseStack, buffer, packedLight);
            poseStack.popPose();
        }
    }
}
