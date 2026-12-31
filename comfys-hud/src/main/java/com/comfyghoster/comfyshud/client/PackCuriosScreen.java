package com.comfyghoster.comfyshud.client;

import java.util.IdentityHashMap;
import java.util.Map;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.client.ICuriosScreen;
import top.theillusivec4.curios.common.inventory.CurioSlot;
import top.theillusivec4.curios.common.inventory.container.CuriosContainer;
import top.theillusivec4.curios.common.network.client.CPacketPage;
import top.theillusivec4.curios.common.network.client.CPacketToggleCosmetics;

// La ventana de accesorios (Curios): el mismo marco dorado y los mismos huecos que la mochila. A la izquierda, los huecos de
// accesorios (anillos, collar, cinturón...) en columnas de cuatro; a la derecha, tu mochila y tu barra rápida para poder
// equipar y quitar con el ratón (o con Shift + clic).
// Por dentro es el menú de Curios de siempre (CuriosContainer, con toda su lógica: qué objeto cabe en qué hueco, páginas,
// cosméticos...): el servidor no nota nada. Solo cambia el dibujo, con la misma técnica que la mochila: cada hueco tiene su
// sitio en el panel, y ese sitio se guarda en la x/y del hueco (en unidades de panel) para que Minecraft sepa dónde hacer clic.
// Como en la mochila, a la izquierda va el panel de efectos activos (EffectsPanel), si tienes alguno.
public class PackCuriosScreen extends AbstractContainerScreen<CuriosContainer> implements ICuriosScreen, EffectsPanel.Host {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, path);
    }

    private static final ResourceLocation PANEL = id("panel");
    private static final ResourceLocation SLOT = id("slot");
    private static final ResourceLocation SLOT_HOTBAR = id("slot_hotbar");
    private static final ResourceLocation SLOT_HOVER = id("slot_hover");
    private static final ResourceLocation DIVIDER = id("divider");
    private static final SoundEvent UNFOLD_SOUND = SoundEvent.createVariableRangeEvent(id("pack.unfold"));

    // --- Distribución del panel (unidades de panel, como en la mochila) ---
    private static final int PAD = 14;          // margen interior (el marco dorado mide 16 con las volutas)
    private static final int PITCH = 20;        // distancia entre huecos de la mochila
    private static final int HEADER = 14;       // la franja de arriba con el título y los botones
    private static final int ROWS = 4;          // huecos de accesorios por columna
    private static final int ROW_PITCH = 22;    // 4 filas de 22 = lo mismo que la mochila (3 filas + hueco + barra rápida)
    private static final int MIN_COLS = 2;
    private static final int GAP = 14;          // separación entre accesorios y mochila
    private static final int INV_W = 178;       // 9 huecos de mochila
    private static final int BODY_H = 84;
    private static final int HIDDEN = -10000;   // los huecos que no se enseñan (armadura, crafteo...) se mandan lejos

    private static final int GOLD = 0xE9C46A;
    private static final int TURQUOISE = 0x6FE6D6;

    private record Spot(int u, int v, boolean hotbar) {
    }

    private record Rect(float x, float y, float w, float h) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final Map<Slot, Spot> spots = new IdentityHashMap<>();
    private int panelW;
    private int panelH;
    private int invX;
    private int bodyY;
    private float panelX;
    private float panelY;
    private float scale;
    private boolean soundPlayed;
    // Botones de la franja de arriba (en píxeles de pantalla; se recalculan al dibujar)
    private Rect backRect;
    private Rect cosmeticRect;
    private Rect prevRect;
    private Rect nextRect;
    // El panel de efectos activos (a la izquierda). ¿Había efectos al abrir? Entonces se le deja sitio (se decide al abrir, para que
    // la ventana no salte de sitio si se acaban mientras está abierta)
    private final EffectsPanel effects = new EffectsPanel();
    private boolean effectsReserved;

    public PackCuriosScreen(CuriosContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        // Como en la mochila: la "imagen" del menú es toda la pantalla y todo se coloca en coordenadas propias
        imageWidth = width;
        imageHeight = height;
        effectsReserved = EffectsPanel.wanted(1.0f) > 0.0f;
        super.init();
        relayout();
        if (!soundPlayed) {
            soundPlayed = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(UNFOLD_SOUND, 1.0f, 0.9f));
        }
    }

    // Calcula el tamaño del panel (crece con el número de accesorios), dónde va cada hueco y a qué escala se dibuja.
    // Se repite en cada fotograma y en cada clic: el menú de Curios cambia sus huecos al cambiar de página o de cosméticos
    private void relayout() {
        int curioCount = 0;
        for (Slot slot : menu.slots) {
            if (slot instanceof CurioSlot) {
                curioCount++;
            }
        }
        int cols = Math.max(MIN_COLS, (curioCount + ROWS - 1) / ROWS);
        int curiosW = cols * PITCH - 2;
        invX = PAD + curiosW + GAP;
        bodyY = PAD + HEADER;
        panelW = invX + INV_W + PAD;
        panelH = bodyY + BODY_H + PAD;

        float size = Config.PANEL_SIZE.get().floatValue();
        float wanted = Math.min(width * 0.78f / panelW, height * 0.62f / panelH) * size;
        // (con efectos, el panel de efectos y la ventana juntos no deben pasar del 94 % del ancho de la pantalla)
        if (effectsReserved) {
            wanted = Math.min(wanted, width * 0.94f / (panelW + EffectsPanel.FULL_W + EffectsPanel.GAP) * size);
        }
        // Cada unidad de panel, un número entero de píxeles de la ventana: el pixel art se ve nítido
        double guiScale = minecraft.getWindow().getGuiScale();
        float rounded = (float) (Math.max(1.0, Math.round(wanted * guiScale)) / guiScale);
        if (panelW * rounded > width * 0.97f || panelH * rounded > height * 0.9f) {
            rounded = (float) (Math.max(1.0, Math.floor(wanted * guiScale)) / guiScale);
        }
        scale = rounded;
        // La ventana y el panel de efectos (si se le dejó sitio), los dos juntos centrados
        float effectsPx = effectsReserved ? EffectsPanel.fit(scale, width - 8.0f - panelW * scale) : 0.0f;
        panelX = (float) (Math.round(((width - panelW * scale - effectsPx) / 2.0f + effectsPx) * guiScale) / guiScale);
        panelY = (float) (Math.round((height - panelH * scale) / 2.0f * guiScale) / guiScale);

        spots.clear();
        int curioIndex = 0;
        for (Slot slot : menu.slots) {
            Spot spot = null;
            int i = slot.index;
            if (slot instanceof CurioSlot) {
                spot = new Spot(PAD + curioIndex / ROWS * PITCH, bodyY + curioIndex % ROWS * ROW_PITCH, false);
                curioIndex++;
            } else if (i >= 9 && i <= 35) {
                spot = new Spot(invX + (i - 9) % 9 * PITCH, bodyY + (i - 9) / 9 * PITCH, false);
            } else if (i >= 36 && i <= 44) {
                spot = new Spot(invX + (i - 36) * PITCH, bodyY + 66, true);
            }
            if (spot != null) {
                spots.put(slot, spot);
            }
            slot.x = spot != null ? spot.u() : HIDDEN;
            slot.y = spot != null ? spot.v() : HIDDEN;
        }
    }

    private float sx(float u) {
        return panelX + u * scale;
    }

    private float sy(float v) {
        return panelY + v * scale;
    }

    // ---------------------------------------------------------------- ratón

    // Los huecos guardan su sitio del panel en x/y (unidades de panel): se comprueba contra ese sitio, ya escalado
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return mouseX >= sx(x) && mouseX < sx(x + 18) && mouseY >= sy(y) && mouseY < sy(y + 18);
    }

    // Clic fuera del panel = tirar lo que se lleva en el ratón (como fuera del inventario normal). El panel de efectos cuenta como dentro
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        if (effects.isMouseOver(mouseX, mouseY)) {
            return false;
        }
        return mouseX < panelX || mouseX >= sx(panelW) || mouseY < panelY || mouseY >= sy(panelH);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.6f));
    }

    private void changePage(boolean next) {
        if (next ? menu.currentPage < menu.totalPages - 1 : menu.currentPage > 0) {
            PacketDistributor.sendToServer(new CPacketPage(menu.containerId, next));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        relayout();
        if (button == 0) {
            if (backRect != null && backRect.has(mouseX, mouseY)) {
                click();
                CuriosLink.openInventory(minecraft);
                return true;
            }
            if (menu.hasCosmetics && cosmeticRect != null && cosmeticRect.has(mouseX, mouseY)) {
                click();
                menu.toggleCosmetics();
                PacketDistributor.sendToServer(new CPacketToggleCosmetics(menu.containerId));
                return true;
            }
            if (menu.totalPages > 1) {
                if (prevRect != null && prevRect.has(mouseX, mouseY)) {
                    click();
                    changePage(false);
                    return true;
                }
                if (nextRect != null && nextRect.has(mouseX, mouseY)) {
                    click();
                    changePage(true);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        relayout();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        relayout();
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    // La rueda sobre el panel cambia de página (si hay varias); sobre los efectos, los desplaza
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (effects.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (menu.totalPages > 1 && !hasClickedOutside(mouseX, mouseY, 0, 0, 0) && scrollY != 0.0) {
            changePage(scrollY < 0.0);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ---------------------------------------------------------------- dibujo

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        relayout();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    // Objeto en el hueco: su descripción de siempre. Hueco vacío: cómo se llama el tipo de hueco (anillo, collar...). Un efecto del panel de
    // efectos: su explicación
    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (effects.hovered() && menu.getCarried().isEmpty()) {
            effects.renderTooltip(graphics, mouseX, mouseY);
            return;
        }
        if (!menu.getCarried().isEmpty() || hoveredSlot == null) {
            return;
        }
        if (hoveredSlot.hasItem()) {
            super.renderTooltip(graphics, mouseX, mouseY);
        } else if (hoveredSlot instanceof CurioSlot curio) {
            graphics.renderTooltip(font, Component.literal(curio.getSlotName()), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Los efectos activos, a la izquierda, a la altura del borde de arriba de la ventana (pueden bajar más que ella, hasta el borde de
        // la pantalla)
        effects.place(panelX, panelY, height - 8.0f - panelY, scale);
        effects.render(graphics, mouseX, mouseY);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(panelX, panelY, 0.0f);
        pose.scale(scale, scale, 1.0f);
        graphics.blitSprite(PANEL, 0, 0, panelW, panelH);
        graphics.blitSprite(DIVIDER, invX - 1, bodyY + 58, INV_W + 2, 7);
        for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
            Slot slot = entry.getKey();
            Spot spot = entry.getValue();
            if (!slot.isActive()) {
                continue;
            }
            // Cosméticos en violeta; los huecos apagados (un objeto o efecto los desactiva) en rojizo
            if (slot instanceof CurioSlot curio && !curio.isActiveState()) {
                RenderSystem.setShaderColor(1.0f, 0.55f, 0.55f, 1.0f);
            } else if (slot instanceof CurioSlot curio && curio.isCosmetic()) {
                RenderSystem.setShaderColor(0.8f, 0.65f, 1.0f, 1.0f);
            }
            graphics.blitSprite(spot.hotbar() ? SLOT_HOTBAR : SLOT, spot.u(), spot.v(), 18, 18);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            if (slot.getItem().isEmpty()) {
                renderGhostIcon(graphics, slot, spot);
            }
        }
        if (hoveredSlot != null && spots.containsKey(hoveredSlot)) {
            Spot spot = spots.get(hoveredSlot);
            graphics.blitSprite(SLOT_HOVER, spot.u(), spot.v(), 18, 18);
        }
        for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
            Slot slot = entry.getKey();
            ItemStack stack = slot.getItem();
            if (slot.isActive() && !stack.isEmpty()) {
                Spot spot = entry.getValue();
                graphics.renderItem(stack, spot.u() + 1, spot.v() + 1, slot.index);
                graphics.renderItemDecorations(font, stack, spot.u() + 1, spot.v() + 1);
            }
        }
        pose.popPose();
        renderHeader(graphics, mouseX, mouseY);
    }

    // El hueco vacío muestra la silueta de su tipo (anillo, collar...), en turquesa como las de la armadura
    private void renderGhostIcon(GuiGraphics graphics, Slot slot, Spot spot) {
        Pair<ResourceLocation, ResourceLocation> icon = slot.getNoItemIcon();
        if (icon == null) {
            return;
        }
        TextureAtlasSprite sprite = minecraft.getTextureAtlas(icon.getFirst()).apply(icon.getSecond());
        graphics.blit(spot.u() + 1, spot.v() + 1, 0, 16, 16, sprite, 0.45f, 0.9f, 0.85f, 0.75f);
    }

    // La franja de arriba: "< Inventario" a la izquierda, el título en el centro y, a la derecha, cosméticos y páginas
    private void renderHeader(GuiGraphics graphics, int mouseX, int mouseY) {
        int textY = Math.round(sy(PAD + HEADER / 2.0f)) - 4;
        int fontH = font.lineHeight;

        Component back = Component.literal("< ").append(Component.translatable("comfyshud.curios_back"));
        int backW = font.width(back);
        int backX = Math.round(sx(PAD));
        backRect = new Rect(backX - 2, textY - 2, backW + 4, fontH + 4);
        graphics.drawString(font, back, backX, textY, backRect.has(mouseX, mouseY) ? 0xFFFFFF : GOLD);

        Component title = Component.translatable(menu.isViewingCosmetics ? "comfyshud.curios_title_cosmetic" : "comfyshud.curios_title");
        graphics.drawCenteredString(font, title, Math.round(sx(panelW / 2.0f)), textY, GOLD);

        int right = Math.round(sx(panelW - PAD));
        prevRect = null;
        nextRect = null;
        if (menu.totalPages > 1) {
            Component next = Component.literal(">");
            int nextW = font.width(next);
            nextRect = new Rect(right - nextW - 3, textY - 2, nextW + 6, fontH + 4);
            graphics.drawString(font, next, right - nextW, textY, menu.currentPage < menu.totalPages - 1
                    ? (nextRect.has(mouseX, mouseY) ? 0xFFFFFF : GOLD) : 0x7A6A40);
            Component count = Component.literal((menu.currentPage + 1) + "/" + menu.totalPages);
            int countW = font.width(count);
            int countX = right - nextW - 6 - countW;
            graphics.drawString(font, count, countX, textY, GOLD);
            Component prev = Component.literal("<");
            int prevW = font.width(prev);
            int prevX = countX - 6 - prevW;
            prevRect = new Rect(prevX - 3, textY - 2, prevW + 6, fontH + 4);
            graphics.drawString(font, prev, prevX, textY, menu.currentPage > 0
                    ? (prevRect.has(mouseX, mouseY) ? 0xFFFFFF : GOLD) : 0x7A6A40);
            right = prevX - 14;
        }
        cosmeticRect = null;
        if (menu.hasCosmetics) {
            Component cosmetics = Component.translatable("comfyshud.curios_cosmetics");
            int cosmeticsW = font.width(cosmetics);
            cosmeticRect = new Rect(right - cosmeticsW - 2, textY - 2, cosmeticsW + 4, fontH + 4);
            graphics.drawString(font, cosmetics, right - cosmeticsW, textY,
                    cosmeticRect.has(mouseX, mouseY) ? 0xFFFFFF : menu.isViewingCosmetics ? TURQUOISE : GOLD);
        }
    }

    // Los huecos, objetos y brillos ya se dibujan en el panel: ni los cuadraditos de siempre ni su resaltado
    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }
}
