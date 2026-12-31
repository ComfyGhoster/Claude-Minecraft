package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// La mira de Comfy's (en vez de la de Minecraft), fina y con la RECARGA de tu herramienta o arma a la vista:
// - en el centro, dos flechitas "> <"; al apuntar a una criatura se convierten en cuatro esquinas que la rodean (entran deslizándose)
// - mientras el arma o la herramienta se recarga (tras golpear), una línea a cada lado que se llena DESDE EL CENTRO HACIA FUERA hasta
//   unos corchetes "[ ]"; al completarse, destellan y se desvanecen. (Es la recarga de golpe de Minecraft: con la barra llena, el golpe hace
//   todo su daño)
// Como la de Minecraft, se dibuja "en negativo" (invierte los colores de lo que hay detrás): se ve sobre cualquier fondo. Con la pantalla
// de depuración (F3) se deja la de Minecraft (los ejes de colores). Se apaga con la opción customCrosshair
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class Crosshair {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "textures/gui/white.png");
    // Medidas (píxeles de la interfaz): dónde empiezan las líneas (desde el centro) y lo largas que son
    private static final int GAP = 9;
    private static final int LENGTH = 40;

    // Animaciones: cuánto se ven las líneas (0-1), las esquinas de "apuntando a una criatura" (0-1), y el destello al completarse
    private static float barsShown;
    private static float targetShown;
    private static long fullAt = -1L;
    private static float lastStrength = 1.0f;
    private static long lastFrame = Util.getMillis();

    private Crosshair() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "crosshair"), Crosshair::render);
    }

    // ¿Se dibuja la nuestra? (las mismas condiciones que la de Minecraft, menos con F3, que lleva sus ejes)
    static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.CUSTOM_CROSSHAIR.get() || mc.player == null || mc.gameMode == null || !mc.options.getCameraType().isFirstPerson()) {
            return false;
        }
        if (mc.getDebugOverlay().showDebugScreen() && !mc.player.isReducedDebugInfo() && !mc.options.reducedDebugInfo().get()) {
            return false;
        }
        return mc.gameMode.getPlayerMode() != GameType.SPECTATOR || mc.hitResult instanceof EntityHitResult;
    }

    @SubscribeEvent
    static void hideVanilla(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) && active()) {
            event.setCanceled(true);
        }
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        if (!active() || mc.options.hideGui) {
            return;
        }
        LocalPlayer player = mc.player;
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;

        // La recarga (0 recién golpeado, 1 lista) y sus animaciones
        float strength = player.getAttackStrengthScale(delta.getGameTimeDeltaPartialTick(true));
        boolean charging = strength < 0.999f;
        if (!charging && lastStrength < 0.999f) {
            fullAt = now;
        }
        lastStrength = strength;
        float flash = fullAt < 0 ? 0.0f : Math.max(0.0f, 1.0f - (now - fullAt) / 320.0f);
        barsShown = approach(barsShown, charging ? 1.0f : 0.0f, charging ? 0.08f : 0.32f, dt);
        boolean targeting = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY;
        targetShown = approach(targetShown, targeting ? 1.0f : 0.0f, 0.12f, dt);

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        // El centro: "> <" (o las cuatro esquinas, al apuntar a una criatura)
        float chevrons = 1.0f - targetShown;
        if (chevrons > 0.02f) {
            tone(g, chevrons);
            int open = Math.round(2 * targetShown);
            for (int k = -2; k <= 2; k++) {
                int off = 3 + Math.abs(k) + open;
                px(g, cx - off - 1, cy + k, 1, 1);
                px(g, cx + off, cy + k, 1, 1);
            }
            px(g, cx, cy, 1, 1);
        }
        if (targetShown > 0.02f) {
            tone(g, targetShown);
            // Las esquinas entran desde fuera
            int r = Math.round(Mth.lerp(targetShown, 10.0f, 5.0f));
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    int x = cx + sx * r - (sx > 0 ? 1 : 0);
                    int y = cy + sy * r - (sy > 0 ? 1 : 0);
                    px(g, sx > 0 ? x - 2 : x, y, 3, 1);
                    px(g, x, sy > 0 ? y - 2 : y, 1, 3);
                }
            }
        }

        // Las líneas de la recarga: el carril tenue y lo lleno, desde el centro hacia fuera, y los corchetes de los extremos
        float bars = Math.max(barsShown, flash);
        if (bars > 0.02f) {
            int filled = Math.round(LENGTH * (charging ? strength : 1.0f));
            tone(g, 0.35f * bars);
            px(g, cx - GAP - LENGTH, cy, LENGTH - filled, 1);
            px(g, cx + GAP + filled, cy, LENGTH - filled, 1);
            tone(g, (0.9f + 0.1f * flash) * bars);
            px(g, cx - GAP - filled, cy, filled, 1);
            px(g, cx + GAP, cy, filled, 1);
            // Los corchetes; al completarse, un destello (se abren un poco)
            int spread = Math.round(2 * flash);
            tone(g, Math.min(1.0f, bars * (0.8f + 0.2f * flash)));
            int left = cx - GAP - LENGTH - 3 - spread;
            int right = cx + GAP + LENGTH + 2 + spread;
            px(g, left, cy - 3, 1, 7);
            px(g, left + 1, cy - 3, 1, 1);
            px(g, left + 1, cy + 3, 1, 1);
            px(g, right, cy - 3, 1, 7);
            px(g, right - 1, cy - 3, 1, 1);
            px(g, right - 1, cy + 3, 1, 1);
        }

        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // Cuánto se nota (0 nada, 1 del todo): en negativo, el gris claro invierte poco y el blanco, del todo
    private static void tone(GuiGraphics g, float amount) {
        float v = Mth.clamp(amount, 0.0f, 1.0f);
        g.setColor(v, v, v, 1.0f);
    }

    // Un rectángulo de "píxeles" (con una textura blanca: así respeta el modo "en negativo", que el relleno normal no respeta)
    private static void px(GuiGraphics g, int x, int y, int w, int h) {
        if (w > 0 && h > 0) {
            g.blit(WHITE, x, y, w, h, 0.0f, 0.0f, 1, 1, 1, 1);
        }
    }

    private static float approach(float value, float target, float seconds, float dt) {
        float step = dt / seconds;
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }
}
