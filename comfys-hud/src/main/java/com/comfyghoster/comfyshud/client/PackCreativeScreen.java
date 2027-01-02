package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Field;
import java.util.List;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.PouchBag;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;

// EL INVENTARIO DE CREATIVO CON EL ESTILO DE LA MOCHILA. Por dentro es el inventario creativo de Minecraft de siempre (hereda de
// CreativeModeInventoryScreen: su menú, sus clics, el buscador, las páginas de pestañas de NeoForge, la papelera, JEI/EMI...): el
// servidor no nota nada. Solo cambia el dibujo:
//  - el marco de madera y los huecos de la mochila (los mismos sprites) en lugar de la textura gris de Minecraft
//  - las pestañas de grupos de objetos (también las de otros mods) en dos columnas a la IZQUIERDA del panel, como huecos con su icono
//  - la barra de desplazamiento y el buscador redibujados en madera
//  - a la DERECHA, el muñeco de papel: tu personaje sobre el tocón, con la luz suave detrás (como en la mochila). Se gira arrastrando
//  - la gema de arriba abre la mochila (crafteo 2x2, ropa, accesorios...)
// Las posiciones de los huecos son las de Minecraft (no se tocan): así todo lo que se apoya en ellas sigue funcionando
public class PackCreativeScreen extends CreativeModeInventoryScreen {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, path);
    }

    private static final ResourceLocation PANEL = id("panel");
    private static final ResourceLocation CREST = id("crest");
    private static final ResourceLocation SLOT = id("slot");
    private static final ResourceLocation SLOT_HOTBAR = id("slot_hotbar");
    private static final ResourceLocation SLOT_RESULT = id("slot_result");
    private static final ResourceLocation SLOT_HOVER = id("slot_hover");
    private static final ResourceLocation PEDESTAL = Orbs.tex("stump");
    private static final ResourceLocation GLOW = id("textures/gui/glow.png");
    private static final ResourceLocation HEART_FULL = id("textures/gui/heart_full.png");
    private static final SoundEvent OPEN_SOUND = SoundEvent.createVariableRangeEvent(id("pack.open"));

    // El marco sobresale esto alrededor de la zona de Minecraft (195 x 136)
    private static final int FRAME = 12;
    // Pestañas: huecos de 18 cada 20, en dos columnas (las de arriba de Minecraft fuera, las de abajo dentro)
    private static final int TAB = 18;
    private static final int TAB_PITCH = 20;
    private static final int TABS_GAP = 4;
    // La mochila de la cadera (PouchBag), en la pestaña del inventario: a la izquierda de las pestañas, a ras del borde de abajo del panel. Dónde
    // va, respecto a la zona de Minecraft (leftPos, topPos)
    private static final int POUCH_X = -(FRAME + TABS_GAP + 2 * TAB_PITCH + 10) - PackScreen.POUCH_W;
    private static final int POUCH_Y = 136 + FRAME + 4 - PackScreen.POUCH_H;
    private static final int TEXT = 0xFFE9D9B0;
    private static final int GOLD = 0xFFE9C46A;

    private static final Field SEARCH_BOX = field("searchBox");
    private static final Field SCROLL_OFFS = field("scrollOffs");
    private static final Field SELECTED_TAB = field("selectedTab");

    private static Field field(String name) {
        try {
            Field f = CreativeModeInventoryScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysHud.LOGGER.warn("Could not find {} in the creative inventory; drawing it without that part", name);
            return null;
        }
    }

    private static Object get(Field f, Object owner) {
        if (f == null) {
            return null;
        }
        try {
            return f.get(owner);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static boolean soundPlayed;
    private final long openedAt = Util.getMillis();
    // El muñeco de papel
    private float feetX;
    private float feetY;
    private float modelScale;
    private float pedestalWidth;
    private float spin;
    private float spinTarget;
    private boolean dragging;
    private long lastFrame = Util.getMillis();

    public PackCreativeScreen(LocalPlayer player, FeatureFlagSet features, boolean operatorTab) {
        super(player, features, operatorTab);
    }

    @Override
    protected void init() {
        super.init();
        // (si la ventana es tan estrecha que no cabe, no sale: se llega a ella por la gema, en la mochila grande)
        PouchClient.show(PouchClient.available(minecraft.player) && leftPos + POUCH_X + 4 >= 0);
        // El muñeco, a la derecha del panel, con el tamaño que quepa
        float free = width - (leftPos + imageWidth + FRAME + 10.0f) - 8.0f;
        modelScale = Math.min(height * 0.21f, free / 2.0f);
        if (modelScale < 22.0f) {
            modelScale = 0.0f;
        }
        pedestalWidth = modelScale * 1.5f;
        feetX = leftPos + imageWidth + FRAME + 10.0f + pedestalWidth * 0.65f;
        feetY = Math.min(topPos + imageHeight / 2.0f + modelScale * 0.95f + 4.0f, height - 14.0f);
        if (!soundPlayed) {
            soundPlayed = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(OPEN_SOUND, 1.2f, 0.5f));
        }
    }

    @Override
    public void removed() {
        super.removed();
        soundPlayed = false;
        PouchClient.show(false);
    }

    // El sitio de cada hueco de la mochila (lo usa CreativePouchSlotMixin): el objeto va 1 píxel dentro de su hueco
    public static int pouchSlotX(int cell) {
        return POUCH_X + PackScreen.POUCH_SLOTS_X + 1 + cell % PouchBag.COLUMNS * 20;
    }

    public static int pouchSlotY(int cell) {
        return POUCH_Y + PackScreen.POUCH_SLOTS_Y + 1 + cell / PouchBag.COLUMNS * 20;
    }

    private boolean pouchVisible() {
        return PouchBag.shown && isInventoryOpen();
    }

    private boolean inPouch(double mouseX, double mouseY) {
        double x = mouseX - leftPos - POUCH_X;
        double y = mouseY - topPos - POUCH_Y;
        return pouchVisible() && x >= 4 && x < 96 && y >= 4 && y < 116;
    }

    private CreativeModeTab selected() {
        return (CreativeModeTab) get(SELECTED_TAB, null);
    }

    private float time() {
        return (Util.getMillis() - openedAt) / 1000.0f;
    }

    // ---------------------------------------------------------------- pestañas (a la izquierda)

    // Dónde va la pestaña: columna de fuera para las de arriba de Minecraft, la de dentro para las de abajo; en orden de su columna
    private int[] tabPos(CreativeModeTab tab) {
        CreativeTabsScreenPage page = getCurrentPage();
        boolean top = page == null || page.isTop(tab);
        int column = page == null ? tab.column() : page.getColumn(tab);
        int x = leftPos - FRAME - TABS_GAP - (top ? 2 : 1) * TAB_PITCH + 1;
        int y = topPos - 6 + column * TAB_PITCH;
        return new int[] { x, y };
    }

    private boolean inTab(CreativeModeTab tab, double mouseX, double mouseY) {
        int[] p = tabPos(tab);
        return mouseX >= p[0] && mouseX < p[0] + TAB && mouseY >= p[1] && mouseY < p[1] + TAB;
    }

    private List<CreativeModeTab> visibleTabs() {
        CreativeTabsScreenPage page = getCurrentPage();
        return page == null ? List.of() : page.getVisibleTabs();
    }

    // OJO: Minecraft llama a esto (en mouseClicked y mouseReleased) con el ratón RELATIVO al panel (ratón - leftPos, ratón - topPos), no
    // con la posición en pantalla. Antes se comparaba como si fuera absoluta: las pestañas dibujadas no respondían y, en cambio, clics
    // en la rejilla (desplazados leftPos/topPos) cambiaban de pestaña: había que tocar huecos en blanco para que funcionara
    @Override
    protected boolean checkTabClicked(CreativeModeTab tab, double relX, double relY) {
        return inTab(tab, relX + leftPos, relY + topPos);
    }

    @Override
    protected boolean checkTabHovering(GuiGraphics graphics, CreativeModeTab tab, int mouseX, int mouseY) {
        if (inTab(tab, mouseX, mouseY)) {
            graphics.renderTooltip(font, tab.getDisplayName(), mouseX, mouseY);
            return true;
        }
        return false;
    }

    @Override
    protected void renderTabButton(GuiGraphics graphics, CreativeModeTab tab) {
        int[] p = tabPos(tab);
        boolean isSelected = tab == selected();
        // La elegida: hueco dorado, algo adelantada hacia el panel
        int x = p[0] + (isSelected ? 2 : 0);
        if (isSelected) {
            // (un borde dorado y un brillo verde suave detrás: se ve de un vistazo cuál está abierta)
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(0.55f, 1.0f, 0.4f, 0.55f);
            graphics.blit(GLOW, x - 7, p[1] - 7, 32, 32, 0.0f, 0.0f, 128, 128, 128, 128);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            graphics.fill(x - 1, p[1] - 1, x + TAB + 1, p[1] + TAB + 1, GOLD);
        }
        graphics.blitSprite(isSelected ? SLOT_RESULT : SLOT, x, p[1], TAB, TAB);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0f, 0.0f, 100.0f);
        graphics.renderItem(tab.getIconItem(), x + 1, p[1] + 1);
        graphics.renderItemDecorations(font, tab.getIconItem(), x + 1, p[1] + 1);
        graphics.pose().popPose();
    }

    // ---------------------------------------------------------------- ratón

    private boolean inDoll(double mouseX, double mouseY) {
        return modelScale > 0.0f && Math.abs(mouseX - feetX) <= pedestalWidth * 0.6f && mouseY <= feetY + pedestalWidth * 0.2f
                && mouseY >= feetY - modelScale * 2.0f;
    }

    private boolean inTabsColumn(double mouseX, double mouseY) {
        return mouseX >= leftPos - FRAME - TABS_GAP - 2 * TAB_PITCH && mouseX < leftPos && mouseY >= topPos - FRAME
                && mouseY < topPos + imageHeight + FRAME + 20;
    }

    private boolean inFrame(double mouseX, double mouseY) {
        return mouseX >= leftPos - FRAME && mouseX < leftPos + imageWidth + FRAME && mouseY >= topPos - FRAME
                && mouseY < topPos + imageHeight + FRAME;
    }

    // La gema del emblema de arriba: abre la mochila
    private boolean inGem(double mouseX, double mouseY) {
        float cx = leftPos + imageWidth / 2.0f;
        return Math.abs(mouseX - cx) <= 9 && mouseY >= topPos - FRAME - 9 && mouseY <= topPos - FRAME + 8;
    }

    // Clic en el muñeco, en las pestañas o en el marco no cuenta como "fuera" (no tira lo que llevas en el ratón)
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (inDoll(mouseX, mouseY) || inTabsColumn(mouseX, mouseY) || inFrame(mouseX, mouseY) || inGem(mouseX, mouseY)
                || inPouch(mouseX, mouseY)) {
            return false;
        }
        // (lo mismo que Minecraft, sin su comprobación de la pestaña elegida, que mezcla coordenadas absolutas y relativas)
        return mouseX < left || mouseY < top || mouseX >= left + imageWidth || mouseY >= top + imageHeight;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && menu.getCarried().isEmpty() && inGem(mouseX, mouseY) && minecraft.player != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1.0f));
            minecraft.setScreen(new PackScreen(minecraft.player));
            return true;
        }
        if (button == 0 && inDoll(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            dragging = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            spinTarget += (float) dragX * 2.5f;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // Los efectos de pociones de Minecraft se pintarían encima del muñeco: aquí no se enseñan (están en la mochila)
    @Override
    public boolean canSeeEffects() {
        return false;
    }

    // ---------------------------------------------------------------- dibujo

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        spin += (spinTarget - spin) * Math.min(1.0f, dt * 10.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        CreativeModeTab tab = selected();

        renderDoll(graphics, mouseX, mouseY);

        if (pouchVisible()) {
            graphics.blit(PackScreen.POUCH_PANEL, leftPos + POUCH_X, topPos + POUCH_Y, 0.0f, 0.0f, PackScreen.POUCH_W, PackScreen.POUCH_H,
                    PackScreen.POUCH_W, PackScreen.POUCH_H);
        }
        // El fondo de las pestañas y el panel (marco de madera de nueve trozos, como los de la mochila)
        List<CreativeModeTab> tabs = visibleTabs();
        if (!tabs.isEmpty()) {
            int rows = 0;
            for (CreativeModeTab t : tabs) {
                rows = Math.max(rows, (getCurrentPage().getColumn(t)) + 1);
            }
            int tx = leftPos - FRAME - TABS_GAP - 2 * TAB_PITCH - 10;
            graphics.blitSprite(PANEL, tx, topPos - FRAME - 4, 2 * TAB_PITCH + 26, rows * TAB_PITCH + 22);
        }
        graphics.blitSprite(PANEL, leftPos - FRAME, topPos - FRAME, imageWidth + FRAME * 2, imageHeight + FRAME * 2);
        graphics.blitSprite(CREST, leftPos + imageWidth / 2 - 36, topPos - FRAME - 9, 72, 18);
        if (inGem(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            RenderSystem.setShaderColor(0.6f, 1.0f, 0.45f, 0.6f);
            graphics.blit(GLOW, leftPos + imageWidth / 2 - 11, topPos - FRAME - 11, 22, 22, 0.0f, 0.0f, 128, 128, 128, 128);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        for (CreativeModeTab t : tabs) {
            renderTabButton(graphics, t);
        }

        // Los huecos (los que se ven en esta pestaña): los de la barra rápida, con su borde verde; la papelera, en rojo
        for (Slot slot : menu.slots) {
            if (!slot.isActive()) {
                continue;
            }
            int x = leftPos + slot.x - 1;
            int y = topPos + slot.y - 1;
            boolean trash = slot.container != minecraft.player.getInventory() && slot.x == 173 && slot.y == 112;
            if (trash) {
                graphics.blitSprite(SLOT, x, y, 18, 18);
                renderTrash(graphics, x, y);
            } else {
                boolean hotbar = slot.y == 112 && slot.x <= 9 + 8 * 18;
                graphics.blitSprite(hotbar ? SLOT_HOTBAR : SLOT, x, y, 18, 18);
            }
        }

        if (tab != null) {
            if (tab.getType() == CreativeModeTab.Type.INVENTORY) {
                // Donde Minecraft dibuja un muñequito, el corazón de la mochila (tu muñeco va a la derecha, en grande)
                float pulse = 1.0f + 0.04f * Mth.sin(time() * 3.0f);
                PoseStack pose = graphics.pose();
                pose.pushPose();
                pose.translate(leftPos + 89.0f, topPos + 27.0f, 0.0f);
                pose.scale(pulse * 1.5f, pulse * 1.5f, 1.0f);
                graphics.blit(HEART_FULL, -8, -8, 0.0f, 0.0f, 16, 16, 16, 16);
                pose.popPose();
            }
            if (tab.hasSearchBar()) {
                // El buscador: una tira oscura con borde dorado
                int sx = leftPos + 80;
                int sy = topPos + 4;
                int sw = tab.getSearchBarWidth() + 10;
                graphics.fill(sx - 1, sy - 1, sx + sw + 1, sy + 13, GOLD);
                graphics.fill(sx, sy, sx + sw, sy + 12, 0xFF1A120B);
                EditBox box = (EditBox) get(SEARCH_BOX, this);
                if (box != null) {
                    box.render(graphics, mouseX, mouseY, partialTick);
                }
            }
            if (tab.canScroll()) {
                renderScroller(graphics, menu.canScroll());
            }
        }
    }

    // La barra de desplazamiento: un surco oscuro con un tirador de madera
    private void renderScroller(GuiGraphics graphics, boolean enabled) {
        int x = leftPos + 175;
        int y = topPos + 18;
        int h = 112;
        ScrollBar.pill(graphics, x - 1, y - 1, x + 13, y + h + 1, 0xFF6B4A2B);
        ScrollBar.pill(graphics, x, y, x + 12, y + h, 0xFF1A120B);
        Object offs = get(SCROLL_OFFS, this);
        float s = offs instanceof Float f ? f : 0.0f;
        int ty = y + Math.round((h - 15) * s);
        int light = enabled ? 0xFFE9C46A : 0xFF6E6250;
        int dark = enabled ? 0xFF8A5A2B : 0xFF3F362B;
        ScrollBar.pill(graphics, x + 1, ty, x + 11, ty + 15, dark);
        ScrollBar.pill(graphics, x + 1, ty, x + 10, ty + 14, light);
        graphics.fill(x + 3, ty + 4, x + 9, ty + 5, dark);
        graphics.fill(x + 3, ty + 7, x + 9, ty + 8, dark);
        graphics.fill(x + 3, ty + 10, x + 9, ty + 11, dark);
    }

    // La papelera: un cubo dibujado a mano, rojizo
    private static void renderTrash(GuiGraphics graphics, int x, int y) {
        int c = 0xFFD9634C;
        int d = 0xFF7A2E22;
        graphics.fill(x + 5, y + 4, x + 13, y + 5, c);
        graphics.fill(x + 7, y + 3, x + 11, y + 4, c);
        graphics.fill(x + 5, y + 6, x + 13, y + 15, d);
        graphics.fill(x + 6, y + 6, x + 12, y + 14, c);
        graphics.fill(x + 7, y + 7, x + 8, y + 13, d);
        graphics.fill(x + 10, y + 7, x + 11, y + 13, d);
    }

    // El muñeco de papel: luz suave detrás, el tocón y el personaje (gira arrastrando; la cabeza sigue al cursor)
    private void renderDoll(GuiGraphics graphics, int mouseX, int mouseY) {
        if (modelScale <= 0.0f || minecraft.player == null) {
            return;
        }
        float t = time();
        float glowIn = Mth.clamp(t / 0.35f, 0.0f, 1.0f);
        float pulse = 0.5f + 0.5f * Mth.sin(t * 2.2f);
        float chestY = feetY - modelScale * 0.95f;
        float back = modelScale * 2.6f;
        RenderSystem.setShaderColor(1.0f, 0.85f, 0.55f, 0.14f * glowIn);
        blitScaled(graphics, GLOW, feetX - back / 2.0f, chestY - back / 2.0f, back, back, 128, 128);
        float gw = pedestalWidth * 1.35f;
        float gh = pedestalWidth * 0.55f;
        RenderSystem.setShaderColor(0.55f, 0.95f, 0.4f, (0.14f + 0.08f * pulse) * glowIn);
        blitScaled(graphics, GLOW, feetX - gw / 2.0f, feetY - gh / 2.0f, gw, gh, 128, 128);
        float ph = pedestalWidth * 34.0f / 112.0f;
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, glowIn);
        blitScaled(graphics, PEDESTAL, feetX - pedestalWidth / 2.0f, feetY - ph * 14.0f / 34.0f, pedestalWidth, ph, 112, 34);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        float headY = feetY - modelScale * 1.62f;
        float lookX = (float) Math.atan((feetX - mouseX) / 40.0f);
        float lookY = (float) Math.atan((headY - mouseY) / 40.0f);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0f, 0.0f, 20.0f);
        Portrait.render(graphics, minecraft.player, feetX, feetY, modelScale, spin + lookX * 20.0f, lookX * 20.0f, -lookY * 20.0f, true);
        graphics.pose().popPose();
    }

    private static void blitScaled(GuiGraphics graphics, ResourceLocation texture, float x, float y, float w, float h, int texW, int texH) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        pose.scale(w / texW, h / texH, 1.0f);
        graphics.blit(texture, 0, 0, 0.0f, 0.0f, texW, texH, texW, texH);
        pose.popPose();
    }

    // El título de la pestaña, en color pergamino (el gris de Minecraft no se lee sobre la madera)
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        CreativeModeTab tab = selected();
        if (tab != null && tab.showTitle()) {
            graphics.drawString(font, tab.getDisplayName(), 8, 6, TEXT, true);
        }
    }

    // El brillo del hueco señalado: el de la mochila
    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, float partialTick) {
        if (slot.isHighlightable()) {
            graphics.blitSprite(SLOT_HOVER, slot.x - 1, slot.y - 1, 18, 18);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (inGem(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("comfyshud.open_pack"), mouseX, mouseY);
        }
    }

    // Para la prueba (DevCreativeShot): el centro de una pestaña tal como se dibuja, las visibles y la elegida
    public int[] devTabCenter(CreativeModeTab tab) {
        int[] p = tabPos(tab);
        return new int[] { p[0] + TAB / 2, p[1] + TAB / 2 };
    }

    public List<CreativeModeTab> devVisibleTabs() {
        return visibleTabs();
    }

    public CreativeModeTab devSelected() {
        return selected();
    }

    // Para EMI: el muñeco y las pestañas no se tapan con su lista
    public int[][] devExclusions() {
        int tx = leftPos - FRAME - TABS_GAP - 2 * TAB_PITCH - 10;
        // (con la mochila a la vista, también ella)
        int from = pouchVisible() ? leftPos + POUCH_X : tx;
        int[] tabs = { from, topPos - FRAME - 4, leftPos - from, imageHeight + FRAME * 2 + 8 };
        if (modelScale <= 0.0f) {
            return new int[][] { tabs };
        }
        int[] doll = { Math.round(feetX - pedestalWidth * 0.7f), Math.round(feetY - modelScale * 2.1f), Math.round(pedestalWidth * 1.4f),
                Math.round(modelScale * 2.3f) };
        return new int[][] { tabs, doll };
    }
}
