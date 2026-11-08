package com.comfyghoster.comfyscompanions.client;

import java.lang.reflect.Field;
import java.util.List;

import com.comfyghoster.comfyscompanions.ComfysCompanions;
import com.comfyghoster.comfyscompanions.GesturePlayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

// El codo del gesto "Come on" en el jugador local. Mientras dura el gesto:
// 1. Antes de dibujar al jugador, se "salta" el dibujo de su brazo derecho de una pieza (y de su manga).
// 2. Esta capa dibuja en su lugar el brazo en dos mitades, con el antebrazo doblado según el gesto.
// 3. La capa va justo ANTES de la del objeto en la mano, y deja el brazo escondido en la postura de la mano doblada, para
//    que el objeto que llevas en la mano acompañe a la mano de verdad.
// Si llevas peto no se hace (la manga de la armadura no se dobla), y se puede apagar con la opción gestureElbow.
public class PlayerElbowLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    // ¿Se escondió el brazo en este dibujo? Así la capa solo dibuja el brazo nuevo si el de serie se escondió de verdad
    private static boolean armHidden;
    // Para avisar una sola vez en el log si el brazo de serie vuelve a verse
    private static boolean warnedArmShown;

    private final ElbowArm slim;
    private final ElbowArm wide;

    public PlayerElbowLayer(PlayerRenderer renderer, EntityModelSet models) {
        super(renderer);
        this.slim = new ElbowArm(models.bakeLayer(LimbModels.ARMS_SLIM), true);
        this.wide = new ElbowArm(models.bakeLayer(LimbModels.ARMS_WIDE), true);
    }

    // ¿Este jugador debe dibujarse ahora con el codo del gesto?
    private static boolean wantsElbow(Player player) {
        return player == Minecraft.getInstance().player && GesturePlayer.elbowActive() && !player.isInvisible()
                && !player.isSpectator() && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!armHidden) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        // Otro mod (EMF restaura el estado de las piezas, incluido skipDraw, al animar el modelo) puede haber devuelto el brazo
        // de serie a "visible" después de que lo escondiéramos: entonces se vería el brazo duplicado. Si pasa, no se dibuja el
        // del codo y el gesto sale con el brazo normal
        if (!model.rightArm.skipDraw) {
            if (!warnedArmShown) {
                warnedArmShown = true;
                ComfysCompanions.LOGGER.warn("El brazo derecho ({}) volvió a ser visible tras esconderlo para el gesto (otro mod lo restablece); "
                        + "se omite el codo para no duplicar el brazo", model.rightArm.getClass().getName());
            }
            return;
        }
        ElbowArm elbowArm = player.getSkin().model() == PlayerSkin.Model.SLIM ? slim : wide;
        float flex = GesturePlayer.elbowFlex(partialTick);
        elbowArm.pose(model.rightArm, flex, 0.0f);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(player.getSkin().texture()));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);
        elbowArm.render(poseStack, consumer, packedLight, overlay, -1, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
    }

    // --- Eventos: esconder el brazo de serie y añadir la capa ---
    @EventBusSubscriber(modid = ComfysCompanions.MODID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        static void onPre(RenderPlayerEvent.Pre event) {
            if (wantsElbow(event.getEntity())) {
                PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
                model.rightArm.skipDraw = true;
                model.rightSleeve.skipDraw = true;
                armHidden = true;
            }
        }

        @SubscribeEvent
        static void onPost(RenderPlayerEvent.Post event) {
            if (armHidden) {
                PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
                model.rightArm.skipDraw = false;
                model.rightSleeve.skipDraw = false;
                armHidden = false;
            }
        }
    }

    // Añade la capa a los dos modelos de jugador (ancho y fino), colocándola justo antes de la capa del objeto en la mano
    public static void addTo(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                PlayerElbowLayer layer = new PlayerElbowLayer(renderer, event.getEntityModels());
                renderer.addLayer(layer);
                moveBeforeItemLayer(renderer, layer);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void moveBeforeItemLayer(PlayerRenderer renderer, PlayerElbowLayer layer) {
        try {
            Field field = LivingEntityRenderer.class.getDeclaredField("layers");
            field.setAccessible(true);
            List<RenderLayer<?, ?>> layers = (List<RenderLayer<?, ?>>) field.get(renderer);
            layers.remove(layer);
            int index = layers.size();
            for (int i = 0; i < layers.size(); i++) {
                if (layers.get(i) instanceof ItemInHandLayer) {
                    index = i;
                    break;
                }
            }
            layers.add(index, layer);
        } catch (ReflectiveOperationException | RuntimeException error) {
            ComfysCompanions.LOGGER.warn("No se pudo colocar la capa del codo antes de la del objeto en la mano; durante el gesto el objeto no seguirá a la mano doblada", error);
        }
    }
}
