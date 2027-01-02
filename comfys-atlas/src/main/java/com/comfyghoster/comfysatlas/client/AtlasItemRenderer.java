package com.comfyghoster.comfysatlas.client;

import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.map.HandMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

// EL ATLAS EN LAS MANOS DEL CUERPO (tercera persona, otros jugadores, y la primera persona de Comfy's First Person): el libro abierto,
// sujeto por la mano derecha pero desplazado hacia el centro del pecho, para que quede entre las dos manos (la postura de brazos es
// AtlasArmPose). Si es TU libro, en sus páginas se ve tu mapa; si es el de otro, papel. En el inventario, en el suelo y en marcos se ve el
// dibujo plano del objeto (lo decide el modelo atlas.json con "separate_transforms")
public class AtlasItemRenderer extends BlockEntityWithoutLevelRenderer {
    // Ajustes de la colocación (en el espacio del objeto en la mano)
    public static float rotX = 45f, rotY = 0f, rotZ = 0f, offX = -0.25f, offY = 0.05f, offZ = 0.0f, scale = 0.4f;
    // Y en PRIMERA PERSONA con Comfy's First Person (tu propio libro, visto desde tus ojos): allí los brazos van en la postura de leer de
    // ese mod (Poses.bookArm), distinta de la de tercera persona, así que el libro necesita otra colocación para quedar centrado entre las
    // dos manos, con las páginas hacia los ojos (el libro va de la mano derecha hacia el centro: con esos brazos, hacia -x)
    public static float fpRotX = 45f, fpRotY = 0f, fpRotZ = 0f, fpOffX = -0.385f, fpOffY = 0.0f, fpOffZ = 0.0f, fpScale = 0.42f;

    // PEGANDO: cerrado y en una mano, el lomo en el puño y el canto hacia delante
    public static float shutRotX = 0f, shutRotZ = 90f, shutOffX = 0.0f, shutOffY = -0.12f, shutOffZ = 0.0f;

    // Agachado, lo que se gira y se corre de más para quedar plano contra el pecho
    public static float hugRotX = 50f, hugY = 0f, hugZ = 0f;

    public AtlasItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        boolean left = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        boolean mine = mc.player != null && (mc.player.getMainHandItem() == stack || mc.player.getOffhandItem() == stack);
        // Si llevas el Atlas en la mano principal, la otra mano no dibuja otro (las dos sujetan el mismo libro)
        if (mine && mc.player.getOffhandItem() == stack && HandBook.isAtlas(mc.player.getMainHandItem())) {
            return;
        }
        if (context == ItemDisplayContext.NONE) {
            // (volando o en el suelo, tras lanzarlo con Comfy's Combat: cerrado)
            pose.pushPose();
            pose.translate(0.5f, 0.5f, 0.5f);
            pose.scale(scale, scale, scale);
            pose.translate(-0.4f, 0.0f, 0.0f);
            BookModel.render(pose, buffers, light, BookSkin.PAGES, Float.NaN, BookHold.GRAB, null, false);
            pose.popPose();
            return;
        }
        pose.pushPose();
        // (ItemRenderer movió el origen a la esquina del cubo de 1x1x1: se devuelve al centro)
        pose.translate(0.5f, 0.5f, 0.5f);
        // Desde la mano hacia el centro del cuerpo (la mano izquierda, al revés)
        float side = left ? -1 : 1;
        boolean twoHands = !mine || (mc.player.getMainHandItem() == stack && mc.player.getOffhandItem().isEmpty());
        // (¿es tu libro dibujado desde tus ojos? Con Comfy's First Person tu cuerpo solo se dibuja en primera persona en esa pasada)
        // (agachado, contra el pecho: ver hug*. También desde los ojos: ahí está en el cuerpo, como lo ven los demás)
        float hug = twoHands ? BookHold.hugged(BookHold.holder(stack), mc.getTimer().getGameTimeDeltaPartialTick(false)) : 0.0f;
        boolean fp = mine && twoHands && hug < FirstPersonCompat.ON_CHEST && FirstPersonCompat.active() && mc.options.getCameraType().isFirstPerson();
        if (mine && !fp && hug > 0.0f && mc.options.getCameraType().isFirstPerson()) {
            hug = 1.0f;
        }
        float shut = twoHands ? BookHold.shut(BookHold.holder(stack), mc.getTimer().getGameTimeDeltaPartialTick(false)) : 0.0f;
        float keep = 1.0f - shut;
        pose.translate(side * shutOffX * shut, shutOffY * shut, shutOffZ * shut);
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(shut, (fp ? fpRotX : rotX) + hug * hugRotX, shutRotX)));
        pose.mulPose(Axis.YP.rotationDegrees(side * (fp ? fpRotY : rotY) * keep));
        pose.mulPose(Axis.ZP.rotationDegrees(side * Mth.lerp(shut, fp ? fpRotZ : rotZ, shutRotZ)));
        if (fp) {
            pose.translate(side * fpOffX * keep, fpOffY * keep, fpOffZ * keep);
            pose.scale(fpScale, fpScale, fpScale);
        } else {
            pose.translate(side * (twoHands ? offX : 0.0f) * keep, (offY + hug * hugY) * keep, (offZ + hug * hugZ) * keep);
            pose.scale(scale, scale, scale);
        }
        ResourceLocation pages = mine && Config.MAP_IN_HAND.get() ? HandMap.texture() : BookSkin.PAGES;
        AbstractClientPlayer holder = BookHold.holder(stack);
        float age = BookHold.age(holder, mc.getTimer().getGameTimeDeltaPartialTick(false));
        // (en el bolsillo no se ve; al salir crece un poco, como si saliera de la tela)
        if (age >= BookHold.POCKET) {
            float out = Mth.lerp(Math.min(1.0f, (age - BookHold.POCKET) / 3.0f), 0.55f, 1.0f);
            pose.scale(out, out, out);
            BookModel.render(pose, buffers, light, pages, mine ? HandBook.arrowAngle(mc.player) : Float.NaN, age, holder, false);
        }
        pose.popPose();
    }
}
