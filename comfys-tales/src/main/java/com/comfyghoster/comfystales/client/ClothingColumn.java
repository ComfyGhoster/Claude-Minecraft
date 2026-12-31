package com.comfyghoster.comfystales.client;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// La ropa en el inventario de Minecraft cuando NO está Comfy's HUD (que dibuja la suya): una columna de huecos a la izquierda, de la cabeza a
// los pies. Clic = ponerse la prenda del cursor o quitarse la puesta; con mayúsculas, directa al inventario; y mayúsculas + clic en una
// prenda del inventario se la pone. Aquí solo se dibuja y se avisa: quien pone y quita es el servidor (ClothingBar, ServerWardrobe)
public final class ClothingColumn {
    // Un hueco (18, como los de Minecraft), el margen de alrededor y la separación con el inventario
    private static final int CELL = 18;
    private static final int PAD = 4;
    private static final int GAP = 2;
    private static final int W = CELL + 2 * PAD;
    // El libro de recetas mide 147 de ancho, va 86 a la izquierda del centro, y sus pestañas sobresalen 30
    private static final int BOOK_LEFT = 147 / 2 + 86 + 30;
    // El botón del ratón que se pulsó en la columna: al soltarlo, Minecraft no debe enterarse (tiraría al suelo lo que llevas en el cursor)
    private static int pressed = -1;

    private ClothingColumn() {
    }

    // Dónde empieza la columna, o -1 si no cabe: pegada al inventario o, con el libro de recetas abierto, a la izquierda del libro
    private static int left(InventoryScreen screen) {
        int x = (screen.getRecipeBookComponent().isVisible() ? screen.width / 2 - BOOK_LEFT : screen.getGuiLeft()) - GAP - W;
        return x < 0 || ClothingBar.count() == 0 ? -1 : x;
    }

    private static int cellAt(InventoryScreen screen, double mouseX, double mouseY) {
        int x = left(screen);
        if (x < 0 || mouseX < x + PAD || mouseX >= x + PAD + CELL) {
            return -1;
        }
        int index = (int) Math.floor((mouseY - screen.getGuiTop() - PAD) / CELL);
        return index >= 0 && index < ClothingBar.count() ? index : -1;
    }

    private static boolean inside(InventoryScreen screen, double mouseX, double mouseY) {
        int x = left(screen);
        int y = screen.getGuiTop();
        return x >= 0 && mouseX >= x && mouseX < x + W && mouseY >= y && mouseY < y + ClothingBar.count() * CELL + 2 * PAD;
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) {
            return;
        }
        int x = left(screen);
        if (x < 0) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int y = screen.getGuiTop();
        int count = ClothingBar.count();
        // Día (piedra suave) o noche: la misma opción que la galería
        boolean dark = TalesClientConfig.darkMode();
        int panel = dark ? 0xFF323334 : 0xFFCACDC1;
        int light = dark ? 0xFF4A4B4D : 0xFFE4E6DB;
        int cell = dark ? 0xFF505256 : 0xFF9A9E91;
        int cellEdge = dark ? 0xFF161617 : 0xFF7E8377;
        rounded(g, x, y, W, count * CELL + 2 * PAD, dark ? 0xFF0C0C0D : 0xFF23261F);
        rounded(g, x + 1, y + 1, W - 2, count * CELL + 2 * PAD - 2, panel);
        g.fill(x + 3, y + 1, x + W - 3, y + 2, light);
        ItemStack carried = screen.getMenu().getCarried();
        int hovered = cellAt(screen, event.getMouseX(), event.getMouseY());
        for (int i = 0; i < count; i++) {
            int cx = x + PAD;
            int cy = y + PAD + i * CELL;
            rounded(g, cx, cy, CELL, CELL, cellEdge);
            g.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, cell);
            // Con una prenda en el cursor, se ilumina el hueco donde encaja
            if (ClothingBar.fits(i, carried)) {
                g.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0x807BD06A);
            }
            ItemStack worn = ClothingBar.worn(i);
            if (worn.isEmpty()) {
                // (solo la silueta: a todo color parecía que la llevabas puesta)
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(0.0f, 0.0f, 0.0f, dark ? 0.55f : 0.35f);
                ClothingBar.drawEmptyIcon(g, i, cx + 1, cy + 1);
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.disableBlend();
            } else {
                g.renderItem(worn, cx + 1, cy + 1);
            }
            if (i == hovered) {
                g.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0x60FFFFFF);
            }
        }
        if (hovered >= 0 && carried.isEmpty()) {
            ItemStack worn = ClothingBar.worn(hovered);
            if (worn.isEmpty()) {
                g.renderComponentTooltip(Minecraft.getInstance().font, ClothingBar.emptyTooltip(hovered), event.getMouseX(), event.getMouseY());
            } else {
                g.renderTooltip(Minecraft.getInstance().font, worn, event.getMouseX(), event.getMouseY());
            }
        }
    }

    // Un rectángulo con las esquinas redondeadas
    private static void rounded(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
    }

    @SubscribeEvent
    public static void onPress(ScreenEvent.MouseButtonPressed.Pre event) {
        pressed = -1;
        if (!(event.getScreen() instanceof InventoryScreen screen)) {
            return;
        }
        if (inside(screen, event.getMouseX(), event.getMouseY())) {
            int index = cellAt(screen, event.getMouseX(), event.getMouseY());
            if (index >= 0 && event.getButton() <= 1) {
                ClothingBar.click(index, Screen.hasShiftDown());
            }
            pressed = event.getButton();
            event.setCanceled(true);
            return;
        }
        // Mayúsculas + clic en una prenda del inventario
        Slot slot = screen.getSlotUnderMouse();
        if (ClothingBar.count() > 0 && event.getButton() == 0 && Screen.hasShiftDown() && slot != null && screen.getMenu().getCarried().isEmpty()
                && slot.container == Minecraft.getInstance().player.getInventory() && ClothingBar.isGarment(slot.getItem())) {
            ClothingBar.wearFromSlot(slot.index);
            pressed = event.getButton();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRelease(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getButton() == pressed) {
            pressed = -1;
            event.setCanceled(true);
        }
    }
}
