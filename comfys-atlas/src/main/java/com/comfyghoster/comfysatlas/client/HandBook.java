package com.comfyghoster.comfysatlas.client;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.map.HandMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;

// EL ATLAS EN PRIMERA PERSONA (sin Comfy's First Person): igual que Minecraft sostiene el mapa con dos manos (ItemInHandRenderer.
// renderTwoHandedMap: lo subes al mirar abajo, baja al cambiar de objeto, se mece al golpear), pero en vez de una hoja cuadrada es el
// LIBRO ABIERTO, más ancho, con las manos más separadas agarrando las tapas. Con algo en la otra mano, se lleva con una sola mano, más
// pequeño, a un lado
public final class HandBook {
    private HandBook() {
    }

    public static boolean isAtlas(ItemStack stack) {
        return stack.is(ComfysAtlas.ATLAS.get());
    }

    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
        boolean isMain = event.getHand() == InteractionHand.MAIN_HAND;
        if (!isAtlas(event.getItemStack())) {
            return;
        }
        // Con Comfy's First Person el cuerpo entero se ve desde los ojos y el libro va en sus manos (AtlasItemRenderer): aquí no se dibuja
        if (FirstPersonCompat.active()) {
            event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        if (player.isScoping()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        if (isMain && off.isEmpty()) {
            twoHanded(mc, player, pose, event.getMultiBufferSource(), event.getPackedLight(), event.getInterpolatedPitch(), event.getEquipProgress(),
                    event.getSwingProgress());
        } else {
            HumanoidArm arm = isMain ? player.getMainArm() : player.getMainArm().getOpposite();
            if (!isMain && isAtlas(main)) {
                pose.popPose();
                return;
            }
            oneHanded(mc, player, pose, event.getMultiBufferSource(), event.getPackedLight(), event.getEquipProgress(), arm, event.getSwingProgress());
        }
        pose.popPose();
    }

    // (como ItemInHandRenderer.calculateMapTilt: cuanto más miras abajo, más sube el libro)
    private static float tilt(float pitch) {
        float f = 1.0F - pitch / 45.0F + 0.1F;
        f = Mth.clamp(f, 0.0F, 1.0F);
        return -Mth.cos(f * (float) Math.PI) * 0.5F + 0.5F;
    }

    // Colocación del libro en primera persona (públicas para poder ajustarlas en las pruebas)
    public static float spread = 0.3f, bookUp = -0.05f, bookFwd = -0.02f, bookScale = 0.16f;

    private static void twoHanded(Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, float pitch, float equip,
            float swing) {
        float f = Mth.sqrt(swing);
        float f1 = -0.2F * Mth.sin(swing * (float) Math.PI);
        float f2 = -0.4F * Mth.sin(f * (float) Math.PI);
        pose.translate(0.0F, -f1 / 2.0F, f2);
        float t = tilt(pitch);
        float age = BookHold.age(player, mc.getTimer().getGameTimeDeltaPartialTick(false));
        if (age < BookHold.POCKET) {
            return;
        }
        // (al sacarlo manda su animación; después, el vaivén normal de Minecraft al golpear o cambiar)
        float settled = Mth.clamp((age - BookHold.OPEN) / 4.0F, 0.0F, 1.0F);
        pose.translate(0.0F, 0.04F + equip * settled * -1.2F + t * -0.5F, -0.72F);
        pose.mulPose(Axis.XP.rotationDegrees(t * -85.0F));
        // Del bolsillo (abajo a la derecha, de canto) hasta delante
        float away = 1.0F - BookHold.carried(age);
        pose.translate(away * 0.5F, away * -0.95F, away * 0.2F);
        pose.mulPose(Axis.ZP.rotationDegrees(away * -50.0F));
        pose.mulPose(Axis.XP.rotationDegrees(away * 35.0F));
        // Cerrado, el libro es solo su mitad derecha: se centra, y al abrirse vuelve a su sitio. Cada mano va pegada al borde de su tapa
        float open = BookHold.open(age);
        float size = bookScale * 2.0F;
        float shift = -0.5F * (1.0F - open);
        float[] edge = BookModel.coverEdge(open);
        float[] flat = BookModel.coverEdge(1.0F);
        float missing = 1.0F - BookHold.reached(age);
        if (!player.isInvisible()) {
            pose.pushPose();
            pose.translate(shift * size, 0.0F, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(90.0F));
            arm(mc, player, pose, buffers, light, HumanoidArm.RIGHT, spread);
            pose.popPose();
            pose.pushPose();
            pose.translate((edge[0] + shift - flat[0]) * size - missing * 0.9F, missing * -0.75F, (edge[1] - flat[1]) * size);
            pose.mulPose(Axis.YP.rotationDegrees(90.0F));
            arm(mc, player, pose, buffers, light, HumanoidArm.LEFT, spread);
            pose.popPose();
        }
        float f4 = Mth.sin(f * (float) Math.PI);
        pose.mulPose(Axis.XP.rotationDegrees(f4 * 20.0F));
        pose.scale(2.0F, 2.0F, 2.0F);
        // Del espacio del mapa de Minecraft al del libro: la cara de las páginas hacia la cámara y su "arriba" hacia arriba
        pose.translate(0, bookUp, bookFwd);
        pose.mulPose(Axis.XP.rotationDegrees(90.0F));
        pose.scale(bookScale, bookScale, bookScale);
        pose.translate(shift, 0.0F, 0.0F);
        BookModel.render(pose, buffers, light, HandMap.texture(), arrowAngle(player), age, player, true);
    }

    private static void oneHanded(Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, float equip,
            HumanoidArm arm, float swing) {
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        pose.translate(side * 0.125F, -0.125F, 0.0F);
        pose.pushPose();
        pose.translate(side * 0.5F, -0.12F + equip * -1.2F, -0.75F);
        float f1 = Mth.sqrt(swing);
        float f2 = Mth.sin(f1 * (float) Math.PI);
        pose.translate(side * -0.5F * f2, 0.4F * Mth.sin(f1 * (float) (Math.PI * 2)) - 0.3F * f2, -0.3F * Mth.sin(swing * (float) Math.PI));
        pose.mulPose(Axis.XP.rotationDegrees(f2 * -45.0F + 50.0F));
        pose.mulPose(Axis.YP.rotationDegrees(side * -12.0F));
        pose.scale(0.24f, 0.24f, 0.24f);
        BookModel.render(pose, buffers, light, HandMap.texture(), arrowAngle(player), BookHold.age(player, mc.getTimer().getGameTimeDeltaPartialTick(false)), player, true);
        pose.popPose();
    }

    // Giro de la flecha: con el mapa girando, siempre arriba; con el norte fijo, hacia donde miras
    static float arrowAngle(AbstractClientPlayer player) {
        if (!Config.MAP_IN_HAND.get()) {
            return Float.NaN;
        }
        return Config.ROTATE_MAP.get() ? 0f : 180f - HandMap.drawnYaw;
    }

    // Un brazo agarrando el libro (como ItemInHandRenderer.renderMapHand, con las manos más separadas porque el libro es más ancho)
    private static void arm(Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, HumanoidArm arm, float spread) {
        PlayerRenderer renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(player);
        pose.pushPose();
        float f = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        pose.mulPose(Axis.YP.rotationDegrees(92.0F));
        pose.mulPose(Axis.XP.rotationDegrees(45.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(f * -41.0F));
        pose.translate(f * spread, -1.1F, 0.45F);
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(pose, buffers, light, player);
        } else {
            renderer.renderLeftHand(pose, buffers, light, player);
        }
        pose.popPose();
    }
}
