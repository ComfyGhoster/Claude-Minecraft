package com.comfyghoster.comfysworkshop.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.comfyghoster.comfysworkshop.menu.WorkshopMenu;
import com.comfyghoster.comfysworkshop.net.CraftRequest;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.network.PacketDistributor;

// La pantalla de la mesa de trabajo. No tapa el mundo (la cámara ya está sobre la mesa): solo dibuja a la izquierda el libro con
// las recetas que PUEDES fabricar ahora mismo, y abajo los ingredientes de la receta elegida con el botón de fabricar.
// Con F se "inspecciona" el objeto: el libro se esconde, la cámara se centra y el objeto se puede girar arrastrando.
// Extiende la pantalla de contenedor de Minecraft para que el menú (la lógica) siga siendo el de siempre, pero NO dibuja ni
// usa las casillas del inventario: todo el dibujo y los clics son nuestros
public class WorkshopScreen extends AbstractContainerScreen<WorkshopMenu> {
    private static final int PARCHMENT = 0xFFEBDDB8;
    private static final int PARCHMENT_DARK = 0xFFD9C48F;
    private static final int LEATHER = 0xFF5B3A1E;
    private static final int LEATHER_LIGHT = 0xFF7A5230;
    private static final int INK = 0xFF3B2A14;
    private static final int ROW_HEIGHT = 20;
    private static final int BOOK_WIDTH = 176;
    // El libro se dibuja a esta escala (más pequeño) para que se vea más la mesa. Sus medidas de abajo están en "píxeles del
    // libro" (sin escalar); al ratón y a la pantalla se les aplica la escala
    private static final float S = 0.7F;
    private static final int KEY_F = 70;
    // Margen inferior sin nada nuestro: EMI (si está instalado) dibuja su barra de búsqueda y sus botones abajo y taparía
    // el botón Fabricar y los textos de ayuda
    private static final int BOTTOM_MARGIN = 34;

    // Pestañas del libro: "Todo" y las categorías que Minecraft ya da a cada receta
    private enum Tab {
        ALL(null, 0xFFF2D675, Items.CRAFTING_TABLE, "all"),
        BUILDING(CraftingBookCategory.BUILDING, 0xFFE59AA5, Items.BRICKS, "building"),
        EQUIPMENT(CraftingBookCategory.EQUIPMENT, 0xFF7FD3DA, Items.IRON_SWORD, "equipment"),
        REDSTONE(CraftingBookCategory.REDSTONE, 0xFFD9786A, Items.REDSTONE, "redstone"),
        MISC(CraftingBookCategory.MISC, 0xFFB79AE0, Items.STICK, "misc");

        final CraftingBookCategory category;
        final int color;
        final ItemStack icon;
        final String key;

        Tab(CraftingBookCategory category, int color, Item icon, String key) {
            this.category = category;
            this.color = color;
            this.icon = new ItemStack(icon);
            this.key = key;
        }
    }

    // Una receta que se puede fabricar ahora
    private record Entry(RecipeHolder<CraftingRecipe> holder, ItemStack result, String name) {
    }

    // Un ingrediente de la receta elegida: el objeto que se enseña, cuántos hacen falta y cuántos tienes
    private record Need(ItemStack shown, int need, int have) {
    }

    private final List<Entry> craftable = new ArrayList<>();
    private final List<Entry> visible = new ArrayList<>();
    private final List<Need> needs = new ArrayList<>();
    private Entry selected;
    private Tab tab = Tab.ALL;
    private int scroll;
    private int lastInventoryVersion = -1;
    private EditBox search;
    private Button craftButton;
    private boolean savedHideGui;
    private boolean guiSaved;

    public WorkshopScreen(WorkshopMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        WorkshopCamera.open();
    }

    @Override
    protected void init() {
        imageWidth = width;
        imageHeight = height;
        super.init();
        Minecraft mc = Minecraft.getInstance();
        // Se esconde el HUD normal (barra rápida, vida...) para que se vea solo la mesa; se restaura al cerrar
        if (!guiSaved) {
            savedHideGui = mc.options.hideGui;
            guiSaved = true;
        }
        mc.options.hideGui = true;

        search = new EditBox(font, bookX() + 22, bookY() + 22, BOOK_WIDTH - 44, 14, Component.translatable("gui.comfysworkshop.search"));
        search.setHint(Component.translatable("gui.comfysworkshop.search").withStyle(ChatFormatting.GRAY));
        search.setBordered(false);
        search.setTextColor(INK);
        search.setResponder(text -> refilter());

        craftButton = Button.builder(Component.translatable("gui.comfysworkshop.craft"), b -> craft())
                .bounds(0, height - BOTTOM_MARGIN - 34, 110, 20).build();
        craftButton.active = false;
        lastInventoryVersion = -1;
    }

    // --- Medidas -----------------------------------------------------------------------------------------------------

    // Alto de la pantalla medido en "píxeles del libro" (sin escalar)
    private int virtualHeight() {
        return Math.round(height / S);
    }

    private int bookX() {
        return 14;
    }

    private int bookY() {
        return Math.max(10, (virtualHeight() - bookHeight()) / 2);
    }

    private int bookHeight() {
        return Math.min(virtualHeight() - 20, 300);
    }

    // Cuánto se ha deslizado el libro hacia la izquierda (al inspeccionar sale de la pantalla)
    private float slide() {
        return -(BOOK_WIDTH + 70) * WorkshopCamera.inspectEased();
    }

    // Centro horizontal de la zona libre a la derecha del libro (o de toda la pantalla al inspeccionar)
    private int freeCenter() {
        float bookRight = (bookX() + BOOK_WIDTH + 30) * S;
        float normal = bookRight + (width - bookRight) / 2;
        return Math.round(Mth.lerp(WorkshopCamera.inspectEased(), normal, width / 2.0F));
    }

    // --- Lista de recetas -------------------------------------------------------------------------------------------

    // Calcula qué recetas se pueden fabricar con lo que lleva el jugador (solo cuando cambia su inventario)
    private void rebuildCraftable() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        StackedContents contents = new StackedContents();
        mc.player.getInventory().fillStackedContents(contents);
        String previous = selected == null ? null : selected.holder().id().toString();
        craftable.clear();
        for (RecipeHolder<CraftingRecipe> holder : mc.level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            if (recipe.isSpecial() || recipe.isIncomplete() || !recipe.canCraftInDimensions(3, 3)) {
                continue;
            }
            ItemStack result = recipe.getResultItem(mc.level.registryAccess());
            if (result.isEmpty() || !contents.canCraft(recipe, null)) {
                continue;
            }
            craftable.add(new Entry(holder, result, result.getHoverName().getString()));
        }
        craftable.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        selected = null;
        if (previous != null) {
            for (Entry entry : craftable) {
                if (entry.holder().id().toString().equals(previous)) {
                    selected = entry;
                }
            }
        }
        if (selected == null) {
            WorkshopCamera.setInspect(false);
        }
        refilter();
        updateNeeds();
    }

    private void refilter() {
        visible.clear();
        String text = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        for (Entry entry : craftable) {
            if (tab.category != null && entry.holder().value().category() != tab.category) {
                continue;
            }
            if (!text.isEmpty() && !entry.name().toLowerCase(Locale.ROOT).contains(text)) {
                continue;
            }
            visible.add(entry);
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private int listTop() {
        return bookY() + 44;
    }

    private int listHeight() {
        return bookHeight() - 44 - 14;
    }

    private int visibleRows() {
        return Math.max(1, listHeight() / ROW_HEIGHT);
    }

    private int maxScroll() {
        return Math.max(0, visible.size() - visibleRows());
    }

    // Ingredientes de la receta elegida: se enseña lo que el jugador lleva (si una receta admite cualquier tablón, el que tenga)
    private void updateNeeds() {
        needs.clear();
        craftButton.active = selected != null;
        if (selected == null) {
            WorkshopCamera.setPreview(ItemStack.EMPTY);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        List<ItemStack> inventory = new ArrayList<>(mc.player.getInventory().items);
        inventory.addAll(mc.player.getInventory().offhand);
        List<Ingredient> kinds = new ArrayList<>();
        List<ItemStack> shown = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        for (Ingredient ingredient : selected.holder().value().getIngredients()) {
            if (ingredient.isEmpty()) {
                continue;
            }
            ItemStack representative = ItemStack.EMPTY;
            for (ItemStack stack : inventory) {
                if (!stack.isEmpty() && ingredient.test(stack)) {
                    representative = stack.copyWithCount(1);
                    break;
                }
            }
            if (representative.isEmpty()) {
                ItemStack[] options = ingredient.getItems();
                representative = options.length == 0 ? ItemStack.EMPTY : options[0].copyWithCount(1);
            }
            // El mismo ingrediente repetido en varias casillas se junta en uno solo ("2/4")
            int found = -1;
            for (int i = 0; i < kinds.size(); i++) {
                if (kinds.get(i).test(representative) && ingredient.test(shown.get(i))) {
                    found = i;
                    break;
                }
            }
            if (found >= 0) {
                counts.set(found, counts.get(found) + 1);
            } else {
                kinds.add(ingredient);
                shown.add(representative);
                counts.add(1);
            }
        }
        for (int i = 0; i < kinds.size(); i++) {
            int have = 0;
            for (ItemStack stack : inventory) {
                if (!stack.isEmpty() && kinds.get(i).test(stack)) {
                    have += stack.getCount();
                }
            }
            needs.add(new Need(shown.get(i), counts.get(i), have));
        }
    }

    private void select(Entry entry) {
        selected = entry;
        updateNeeds();
        WorkshopCamera.setPreview(entry.result());
    }

    private void craft() {
        if (selected != null) {
            PacketDistributor.sendToServer(new CraftRequest(selected.holder().id(), hasShiftDown()));
        }
    }

    // --- Dibujo ------------------------------------------------------------------------------------------------------

    @Override
    public void containerTick() {
        super.containerTick();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getInventory().getTimesChanged() != lastInventoryVersion) {
            lastInventoryVersion = mc.player.getInventory().getTimesChanged();
            rebuildCraftable();
        }
    }

    // Sin fondo: el mundo (la mesa) se ve entero
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float ie = WorkshopCamera.inspectEased();
        // Posición del ratón dentro del libro (deshaciendo la escala y el deslizamiento)
        float vmx = mouseX / S - slide();
        float vmy = mouseY / S;

        Tab hoveredTab = null;
        int hovered = -1;
        if (ie < 0.99F) {
            g.pose().pushPose();
            g.pose().scale(S, S, 1);
            g.pose().translate(slide(), 0, 0);
            hoveredTab = renderBook(g, vmx, vmy, partialTick);
            hovered = hoveredRow;
            g.pose().popPose();
        }

        renderIngredients(g, mouseX, mouseY);
        int center = freeCenter();
        craftButton.setX(center - 55);
        craftButton.render(g, mouseX, mouseY, partialTick);
        if (selected != null) {
            if (ie < 0.5F) {
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.shift_all"), center, height - BOTTOM_MARGIN - 11, 0xFFFFFFFF);
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.inspect_hint"), center, height - BOTTOM_MARGIN - 46, 0xFFFFFFFF);
            } else {
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.inspect_exit"), center, height - BOTTOM_MARGIN - 11, 0xFFFFFFFF);
            }
        }

        // Ayudas al pasar el ratón
        if (hovered >= 0 && hovered < visible.size()) {
            // El aviso sale a la derecha del libro: algunos mods le añaden cuadros enormes que taparían la lista
            int tooltipX = Math.round((bookX() + BOOK_WIDTH + 34) * S + slide() * S);
            g.renderTooltip(font, visible.get(hovered).result(), tooltipX, mouseY);
        } else if (hoveredTab != null) {
            g.renderTooltip(font, Component.translatable("gui.comfysworkshop.tab." + hoveredTab.key), mouseX, mouseY);
        }
    }

    private int hoveredRow = -1;

    // Dibuja el libro (ya con la escala aplicada) y devuelve la pestaña señalada, si hay alguna
    private Tab renderBook(GuiGraphics g, float mouseX, float mouseY, float partialTick) {
        int bx = bookX();
        int by = bookY();
        int bh = bookHeight();

        // Pestañas de colores a un lado del libro (asoman por detrás)
        Tab hoveredTab = null;
        for (int i = 0; i < Tab.values().length; i++) {
            Tab t = Tab.values()[i];
            int tx = bx + BOOK_WIDTH - 2;
            int ty = by + 24 + i * 26;
            int w = t == tab ? 30 : 26;
            g.fill(tx, ty, tx + w, ty + 22, 0xFF3A2410);
            g.fill(tx, ty + 1, tx + w - 1, ty + 21, t.color);
            g.renderItem(t.icon, tx + 6, ty + 3);
            if (mouseX >= tx && mouseX < tx + w && mouseY >= ty && mouseY < ty + 22) {
                hoveredTab = t;
            }
        }

        // Libro: tapa de cuero, hoja de pergamino
        g.fill(bx - 5, by - 5, bx + BOOK_WIDTH + 5, by + bh + 5, 0xFF2B1A0B);
        g.fill(bx - 4, by - 4, bx + BOOK_WIDTH + 4, by + bh + 4, LEATHER);
        g.fill(bx - 4, by - 4, bx + BOOK_WIDTH + 4, by - 2, LEATHER_LIGHT);
        g.fill(bx, by, bx + BOOK_WIDTH, by + bh, PARCHMENT);
        g.fill(bx, by, bx + BOOK_WIDTH, by + 1, PARCHMENT_DARK);
        g.fill(bx, by + bh - 1, bx + BOOK_WIDTH, by + bh, PARCHMENT_DARK);
        // Anillas a la izquierda
        for (int i = 0; i < 4; i++) {
            int ry = by + 30 + i * (bh - 60) / 3;
            g.fill(bx - 9, ry, bx + 2, ry + 4, 0xFFB9B9B9);
            g.fill(bx - 9, ry + 3, bx + 2, ry + 4, 0xFF6E6E6E);
        }

        g.drawString(font, title, bx + 10, by + 8, INK, false);
        // Caja del buscador
        g.fill(bx + 18, by + 18, bx + BOOK_WIDTH - 18, by + 36, PARCHMENT_DARK);
        g.fill(bx + 19, by + 19, bx + BOOK_WIDTH - 19, by + 35, 0xFFF4EAD0);
        search.setY(by + 23);
        search.render(g, (int) mouseX, (int) mouseY, partialTick);

        // Filas de recetas
        int top = listTop();
        int rows = visibleRows();
        hoveredRow = -1;
        // OJO: el recorte NO se ve afectado por la escala del libro (se da en píxeles reales de la pantalla), así que hay que
        // convertirlo: escalar y sumar el deslizamiento. Si no, el recorte empieza más abajo que las filas y las de arriba
        // desaparecen (aunque el ratón siga detectándolas)
        g.enableScissor(Math.round((bx + slide()) * S), Math.round(top * S),
                Math.round((bx + BOOK_WIDTH + slide()) * S), Math.round((top + rows * ROW_HEIGHT) * S));
        for (int i = 0; i < rows && scroll + i < visible.size(); i++) {
            Entry entry = visible.get(scroll + i);
            int ry = top + i * ROW_HEIGHT;
            boolean over = mouseX >= bx + 8 && mouseX < bx + BOOK_WIDTH - 12 && mouseY >= ry && mouseY < ry + ROW_HEIGHT;
            if (over) {
                hoveredRow = scroll + i;
            }
            if (entry == selected) {
                g.fill(bx + 8, ry, bx + BOOK_WIDTH - 12, ry + ROW_HEIGHT - 1, 0xFFE0B35A);
            } else if (over) {
                g.fill(bx + 8, ry, bx + BOOK_WIDTH - 12, ry + ROW_HEIGHT - 1, 0xFFE3CD98);
            }
            g.renderItem(entry.result(), bx + 11, ry + 1);
            g.renderItemDecorations(font, entry.result(), bx + 11, ry + 1);
            g.drawString(font, font.plainSubstrByWidth(entry.name(), BOOK_WIDTH - 54), bx + 31, ry + 6, INK, false);
        }
        g.disableScissor();
        if (visible.isEmpty()) {
            Component empty = Component.translatable(craftable.isEmpty() ? "gui.comfysworkshop.nothing" : "gui.comfysworkshop.no_match");
            int lineY = top + 8;
            for (var line : font.split(empty, BOOK_WIDTH - 28)) {
                g.drawString(font, line, bx + 14, lineY, 0xFF7A6A4A, false);
                lineY += 10;
            }
        }
        // Barra de desplazamiento
        if (maxScroll() > 0) {
            int trackX = bx + BOOK_WIDTH - 9;
            int trackH = rows * ROW_HEIGHT;
            g.fill(trackX, top, trackX + 3, top + trackH, PARCHMENT_DARK);
            int thumbH = Math.max(12, trackH * rows / visible.size());
            int thumbY = top + (trackH - thumbH) * scroll / maxScroll();
            g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, LEATHER);
        }
        return hoveredTab;
    }

    // Ingredientes flotando sobre la mesa (abajo), con "tengo/necesito" como en el vídeo de referencia
    private void renderIngredients(GuiGraphics g, int mouseX, int mouseY) {
        if (needs.isEmpty()) {
            return;
        }
        int slot = 44;
        int total = needs.size() * slot;
        int x0 = freeCenter() - total / 2;
        int y = height - BOTTOM_MARGIN - 100;
        Need tooltip = null;
        for (int i = 0; i < needs.size(); i++) {
            Need n = needs.get(i);
            int x = x0 + i * slot;
            g.fill(x, y, x + 36, y + 36, 0xCC2B1A0B);
            g.fill(x + 1, y + 1, x + 35, y + 35, 0xCCE9D8B0);
            g.renderItem(n.shown(), x + 10, y + 5);
            String count = Math.min(n.have(), 999) + "/" + n.need();
            int color = n.have() >= n.need() ? 0xFF3B2A14 : 0xFFB03A2E;
            g.drawString(font, count, x + 18 - font.width(count) / 2, y + 24, color, false);
            if (mouseX >= x && mouseX < x + 36 && mouseY >= y && mouseY < y + 36) {
                tooltip = n;
            }
        }
        if (tooltip != null) {
            g.renderTooltip(font, tooltip.shown(), mouseX, mouseY);
        }
    }

    // --- Ratón y teclado (propios: no se usan las casillas del inventario) -----------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (craftButton.active && craftButton.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        // Inspeccionando: hacer clic y arrastrar gira el objeto
        if (WorkshopCamera.isInspecting()) {
            WorkshopCamera.dragging = true;
            return true;
        }
        double vmx = mouseX / S - slide();
        double vmy = mouseY / S;
        int bx = bookX();
        // Pestañas
        for (int i = 0; i < Tab.values().length; i++) {
            int tx = bx + BOOK_WIDTH - 2;
            int ty = bookY() + 24 + i * 26;
            if (vmx >= tx && vmx < tx + 30 && vmy >= ty && vmy < ty + 22) {
                tab = Tab.values()[i];
                scroll = 0;
                refilter();
                return true;
            }
        }
        boolean overSearch = vmx >= bx + 18 && vmx < bx + BOOK_WIDTH - 18 && vmy >= bookY() + 18 && vmy < bookY() + 36;
        search.setFocused(overSearch);
        if (overSearch) {
            return true;
        }
        // Filas
        int top = listTop();
        if (vmx >= bx + 8 && vmx < bx + BOOK_WIDTH - 12 && vmy >= top && vmy < top + visibleRows() * ROW_HEIGHT) {
            int index = scroll + (int) ((vmy - top) / ROW_HEIGHT);
            if (index < visible.size()) {
                select(visible.get(index));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        WorkshopCamera.dragging = false;
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (WorkshopCamera.isInspecting() && WorkshopCamera.dragging) {
            WorkshopCamera.previewYaw += (float) dragX * 0.8F;
            WorkshopCamera.previewPitch = Mth.clamp(WorkshopCamera.previewPitch + (float) dragY * 0.5F, -80, 80);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (WorkshopCamera.isInspecting()) {
            return true;
        }
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (search.isFocused()) {
            if (keyCode == 256) {
                search.setFocused(false);
                return true;
            }
            return search.keyPressed(keyCode, scanCode, modifiers) || search.canConsumeInput();
        }
        // F: inspeccionar el objeto de la receta elegida
        if (keyCode == KEY_F && (selected != null || WorkshopCamera.isInspecting())) {
            WorkshopCamera.setInspect(!WorkshopCamera.isInspecting());
            return true;
        }
        // Esc: si se está inspeccionando, vuelve al libro; si no, cierra la mesa
        if (keyCode == 256 && WorkshopCamera.isInspecting()) {
            WorkshopCamera.setInspect(false);
            return true;
        }
        if (keyCode == 256 || minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return search.isFocused() && search.charTyped(codePoint, modifiers);
    }

    @Override
    public void removed() {
        super.removed();
        WorkshopCamera.close();
        Minecraft.getInstance().options.hideGui = savedHideGui;
    }
}
