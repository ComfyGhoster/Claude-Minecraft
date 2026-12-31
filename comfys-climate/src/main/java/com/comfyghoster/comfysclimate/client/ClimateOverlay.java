package com.comfyghoster.comfysclimate.client;

import com.comfyghoster.comfysclimate.ClientConfig;
import com.comfyghoster.comfysclimate.ComfysClimate;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// Lo que se ve en pantalla (por debajo del HUD):
// - FRÍO (desde un 30 %): escarcha en los bordes, cada vez más (la misma de Minecraft al quedarse en nieve polvo)
// - CALOR (desde un 30 %): un brillo cálido en los bordes que late despacio y, desde un 45 %, gotas de sudor que resbalan
public final class ClimateOverlay {
    private static final ResourceLocation FROST = ResourceLocation.withDefaultNamespace("textures/misc/powder_snow_outline.png");
    private static final ResourceLocation HEAT = ResourceLocation.fromNamespaceAndPath(ComfysClimate.MODID, "textures/gui/heat_vignette.png");
    private static final ResourceLocation DROP = ResourceLocation.fromNamespaceAndPath(ComfysClimate.MODID, "textures/gui/sweat_drop.png");
    private static long lastFrame = Util.getMillis();

    private ClimateOverlay() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(ComfysClimate.MODID, "overlay"),
                ClimateOverlay::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        long now = Util.getMillis();
        ClientClimate.smooth(Math.min(0.1f, (now - lastFrame) / 1000.0f));
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) {
            return;
        }
        float cold = ClimateHud.cold();
        float heat = ClimateHud.heat();
        int w = g.guiWidth();
        int h = g.guiHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        if (cold > 0.3f && ClientConfig.FROST_OVERLAY.get()) {
            float a = smooth((cold - 0.3f) / 0.7f) * 0.9f;
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, a);
            g.blit(FROST, 0, 0, -90, 0.0f, 0.0f, w, h, w, h);
        }
        if (heat > 0.3f && ClientConfig.HEAT_OVERLAY.get()) {
            float t = now / 1000.0f;
            float a = smooth((heat - 0.3f) / 0.7f) * (0.75f + 0.25f * Mth.sin(t * 1.7f));
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, a);
            g.blit(HEAT, 0, 0, -90, 0.0f, 0.0f, w, h, w, h);
            if (heat > 0.45f) {
                sweat(g, w, h, heat, now);
            }
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.depthMask(true);
    }

    // Gotas de sudor: aparecen junto a los bordes, resbalan hacia abajo y se desvanecen (cada una a su ritmo)
    private static void sweat(GuiGraphics g, int w, int h, float heat, long now) {
        int count = 2 + Math.round((heat - 0.45f) / 0.55f * 6.0f);
        int size = 2;
        for (int i = 0; i < count; i++) {
            long period = 2600L + (i * 517L) % 1400L;
            long cycle = (now + i * 911L) / period;
            float life = ((now + i * 911L) % period) / (float) period;
            double r1 = hash(i, cycle, 1);
            double r2 = hash(i, cycle, 2);
            // Junto a un borde: a la izquierda, a la derecha o arriba
            int x;
            int y;
            if (r1 < 0.4) {
                x = (int) (r2 * w * 0.12);
                y = (int) (hash(i, cycle, 3) * h * 0.7);
            } else if (r1 < 0.8) {
                x = (int) (w - 8 - r2 * w * 0.12);
                y = (int) (hash(i, cycle, 3) * h * 0.7);
            } else {
                x = (int) (w * 0.15 + r2 * w * 0.7);
                y = (int) (hash(i, cycle, 3) * h * 0.08);
            }
            y += Math.round(life * life * 40.0f);
            float a = Math.min(1.0f, Math.min(life * 5.0f, (1.0f - life) * 2.5f)) * 0.85f;
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, a);
            g.blit(DROP, x, y, 0, 0.0f, 0.0f, 5 * size, 7 * size, 5 * size, 7 * size);
        }
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    private static double hash(long a, long b, int seed) {
        long h = a * 73856093L ^ b * 19349663L ^ seed * 83492791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535.0;
    }
}
