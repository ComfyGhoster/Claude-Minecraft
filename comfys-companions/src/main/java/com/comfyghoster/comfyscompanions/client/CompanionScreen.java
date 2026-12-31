package com.comfyghoster.comfyscompanions.client;

import com.comfyghoster.comfyscompanions.CompanionEntity;
import com.comfyghoster.comfyscompanions.CompanionMenu;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Pair;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.fml.ModList;

// La pantalla de equipo de la compañera (Asha): sus huecos de armadura y manos, su figura, su vida y armadura, su bolsa y, debajo, tu
// inventario. Las posiciones de los huecos son las del inventario de Minecraft (ver CompanionMenu).
// - Con Comfy's HUD: con el MISMO ESTILO que nuestro inventario (sus texturas): dos paneles de corteza (el de Asha y el tuyo) con el
//   emblema de la gema-hoja, huecos tallados en la madera (los de tu barra rápida con el borde verde), las siluetas oscuras de la armadura
//   en sus huecos vacíos, una ramita que separa su bolsa y Asha de pie sobre un tocón
// - Sin él: con la textura del inventario de Minecraft (así un resource pack que la cambie también la cambia aquí)
public class CompanionScreen extends AbstractContainerScreen<CompanionMenu> {
    private static final ResourceLocation INVENTORY = ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");
    private static final ResourceLocation SLOT_SPRITE = ResourceLocation.withDefaultNamespace("container/slot");
    private static final ResourceLocation HEART = ResourceLocation.withDefaultNamespace("hud/heart/full");
    private static final ResourceLocation ARMOR = ResourceLocation.withDefaultNamespace("hud/armor_full");

    // El estilo de Comfy's HUD (sus texturas; solo si está instalado)
    private static final boolean PACK = ModList.get().isLoaded("comfyshud");
    private static final ResourceLocation PANEL = pack("panel");
    private static final ResourceLocation CREST = pack("crest");
    private static final ResourceLocation DIVIDER = pack("divider");
    private static final ResourceLocation SLOT = pack("slot");
    private static final ResourceLocation SLOT_HOTBAR = pack("slot_hotbar");
    private static final ResourceLocation STUMP = pack("textures/gui/hud/stump.png");
    private static final ResourceLocation GLOW = pack("textures/gui/glow.png");
    private static final ResourceLocation PACK_HEART = pack("textures/gui/heart_full.png");
    private static final ResourceLocation ICON_HELMET = pack("textures/gui/hud/icon_helmet.png");
    private static final ResourceLocation ICON_CHESTPLATE = pack("textures/gui/hud/icon_chestplate.png");
    private static final ResourceLocation ICON_LEGGINGS = pack("textures/gui/hud/icon_leggings.png");
    private static final ResourceLocation ICON_BOOTS = pack("textures/gui/hud/icon_boots.png");
    private static final ResourceLocation ICON_SHIELD = pack("textures/gui/hud/icon_shield.png");
    // Cuánto sobresalen los paneles de corteza alrededor de los huecos (y el emblema por arriba)
    private static final int BORDER = 9;
    private static final int CREST_UP = 18;
    private static final int TEXT_LIGHT = 0xFFE8DCC0;

    private static ResourceLocation pack(String path) {
        return ResourceLocation.fromNamespaceAndPath("comfyshud", path);
    }

    public CompanionScreen(CompanionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = CompanionMenu.WIDTH;
        imageHeight = CompanionMenu.HEIGHT;
        // El nombre ocupa el sitio donde el inventario normal pone "Crafteo"; el rótulo "Inventario" no se muestra
        titleLabelX = 98;
        titleLabelY = 8;
        inventoryLabelY = 10_000;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        if (PACK) {
            renderWoodBg(graphics, mouseX, mouseY);
        } else {
            renderVanillaBg(graphics, mouseX, mouseY);
        }
    }

    // ---- Con Comfy's HUD: madera viva
    private void renderWoodBg(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Los dos paneles de corteza (el de Asha y el tuyo) y el emblema encima del de Asha
        graphics.blitSprite(PANEL, left - BORDER, top - BORDER, imageWidth + BORDER * 2, CompanionMenu.ASHA_PANEL_HEIGHT + BORDER);
        int playerTop = top + CompanionMenu.PLAYER_PANEL_TOP;
        graphics.blitSprite(PANEL, left - BORDER, playerTop - 4, imageWidth + BORDER * 2, 90 + 4 + BORDER);
        graphics.blitSprite(CREST, left + imageWidth / 2 - 36, top - BORDER - 9, 72, 18);
        // La ramita sobre la bolsa y su rótulo
        graphics.blitSprite(DIVIDER, left + 6, top + 80, 166, 7);
        graphics.drawString(font, Component.translatable("comfyscompanions.gui.bag"), left + 8, top + 85, TEXT_LIGHT, false);
        // Los huecos tallados
        for (Slot slot : menu.slots) {
            boolean hotbar = slot.container instanceof Inventory && slot.getContainerSlot() < 9;
            graphics.blitSprite(hotbar ? SLOT_HOTBAR : SLOT, left + slot.x - 1, top + slot.y - 1, 18, 18);
        }
        // Vida y armadura de la compañera
        CompanionEntity companion = menu.companion();
        graphics.blit(PACK_HEART, left + 97, top + 21, 0.0f, 0.0f, 11, 11, 11, 11);
        graphics.drawString(font, Math.round(companion.getHealth()) + " / " + Math.round(companion.getMaxHealth()), left + 111, top + 23, TEXT_LIGHT,
                false);
        graphics.blitSprite(ARMOR, left + 98, top + 34, 9, 9);
        graphics.drawString(font, String.valueOf(companion.getArmorValue()), left + 111, top + 35, TEXT_LIGHT, false);
        // Asha de pie sobre un tocón, con una luz verde suave a sus pies (el tocón: 112 x 34, el centro de su cara de arriba en la fila 14)
        int feetX = left + 51;
        int feetY = top + 76;
        float stumpW = 52.0f;
        float stumpH = stumpW * 34.0f / 112.0f;
        RenderSystem.setShaderColor(0.55f, 0.95f, 0.4f, 0.06f);
        blitScaled(graphics, GLOW, feetX - stumpW * 0.6f, feetY - stumpH * 0.4f, stumpW * 1.2f, stumpH * 0.8f, 128, 128);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        blitScaled(graphics, STUMP, feetX - stumpW / 2.0f, feetY - stumpH * 14.0f / 34.0f, stumpW, stumpH, 112, 34);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0f, 0.0f, 20.0f);
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, left + 26, top + 6, left + 75, top + 76, 30, 0.0625f, mouseX, mouseY,
                companion);
        graphics.pose().popPose();
    }

    // Una textura entera estirada a un tamaño con decimales
    private static void blitScaled(GuiGraphics graphics, ResourceLocation texture, float x, float y, float w, float h, int texW, int texH) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0f);
        graphics.pose().scale(w / texW, h / texH, 1.0f);
        graphics.blit(texture, 0, 0, 0.0f, 0.0f, texW, texH, texW, texH);
        graphics.pose().popPose();
    }

    // Los huecos vacíos de armadura y escudo: con Comfy's HUD, sus siluetas rellenas de un solo color oscuro
    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        if (PACK && !slot.hasItem()) {
            Pair<ResourceLocation, ResourceLocation> icon = slot.getNoItemIcon();
            if (icon != null) {
                String path = icon.getSecond().getPath();
                ResourceLocation own = path.endsWith("helmet") ? ICON_HELMET : path.endsWith("chestplate") ? ICON_CHESTPLATE
                        : path.endsWith("leggings") ? ICON_LEGGINGS : path.endsWith("boots") ? ICON_BOOTS : path.endsWith("shield") ? ICON_SHIELD : null;
                if (own != null) {
                    graphics.blit(own, slot.x, slot.y, 0.0f, 0.0f, 16, 16, 16, 16);
                    return;
                }
            }
        }
        super.renderSlot(graphics, slot);
    }

    // Los textos en claro sobre la madera (con Comfy's HUD)
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (PACK) {
            graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT_LIGHT, false);
        } else {
            super.renderLabels(graphics, mouseX, mouseY);
        }
    }

    // Los paneles de corteza sobresalen de la pantalla de siempre: un clic en su borde no cuenta como "fuera" (no suelta lo que llevas)
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (!PACK) {
            return super.hasClickedOutside(mouseX, mouseY, left, top, button);
        }
        return mouseX < left - BORDER || mouseY < top - BORDER - CREST_UP / 2 || mouseX >= left + imageWidth + BORDER
                || mouseY >= top + imageHeight + BORDER;
    }

    // ---- Sin Comfy's HUD: con la textura del inventario de Minecraft
    private void renderVanillaBg(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        // Dos paneles hechos con trozos de la textura del inventario, con un hueco entre ellos para que se vea que son
        // inventarios distintos:
        // - Panel de Asha: la parte de arriba (armadura, figura), una fila de huecos que hace de su bolsa y el borde de abajo
        // - Tu panel: el borde de arriba y tu inventario con la barra de objetos
        graphics.blit(INVENTORY, left, top, 0, 0, imageWidth, 83);
        // La franja del rótulo "Bolsa": una fila lisa del fondo (con sus bordes laterales) estirada a 10 píxeles de alto
        graphics.blit(INVENTORY, left, top + 83, imageWidth, CompanionMenu.BAG_LABEL_HEIGHT, 0.0f, 82.0f, imageWidth, 1, 256, 256);
        graphics.blit(INVENTORY, left, top + CompanionMenu.BAG_ROW_TOP, 0, 83, imageWidth, 18);
        graphics.blit(INVENTORY, left, top + CompanionMenu.BAG_ROW_TOP + 18, 0, 160, imageWidth, 6);
        graphics.drawString(font, Component.translatable("comfyscompanions.gui.bag"), left + 8, top + 85, 0x404040, false);
        int playerTop = top + CompanionMenu.PLAYER_PANEL_TOP;
        graphics.blit(INVENTORY, left, playerTop, 0, 0, imageWidth, 7);
        graphics.blit(INVENTORY, left, playerTop + 7, 0, 83, imageWidth, 83);

        // Tapa el dibujo del crafteo (cuadrícula, flecha y resultado) con un trozo liso del propio fondo del inventario,
        // estirado: así hace juego con cualquier resource pack
        graphics.blit(INVENTORY, left + 96, top + 16, 76, 38, 100.0f, 58.0f, 60, 18, 256, 256);

        // El hueco de la mano principal (el de la secundaria ya viene dibujado en la textura)
        graphics.blitSprite(SLOT_SPRITE, left + 76, top + 42, 18, 18);

        // Vida y armadura de la compañera, con los iconos del propio juego
        CompanionEntity companion = menu.companion();
        graphics.blitSprite(HEART, left + 98, top + 22, 9, 9);
        graphics.drawString(font, Math.round(companion.getHealth()) + " / " + Math.round(companion.getMaxHealth()), left + 110, top + 23, 0x404040, false);
        graphics.blitSprite(ARMOR, left + 98, top + 34, 9, 9);
        graphics.drawString(font, String.valueOf(companion.getArmorValue()), left + 110, top + 35, 0x404040, false);

        // La figura, igual que en el inventario normal
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, left + 26, top + 8, left + 75, top + 78, 30, 0.0625f,
                mouseX, mouseY, companion);
    }
}
