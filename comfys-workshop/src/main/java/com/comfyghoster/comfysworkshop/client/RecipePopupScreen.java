package com.comfyghoster.comfysworkshop.client;

import java.util.List;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;
import com.comfyghoster.comfysworkshop.ComfysWorkshopClient;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;


// El visor de recetas universal (tecla R sobre cualquier objeto; U para ver para qué sirve): un LIBRO PEQUEÑO con la receta en la hoja
// izquierda (su cuadrícula, con los ingredientes que admiten varios objetos cambiando de uno a otro cada segundo) y en la derecha el
// objeto, el paso entre recetas (1/3) y qué se está viendo. Sirve para ver cómo se hace o para qué sirve cualquier objeto, incluso el de
// un ingrediente de la propia receta (clic izquierdo = cómo se hace, clic derecho = para qué sirve; o R / U sobre él). Se cierra con R
// o Esc y vuelve a donde estabas
public class RecipePopupScreen extends Screen {
    private static final int INK = 0xFF3B2A14;
    private static final int INK_SOFT = 0xFF7A6A4A;
    private static final float TEXT_SCALE = 0.75F;
    // El libro pequeño (la textura es de 180 x 116: el libro grande a la mitad) y sus cosas
    private static final int BOOK_W = 360;
    private static final int BOOK_H = 232;
    private static final int GRID_X = 60;
    private static final int GRID_Y = 62;
    private static final int PITCH = 24;
    private static final int CENTER_X = 264;

    private static ResourceLocation gui(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysWorkshop.MODID, "textures/gui/" + name + ".png");
    }

    private static final ResourceLocation BOOK = gui("book");
    private static final ResourceLocation SLOT = gui("slot");
    private static final ResourceLocation RIBBON = gui("ribbon_gray");

    private final Screen parent;
    private final ItemStack target;
    private boolean uses;
    private List<RecipeIndex.View> views;
    private int index;
    private float s = 2.0F;
    private ItemStack hovered = ItemStack.EMPTY;

    public RecipePopupScreen(Screen parent, ItemStack target, boolean uses) {
        super(target.getHoverName());
        this.parent = parent;
        this.target = target.copyWithCount(1);
        this.uses = uses;
    }

    // Abre el visor para este objeto (cómo se hace, o para qué sirve)
    public static void open(Screen parent, ItemStack stack, boolean uses) {
        if (!stack.isEmpty()) {
            Minecraft.getInstance().setScreen(new RecipePopupScreen(parent, stack, uses));
        }
    }

    @Override
    protected void init() {
        s = Math.min(0.82F, Math.min((height - 24) / (BOOK_H + 58.0F), (width - 16) / (BOOK_W + 16.0F)));
        reload();
    }

    private void reload() {
        views = uses ? RecipeIndex.uses(target) : RecipeIndex.making(target);
        index = Mth.clamp(index, 0, Math.max(0, views.size() - 1));
    }

    private int bx() {
        return Math.round((width / s - BOOK_W) / 2.0F);
    }

    private int by() {
        return Math.round((height / s - BOOK_H) / 2.0F);
    }

    // Texto pequeño (letra más pequeña que la del juego)
    private void text(GuiGraphics g, String value, float x, float y, int color) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(TEXT_SCALE, TEXT_SCALE, 1.0F);
        g.drawString(font, value, 0, 0, color, false);
        pose.popPose();
    }

    private void textCentered(GuiGraphics g, String value, float centerX, float y, int color) {
        text(g, value, centerX - font.width(value) * TEXT_SCALE / 2.0F, y, color);
    }

    private static String plain(net.minecraft.util.FormattedCharSequence sequence) {
        StringBuilder out = new StringBuilder();
        sequence.accept((i, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        float mx = mouseX / s;
        float my = mouseY / s;
        hovered = ItemStack.EMPTY;
        g.pose().pushPose();
        g.pose().scale(s, s, 1);
        int bx = bx();
        int by = by();
        g.blit(BOOK, bx, by, 0.0F, 0.0F, BOOK_W, BOOK_H, BOOK_W, BOOK_H);

        if (views.isEmpty()) {
            Component none = Component.translatable("gui.comfysworkshop.popup.none");
            textCentered(g, none.getString(), bx + 95, by + 100, INK_SOFT);
        } else {
            RecipeIndex.View view = views.get(index);
            // Hoja izquierda: la cuadrícula
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    int x = bx + GRID_X + col * PITCH;
                    int y = by + GRID_Y + row * PITCH;
                    g.blit(SLOT, x, y, 0.0F, 0.0F, 22, 22, 22, 22);
                    // (los objetos que valen en esa casilla, ya leídos por el índice: vacía = hueco)
                    ItemStack[] options = view.cells()[row * 3 + col];
                    if (options.length == 0) {
                        continue;
                    }
                    ItemStack shown = options[(int) ((Util.getMillis() / 1000L) % options.length)];
                    g.renderItem(shown, x + 3, y + 3);
                    if (mx >= x && mx < x + 22 && my >= y && my < y + 22) {
                        hovered = shown;
                        g.fill(x + 3, y + 3, x + 19, y + 19, 0x40FFFFFF);
                    }
                }
            }
            // Hoja derecha: el objeto (el que sale de la receta), el paso entre recetas y qué se está viendo
            int rx = bx + CENTER_X;
            g.blit(SLOT, rx - 11, by + 40, 0.0F, 0.0F, 22, 22, 22, 22);
            g.renderItem(view.result(), rx - 8, by + 43);
            g.renderItemDecorations(font, view.result(), rx - 8, by + 43);
            if (mx >= rx - 11 && mx < rx + 11 && my >= by + 40 && my < by + 62) {
                hovered = view.result();
            }
            String page = (index + 1) + "/" + views.size();
            textCentered(g, page, rx, by + 72, INK);
            if (views.size() > 1) {
                text(g, "<", rx - 32, by + 72, mx >= rx - 36 && mx < rx - 24 && my >= by + 68 && my < by + 84 ? 0xFFB07A30 : INK);
                text(g, ">", rx + 27, by + 72, mx >= rx + 24 && mx < rx + 36 && my >= by + 68 && my < by + 84 ? 0xFFB07A30 : INK);
            }
        }
        // El nombre del objeto y qué se ve (hoja derecha, arriba), y la ayuda debajo
        int rx = bx + CENTER_X;
        // Cintas con el nombre del objeto (hoja derecha) y el tipo de receta (hoja izquierda), como en el libro grande
        g.blit(RIBBON, rx - 56, by + 16, 0.0F, 0.0F, 112, 20, 112, 20);
        textCentered(g, font.plainSubstrByWidth(target.getHoverName().getString(), Math.round(96 / TEXT_SCALE)), rx, by + 23, 0xFFF4ECD8);
        if (!views.isEmpty()) {
            g.blit(RIBBON, bx + 95 - 56, by + 16, 0.0F, 0.0F, 112, 20, 112, 20);
            textCentered(g, font.plainSubstrByWidth(typeLabel(views.get(index).type()).getString(), Math.round(96 / TEXT_SCALE)), bx + 95, by + 23, 0xFFF4ECD8);
        }
        int lineY;
        Component mode = Component.translatable(uses ? "gui.comfysworkshop.popup.uses" : "gui.comfysworkshop.popup.recipe");
        textCentered(g, mode.getString(), rx, by + 96, 0xFF8A4A12);
        lineY = by + 112;
        for (var line : font.split(Component.translatable("gui.comfysworkshop.popup.help"), Math.round(120 / TEXT_SCALE))) {
            textCentered(g, plain(line), rx, lineY, INK_SOFT);
            lineY += 9;
        }
        g.pose().popPose();
        if (!hovered.isEmpty()) {
            g.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }

    // El rótulo del tipo de receta: el nuestro si lo conocemos y, si no, el nombre del tipo bonito
    private static Component typeLabel(String type) {
        String family = type.startsWith("crafting") ? "crafting" : type.startsWith("smithing") ? "smithing" : type;
        String key = "gui.comfysworkshop.type." + family;
        if (I18n.exists(key)) {
            return Component.translatable(key);
        }
        String pretty = type.replace('_', ' ');
        return Component.literal(pretty.isEmpty() ? type : Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1));
    }

    private void step(int delta) {
        if (!views.isEmpty()) {
            index = Math.floorMod(index + delta, views.size());
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double mx = mouseX / s;
        double my = mouseY / s;
        int rx = bx() + CENTER_X;
        if (views.size() > 1 && my >= by() + 68 && my < by() + 84) {
            if (mx >= rx - 36 && mx < rx - 24) {
                step(-1);
                return true;
            }
            if (mx >= rx + 24 && mx < rx + 36) {
                step(1);
                return true;
            }
        }
        // Un objeto de la receta: clic = cómo se hace; clic derecho = para qué sirve (otro libro encima de este)
        if (!hovered.isEmpty() && (button == 0 || button == 1)) {
            open(this, hovered, button == 1);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        step(scrollY > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean recipesKey = ComfysWorkshopClient.RECIPES_KEY.matches(keyCode, scanCode);
        boolean usesKey = ComfysWorkshopClient.USES_KEY.matches(keyCode, scanCode);
        if (!hovered.isEmpty() && (recipesKey || usesKey)) {
            // R o U sobre un objeto de la receta: se abre su libro
            open(this, hovered, usesKey);
            return true;
        }
        if (recipesKey || keyCode == 256 || minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (usesKey) {
            uses = !uses;
            index = 0;
            reload();
            return true;
        }
        if (keyCode == 263) {
            step(-1);
            return true;
        }
        if (keyCode == 262) {
            step(1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}