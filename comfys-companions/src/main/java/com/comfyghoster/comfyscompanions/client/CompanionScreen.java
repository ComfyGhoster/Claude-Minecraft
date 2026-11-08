package com.comfyghoster.comfyscompanions.client;

import com.comfyghoster.comfyscompanions.CompanionEntity;
import com.comfyghoster.comfyscompanions.CompanionMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

// La pantalla de equipo de la compañera. Es el inventario de supervivencia de Minecraft (misma textura, mismos huecos de
// armadura y de mano secundaria, misma figura que te sigue con la mirada), así que cualquier resource pack que cambie
// la interfaz del inventario también la cambia. En el sitio del crafteo se muestran su vida y su armadura.
public class CompanionScreen extends AbstractContainerScreen<CompanionMenu> {
    private static final ResourceLocation INVENTORY = ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");
    private static final ResourceLocation SLOT_SPRITE = ResourceLocation.withDefaultNamespace("container/slot");
    private static final ResourceLocation HEART = ResourceLocation.withDefaultNamespace("hud/heart/full");
    private static final ResourceLocation ARMOR = ResourceLocation.withDefaultNamespace("hud/armor_full");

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
