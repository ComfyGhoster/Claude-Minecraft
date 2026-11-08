package com.comfyghoster.comfyspack.client;

import com.comfyghoster.comfyspack.ComfysPack;
import com.comfyghoster.comfyspack.Config;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// Nuestra barra de objetos, con el estilo del inventario de fantasía (los mismos huecos). Sustituye a la de Minecraft y, con ella, a lo
// que Minecraft dibuja justo encima: el nombre del objeto, la experiencia y las burbujas de aire (todo se recoloca aquí). Los
// corazones, la comida y la armadura se esconden (ver StatusHud) porque ya los enseña el retrato
@EventBusSubscriber(modid = ComfysPack.MODID, value = Dist.CLIENT)
public final class Hotbar {
    private static final ResourceLocation SLOT = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "slot_hotbar");
    private static final ResourceLocation SLOT_PLAIN = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "slot");
    private static final ResourceLocation SLOT_HOVER = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "slot_hover");
    // La barra de aire: largo y alto en píxeles, y a cuántos píxeles bajo el centro de la pantalla (la mira) va
    private static final int AIR_BAR_WIDTH = 140;
    private static final int AIR_BAR_HEIGHT = 5;
    private static final int AIR_BAR_OFFSET = 22;

    // Mismas medidas que en el inventario: hueco de 18, separación de 2
    private static final int SIZE = 18;
    private static final int PITCH = 20;
    private static final int WIDTH = 9 * PITCH - 2;
    private static final int LINE_GOLD = 0xFFE9C873;

    // El nombre del objeto en mano aparece un momento al cambiar de hueco o de objeto
    private static final long NAME_MILLIS = 2200L;
    private static final long NAME_FADE = 500L;
    private static int lastSlot = -1;
    private static ItemStack lastStack = ItemStack.EMPTY;
    private static long nameSince;

    private Hotbar() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "hotbar"), Hotbar::render);
    }

    // ¿Se dibuja nuestra barra? (no en espectador: ahí la barra es el menú de espectador de Minecraft)
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return Config.CUSTOM_HOTBAR.get() && mc.player != null && mc.gameMode != null && !mc.player.isSpectator();
    }

    @SubscribeEvent
    static void hideVanilla(RenderGuiLayerEvent.Pre event) {
        if (!active()) {
            return;
        }
        ResourceLocation name = event.getName();
        if (name.equals(VanillaGuiLayers.HOTBAR) || name.equals(VanillaGuiLayers.SELECTED_ITEM_NAME)
                || name.equals(VanillaGuiLayers.EXPERIENCE_BAR) || name.equals(VanillaGuiLayers.EXPERIENCE_LEVEL)
                || name.equals(VanillaGuiLayers.AIR_LEVEL)) {
            event.setCanceled(true);
        }
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!active() || mc.options.hideGui) {
            return;
        }
        LocalPlayer player = mc.player;
        Font font = mc.font;
        int x = (g.guiWidth() - WIDTH) / 2;
        int y = g.guiHeight() - HudMargin.bottom() - Config.HOTBAR_RAISE.get() - SIZE;
        int selected = player.getInventory().selected;

        // Los huecos
        for (int i = 0; i < 9; i++) {
            g.blitSprite(SLOT, x + i * PITCH, y, SIZE, SIZE);
        }
        // La mano izquierda, solo si lleva algo (a la izquierda de la barra, a la altura de los huecos)
        ItemStack offhand = player.getOffhandItem();
        int offX = x - PITCH - 6;
        if (!offhand.isEmpty()) {
            g.blitSprite(SLOT_PLAIN, offX, y, SIZE, SIZE);
        }
        // El hueco elegido: brillo y un marco dorado de 1 px
        int sx = x + selected * PITCH;
        g.fill(sx + 1, y + 1, sx + SIZE - 1, y + SIZE - 1, 0x40B8F08A);
        g.fill(sx - 1, y - 1, sx + SIZE + 1, y, LINE_GOLD);
        g.fill(sx - 1, y + SIZE, sx + SIZE + 1, y + SIZE + 1, LINE_GOLD);
        g.fill(sx - 1, y, sx, y + SIZE, LINE_GOLD);
        g.fill(sx + SIZE, y, sx + SIZE + 1, y + SIZE, LINE_GOLD);

        // Los objetos
        float partial = delta.getGameTimeDeltaPartialTick(false);
        for (int i = 0; i < 9; i++) {
            item(g, font, player, player.getInventory().items.get(i), x + i * PITCH + 1, y + 1, partial, i + 1);
        }
        if (!offhand.isEmpty()) {
            item(g, font, player, offhand, offX + 1, y + 1, partial, 10);
        }

        experience(g, font, player, x, y);
        air(g, player);
        selectedName(g, font, player, y);
    }

    // Un objeto con su numerito y su recarga, con el "salto" al recogerlo (animationsToGo) como en Minecraft
    private static void item(GuiGraphics g, Font font, Player player, ItemStack stack, int x, int y, float partial, int seed) {
        if (stack.isEmpty()) {
            return;
        }
        float pop = stack.getPopTime() - partial;
        if (pop > 0.0f) {
            float s = 1.0f + pop / 5.0f;
            g.pose().pushPose();
            g.pose().translate(x + 8, y + 12, 0.0f);
            g.pose().scale(1.0f / s, (s + 1.0f) / 2.0f, 1.0f);
            g.pose().translate(-(x + 8), -(y + 12), 0.0f);
        }
        g.renderItem(player, stack, x, y, seed);
        if (pop > 0.0f) {
            g.pose().popPose();
        }
        g.renderItemDecorations(font, stack, x, y);
    }

    // La experiencia: una barra fina sobre los huecos y el nivel encima, en verde
    private static void experience(GuiGraphics g, Font font, LocalPlayer player, int x, int y) {
        if (player.jumpableVehicle() != null) {
            return;
        }
        int barY = y - 6;
        if (player.experienceProgress > 0.0f || player.experienceLevel > 0) {
            g.fill(x, barY, x + WIDTH, barY + 3, 0xC0060806);
            int filled = Math.round(WIDTH * Mth.clamp(player.experienceProgress, 0.0f, 1.0f));
            if (filled > 0) {
                g.fill(x + 1, barY + 1, x + 1 + Math.min(filled, WIDTH - 2), barY + 2, 0xFF79AE4B);
            }
        }
        if (player.experienceLevel > 0) {
            String level = String.valueOf(player.experienceLevel);
            int tx = x + (WIDTH - font.width(level)) / 2;
            int ty = barY - 10;
            g.drawString(font, level, tx, ty, 0xFFB8F08A, true);
        }
    }

    // El aire bajo el agua: una barra azul larga en el centro de la pantalla, justo bajo la mira (en vez de las burbujas de Minecraft).
    // Solo se ve bajo el agua o recién salido, como las burbujas; parpadea cuando queda poco
    private static void air(GuiGraphics g, LocalPlayer player) {
        int max = player.getMaxAirSupply();
        int air = Math.clamp(player.getAirSupply(), 0, max);
        if (!player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) && air >= max) {
            return;
        }
        int x = (g.guiWidth() - AIR_BAR_WIDTH) / 2;
        int y = g.guiHeight() / 2 + AIR_BAR_OFFSET;
        float ratio = air / (float) max;
        // Marco dorado fino y fondo oscuro
        g.fill(x - 1, y - 1, x + AIR_BAR_WIDTH + 1, y + AIR_BAR_HEIGHT + 1, LINE_GOLD);
        g.fill(x, y, x + AIR_BAR_WIDTH, y + AIR_BAR_HEIGHT, 0xFF05080C);
        int filled = Math.round(AIR_BAR_WIDTH * ratio);
        if (filled > 0) {
            boolean blink = ratio < 0.3f && (Util.getMillis() / 250L) % 2L == 0L;
            g.fill(x, y, x + filled, y + AIR_BAR_HEIGHT, blink ? 0xFF9ED2FF : 0xFF2F7FD8);
            // Un brillo claro en la mitad de arriba
            g.fill(x, y, x + filled, y + AIR_BAR_HEIGHT / 2, blink ? 0xFFD6ECFF : 0xFF5BA4F0);
        }
    }

    // El nombre del objeto en mano, centrado sobre la barra, que se desvanece
    private static void selectedName(GuiGraphics g, Font font, LocalPlayer player, int y) {
        int slot = player.getInventory().selected;
        ItemStack stack = player.getInventory().getSelected();
        long now = Util.getMillis();
        if (slot != lastSlot || !ItemStack.isSameItemSameComponents(stack, lastStack)) {
            // El mismo objeto con otra cantidad no cuenta como cambio
            if (slot != lastSlot || !ItemStack.isSameItem(stack, lastStack)
                    || !stack.getHoverName().getString().equals(lastStack.getHoverName().getString())) {
                nameSince = now;
            }
            lastSlot = slot;
            lastStack = stack.copy();
        }
        long age = now - nameSince;
        if (stack.isEmpty() || age >= NAME_MILLIS) {
            return;
        }
        float alpha = age < NAME_MILLIS - NAME_FADE ? 1.0f : (NAME_MILLIS - age) / (float) NAME_FADE;
        int a = Math.round(255.0f * alpha);
        if (a <= 8) {
            return;
        }
        Component name = Component.empty().append(stack.getHoverName()).withStyle(stack.getRarity().color());
        if (stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            name = name.copy().withStyle(net.minecraft.ChatFormatting.ITALIC);
        }
        int tx = (g.guiWidth() - font.width(name)) / 2;
        int ty = y - (player.experienceLevel > 0 ? 28 : 18);
        g.drawString(font, name, tx, ty, 0xFFFFFF | (a << 24), true);
    }
}
