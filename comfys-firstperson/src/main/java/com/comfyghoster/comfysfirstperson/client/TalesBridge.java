package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.neoforged.fml.ModList;

// Comfy's Tales, por reflexión (no es obligatorio): con él, los brazos y piernas en primera persona llevan el cuerpo del personaje (la piel en
// ropa interior) y su ropa del guardarropa, en vez de la skin (FirstPersonBody de Tales)
final class TalesBridge {
    private static boolean tried;
    private static Method hidesSkin;
    private static Method render;
    private static Method coversLegs;

    private TalesBridge() {
    }

    private static void load() {
        if (tried) {
            return;
        }
        tried = true;
        if (!ModList.get().isLoaded("comfystales")) {
            return;
        }
        try {
            Class<?> type = Class.forName("com.comfyghoster.comfystales.client.FirstPersonBody");
            hidesSkin = type.getMethod("hidesSkin");
            try {
                coversLegs = type.getMethod("coversLegs", AbstractClientPlayer.class);
            } catch (NoSuchMethodException e) {
                coversLegs = null;
            }
            render = type.getMethod("render", PlayerRenderer.class, AbstractClientPlayer.class, PoseStack.class, MultiBufferSource.class,
                    int.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            hidesSkin = null;
            render = null;
        }
    }

    static boolean hidesSkin() {
        load();
        if (hidesSkin == null || render == null) {
            return false;
        }
        try {
            return (Boolean) hidesSkin.invoke(null);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    // (si Tales no puede dibujar su cuerpo, la skin no se esconde: mejor la skin que un brazo invisible)
    static boolean coversLegs(AbstractClientPlayer player) {
        load();
        if (coversLegs == null) {
            return false;
        }
        try {
            return (Boolean) coversLegs.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    static boolean canRender() {
        load();
        return render != null;
    }

    static void render(PlayerRenderer renderer, AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffers, int light) {
        load();
        if (render == null) {
            return;
        }
        try {
            render.invoke(null, renderer, player, pose, buffers, light);
        } catch (ReflectiveOperationException e) {
            render = null;
        }
    }
}
