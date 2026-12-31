package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;

import com.mojang.blaze3d.systems.RenderSystem;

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

// Nuestra barra de objetos, de MADERA VIVA como el título de Comfy's Tales (arte en textures/gui/hud, de herramientas/GenerarHud.java):
// una viga con los 9 huecos tallados, una enredadera encima y raíces y hiedra colgando por debajo. Va arriba a la izquierda (el sitio lo
// decide HudLayout y se cambia con el editor del HUD). Sustituye a la barra de Minecraft, al nombre del objeto en mano y a las burbujas de
// aire. La experiencia y los orbes de frío y calor, que antes iban aquí, están con el retrato (ver StatusHud)
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class Hotbar {
    private static final ResourceLocation BAR = Orbs.tex("hotbar");
    private static final ResourceLocation SELECTED = Orbs.tex("slot_selected");
    private static final ResourceLocation OFFHAND = Orbs.tex("slot_offhand");
    // La viga: 202 x 39; los huecos empiezan en x 12 y en la fila 10
    private static final int BAR_W = 202;
    private static final int BAR_H = 39;
    private static final int OFFHAND_SIZE = 24;
    // La casilla de la MANO LIBRE (FreeHand), fuera de la viga, a su derecha: siempre vacía, con el dibujo de una mano
    private static final ResourceLocation FREE_HAND = Orbs.tex("icon_free_hand");
    private static final int GAP = 3;
    private static final int FREE_W = OFFHAND_SIZE + GAP;
    private static final int SLOTS_X = 12;
    private static final int SLOTS_Y = 10;
    // La barra de aire: largo y alto en píxeles, y a cuántos píxeles bajo el centro de la pantalla (la mira) va
    // (más fina que antes: 3 de canal dentro de un marco de 5; y más abajo, para no estorbar a la mira)
    private static final int AIR_BAR_WIDTH = 120;
    private static final int AIR_BAR_HEIGHT = 3;
    private static final int AIR_FILL_WIDTH = 160;
    private static final int AIR_BAR_OFFSET = 62;
    private static final ResourceLocation AIR_FRAME = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "air_frame");
    private static final ResourceLocation AIR_FILL = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "air_fill");
    private static final ResourceLocation AIR_BUBBLE = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "air_bubble");

    // Mismas medidas que en el inventario: hueco de 18, separación de 2
    private static final int SIZE = 18;
    private static final int PITCH = 20;
    private static final int WIDTH = 9 * PITCH - 2;

    // El nombre del objeto en mano aparece un momento al cambiar de hueco o de objeto
    private static final long NAME_MILLIS = 2200L;
    private static final long NAME_FADE = 500L;
    private static int lastSlot = -1;
    private static ItemStack lastStack = ItemStack.EMPTY;
    private static long nameSince;

    private Hotbar() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "hotbar"), Hotbar::render);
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
        boolean free = FreeHand.available();
        boolean bare = free && FreeHand.active();
        HudLayout.Box box = HudLayout.locate(g, HudLayout.Element.HOTBAR, free ? BAR_W + FREE_W : BAR_W, BAR_H, 1.0f);
        HudLayout.begin(g, HudLayout.Element.HOTBAR, box);
        int x = SLOTS_X;
        int y = SLOTS_Y;
        int selected = player.getInventory().selected;
        RenderSystem.enableBlend();

        // La viga con los huecos
        Orbs.blit(g, BAR, 0, 0, BAR_W, BAR_H);
        // La mano izquierda, solo si lleva algo: en su marco de madera, en el lado de la barra que da al centro de la pantalla
        ItemStack offhand = player.getOffhandItem();
        boolean offhandRight = HudLayout.place(HudLayout.Element.HOTBAR).anchorX() == 0;
        // (a la derecha, después de la mano libre)
        int offX = offhandRight ? BAR_W + GAP + (free ? FREE_W : 0) : -OFFHAND_SIZE - GAP;
        if (!offhand.isEmpty()) {
            Orbs.blit(g, OFFHAND, offX, y - 3, OFFHAND_SIZE, OFFHAND_SIZE);
            float extra = (OFFHAND_SIZE + 3) * box.scale();
            HudLayout.extend(HudLayout.Element.HOTBAR, box, offhandRight ? 0.0f : extra, offhandRight ? extra : 0.0f);
        }
        // El hueco elegido: un brillo y su marco de madera dorada con brotes
        int freeX = BAR_W + GAP;
        if (free) {
            Orbs.blit(g, OFFHAND, freeX, y - 3, OFFHAND_SIZE, OFFHAND_SIZE);
        }
        int sx = bare ? freeX + 3 : x + selected * PITCH;
        g.fill(sx + 1, y + 1, sx + SIZE - 1, y + SIZE - 1, 0x38B8F08A);
        g.flush();
        Orbs.blit(g, SELECTED, sx - 4, y - 4, 26, 26);
        if (free) {
            Orbs.blit(g, FREE_HAND, freeX + 4, y + 1, 16, 16);
        }

        // Los objetos
        float partial = delta.getGameTimeDeltaPartialTick(false);
        for (int i = 0; i < 9; i++) {
            item(g, font, player, player.getInventory().items.get(i), x + i * PITCH + 1, y + 1, partial, i + 1);
        }
        if (!offhand.isEmpty()) {
            item(g, font, player, offhand, offX + 4, y + 1, partial, 10);
        }

        selectedName(g, font, player, box.y() < g.guiHeight() / 2.0f);
        HudLayout.end(g);
        air(g, player);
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

    // El aire bajo el agua: una barra azul larga en el centro de la pantalla, justo bajo la mira (en vez de las burbujas de Minecraft).
    // Solo se ve bajo el agua o recién salido, como las burbujas; parpadea cuando queda poco
    private static void air(GuiGraphics g, LocalPlayer player) {
        int max = player.getMaxAirSupply();
        int air = Math.clamp(player.getAirSupply(), 0, max);
        // Solo bajo el agua: en la superficie (con la cabeza fuera) se respira y la barra se esconde
        if (!player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
            return;
        }
        int x = (g.guiWidth() - AIR_BAR_WIDTH) / 2;
        int y = g.guiHeight() / 2 + AIR_BAR_OFFSET;
        float ratio = air / (float) max;
        // Marco de hierro con tapas doradas (sprite air_frame: 5 de alto, el canal de dentro mide 3) y la burbuja a la izquierda
        g.blitSprite(AIR_FRAME, x - 4, y - 1, AIR_BAR_WIDTH + 8, AIR_BAR_HEIGHT + 2);
        g.blitSprite(AIR_BUBBLE, x - 15, y - 2, 7, 7);
        int filled = Math.round(AIR_BAR_WIDTH * ratio);
        if (filled > 0) {
            boolean blink = ratio < 0.3f && (Util.getMillis() / 250L) % 2L == 0L;
            if (blink) {
                // Con poco aire, parpadea más claro
                RenderSystem.setShaderColor(1.5f, 1.5f, 1.5f, 1.0f);
            }
            g.blitSprite(AIR_FILL, AIR_FILL_WIDTH, AIR_BAR_HEIGHT, 0, 0, x, y, Math.min(filled, AIR_FILL_WIDTH), AIR_BAR_HEIGHT);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    // El nombre del objeto en mano, centrado en la barra (debajo de ella si está en la mitad de arriba de la pantalla), que se desvanece
    private static void selectedName(GuiGraphics g, Font font, LocalPlayer player, boolean below) {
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
        // (un nombre muy largo no se sale por el lado de la barra: empieza donde ella)
        int tx = Math.max(0, (BAR_W - font.width(name)) / 2);
        int ty = below ? BAR_H + 2 : -11;
        g.drawString(font, name, tx, ty, 0xFFFFFF | (a << 24), true);
    }
}
