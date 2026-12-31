package com.comfyghoster.comfyscombat.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;

// CUÁNTA LUZ HAY DONDE ESTÁS: de noche y en sitios oscuros, el contorno blanco de los enemigos a tu alcance se hace más transparente (blanco
// puro sobre negro resalta demasiado). Lo aplica OutlineOcclusion
final class OutlineLight {
    // Lo que queda del contorno en la oscuridad total
    private static final float DARK = 0.3f;
    // Segundos que tarda (más o menos) en adaptarse al entrar o salir de lo oscuro: sin saltos
    private static final float SECONDS = 0.6f;

    private static float value = 1.0f;
    private static long last;

    private OutlineLight() {
    }

    // De DARK (oscuro) a 1 (bien iluminado). Se llama una vez por fotograma
    static float outline() {
        Minecraft mc = Minecraft.getInstance();
        Entity viewer = mc.getCameraEntity();
        if (mc.level == null || viewer == null) {
            return 1.0f;
        }
        BlockPos at = BlockPos.containing(viewer.getEyePosition());
        // La luz del cielo cuenta según la hora y el tiempo que haga (getSkyDarken: 1 de día, 0,2 de noche); las antorchas, siempre
        float day = Mth.clamp((mc.level.getSkyDarken(1.0f) - 0.2f) / 0.8f, 0.0f, 1.0f);
        float sky = mc.level.getBrightness(LightLayer.SKY, at) / 15.0f * day;
        float block = mc.level.getBrightness(LightLayer.BLOCK, at) / 15.0f;
        float light = Mth.clamp((Math.max(sky, block) - 0.15f) / 0.6f, 0.0f, 1.0f);
        float target = Mth.lerp(light * light * (3.0f - 2.0f * light), DARK, 1.0f);
        long now = Util.getMillis();
        float seconds = (now - last) / 1000.0f;
        last = now;
        // (tras un rato sin dibujar el mundo, directo)
        value = seconds > 1.0f ? target : target + (value - target) * (float) Math.exp(-seconds / SECONDS);
        return value;
    }
}
