package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Garments;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

// La pantalla del Guardarropa (se abre con clic derecho en uno). Todo dibujado con una textura de pixel art
// (textures/gui/wardrobe.png, la hace herramientas/GenerarGuardarropa):
// - a la izquierda, en un nicho con cortinas, tu personaje sobre una peana (sigue al ratón, como en el inventario), con lo que
//   llevas puesto
// - a la derecha, los separadores del armario (uno por hueco del cuerpo: cabeza, cuello, torso, espalda, piernas y pies) y,
//   debajo, las prendas que has aprendido de ese hueco. Clic en una para ponértela o quitártela (la que llevas brilla en dorado)
// - abajo, cuánto abriga lo que llevas y cuántas prendas has aprendido
public class WardrobeScreen extends Screen {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID,
            "textures/gui/wardrobe.png");
    // Tamaño de la ventana y de la textura
    private static final int WIDTH = 256;
    private static final int HEIGHT = 196;
    // El nicho del personaje: la zona donde se dibuja (su centro es el del cuerpo: así los pies quedan sobre la peana)
    private static final int DOLL_X1 = 14;
    private static final int DOLL_Y1 = 72;
    private static final int DOLL_X2 = 92;
    private static final int DOLL_Y2 = 174;
    private static final int DOLL_SCALE = 50;
    // Los separadores: posición del primero, tamaño y separación; dónde están en la textura (normal y elegido) y sus iconos
    private static final int TAB_X = 108;
    private static final int TAB_Y = 20;
    private static final int TAB_W = 22;
    private static final int TAB_H = 24;
    private static final int TAB_STEP = 23;
    private static final int TAB_U = 0;
    private static final int TAB_V = 200;
    private static final int TAB_SELECTED_U = 22;
    private static final int ICON_U = 44;
    private static final int ICON_V = 200;
    // Las filas de prendas: posición, tamaño, separación y sus fondos en la textura (normal, ratón encima y puesta)
    private static final int ROW_X = 110;
    private static final int ROW_Y = 60;
    private static final int ROW_W = 132;
    private static final int ROW_H = 24;
    private static final int ROW_STEP = 25;
    private static final int ROW_U = 0;
    private static final int ROW_V = 224;
    private static final int MAX_ROWS = 4;
    // El copo de nieve del abrigo (lleno y vacío)
    private static final int FLAKE_U = 140;
    private static final int FLAKE_V = 200;

    private int left;
    private int top;
    private Garments.Slot tab = Garments.Slot.HEAD;

    public WardrobeScreen() {
        super(Component.translatable("wardrobe.comfystales.title"));
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        // Empieza en el primer separador que tenga algo puesto o aprendido
        for (Garments.Slot slot : Garments.Slot.values()) {
            if (!learnedOf(slot).isEmpty()) {
                tab = slot;
                break;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // Las prendas aprendidas de un hueco (en el orden de Garments)
    private static List<Garments.Garment> learnedOf(Garments.Slot slot) {
        List<Garments.Garment> result = new ArrayList<>();
        for (Garments.Garment garment : Garments.ofSlot(slot)) {
            if (ClientWardrobe.knows(garment.id())) {
                result.add(garment);
            }
        }
        return result;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(TEXTURE, left, top, 0, 0, WIDTH, HEIGHT, 256, 288);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        Minecraft mc = Minecraft.getInstance();
        // Título, en la placa de arriba
        graphics.drawString(font, title, left + WIDTH / 2 - font.width(title) / 2, top + 5, 0x3B2414, false);

        // Tu personaje en el nicho
        if (mc.player != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, left + DOLL_X1, top + DOLL_Y1, left + DOLL_X2,
                    top + DOLL_Y2, DOLL_SCALE, 0.0625f, mouseX, mouseY, mc.player);
        }

        // Los separadores (el elegido, más claro y unido al panel)
        Component tabTooltip = null;
        Garments.Slot[] slots = Garments.Slot.values();
        for (int i = 0; i < slots.length; i++) {
            int x = left + TAB_X + i * TAB_STEP;
            int y = top + TAB_Y;
            boolean selected = slots[i] == tab;
            graphics.blit(TEXTURE, x, y, selected ? TAB_SELECTED_U : TAB_U, TAB_V, TAB_W, TAB_H, 256, 288);
            graphics.blit(TEXTURE, x + 3, y + (selected ? 3 : 5), ICON_U + i * 16, ICON_V, 16, 16, 256, 288);
            if (inside(mouseX, mouseY, x, y, TAB_W, TAB_H)) {
                tabTooltip = Component.translatable(slots[i].nameKey());
            }
        }
        // El nombre del hueco elegido
        Component slotName = Component.translatable(tab.nameKey());
        graphics.drawString(font, slotName, left + ROW_X + 2, top + 48, 0xE9D9B0, true);

        // Las prendas aprendidas de ese hueco
        List<Garments.Garment> garments = learnedOf(tab);
        Component rowTooltip = null;
        if (garments.isEmpty()) {
            drawCentered(graphics, Component.translatable("wardrobe.comfystales.empty"), top + ROW_Y + 34, 0xBFAE88);
            drawCentered(graphics, Component.translatable("wardrobe.comfystales.empty_hint"), top + ROW_Y + 46, 0x8F8064);
        }
        for (int i = 0; i < garments.size() && i < MAX_ROWS; i++) {
            Garments.Garment garment = garments.get(i);
            int x = left + ROW_X;
            int y = top + ROW_Y + i * ROW_STEP;
            boolean worn = ClientWardrobe.wearing(garment.id());
            boolean hover = inside(mouseX, mouseY, x, y, ROW_W, ROW_H);
            // (la fila de la prenda puesta tiene su propio fondo, con el marco dorado)
            graphics.blit(TEXTURE, x, y, ROW_U, worn ? ROW_V + ROW_H : ROW_V, ROW_W, ROW_H, 256, 288);
            if (hover && !worn) {
                graphics.fill(x + 1, y + 1, x + ROW_W - 1, y + ROW_H - 1, 0x22FFF2C8);
            }
            graphics.renderItem(new ItemStack(garment.item().get()), x + 4, y + 4);
            Component name = Component.translatable(garment.nameKey());
            graphics.drawString(font, name, x + 24, y + 4, worn ? 0xFFD86B : 0xEFE3C4, true);
            // Lo que abriga: un copo por punto
            for (int f = 0; f < Math.max(1, garment.warmth()); f++) {
                graphics.blit(TEXTURE, x + 24 + f * 8, y + 14, FLAKE_U + (garment.warmth() == 0 ? 8 : 0), FLAKE_V, 7, 7, 256, 288);
            }
            Component state = Component.translatable(worn ? "wardrobe.comfystales.worn" : "wardrobe.comfystales.wear");
            graphics.drawString(font, state, x + ROW_W - 5 - font.width(state), y + 13, worn ? 0xFFD86B : 0x9FB59A, false);
            if (hover) {
                rowTooltip = Component.translatable(worn ? "wardrobe.comfystales.click_remove" : "wardrobe.comfystales.click_wear",
                        name);
            }
        }

        // Abajo: el abrigo de lo que llevas y cuántas has aprendido
        int warmth = 0;
        for (Garments.Garment garment : Garments.ALL) {
            if (ClientWardrobe.wearing(garment.id())) {
                warmth += garment.warmth();
            }
        }
        int bottom = top + HEIGHT - 20;
        // (sin nada que abrigue, el rótulo en azul frío)
        Component warmthText = Component.translatable("wardrobe.comfystales.warmth");
        graphics.drawString(font, warmthText, left + ROW_X + 2, bottom, warmth == 0 ? 0x9CC4E4 : 0xE9D9B0, false);
        int flakesX = left + ROW_X + 4 + font.width(warmthText);
        int max = Garments.maxWarmth();
        for (int f = 0; f < max; f++) {
            graphics.blit(TEXTURE, flakesX + f * 7, bottom + 1, FLAKE_U + (f < warmth ? 0 : 8), FLAKE_V, 7, 7, 256, 288);
        }
        long known = Garments.ALL.stream().filter(g -> ClientWardrobe.knows(g.id())).count();
        Component count = Component.translatable("wardrobe.comfystales.learned_count", known, Garments.ALL.size());
        graphics.drawString(font, count, left + 239 - font.width(count), bottom, 0xBFAE88, false);
        boolean overWarmth = inside(mouseX, mouseY, left + ROW_X, bottom - 3, flakesX + max * 7 - left - ROW_X, 14);

        if (tabTooltip != null) {
            graphics.renderTooltip(font, tabTooltip, mouseX, mouseY);
        } else if (rowTooltip != null) {
            graphics.renderTooltip(font, rowTooltip, mouseX, mouseY);
        } else if (overWarmth) {
            // Qué es el abrigo (y, sin ropa, el aviso de que se pasa frío)
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("wardrobe.comfystales.warmth_value", warmth, max).withStyle(ChatFormatting.AQUA));
            lines.add(Component.translatable(warmth == 0 ? "wardrobe.comfystales.cold" : "wardrobe.comfystales.warmth_tip")
                    .withStyle(ChatFormatting.GRAY));
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private void drawCentered(GuiGraphics graphics, Component text, int y, int color) {
        graphics.drawString(font, text, left + ROW_X + ROW_W / 2 - font.width(text) / 2, y, color, false);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            Garments.Slot[] slots = Garments.Slot.values();
            for (int i = 0; i < slots.length; i++) {
                if (inside(mouseX, mouseY, left + TAB_X + i * TAB_STEP, top + TAB_Y, TAB_W, TAB_H)) {
                    if (tab != slots[i]) {
                        tab = slots[i];
                        click(1.3f);
                    }
                    return true;
                }
            }
            List<Garments.Garment> garments = learnedOf(tab);
            for (int i = 0; i < garments.size() && i < MAX_ROWS; i++) {
                if (inside(mouseX, mouseY, left + ROW_X, top + ROW_Y + i * ROW_STEP, ROW_W, ROW_H)) {
                    ClientWardrobe.toggle(garments.get(i));
                    click(1.0f);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static void click(float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.6f));
    }

    // Al cerrar: el sonido de cerrar el armario
    // La tecla del inventario (F, la de abrir el inventario de Comfy's HUD) también cierra el guardarropa
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft != null && minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.CHEST_CLOSE, 0.5f, 0.85f);
        }
        super.onClose();
    }
}
