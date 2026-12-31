package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.PlayerRaces;
import com.comfyghoster.comfystales.Races;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

// El personaje creado (pantalla de creación) en el mundo: en vez de la cabeza de su skin, la suya pintada (CharacterTextures); encima,
// el pelo y la barba en 3D (HairRenderer) y, las mujeres, el pecho. Con casco o sombrero se ve el pelo que asoma por debajo; el pecho, con armadura o camisa, se dibuja con la tela de la armadura o de la prenda. Los jugadores sin personaje creado se ven como
// siempre. Las proporciones del cuerpo (músculo, contextura) van en CharacterBody, y los brazos finos o normales, en el mixin del
// EntityRenderDispatcher
public class CharacterLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public CharacterLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    public static void register(EntityRenderersEvent.AddLayers event) {
        // (con otro paquete de recursos puede haber otras texturas de armadura)
        EXISTS.clear();
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new CharacterLayer(renderer));
            }
        }
    }

    // Antes de dibujarle: la cabeza es la de su skin (su cara se queda); solo si eligió otro peinado, fuera la segunda capa de la cabeza
    // de su skin (su pelo en relieve taparía el peinado elegido)
    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (event.getEntity() instanceof AbstractClientPlayer player) {
            Appearance look = ClientAppearance.of(player);
            if (look != null && !look.ownHair()) {
                event.getRenderer().getModel().hat.visible = false;
            }
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        Appearance look = ClientAppearance.of(player);
        if (look == null || player.isInvisible()) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);
        ResourceLocation texture = CharacterTextures.of(look, NakedSkins.toneOf(player), player.getSkin().texture());
        // Lo pintado encima de su cabeza y las orejas siguen a la cabeza (si no se ve, nada de esto)
        if (headShown(player, model)) {
            pose.pushPose();
            model.head.translateAndRotate(pose);
            if (CharacterTextures.paintsHead(look)) {
                CharacterModels.head().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, overlay);
            }
            // Las orejas planas (CharacterEars), del tono de su piel. Con casco o sombrero, no (lo atravesarían)
            boolean covered = headCovered(player);
            if (look.hasEars() && !covered) {
                CharacterEars.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CharacterEars.texture(NakedSkins.toneOf(player)))),
                        light, overlay, look.earStyle());
            }
            pose.popPose();
            // El pelo y la barba (los mechones largos tienen en cuenta también dónde está el cuerpo)
            boolean beard = !look.female() && look.beardStyle() >= 2;
            if (look.hair3d() || beard) {
                HairRenderer.Body body = HairRenderer.Body.of(model, player, pose, limbSwingAmount, partialTicks, ageInTicks, look.female());
                VertexConsumer buffer = buffers.getBuffer(HairRenderer.renderType());
                if (look.hair3d()) {
                    boolean ears = !covered && (look.hasEars() || PlayerRaces.is(player, Races.ELF));
                    HairRenderer.hair(pose, buffer, light, overlay, look.hairStyle(), look.hairRgb(), ears, HairRenderer.coverOf(player), body);
                }
                if (beard) {
                    HairRenderer.beard(pose, buffer, light, overlay, look.beardStyle(), look.hairRgb(), body);
                }
            }
        }
        // El pecho sigue al torso
        if (look.female()) {
            pose.pushPose();
            model.body.translateAndRotate(pose);
            GarmentBend.followChest(pose, model.body);
            renderChest(pose, buffers, light, overlay, player, texture, model);
            pose.popPose();
        }
    }

    // ¿Se dibuja su cabeza (y lo que va en ella: pelo, barba, orejas, cuernos, cara)? En primera persona, nunca la propia: la cámara está
    // dentro y se vería flotando delante. No basta con mirar si la cabeza está oculta: otra capa (de otro mod) puede volver a mostrarla.
    // Durmiendo, Minecraft dibuja el cuerpo entero aunque la vista sea la de los ojos. En el inventario o en el HUD sí se ve
    static boolean headShown(LivingEntity entity, HumanoidModel<?> model) {
        if (!model.head.visible) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (entity != mc.getCameraEntity()) {
            return true;
        }
        return !FirstPersonMode.isFirstPersonPass()
                && !(entity.isSleeping() && mc.screen instanceof InBedChatScreen && !mc.gameRenderer.getMainCamera().isDetached());
    }

    // ¿Lleva algo en la cabeza (casco, calabaza, cráneo, o un sombrero del guardarropa)?
    static boolean headCovered(AbstractClientPlayer player) {
        if (!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            return true;
        }
        for (Garments.Garment garment : Garments.ALL) {
            if (garment.slot() == Garments.Slot.HEAD && ClientWardrobe.wears(player, garment)) {
                return true;
            }
        }
        return false;
    }

    // El pecho: con armadura de pecho, con su tela (y su tinte, como lo hace Minecraft); con una prenda del torso, con la de la prenda;
    // si no, la piel con el top
    private static final java.util.Map<ResourceLocation, Boolean> EXISTS = new java.util.HashMap<>();

    private static boolean exists(ResourceLocation texture) {
        return EXISTS.computeIfAbsent(texture,
                t -> net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(t).isPresent());
    }

    private static void renderChest(PoseStack pose, MultiBufferSource buffers, int light, int overlay, AbstractClientPlayer player,
            ResourceLocation texture, net.minecraft.client.model.HumanoidModel<?> parentModel) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == EquipmentSlot.CHEST) {
            ArmorMaterial material = armor.getMaterial().value();
            IClientItemExtensions extensions = IClientItemExtensions.of(chest);
            // Armaduras de mods con su propio modelo 3D (GeckoLib...): el pecho no sabría coger su tela; no se dibuja
            if (extensions.getHumanoidArmorModel(player, chest, EquipmentSlot.CHEST, parentModel) != parentModel) {
                return;
            }
            int fallback = extensions.getDefaultDyeColor(chest);
            for (int i = 0; i < material.layers().size(); i++) {
                ArmorMaterial.Layer layer = material.layers().get(i);
                int color = extensions.getArmorLayerTintColor(chest, player, layer, i, fallback);
                if (color != 0) {
                    ResourceLocation armorTexture = net.neoforged.neoforge.client.ClientHooks.getArmorTexture(player, chest, layer, false,
                            EquipmentSlot.CHEST);
                    // (si la textura no existe, nada: se vería la de "falta textura")
                    if (exists(armorTexture)) {
                        CharacterModels.chestArmor().render(pose, buffers.getBuffer(RenderType.armorCutoutNoCull(armorTexture)), light,
                                OverlayTexture.NO_OVERLAY, color);
                    }
                }
            }
            return;
        }
        for (Garments.Garment garment : Garments.ALL) {
            if (garment.slot() == Garments.Slot.TORSO && GarmentModels.hasModel(garment) && ClientWardrobe.wears(player, garment)
                    && !GarmentLayer.coveredByArmor(player, garment)) {
                CharacterModels.chestCloth().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(GarmentModels.texture(garment))),
                        light, overlay);
                return;
            }
        }
        CharacterModels.chestSkin().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, overlay);
    }
}
