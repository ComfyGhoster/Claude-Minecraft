package com.comfyghoster.comfysworkshop.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.comfyghoster.comfysworkshop.menu.WorkshopMenu;
import com.comfyghoster.comfysworkshop.net.CraftRequest;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;

// La pantalla de la mesa de trabajo. No tapa el mundo (la cámara ya está sobre la mesa): a la izquierda dibuja el LIBRO DE RECETAS (tapas
// de madera tallada viva, hoja de pergamino, enredadera, setas...) con las recetas que puedes fabricar, y abajo los ingredientes de la
// receta elegida con el botón de fabricar. Con Tab se "inspecciona" el objeto: el libro se esconde y el objeto se gira arrastrando.
// El botón del catalejo ABRE el libro: se desliza al centro de la pantalla, se abre la tapa y quedan dos hojas: a la izquierda las recetas
// en una cuadrícula (con páginas que se pasan) y a la derecha la receta elegida con sus ingredientes y el botón de fabricar. La mesa de
// detrás se oscurece. El catalejo otra vez (o Esc) lo cierra y vuelve a su sitio.
// Extiende la pantalla de contenedor de Minecraft para que el menú (la lógica) siga siendo el de siempre, pero NO dibuja ni
// usa las casillas del inventario: todo el dibujo y los clics son nuestros
public class WorkshopScreen extends AbstractContainerScreen<WorkshopMenu> {
    private static final int PARCHMENT_DARK = 0xFFD9C48F;
    private static final int LEATHER = 0xFF5B3A1E;
    private static final int LEATHER_LIGHT = 0xFF7A5230;
    private static final int INK = 0xFF3B2A14;
    private static final int INK_SOFT = 0xFF7A6A4A;
    private static final int INK_RED = 0xFFA83A2A;
    private static final int INK_GREEN = 0xFF2E6B1E;
    // El color del papel (para los velos que tapan lo que aún no ha aparecido)
    private static final int PAPER = 0xE8D9B0;
    private static final int ROW_HEIGHT = 20;
    private static final int BOOK_WIDTH = 176;
    // El libro pequeño se dibuja a esta escala (para que se vea más la mesa). Sus medidas de abajo están en "píxeles del libro" (sin
    // escalar); al ratón y a la pantalla se les aplica la escala. Las tapas y los adornos se dibujan aparte, sin escalar (más nítidos)
    private static final float SMALL = 0.7F;
    private final float scale = SMALL;
    // Lo que sobresale la tapa de madera alrededor de la hoja (en píxeles de la pantalla): por el lomo (izquierda) algo más
    private static final int COVER_SPINE = 12;
    private static final int COVER_EDGE = 9;
    // Lo que asoman las pestañas por la derecha de la tapa
    private static final int TAB_OUT = 18;
    // Inspeccionar el objeto: Tab (F es la tecla del inventario: con ella se cierran las pantallas, o se sale de la inspección)
    private static final int KEY_INSPECT = 258;
    // Margen inferior sin nada nuestro: EMI (si está instalado) dibuja su barra de búsqueda y sus botones abajo y taparía
    // el botón Fabricar y los textos de ayuda
    private static final int BOTTOM_MARGIN = 34;
    // Tiempos de las animaciones (segundos): abrir el libro, cerrarlo y pasar una página
    private static final float OPEN_SECONDS = 1.1F;
    private static final float CLOSE_SECONDS = 0.8F;
    private static final float TURN_SECONDS = 0.6F;

    // Pestañas del libro: "Todo" y las categorías que Minecraft ya da a cada receta
    private enum Tab {
        ALL(null, 0xF2D675, Items.CRAFTING_TABLE, "all"),
        BUILDING(CraftingBookCategory.BUILDING, 0xE59AA5, Items.BRICKS, "building"),
        EQUIPMENT(CraftingBookCategory.EQUIPMENT, 0x7FD3DA, Items.IRON_SWORD, "equipment"),
        REDSTONE(CraftingBookCategory.REDSTONE, 0xD9786A, Items.REDSTONE, "redstone"),
        MISC(CraftingBookCategory.MISC, 0xB79AE0, Items.STICK, "misc");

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

    // Una receta de la lista (sacada del índice compartido con el otro libro): si se puede fabricar ahora y su orden (0 = se puede fabricar,
    // 1 = la conoces o lleva algo que tienes, 2 = las demás; con "Todo" activado salen todas)
    private record Entry(RecipeIndex.Craft craft, ItemStack result, String name, boolean canCraft, int order) {
        RecipeHolder<CraftingRecipe> holder() {
            return craft.holder();
        }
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
    private boolean craftActive;
    private boolean savedHideGui;
    // Crafteo libre: la cuadrícula de la mesa (y tu inventario) en vez de las recetas. Los objetos de la cuadrícula se ven en 3D
    private boolean gridMode;
    private float gridT;
    private record Spot(int x, int y, int size) {
    }
    private final Map<Slot, Spot> spots = new IdentityHashMap<>();
    private final Map<Long, Spot> spotsByVanilla = new HashMap<>();
    private boolean guiSaved;
    // Animaciones: el reloj, la entrada del libro al abrir la mesa (0 = fuera, 1 = en su sitio) y el libro abierto en grande
    // (0 = pequeño junto a la mesa, 1 = abierto en el centro)
    private long lastFrameNanos = System.nanoTime();
    private boolean firstInit = true;
    private float introT;
    private float openT;
    // Libro abierto: la página de recetas que se ve, y la hoja que se está pasando (1 = ya pasó; dir 1 = adelante, -1 = atrás)
    private int page;
    private float turnT = 1.0F;
    private int turnDir = 1;
    // La página que se veía antes de pasar la hoja (sigue a la vista hasta que la hoja la tapa)
    private int turnFrom;
    // El objeto bajo el ratón (para el visor de recetas R / U)
    private ItemStack hovered = ItemStack.EMPTY;
    private int hoveredRow = -1;
    private int hoveredBig = -1;
    // Solo para las pruebas de desarrollo: un ratón "de mentira"
    private boolean devMouseOn;
    private int devMouseX;
    private int devMouseY;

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
        // (al cambiar el tamaño de la ventana se vuelve a llamar: se conserva lo escrito en el buscador)
        String typed = search == null ? "" : search.getValue();
        search = new EditBox(font, 0, 0, BOOK_WIDTH - 44, 12, Component.translatable("gui.comfysworkshop.search"));
        search.setHint(Component.translatable("gui.comfysworkshop.search").withStyle(ChatFormatting.GRAY));
        search.setBordered(false);
        search.setTextColor(INK);
        search.setValue(typed);
        search.setResponder(text -> {
            page = 0;
            refilter();
        });
        craftActive = false;
        lastInventoryVersion = -1;
        layoutGrid();
        if (firstInit) {
            // Al abrir la mesa: el libro entra desde la izquierda y, si se dejó abierto en grande, se vuelve a abrir (con su animación)
            firstInit = false;
            introT = 0;
            openT = 0;
        }
    }

    // --- Medidas del libro pequeño (en píxeles del libro) --------------------------------------------------------------

    private int virtualHeight() {
        return Math.round(height / scale);
    }

    private int bookX() {
        return 24;
    }

    private int bookY() {
        return Math.max(22, (virtualHeight() - bookHeight()) / 2);
    }

    private int bookHeight() {
        return Math.min(virtualHeight() - 44, 300);
    }

    // Cuánto se ha deslizado el libro hacia la izquierda (al entrar, al inspeccionar y en el crafteo libre sale de la pantalla)
    private float slide() {
        return -(BOOK_WIDTH + 90) * Math.max(away(), 1 - ease(introT));
    }

    // 0 = con el libro a la vista; 1 = escondido (inspeccionando o en el crafteo libre)
    private float away() {
        return Math.max(WorkshopCamera.inspectEased(), gridEased());
    }

    private float gridEased() {
        return ease(gridT);
    }

    private static float ease(float t) {
        float c = Mth.clamp(t, 0, 1);
        return c * c * (3 - 2 * c);
    }

    // De 0 a 1 mientras t va de "from" a "to"
    private static float seg(float t, float from, float to) {
        return Mth.clamp((t - from) / (to - from), 0, 1);
    }

    // La hoja del libro pequeño en píxeles de la pantalla: {izquierda, arriba, derecha, abajo}
    private float[] smallPage() {
        float left = Math.round((bookX() + slide()) * scale);
        float top = Math.round(bookY() * scale);
        return new float[] { left, top, left + Math.round(BOOK_WIDTH * scale), top + Math.round(bookHeight() * scale) };
    }

    // La tapa del libro pequeño (la hoja más la madera de alrededor)
    private float[] smallCover() {
        float[] p = smallPage();
        return new float[] { p[0] - COVER_SPINE, p[1] - COVER_EDGE, p[2] + COVER_EDGE, p[3] + COVER_EDGE + 1 };
    }

    // Borde derecho de la tapa sin el deslizamiento (para colocar los botones y la zona libre)
    private int coverRightRest() {
        return Math.round(bookX() * scale) + Math.round(BOOK_WIDTH * scale) + COVER_EDGE;
    }

    // Centro horizontal de la zona libre a la derecha del libro (o de toda la pantalla al inspeccionar)
    private int freeCenter() {
        float bookRight = coverRightRest() + TAB_OUT + 6;
        float normal = bookRight + (width - bookRight) / 2;
        return Math.round(Mth.lerp(away(), normal, width / 2.0F));
    }

    // --- Lista de recetas -------------------------------------------------------------------------------------------

    // Calcula la lista de recetas con lo que lleva el jugador (solo cuando cambia su inventario o el interruptor "Todo"). Las recetas
    // salen del índice compartido con el otro libro (RecipeIndex), que ya no pierde ninguna:
    // - Siempre, las que puede fabricar ahora
    // - Con "Todo": TODAS las recetas de la mesa. Primero las que puede fabricar, luego las que conoce o llevan algo que tiene encima
    //   (las que está cerca de poder hacer) y por último las demás; cada grupo por orden alfabético
    private void rebuildCraftable() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        StackedContents contents = new StackedContents();
        mc.player.getInventory().fillStackedContents(contents);
        boolean showAll = showAll();
        java.util.Set<Item> carried = new java.util.HashSet<>();
        if (showAll) {
            for (ItemStack stack : mc.player.getInventory().items) {
                carried.add(stack.getItem());
            }
            for (ItemStack stack : mc.player.getInventory().offhand) {
                carried.add(stack.getItem());
            }
            carried.remove(Items.AIR);
        }
        String previous = selected == null ? null : selected.holder().id().toString();
        craftable.clear();
        for (RecipeIndex.Craft craft : RecipeIndex.crafting()) {
            boolean can;
            try {
                can = contents.canCraft(craft.holder().value(), null);
            } catch (RuntimeException e) {
                can = false;
            }
            if (!can && !showAll) {
                continue;
            }
            int order = can ? 0 : mc.player.getRecipeBook().contains(craft.holder()) || usesAny(craft, carried) ? 1 : 2;
            craftable.add(new Entry(craft, craft.result(), craft.result().getHoverName().getString(), can, order));
        }
        craftable.sort(Comparator.comparingInt(Entry::order).thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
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

    // ¿Lleva la receta algún material de los que tiene el jugador?
    private static boolean usesAny(RecipeIndex.Craft craft, java.util.Set<Item> carried) {
        if (carried.isEmpty()) {
            return false;
        }
        for (ItemStack[] cell : craft.cells()) {
            for (ItemStack option : cell) {
                if (carried.contains(option.getItem())) {
                    return true;
                }
            }
        }
        return false;
    }

    // El interruptor "Todo" (se guarda en la config de cada jugador, así se acuerda la próxima vez)
    private static boolean showAll() {
        return com.comfyghoster.comfysworkshop.Config.SHOW_ALL_RECIPES.get();
    }

    private void toggleShowAll() {
        com.comfyghoster.comfysworkshop.Config.SHOW_ALL_RECIPES.set(!showAll());
        com.comfyghoster.comfysworkshop.Config.SHOW_ALL_RECIPES.save();
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.6F);
        scroll = 0;
        page = 0;
        rebuildCraftable();
    }

    private void refilter() {
        visible.clear();
        String text = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        for (Entry entry : craftable) {
            if (tab.category != null && entry.craft().group() != tab.category) {
                continue;
            }
            if (!text.isEmpty() && !entry.name().toLowerCase(Locale.ROOT).contains(text)) {
                continue;
            }
            visible.add(entry);
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());
        page = Mth.clamp(page, 0, pageCount() - 1);
    }

    private void setTab(Tab value) {
        if (tab != value) {
            tab = value;
            scroll = 0;
            page = 0;
            refilter();
            play(SoundEvents.BOOK_PAGE_TURN, 1.35F, 0.5F);
        }
    }

    private int listTop() {
        return bookY() + 46;
    }

    private int listHeight() {
        return bookHeight() - 46 - 12;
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
        // (una receta a la que le faltan materiales se puede elegir para ver qué falta, pero no fabricar)
        craftActive = selected != null && selected.canCraft();
        if (selected == null) {
            WorkshopCamera.setPreview(ItemStack.EMPTY);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        List<ItemStack> inventory = new ArrayList<>(mc.player.getInventory().items);
        inventory.addAll(mc.player.getInventory().offhand);
        List<ItemStack[]> kinds = new ArrayList<>();
        List<ItemStack> shown = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        for (ItemStack[] cell : selected.craft().ingredients()) {
            ItemStack representative = ItemStack.EMPTY;
            for (ItemStack stack : inventory) {
                if (!stack.isEmpty() && RecipeIndex.accepts(cell, stack)) {
                    representative = stack.copyWithCount(1);
                    break;
                }
            }
            if (representative.isEmpty()) {
                representative = cell[0].copyWithCount(1);
            }
            // El mismo ingrediente repetido en varias casillas se junta en uno solo ("2/4")
            int found = -1;
            for (int i = 0; i < kinds.size(); i++) {
                if (RecipeIndex.accepts(kinds.get(i), representative) && RecipeIndex.accepts(cell, shown.get(i))) {
                    found = i;
                    break;
                }
            }
            if (found >= 0) {
                counts.set(found, counts.get(found) + 1);
            } else {
                kinds.add(cell);
                shown.add(representative);
                counts.add(1);
            }
        }
        for (int i = 0; i < kinds.size(); i++) {
            int have = 0;
            for (ItemStack stack : inventory) {
                if (!stack.isEmpty() && RecipeIndex.accepts(kinds.get(i), stack)) {
                    have += stack.getCount();
                }
            }
            needs.add(new Need(shown.get(i), counts.get(i), have));
        }
    }

    private void select(Entry entry) {
        if (selected != entry) {
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1.45F, 0.35F);
        }
        selected = entry;
        updateNeeds();
        WorkshopCamera.setPreview(entry.result());
    }

    private void craft() {
        if (selected != null && selected.canCraft()) {
            PacketDistributor.sendToServer(new CraftRequest(selected.holder().id(), hasShiftDown()));
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.5F);
        }
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // El objeto bajo el ratón (de la lista, de la cuadrícula o de los ingredientes): lo usa el visor de recetas (R / U)
    public ItemStack hoveredStack() {
        return hovered;
    }

    // ¿Se está escribiendo en el buscador? (entonces R y U son letras, no abren el visor de recetas)
    public boolean isTyping() {
        return search != null && search.isFocused();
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
        if (devMouseOn) {
            mouseX = devMouseX;
            mouseY = devMouseY;
        }
        long nowNanos = System.nanoTime();
        float dt = Mth.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0, 0.1F);
        lastFrameNanos = nowNanos;
        gridT = Mth.clamp(gridT + (gridMode ? dt : -dt) / 0.45F, 0, 1);
        introT = Math.min(1, introT + dt / 0.55F);
        updateOpen(dt);
        turnT = Math.min(1, turnT + dt / TURN_SECONDS);
        hovered = ItemStack.EMPTY;
        hoveredRow = -1;
        hoveredBig = -1;
        BookArt.resetColor();

        // El libro abierto en el centro (o abriéndose / cerrándose)
        if (openT > 0.0005F) {
            renderOpenBook(g, mouseX, mouseY, partialTick);
            return;
        }

        float ie = away();
        boolean gridShown = gridEased() > 0.97F;
        // Posición del ratón dentro del libro (deshaciendo la escala y el deslizamiento)
        float vmx = mouseX / scale - slide();
        float vmy = mouseY / scale;

        Tab hoveredTab = null;
        if (ie < 0.99F) {
            hoveredTab = renderSmallBook(g, mouseX, mouseY, vmx, vmy, partialTick);
        }

        int center = freeCenter();
        if (gridMode || gridEased() > 0.02F) {
            if (gridShown) {
                renderGrid(g, mouseX, mouseY, partialTick);
            }
            renderToggle(g, mouseX, mouseY);
            return;
        }
        renderIngredients(g, mouseX, mouseY);
        renderCraftButton(g, center - 55, height - BOTTOM_MARGIN - 34, 110, 20, mouseX, mouseY);
        if (selected != null) {
            if (ie < 0.5F && !selected.canCraft()) {
                // Le faltan materiales: lo que falta sale en rojo en los ingredientes de arriba
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.missing"), center, height - BOTTOM_MARGIN - 11, 0xFFFF8A75);
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.inspect_hint"), center, height - BOTTOM_MARGIN - 46, 0xFFFFFFFF);
            } else if (ie < 0.5F) {
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.shift_all"), center, height - BOTTOM_MARGIN - 11, 0xFFFFFFFF);
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.inspect_hint"), center, height - BOTTOM_MARGIN - 46, 0xFFFFFFFF);
            } else {
                g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.inspect_exit"), center, height - BOTTOM_MARGIN - 11, 0xFFFFFFFF);
            }
        }

        renderToggle(g, mouseX, mouseY);
        renderZoom(g, mouseX, mouseY);
        // Ayudas al pasar el ratón
        if (hoveredRow >= 0 && hoveredRow < visible.size()) {
            // El aviso sale a la derecha del libro: algunos mods le añaden cuadros enormes que taparían la lista
            int tooltipX = Math.round(smallCover()[2] + TAB_OUT + 2);
            g.renderTooltip(font, visible.get(hoveredRow).result(), tooltipX, mouseY);
        } else if (hoveredTab != null) {
            g.renderTooltip(font, Component.translatable("gui.comfysworkshop.tab." + hoveredTab.key), mouseX, mouseY);
        } else if (hoveredSwitch && ie < 0.5F) {
            g.renderTooltip(font, font.split(Component.translatable(showAll() ? "gui.comfysworkshop.show_all.on" : "gui.comfysworkshop.show_all.off"),
                    220), mouseX, mouseY);
        }
    }

    // --- El libro pequeño ----------------------------------------------------------------------------------------------

    // Las pestañas del libro pequeño: asoman por la derecha de la tapa (en píxeles de la pantalla)
    private float[] smallTabRect(int i) {
        float[] cover = smallCover();
        float[] page = smallPage();
        float out = TAB_OUT + (Tab.values()[i] == tab ? 4 : 0);
        float y = page[1] + 8 + i * 20;
        return new float[] { cover[2] - (BookArt.TAB_SIDE.w() - out), y, cover[2] + out, y + BookArt.TAB_SIDE.h() };
    }

    // Dibuja el libro pequeño: pestañas, tapa con sus adornos vivos, hoja y, encima (a escala), el contenido. Devuelve la pestaña señalada
    private Tab renderSmallBook(GuiGraphics g, int mouseX, int mouseY, float vmx, float vmy, float partialTick) {
        float[] cover = smallCover();
        float[] page = smallPage();
        float time = (System.nanoTime() % 1_000_000_000_000L) / 1.0E9F;

        // Pestañas de colores asomando por detrás de la tapa
        Tab hoveredTab = null;
        for (int i = 0; i < Tab.values().length; i++) {
            Tab t = Tab.values()[i];
            float[] r = smallTabRect(i);
            boolean over = mouseX >= r[0] + 8 && mouseX < r[2] && mouseY >= r[1] && mouseY < r[3];
            float light = over || t == tab ? 1.0F : 0.86F;
            BookArt.color(((t.color >> 16) & 255) / 255.0F * light, ((t.color >> 8) & 255) / 255.0F * light, (t.color & 255) / 255.0F * light, 1);
            BookArt.blit(g, BookArt.TAB_SIDE, r[0], r[1]);
            BookArt.resetColor();
            g.pose().pushPose();
            g.pose().translate(r[2] - 15, r[1] + 3, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.renderItem(t.icon, 0, 0);
            g.pose().popPose();
            if (over) {
                hoveredTab = t;
            }
        }

        // Sombra suave del libro sobre la mesa, la tapa de madera y la cinta que cuelga por abajo
        BookArt.fill(g, cover[0] + 3, cover[1] + 4, cover[2] + 3, cover[3] + 4, 0x55000000);
        BookArt.nine(g, BookArt.COVER, cover[0], cover[1], cover[2] - cover[0], cover[3] - cover[1]);
        renderRibbonEnd(g, page[2] - 26, page[3] - 4, 18, time);
        // La hoja (el lomo a la izquierda) con una sombrita sobre la tapa
        BookArt.fill(g, page[0] + 1, page[1] + 1, page[2] + 1, page[3] + 1, 0x40000000);
        BookArt.nine(g, BookArt.PAGE_RIGHT, page[0], page[1], page[2] - page[0], page[3] - page[1]);
        // La enredadera que sube por el lomo, las setas y la rama de la esquina
        renderVine(g, cover[0] - 1, cover[1] + 6, cover[3] - cover[1] - 18, time);
        BookArt.blit(g, BookArt.MUSHROOMS, cover[0] - 4, cover[3] - BookArt.MUSHROOMS.h() + 5);
        BookArt.blit(g, BookArt.BRANCH, cover[2] - BookArt.BRANCH.w() + 6, cover[1] - 9);
        swayLeaf(g, BookArt.LEAF_A, cover[2] - 47, cover[1] - 4, time, 0.0F);
        swayLeaf(g, BookArt.LEAF_B, cover[2] - 22, cover[1] + 15, time, 1.7F);

        // El contenido, a escala
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        g.pose().translate(slide(), 0, 0);
        renderSmallContent(g, vmx, vmy, partialTick);
        g.pose().popPose();
        return hoveredTab;
    }

    // El contenido de la hoja del libro pequeño (ya con la escala aplicada; medidas en píxeles del libro)
    private void renderSmallContent(GuiGraphics g, float mouseX, float mouseY, float partialTick) {
        int bx = bookX();
        int by = bookY();

        // El interruptor "Todo" arriba a la derecha (como el botón de la mesa de Minecraft): apagado, solo lo que puedes fabricar;
        // encendido, todas las recetas de la mesa. El título se recorta para no pisarlo
        hoveredSwitch = renderShowAllSwitch(g, switchX(), switchY(), overSwitch(mouseX, mouseY));
        int titleRoom = switchLabelX() - 6 - (bx + 12);
        g.drawString(font, font.plainSubstrByWidth(title.getString(), Math.max(20, titleRoom)), bx + 12, by + 9, INK, false);
        // Caja del buscador (tallada en la hoja)
        BookArt.nine(g, BookArt.SEARCH, bx + 14, by + 21, BOOK_WIDTH - 26, 18);
        search.setX(bx + 20);
        search.setY(by + 26);
        search.setWidth(BOOK_WIDTH - 40);
        search.render(g, (int) mouseX, (int) mouseY, partialTick);

        // Filas de recetas
        int top = listTop();
        int rows = visibleRows();
        // OJO: el recorte NO se ve afectado por la escala del libro (se da en píxeles reales de la pantalla), así que hay que
        // convertirlo: escalar y sumar el deslizamiento. Si no, el recorte empieza más abajo que las filas y las de arriba
        // desaparecen (aunque el ratón siga detectándolas)
        g.enableScissor(Math.round((bx + slide()) * scale), Math.round(top * scale),
                Math.round((bx + BOOK_WIDTH + slide()) * scale), Math.round((top + rows * ROW_HEIGHT) * scale));
        for (int i = 0; i < rows && scroll + i < visible.size(); i++) {
            Entry entry = visible.get(scroll + i);
            int ry = top + i * ROW_HEIGHT;
            int rx1 = bx + 8;
            int rx2 = bx + BOOK_WIDTH - 14;
            boolean over = mouseX >= rx1 && mouseX < rx2 && mouseY >= ry && mouseY < ry + ROW_HEIGHT;
            if (over) {
                hoveredRow = scroll + i;
                hovered = entry.result();
            }
            if (entry == selected) {
                // La elegida, siempre en dorado (si le faltan materiales, su nombre sigue en rojo)
                BookArt.nine(g, BookArt.ROW_SELECTED, rx1, ry, rx2 - rx1, ROW_HEIGHT - 1);
            } else if (over) {
                BookArt.nine(g, entry.canCraft() ? BookArt.ROW_HOVER : BookArt.ROW_MISSING, rx1, ry, rx2 - rx1, ROW_HEIGHT - 1);
            } else if (!entry.canCraft()) {
                // Le faltan materiales: fondo rojizo, como en la mesa de Minecraft
                BookArt.color(1, 1, 1, 0.55F);
                BookArt.nine(g, BookArt.ROW_MISSING, rx1, ry, rx2 - rx1, ROW_HEIGHT - 1);
                BookArt.resetColor();
            }
            g.renderItem(entry.result(), bx + 12, ry + 1);
            g.renderItemDecorations(font, entry.result(), bx + 12, ry + 1);
            if (!entry.canCraft()) {
                // El objeto, apagado (un velo de pergamino por encima; los objetos se dibujan a profundidad ~150-250)
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                g.fill(bx + 12, ry + 1, bx + 28, ry + 17, 0x88EBDDB8);
                g.pose().popPose();
            }
            g.drawString(font, font.plainSubstrByWidth(entry.name(), BOOK_WIDTH - 58), bx + 32, ry + 6,
                    entry.canCraft() ? INK : 0xFF9A5A44, false);
        }
        g.disableScissor();
        if (visible.isEmpty()) {
            Component empty = Component.translatable(!craftable.isEmpty() ? "gui.comfysworkshop.no_match"
                    : showAll() ? "gui.comfysworkshop.nothing_all" : "gui.comfysworkshop.nothing");
            int lineY = top + 8;
            for (var line : font.split(empty, BOOK_WIDTH - 32)) {
                g.drawString(font, line, bx + 16, lineY, INK_SOFT, false);
                lineY += 10;
            }
        }
        // Barra de desplazamiento: se puede arrastrar o pinchar en ella (y la rueda del ratón mueve la lista en cualquier sitio)
        if (maxScroll() > 0) {
            int trackX = barX();
            int trackH = rows * ROW_HEIGHT;
            BookArt.nine(g, BookArt.SCROLL_TRACK, trackX, top, BAR_W, trackH);
            int thumbH = thumbHeight();
            int thumbY = top + (trackH - thumbH) * scroll / maxScroll();
            boolean lit = draggingBar || overBar(mouseX, mouseY);
            BookArt.nine(g, lit ? BookArt.SCROLL_THUMB_HOVER : BookArt.SCROLL_THUMB, trackX, thumbY, BAR_W, thumbH);
        }
    }

    // --- Adornos vivos (enredadera, cinta y hojitas que se mecen con el viento) --------------------------------------------

    // Fuerza del viento ahora mismo: brisa suave con rachas de vez en cuando
    private static float wind(float time) {
        float gust = (float) (Math.sin(time * 0.37) * Math.sin(time * 0.71 + 1.3));
        return 0.55F + 0.45F * Math.max(0, gust);
    }

    // Una hojita que se mece clavada por su tallo (abajo a la izquierda de la textura)
    private void swayLeaf(GuiGraphics g, BookArt.Sprite leaf, float x, float y, float time, float phase) {
        float angle = (float) (Math.sin(time * 2.1 + phase) * 9.0 + Math.sin(time * 5.3 + phase * 2) * 3.0) * wind(time);
        g.pose().pushPose();
        g.pose().rotateAround(com.mojang.math.Axis.ZP.rotationDegrees(angle), x + 1, y + leaf.h() - 1, 0);
        BookArt.blit(g, leaf, x, y);
        g.pose().popPose();
    }

    // La enredadera que sube por el lomo (la textura se repite) con hojitas sueltas en sus puntas
    private void renderVine(GuiGraphics g, float x, float y, float length, float time) {
        BookArt.nine(g, BookArt.VINE, x, y, BookArt.VINE.w(), length);
        swayLeaf(g, BookArt.LEAF_C, x + 4, y + length - 4, time, 0.6F);
        swayLeaf(g, BookArt.LEAF_A, x + 6, y - 7, time, 2.4F);
    }

    // El final de la cinta marcapáginas, colgando por debajo del libro y meciéndose
    private void renderRibbonEnd(GuiGraphics g, float x, float y, int length, float time) {
        BookArt.Sprite s = BookArt.RIBBON;
        float sway = wind(time);
        for (int i = 0; i < length; i++) {
            float k = i / (float) length;
            float dx = (float) Math.sin(time * 1.9 + i * 0.18) * 2.2F * k * k * sway;
            int v = s.h() - length + i;
            BookArt.blit(g, s, x + Math.round(dx), y + i, s.w(), 1, 0, v, s.w(), 1);
        }
    }

    // La cinta entera: sale del pliegue de la hoja (en "top", como si viniera de entre las páginas), baja tumbada con una ondita de tela
    // y cuelga por debajo del libro meciéndose con el viento. Se dibuja fila a fila para poder ondularla
    private void renderRibbon(GuiGraphics g, float x, float top, float bottom, int below, float time) {
        BookArt.Sprite s = BookArt.RIBBON;
        int onPage = Math.round(bottom - top);
        int total = onPage + below;
        float sway = wind(time);
        float rest = (float) Math.sin(onPage * 0.11) * 1.0F;
        for (int i = 0; i < total; i++) {
            // Fila de la textura: las primeras (oscuras: sale de dentro), luego el tramo del medio repetido y al final la punta en V
            int v;
            if (i < 6) {
                v = i;
            } else if (i >= total - 8) {
                v = s.h() - (total - i);
            } else {
                v = 6 + (i - 6) % (s.h() - 14);
            }
            float dx;
            if (i < onPage) {
                dx = (float) Math.sin(i * 0.11) * 1.0F;
            } else {
                float k = (i - onPage) / (float) below;
                dx = rest + (float) Math.sin(time * 1.9 + i * 0.18) * 2.2F * k * k * sway;
            }
            BookArt.blit(g, s, x + Math.round(dx), top + i, s.w(), 1, 0, v, s.w(), 1);
        }
    }

    // --- Interruptor "Todo" ---------------------------------------------------------------------------------------------

    private static final int SWITCH_W = 22;
    private static final int SWITCH_H = 11;
    // 0 = apagado, 1 = encendido: la bolita se desliza entre los dos (no salta)
    private float switchT = -1;
    private long lastSwitchNanos = System.nanoTime();
    private boolean hoveredSwitch;

    private int switchX() {
        return bookX() + BOOK_WIDTH - 12 - SWITCH_W;
    }

    private int switchY() {
        return bookY() + 7;
    }

    private int switchLabelX() {
        return switchX() - 4 - font.width(Component.translatable("gui.comfysworkshop.show_all"));
    }

    // ¿Está el ratón (en píxeles del libro) sobre el interruptor o su texto?
    private boolean overSwitch(double vmx, double vmy) {
        return vmx >= switchLabelX() - 2 && vmx < switchX() + SWITCH_W + 2 && vmy >= switchY() - 2 && vmy < switchY() + SWITCH_H + 2;
    }

    // Dibuja el interruptor (con su rótulo a la izquierda) en x, y
    private boolean renderShowAllSwitch(GuiGraphics g, int x, int y, boolean over) {
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastSwitchNanos) / 1.0E9F, 0, 0.1F);
        lastSwitchNanos = now;
        float target = showAll() ? 1 : 0;
        switchT = switchT < 0 ? target : switchT < target ? Math.min(target, switchT + dt / 0.15F) : Math.max(target, switchT - dt / 0.15F);
        float eased = ease(switchT);
        Component label = Component.translatable("gui.comfysworkshop.show_all");
        g.drawString(font, label, x - 4 - font.width(label), y + 2, over ? 0xFF7A4A1E : INK, false);
        // El carril: hundido en el papel; verde (como las hojas) al encenderse
        int off = PARCHMENT_DARK;
        int on = 0xFF4E9A30;
        g.fill(x - 1, y - 1, x + SWITCH_W + 1, y + SWITCH_H + 1, 0xFF3A2410);
        g.fill(x, y, x + SWITCH_W, y + SWITCH_H, lerpColor(off, on, eased));
        g.fill(x, y, x + SWITCH_W, y + 1, 0x40000000);
        // La bolita: una clavija de madera con su brillo
        int knob = SWITCH_H - 2;
        int kx = x + 1 + Math.round((SWITCH_W - knob - 2) * eased);
        g.fill(kx, y + 1, kx + knob, y + 1 + knob, over ? LEATHER_LIGHT : LEATHER);
        g.fill(kx + 1, y + 2, kx + knob - 1, y + 3, 0x50FFFFFF);
        g.fill(kx + 1, y + knob, kx + knob - 1, y + knob + 1, 0x40000000);
        return over;
    }

    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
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
            BookArt.fill(g, x + 2, y + 3, x + 38, y + 39, 0x50000000);
            BookArt.nine(g, BookArt.CARD, x, y, 36, 36);
            g.renderItem(n.shown(), x + 10, y + 6);
            String count = Math.min(n.have(), 999) + "/" + n.need();
            int color = n.have() >= n.need() ? INK : 0xFFB03A2E;
            g.drawString(font, count, x + 18 - font.width(count) / 2, y + 24, color, false);
            if (mouseX >= x && mouseX < x + 36 && mouseY >= y && mouseY < y + 36) {
                tooltip = n;
            }
        }
        if (tooltip != null) {
            hovered = tooltip.shown();
            g.renderTooltip(font, tooltip.shown(), mouseX, mouseY);
        }
    }

    // El botón de fabricar: madera tallada (apagado si faltan materiales). Se dibuja y se pincha aquí mismo
    private int craftX;
    private int craftY;
    private int craftW;
    private int craftH;

    private void renderCraftButton(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
        craftX = x;
        craftY = y;
        craftW = w;
        craftH = h;
        boolean over = craftActive && overCraft(mouseX, mouseY);
        BookArt.Sprite s = !craftActive ? BookArt.BUTTON_OFF : over ? BookArt.BUTTON_HOVER : BookArt.BUTTON;
        BookArt.fill(g, x + 1, y + 2, x + w + 1, y + h + 2, 0x50000000);
        BookArt.nine(g, s, x, y, w, h);
        Component text = Component.translatable("gui.comfysworkshop.craft");
        int color = craftActive ? 0xFFFFF4DA : 0xFFB8B0A4;
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2 + (over ? 1 : 0), color, true);
    }

    private boolean overCraft(double mouseX, double mouseY) {
        return craftW > 0 && mouseX >= craftX && mouseX < craftX + craftW && mouseY >= craftY && mouseY < craftY + craftH;
    }

    // --- Libro abierto en el centro (botón del catalejo) ---------------------------------------------------------------

    // Abierto o pequeño (se guarda en la config de cada jugador, como el interruptor "Todo")
    private static boolean bigBook() {
        return com.comfyghoster.comfysworkshop.Config.BIG_BOOK.get();
    }

    private void toggleBigBook() {
        com.comfyghoster.comfysworkshop.Config.BIG_BOOK.set(!bigBook());
        com.comfyghoster.comfysworkshop.Config.BIG_BOOK.save();
        search.setFocused(false);
        int index = selected == null ? -1 : visible.indexOf(selected);
        if (index >= 0 && bigBook()) {
            // Se abre por la página donde está la receta elegida
            page = index / Math.max(1, perPage());
        } else if (index >= 0) {
            // Al cerrarlo, la lista del libro pequeño se coloca para que se vea la receta elegida
            scroll = Mth.clamp(index - visibleRows() / 2, 0, maxScroll());
        }
    }

    // Acerca la animación del libro abierto a lo elegido, con sus sonidos: al abrir, el golpe del libro, la tapa al girar y un susurro de
    // hojas; al cerrar, al revés
    private void updateOpen(float dt) {
        float target = bigBook() && !gridMode && !WorkshopCamera.isInspecting() ? 1 : 0;
        float before = openT;
        if (openT < target) {
            openT = Math.min(target, openT + dt / OPEN_SECONDS);
        } else if (openT > target) {
            openT = Math.max(target, openT - dt / CLOSE_SECONDS);
        }
        if (before == 0 && openT > 0) {
            play(SoundEvents.BOOK_PUT, 0.9F, 0.7F);
        }
        if (before < 0.40F && openT >= 0.40F) {
            play(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F);
            play(SoundEvents.AZALEA_LEAVES_STEP, 1.2F, 0.35F);
        }
        if (before > 0.86F && openT <= 0.86F) {
            play(SoundEvents.BOOK_PAGE_TURN, 0.9F, 0.9F);
        }
        if (before > 0 && openT == 0) {
            play(SoundEvents.BOOK_PUT, 1.0F, 0.6F);
        }
    }

    // Medidas del libro abierto (en píxeles de la pantalla): la tapa entera, el lomo, y las dos hojas
    private record Big(int left, int top, int right, int bottom, int spine, int pageTop, int pageBottom, int leftL, int leftR, int rightL,
            int rightR) {
        float centerY() {
            return (top + bottom) / 2.0F;
        }

        // La mitad derecha (del lomo al borde), que es lo que mide el libro cerrado
        int half() {
            return right - spine;
        }
    }

    private Big big() {
        int bookW = Math.min(width - 40, 470);
        int bookH = Math.min(height - 30, 268);
        int left = (width - bookW) / 2;
        int top = (height - bookH) / 2 + 6;
        int right = left + bookW;
        int bottom = top + bookH;
        int spine = left + bookW / 2;
        return new Big(left, top, right, bottom, spine, top + 8, bottom - 9, left + 8, spine - 1, spine + 1, right - 8);
    }

    // La cuadrícula de recetas de la hoja izquierda: huecos de 18 cada 20 píxeles
    private static final int CELL = 20;

    private int gridCols(Big b) {
        return Math.max(1, (b.leftR() - 16 - (b.leftL() + 10) + 2) / CELL);
    }

    private int gridRows(Big b) {
        return Math.max(1, (b.pageBottom() - 26 - gridY(b) + 2) / CELL);
    }

    private int gridX(Big b) {
        int room = b.leftR() - 16 - (b.leftL() + 10);
        return b.leftL() + 10 + (room - (gridCols(b) * CELL - 2)) / 2;
    }

    private int gridY(Big b) {
        return b.pageTop() + 32;
    }

    private int perPage() {
        Big b = big();
        return gridCols(b) * gridRows(b);
    }

    private int pageCount() {
        int per = Math.max(1, perPage());
        return Math.max(1, (visible.size() + per - 1) / per);
    }

    // Pasa de página (con su animación y su sonido)
    private void turnPage(int dir) {
        int next = Mth.clamp(page + dir, 0, pageCount() - 1);
        if (next == page) {
            return;
        }
        turnFrom = turnT < 1 ? shownPage() : page;
        page = next;
        turnDir = dir;
        turnT = 0;
        play(SoundEvents.BOOK_PAGE_TURN, 0.95F + (float) Math.random() * 0.15F, 1.0F);
    }

    // La página de recetas que se ve en la hoja izquierda ahora mismo: mientras se pasa la hoja, la de antes sigue a la vista hasta que
    // la hoja la tapa (hacia delante, cuando ya ha caído casi del todo; hacia atrás, en cuanto la hoja aparece encima)
    private int shownPage() {
        if (turnT >= 1) {
            return page;
        }
        boolean old = turnDir > 0 ? turnT < 0.80F : turnT < 0.12F;
        return old ? turnFrom : page;
    }

    // Todo el libro abierto: el fondo oscurecido, la animación de abrirse y, ya abierto, sus dos hojas
    private void renderOpenBook(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Big b = big();
        float t = openT;
        float time = (System.nanoTime() % 1_000_000_000_000L) / 1.0E9F;
        // La mesa de detrás se oscurece (más por los bordes, como una viñeta)
        float dim = ease(seg(t, 0, 0.5F));
        g.fill(0, 0, width, height, (Math.round(dim * 0xA8) << 24) | 0x0A0806);
        g.fillGradient(0, 0, width, height / 3, (Math.round(dim * 0x60) << 24), 0);
        g.fillGradient(0, height * 2 / 3, width, height, 0, (Math.round(dim * 0x70) << 24));
        renderDriftingLeaves(g, time, dim);
        if (t < 0.86F) {
            renderTransition(g, b, t, time);
            return;
        }
        renderBig(g, b, mouseX, mouseY, partialTick, seg(t, 0.86F, 1.0F), time);
    }

    // Unas hojitas que cruzan la pantalla con el viento, detrás del libro
    private void renderDriftingLeaves(GuiGraphics g, float time, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        BookArt.Sprite[] kinds = { BookArt.LEAF_A, BookArt.LEAF_B, BookArt.LEAF_C, BookArt.LEAF_A };
        for (int i = 0; i < kinds.length; i++) {
            float speed = 0.045F + i * 0.012F;
            float p = (time * speed + i * 0.27F) % 1.0F;
            float x = -20 + p * (width + 40);
            float y = height * (0.15F + 0.22F * i) + (float) Math.sin(time * 1.1 + i * 2) * 14 + p * 30;
            float spin = time * (40 + i * 15) + i * 90;
            g.pose().pushPose();
            g.pose().rotateAround(com.mojang.math.Axis.ZP.rotationDegrees(spin), x + kinds[i].w() / 2.0F, y + kinds[i].h() / 2.0F, 0);
            BookArt.color(0.75F, 0.75F, 0.7F, alpha * 0.7F);
            BookArt.blit(g, kinds[i], x, y);
            BookArt.resetColor();
            g.pose().popPose();
        }
    }

    // La mitad derecha del libro (tabla de madera y hoja derecha), desplazada dx; o en un rectángulo cualquiera (con sus márgenes)
    private void drawRightHalf(GuiGraphics g, float l, float t, float r, float bt, float insetL, float insetT, float insetR, float insetB) {
        BookArt.nine(g, BookArt.COVER, l, t, r - l, bt - t);
        BookArt.fill(g, l + insetL + 1, t + insetT + 1, r - insetR + 1, bt - insetB + 1, 0x40000000);
        BookArt.nine(g, BookArt.PAGE_RIGHT, l + insetL, t + insetT, r - l - insetL - insetR, bt - t - insetT - insetB);
    }

    private void drawLeftHalf(GuiGraphics g, Big b, float dx) {
        BookArt.nine(g, BookArt.COVER, b.left() + dx, b.top(), b.spine() + 1 - b.left(), b.bottom() - b.top());
        BookArt.fill(g, b.leftL() + dx + 1, b.pageTop() + 1, b.leftR() + dx + 1, b.pageBottom() + 1, 0x40000000);
        BookArt.nine(g, BookArt.PAGE_LEFT, b.leftL() + dx, b.pageTop(), b.leftR() - b.leftL(), b.pageBottom() - b.pageTop());
    }

    // La tapa de fuera (el libro cerrado): madera clara tallada con el medallón del árbol en el centro, y la misma vida que el libro
    // pequeño: la enredadera por el lomo, la rama en la esquina y las setas abajo (quietas: esta tapa puede estar girando en 3D)
    private void drawFrontCover(GuiGraphics g, float l, float t, float r, float bt) {
        BookArt.nine(g, BookArt.COVER_FRONT, l, t, r - l, bt - t);
        BookArt.blit(g, BookArt.EMBLEM, Math.round((l + r) / 2 - BookArt.EMBLEM.w() / 2.0F), Math.round((t + bt) / 2 - BookArt.EMBLEM.h() / 2.0F));
        BookArt.nine(g, BookArt.VINE, l - 1, t + 6, BookArt.VINE.w(), Math.max(10, bt - t - 18));
        BookArt.blit(g, BookArt.BRANCH, r - BookArt.BRANCH.w() + 6, t - 9);
        BookArt.blit(g, BookArt.MUSHROOMS, l - 4, bt - BookArt.MUSHROOMS.h() + 5);
    }

    // La animación de abrir (y, al revés, de cerrar):
    // 1) el libro pequeño se desliza al centro, crece y se le cierra encima la tapa (el libro cerrado, con su medallón)
    // 2) la tapa gira sobre el lomo (en 3D, con perspectiva) y, al pasar de canto, enseña la hoja izquierda, mientras el libro se recentra
    private void renderTransition(GuiGraphics g, Big b, float t, float time) {
        float slideIn = ease(seg(t, 0, 0.40F));
        float open = ease(seg(t, 0.40F, 0.86F));
        int half = b.half();
        float closedL = width / 2.0F - half / 2.0F;
        // Lo que mide la mitad derecha del libro abierto: la tabla empieza 1 píxel antes del lomo
        float bigL = b.spine() - 1;
        if (t < 0.40F) {
            float[] s = smallCover();
            float l =Mth.lerp(slideIn, s[0], closedL);
            float tp = Mth.lerp(slideIn, s[1], b.top());
            float r = Mth.lerp(slideIn, s[2], closedL + half + 1);
            float bt = Mth.lerp(slideIn, s[3], b.bottom());
            BookArt.fill(g, l + 4, tp + 5, r + 4, bt + 5, 0x60000000);
            drawRightHalf(g, l, tp, r, bt, Mth.lerp(slideIn, COVER_SPINE, b.rightL() - bigL), Mth.lerp(slideIn, COVER_EDGE, b.pageTop() - b.top()),
                    Mth.lerp(slideIn, COVER_EDGE, b.right() - b.rightR()), Mth.lerp(slideIn, COVER_EDGE + 1, b.bottom() - b.pageBottom()));
            // La tapa se cierra encima (aparece con un fundido)
            float front = seg(slideIn, 0.35F, 1.0F);
            if (front > 0) {
                BookArt.color(1, 1, 1, front);
                drawFrontCover(g, l, tp, r, bt);
                BookArt.resetColor();
            }
            return;
        }
        float spineX = Mth.lerp(open, closedL + 1, b.spine());
        float dx = spineX - b.spine();
        float cy = b.centerY();
        float angle = open * 180.0F;
        float depth = half * 4.2F;
        float lift = (float) Math.sin(Math.toRadians(angle));
        // Sombras en el suelo y la mitad derecha (quieta sobre el suelo)
        BookArt.fill(g, bigL + dx + 4, b.top() + 5, b.right() + dx + 4, b.bottom() + 5, 0x60000000);
        drawRightHalf(g, bigL + dx, b.top(), b.right() + dx, b.bottom(), b.rightL() - bigL, b.pageTop() - b.top(), b.right() - b.rightR(),
                b.bottom() - b.pageBottom());
        // La sombra que hace la tapa levantada sobre la hoja derecha (junto al lomo)
        if (angle < 90) {
            float reach = half * (float) Math.cos(Math.toRadians(angle)) * 1.1F;
            BookArt.fillHorizontal(g, spineX, b.pageTop(), spineX + reach, b.pageBottom(), (Math.round(lift * 90) << 24), 0);
        }
        if (angle < 90) {
            // La tapa de fuera, levantándose desde la derecha
            BookArt.warp(spineX, cy, angle, depth, false);
            float shade = 0.62F + 0.38F * (float) Math.cos(Math.toRadians(angle));
            BookArt.color(shade, shade, shade, 1);
            drawFrontCover(g, bigL + dx, b.top(), b.right() + dx, b.bottom());
        } else {
            // Ya pasó de canto: se ve por dentro (la tabla izquierda con su hoja) bajando hacia la izquierda
            BookArt.warp(spineX, cy, angle, depth, true);
            float shade = 0.62F + 0.38F * (float) -Math.cos(Math.toRadians(angle));
            BookArt.color(shade, shade, shade, 1);
            drawLeftHalf(g, b, dx);
        }
        BookArt.unwarp();
        BookArt.resetColor();
    }

    // El libro abierto del todo. "reveal" (0 a 1): justo al abrirse, el contenido va apareciendo fila a fila
    private void renderBig(GuiGraphics g, Big b, int mouseX, int mouseY, float partialTick, float reveal, float time) {
        // Pestañas de categorías asomando por arriba de la tabla izquierda (detrás de la tapa)
        Tab hoveredTab = renderBigTabs(g, b, mouseX, mouseY);
        boolean overClose = renderCloseTab(g, b, mouseX, mouseY);
        // Las dos tablas de madera, el lomo y las hojas
        BookArt.fill(g, b.left() + 4, b.top() + 5, b.right() + 4, b.bottom() + 5, 0x60000000);
        drawLeftHalf(g, b, 0);
        drawRightHalf(g, b.spine() - 1, b.top(), b.right(), b.bottom(), b.rightL() - b.spine() + 1, b.pageTop() - b.top(), b.right() - b.rightR(),
                b.bottom() - b.pageBottom());
        BookArt.nine(g, BookArt.SPINE, b.spine() - BookArt.SPINE.w() / 2.0F, b.top() + 2, BookArt.SPINE.w(), b.pageTop() - b.top() - 1);
        BookArt.nine(g, BookArt.SPINE, b.spine() - BookArt.SPINE.w() / 2.0F, b.pageBottom() + 1, BookArt.SPINE.w(), b.bottom() - b.pageBottom() - 3);
        BookArt.fill(g, b.spine() - 1, b.pageTop(), b.spine() + 1, b.pageBottom(), 0x90201208);
        // Adornos vivos: enredadera por el borde izquierdo, setas abajo, rama en la esquina, la cinta... (aparecen con el contenido)
        BookArt.color(1, 1, 1, reveal);
        renderVine(g, b.left() - 2, b.top() + 8, Math.min(140, (b.bottom() - b.top()) * 0.6F), time);
        BookArt.color(1, 1, 1, reveal);
        BookArt.blit(g, BookArt.MUSHROOMS, b.left() - 5, b.bottom() - BookArt.MUSHROOMS.h() + 5);
        BookArt.blit(g, BookArt.BRANCH, b.right() - BookArt.BRANCH.w() + 7, b.top() - 10);
        swayLeaf(g, BookArt.LEAF_A, b.right() - 48, b.top() - 5, time, 0.3F);
        swayLeaf(g, BookArt.LEAF_B, b.right() - 3, b.top() + 18, time, 1.1F);
        swayLeaf(g, BookArt.LEAF_C, b.left() + 26, b.bottom() - 14, time, 2.2F);
        BookArt.resetColor();
        // La cinta marcapáginas, metida en el pliegue de la hoja derecha (algo en sombra) y colgando por abajo
        BookArt.color(0.9F, 0.9F, 0.9F, 1);
        renderRibbon(g, b.spine() + 3, b.pageTop() + (b.pageBottom() - b.pageTop()) * 0.58F, b.pageBottom() + 2, 16, time);
        BookArt.resetColor();

        // Las dos hojas
        renderLeftPage(g, b, mouseX, mouseY, partialTick, reveal);
        renderRightPage(g, b, mouseX, mouseY, time, reveal);
        // La hoja que se está pasando (por encima de todo)
        renderTurningSheet(g, b);

        // Ayudas al pasar el ratón
        if (turnT >= 1 && reveal >= 1) {
            if (hoveredBig >= 0 && hoveredBig < visible.size()) {
                g.renderTooltip(font, visible.get(hoveredBig).result(), mouseX, mouseY);
            } else if (!hovered.isEmpty()) {
                g.renderTooltip(font, hovered, mouseX, mouseY);
            } else if (hoveredTab != null) {
                g.renderTooltip(font, Component.translatable("gui.comfysworkshop.tab." + hoveredTab.key), mouseX, mouseY);
            } else if (overClose) {
                g.renderTooltip(font, Component.translatable("gui.comfysworkshop.book_smaller"), mouseX, mouseY);
            } else if (hoveredSwitch) {
                g.renderTooltip(font, font.split(Component.translatable(showAll() ? "gui.comfysworkshop.show_all.on" : "gui.comfysworkshop.show_all.off"),
                        220), mouseX, mouseY);
            } else if (hoveredArrow != 0) {
                g.renderTooltip(font, Component.translatable(hoveredArrow < 0 ? "gui.comfysworkshop.prev_page" : "gui.comfysworkshop.next_page"),
                        mouseX, mouseY);
            }
        }
    }

    // Las pestañas de arriba (las mismas categorías que en el libro pequeño)
    private float[] bigTabRect(Big b, int i) {
        float x = b.leftL() + 14 + i * 25;
        float rise = Tab.values()[i] == tab ? 4 : 0;
        return new float[] { x, b.top() - 13 - rise, x + BookArt.TAB_TOP.w(), b.top() - 13 - rise + BookArt.TAB_TOP.h() };
    }

    private Tab renderBigTabs(GuiGraphics g, Big b, int mouseX, int mouseY) {
        Tab over = null;
        for (int i = 0; i < Tab.values().length; i++) {
            Tab t = Tab.values()[i];
            float[] r = bigTabRect(b, i);
            boolean hover = mouseX >= r[0] && mouseX < r[2] && mouseY >= r[1] && mouseY < b.top();
            float light = hover || t == tab ? 1.0F : 0.84F;
            BookArt.color(((t.color >> 16) & 255) / 255.0F * light, ((t.color >> 8) & 255) / 255.0F * light, (t.color & 255) / 255.0F * light, 1);
            BookArt.blit(g, BookArt.TAB_TOP, r[0], r[1]);
            BookArt.resetColor();
            g.pose().pushPose();
            g.pose().translate(r[0] + 5, r[1] + 3, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.renderItem(t.icon, 0, 0);
            g.pose().popPose();
            if (hover) {
                over = t;
            }
        }
        return over;
    }

    // La pestaña de cerrar el libro (arriba, en la tabla derecha): el catalejo con un "-"
    private float[] closeTabRect(Big b) {
        float x = b.spine() + 16;
        return new float[] { x, b.top() - 13, x + BookArt.TAB_TOP.w(), b.top() };
    }

    private boolean renderCloseTab(GuiGraphics g, Big b, int mouseX, int mouseY) {
        float[] r = closeTabRect(b);
        boolean over = mouseX >= r[0] && mouseX < r[2] && mouseY >= r[1] && mouseY < r[3];
        float rise = over ? 2 : 0;
        float light = over ? 1.0F : 0.85F;
        BookArt.color(0.55F * light, 0.78F * light, 0.42F * light, 1);
        BookArt.blit(g, BookArt.TAB_TOP, r[0], r[1] - rise);
        BookArt.resetColor();
        g.pose().pushPose();
        g.pose().translate(r[0] + 5, r[1] + 3 - rise, 0);
        g.pose().scale(0.75F, 0.75F, 1);
        g.renderItem(new ItemStack(Items.SPYGLASS), 0, 0);
        g.pose().popPose();
        return over;
    }

    private int hoveredArrow;

    // Hoja izquierda: buscador, interruptor "Todo" y la cuadrícula de recetas con sus páginas
    private void renderLeftPage(GuiGraphics g, Big b, int mouseX, int mouseY, float partialTick, float reveal) {
        int lx = b.leftL() + 10;
        int rx = b.leftR() - 16;
        int top = b.pageTop();
        // Buscador y, a su derecha, el interruptor "Todo"
        int swX = rx - SWITCH_W;
        int swY = top + 9;
        Component label = Component.translatable("gui.comfysworkshop.show_all");
        int searchW = swX - 10 - font.width(label) - lx;
        BookArt.nine(g, BookArt.SEARCH, lx, top + 6, searchW, 16);
        search.setX(lx + 5);
        search.setY(top + 10);
        search.setWidth(searchW - 9);
        search.render(g, mouseX, mouseY, partialTick);
        boolean overSw = mouseX >= swX - 6 - font.width(label) && mouseX < swX + SWITCH_W + 2 && mouseY >= swY - 2 && mouseY < swY + SWITCH_H + 2;
        hoveredSwitch = renderShowAllSwitch(g, swX, swY, overSw);
        // Una raya de tinta con una hojita en medio
        int lineY = top + 26;
        g.fill(lx + 4, lineY, rx - 4, lineY + 1, 0x60705030);
        BookArt.blit(g, BookArt.LEAF_B, (lx + rx) / 2.0F - 4, lineY - 6);

        // La cuadrícula
        int cols = gridCols(b);
        int rows = gridRows(b);
        int gx = gridX(b);
        int gy = gridY(b);
        int per = cols * rows;
        int first = shownPage() * per;
        boolean turning = turnT < 1;
        for (int i = 0; i < per; i++) {
            int col = i % cols;
            int row = i / cols;
            int x = gx + col * CELL;
            int y = gy + row * CELL;
            BookArt.blit(g, BookArt.SLOT, x, y);
            int index = first + i;
            if (index >= visible.size()) {
                continue;
            }
            Entry entry = visible.get(index);
            if (!entry.canCraft()) {
                g.fill(x + 1, y + 1, x + 17, y + 17, 0x38C04030);
            }
            g.renderItem(entry.result(), x + 1, y + 1);
            g.renderItemDecorations(font, entry.result(), x + 1, y + 1);
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            if (!entry.canCraft()) {
                g.fill(x + 1, y + 1, x + 17, y + 17, 0x66EBDDB8);
            }
            boolean over = !turning && mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
            if (over) {
                g.fill(x + 1, y + 1, x + 17, y + 17, 0x60FFFFFF);
                hoveredBig = index;
                hovered = entry.result();
            }
            if (entry == selected) {
                BookArt.blit(g, BookArt.SLOT_SELECTED, x - 2, y - 2);
            }
            // Recién abierto: las filas van apareciendo una tras otra (un velo del color del papel las va descubriendo)
            float rowFade = ease(reveal * 1.6F - row * 0.08F);
            if (rowFade < 1) {
                g.fill(x - 2, y - 2, x + 20, y + 20, (Math.round((1 - rowFade) * 255) << 24) | PAPER);
            }
            g.pose().popPose();
        }
        if (visible.isEmpty()) {
            Component empty = Component.translatable(!craftable.isEmpty() ? "gui.comfysworkshop.no_match"
                    : showAll() ? "gui.comfysworkshop.nothing_all" : "gui.comfysworkshop.nothing");
            int ly = gy + 10;
            for (var line : font.split(empty, rx - lx - 10)) {
                g.drawString(font, line, lx + 6, ly, INK_SOFT, false);
                ly += 10;
            }
        }
        // Al pie: las flechas de página y el número
        hoveredArrow = 0;
        int footY = b.pageBottom() - 19;
        int cx = (lx + rx) / 2;
        String number = (shownPage() + 1) + " / " + pageCount();
        g.drawString(font, number, cx - font.width(number) / 2, footY + 3, INK, false);
        for (int dir = -1; dir <= 1; dir += 2) {
            float ax = dir < 0 ? cx - 44 - BookArt.ARROW.w() : cx + 44;
            boolean enabled = dir < 0 ? page > 0 : page < pageCount() - 1;
            boolean over = enabled && mouseX >= ax - 3 && mouseX < ax + BookArt.ARROW.w() + 3 && mouseY >= footY - 2 && mouseY < footY + 15;
            if (over) {
                hoveredArrow = dir;
            }
            BookArt.Sprite s = over ? BookArt.ARROW_HOVER : BookArt.ARROW;
            if (!enabled) {
                BookArt.color(1, 1, 1, 0.3F);
            }
            float nudge = over ? dir : 0;
            if (dir < 0) {
                BookArt.blitFlipped(g, s, ax + nudge, footY);
            } else {
                BookArt.blit(g, s, ax + nudge, footY);
            }
            BookArt.resetColor();
        }
    }

    // Dónde están las flechas de página (para los clics)
    private int arrowAt(Big b, double mouseX, double mouseY) {
        int lx = b.leftL() + 10;
        int rx = b.leftR() - 16;
        int footY = b.pageBottom() - 19;
        int cx = (lx + rx) / 2;
        for (int dir = -1; dir <= 1; dir += 2) {
            float ax = dir < 0 ? cx - 44 - BookArt.ARROW.w() : cx + 44;
            if (mouseX >= ax - 3 && mouseX < ax + BookArt.ARROW.w() + 3 && mouseY >= footY - 2 && mouseY < footY + 15) {
                return dir;
            }
        }
        return 0;
    }

    // Hoja derecha: la receta elegida (nombre en una placa tallada, cuadrícula de 3x3, el objeto en 3D, los ingredientes que tienes y
    // el botón de fabricar)
    private void renderRightPage(GuiGraphics g, Big b, int mouseX, int mouseY, float time, float reveal) {
        int lx = b.rightL() + 16;
        int rx = b.rightR() - 10;
        int cx = (lx + rx) / 2;
        int top = b.pageTop();
        craftW = 0;
        if (selected == null) {
            int y = top + (b.pageBottom() - top) / 2 - 20;
            BookArt.blit(g, BookArt.LEAF_A, cx - 5, y - 16);
            for (var line : font.split(Component.translatable("gui.comfysworkshop.pick"), rx - lx - 20)) {
                g.drawString(font, line, cx - font.width(line) / 2, y, INK_SOFT, false);
                y += 11;
            }
            return;
        }
        float fade = ease(reveal * 1.4F);
        // La placa con el nombre
        String name = font.plainSubstrByWidth(selected.name(), rx - lx - 24);
        int plaqueW = Math.max(60, font.width(name) + 24);
        BookArt.fill(g, cx - plaqueW / 2.0F + 1, top + 7, cx + plaqueW / 2.0F + 1, top + 23, 0x40000000);
        BookArt.nine(g, BookArt.PLAQUE, cx - plaqueW / 2.0F, top + 6, plaqueW, 16);
        g.drawString(font, name, cx - font.width(name) / 2, top + 10, 0xFFFFF1D2, true);

        // La cuadrícula de 3x3 (los ingredientes con varias opciones van cambiando de objeto cada segundo)
        int gridW = 3 * CELL - 2;
        int gx = cx - gridW / 2 - 30;
        int gy = top + 30;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int x = gx + col * CELL;
                int y = gy + row * CELL;
                BookArt.blit(g, BookArt.SLOT, x, y);
                ItemStack[] options = selected.craft().cells()[row * 3 + col];
                if (options.length == 0) {
                    continue;
                }
                ItemStack shown = options[(int) ((net.minecraft.Util.getMillis() / 1000L) % options.length)];
                g.renderItem(shown, x + 1, y + 1);
                if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                    hovered = shown;
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 300);
                    g.fill(x + 1, y + 1, x + 17, y + 17, 0x60FFFFFF);
                    g.pose().popPose();
                }
            }
        }
        // Una flecha tallada y el objeto que sale, en 3D, girando despacio sobre su hueco
        BookArt.blit(g, BookArt.ARROW, gx + gridW + 7, gy + gridW / 2.0F - 6);
        float ox = gx + gridW + 46;
        float oy = gy + gridW / 2.0F;
        BookArt.blit(g, BookArt.SLOT_SELECTED, ox - 11, oy - 11);
        float bob = (float) Math.sin(time * 2.0) * 1.2F;
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        Item3D.gui(g, selected.result(), ox, oy - 1 + bob, 26 * Math.max(0.2F, fade), time * 40.0F, -14.0F);
        g.pose().popPose();
        if (selected.result().getCount() > 1) {
            String count = "x" + selected.result().getCount();
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.drawString(font, count, Math.round(ox + 12 - font.width(count) / 2.0F), Math.round(oy + 9), INK, false);
            g.pose().popPose();
        }
        if (Math.hypot(mouseX - ox, mouseY - oy) < 12) {
            hovered = selected.result();
        }

        // Los ingredientes: lo que tienes / lo que hace falta (en rojo si no llega)
        int needTop = gy + gridW + 10;
        int buttonY = b.pageBottom() - 36;
        g.fill(lx + 4, needTop - 4, rx - 4, needTop - 3, 0x60705030);
        int rowsFit = Math.max(1, (buttonY - 4 - needTop) / 19);
        boolean twoCols = needs.size() > rowsFit;
        int colW = twoCols ? (rx - lx) / 2 : rx - lx;
        for (int i = 0; i < needs.size(); i++) {
            int col = twoCols ? i / rowsFit : 0;
            int row = twoCols ? i % rowsFit : i;
            if (col > 1 || row >= rowsFit) {
                break;
            }
            Need n = needs.get(i);
            int x = lx + col * colW;
            int y = needTop + row * 19;
            BookArt.blit(g, BookArt.SLOT, x, y);
            g.renderItem(n.shown(), x + 1, y + 1);
            String count = Math.min(n.have(), 999) + "/" + n.need();
            boolean enough = n.have() >= n.need();
            g.drawString(font, count, x + 22, y + 5, enough ? INK_GREEN : INK_RED, false);
            int nameX = x + 26 + font.width(count);
            int room = x + colW - 4 - nameX;
            if (room > 12) {
                g.drawString(font, font.plainSubstrByWidth(n.shown().getHoverName().getString(), room), nameX, y + 5, INK_SOFT, false);
            }
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                hovered = n.shown();
            }
        }

        // El botón de fabricar y, debajo, la ayuda (o qué falta)
        renderCraftButton(g, cx - 46, buttonY, 92, 18, mouseX, mouseY);
        Component hint = Component.translatable(selected.canCraft() ? "gui.comfysworkshop.shift_all" : "gui.comfysworkshop.missing_short");
        g.pose().pushPose();
        g.pose().translate(cx, buttonY + 22, 0);
        g.pose().scale(0.75F, 0.75F, 1);
        g.drawString(font, hint, -font.width(hint) / 2, 0, selected.canCraft() ? INK_SOFT : INK_RED, false);
        g.pose().popPose();
    }

    // La hoja que se pasa: gira sobre el lomo en 3D. Hacia delante sale de la derecha y cae a la izquierda (al revés hacia atrás).
    // Aparece con un fundido sobre su hoja, se levanta (más oscura cuanto más de canto, con su sombra sobre el papel y el canto marcado)
    // y, al caer, se funde con la hoja de abajo, que ya enseña las recetas de la página nueva (ver shownPage)
    private void renderTurningSheet(GuiGraphics g, Big b) {
        if (turnT >= 1) {
            return;
        }
        float k = ease(turnT);
        float angle = turnDir > 0 ? k * 180.0F : 180.0F - k * 180.0F;
        float cos = (float) Math.cos(Math.toRadians(angle));
        float lift = (float) Math.sin(Math.toRadians(angle));
        float cy = b.centerY();
        float depth = b.half() * 3.6F;
        float sheetAlpha = seg(turnT, 0, 0.12F) * (1 - seg(turnT, 0.82F, 1.0F));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        // La sombra que hace la hoja levantada sobre el papel de debajo
        float reach = b.half() * Math.abs(cos) * 1.15F;
        int shadow = Math.round(lift * 110 * sheetAlpha) << 24;
        if (angle < 90) {
            BookArt.fillHorizontal(g, b.spine(), b.pageTop(), b.spine() + reach, b.pageBottom(), shadow, 0);
        } else {
            BookArt.fillHorizontal(g, b.spine() - reach, b.pageTop(), b.spine(), b.pageBottom(), 0, shadow);
        }
        boolean front = angle < 90;
        BookArt.warp(b.spine(), cy, angle, depth, !front);
        float shade = 0.58F + 0.42F * Math.abs(cos);
        BookArt.color(shade, shade, shade * 0.97F, sheetAlpha);
        if (front) {
            BookArt.nine(g, BookArt.PAGE_RIGHT, b.rightL(), b.pageTop(), b.rightR() - b.rightL(), b.pageBottom() - b.pageTop());
            // El canto de la hoja (el borde que va por delante), más oscuro
            BookArt.fill(g, b.rightR() - 2, b.pageTop(), b.rightR(), b.pageBottom(), 0x70503418);
        } else {
            BookArt.nine(g, BookArt.PAGE_LEFT, b.leftL(), b.pageTop(), b.leftR() - b.leftL(), b.pageBottom() - b.pageTop());
            BookArt.fill(g, b.leftL(), b.pageTop(), b.leftL() + 2, b.pageBottom(), 0x70503418);
        }
        BookArt.unwarp();
        BookArt.resetColor();
        g.pose().popPose();
    }

    // --- Botón del catalejo (libro abierto) -------------------------------------------------------------------------------

    // El botón va debajo del de crafteo libre, con el mismo aspecto
    private static final int ZOOM_Y = 12 + 24 + 6;

    private boolean overZoom(double mouseX, double mouseY) {
        return mouseX >= toggleX() && mouseX < toggleX() + TOGGLE_SIZE && mouseY >= ZOOM_Y && mouseY < ZOOM_Y + TOGGLE_SIZE;
    }

    private void renderZoom(GuiGraphics g, int mouseX, int mouseY) {
        if (WorkshopCamera.isInspecting() || gridMode) {
            return;
        }
        int x = toggleX();
        boolean over = overZoom(mouseX, mouseY);
        BookArt.fill(g, x + 1, ZOOM_Y + 2, x + TOGGLE_SIZE + 1, ZOOM_Y + TOGGLE_SIZE + 2, 0x50000000);
        BookArt.nine(g, over ? BookArt.BUTTON_HOVER : BookArt.BUTTON, x, ZOOM_Y, TOGGLE_SIZE, TOGGLE_SIZE);
        g.renderItem(new ItemStack(Items.SPYGLASS), x + 4, ZOOM_Y + 4);
        // Un "+" (abrir el libro) en la esquina, por encima del objeto (que se dibuja a profundidad ~150-250)
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        int sx = x + TOGGLE_SIZE - 9;
        int sy = ZOOM_Y + TOGGLE_SIZE - 9;
        g.fill(sx - 1, sy - 1, sx + 8, sy + 8, 0xFF2B1A0B);
        g.fill(sx, sy, sx + 7, sy + 7, 0xFF3C8527);
        g.fill(sx + 1, sy + 3, sx + 6, sy + 4, 0xFFF4EAD0);
        g.fill(sx + 3, sy + 1, sx + 4, sy + 6, 0xFFF4EAD0);
        g.pose().popPose();
        if (over) {
            g.renderTooltip(font, Component.translatable("gui.comfysworkshop.book_bigger"), mouseX, mouseY);
        }
    }

    // --- Barra de desplazamiento ------------------------------------------------------------------------------------

    private static final int BAR_W = 6;
    // ¿Se está arrastrando la barra? (desde que se pincha en ella hasta que se suelta el botón)
    private boolean draggingBar;

    private int barX() {
        return bookX() + BOOK_WIDTH - 11;
    }

    private int thumbHeight() {
        int trackH = visibleRows() * ROW_HEIGHT;
        return Math.max(14, trackH * visibleRows() / Math.max(1, visible.size()));
    }

    // ¿Está el ratón (en píxeles del libro) sobre la barra? Se deja un margen a los lados para que sea fácil acertar
    private boolean overBar(double vmx, double vmy) {
        int top = listTop();
        return maxScroll() > 0 && vmx >= barX() - 3 && vmx < barX() + BAR_W + 3 && vmy >= top && vmy < top + visibleRows() * ROW_HEIGHT;
    }

    // Pone la lista según la altura del ratón sobre la barra (el centro del tirador va donde está el ratón)
    private void scrollToMouse(double vmy) {
        int trackH = visibleRows() * ROW_HEIGHT;
        int thumbH = thumbHeight();
        double k = (vmy - listTop() - thumbH / 2.0) / Math.max(1, trackH - thumbH);
        scroll = Mth.clamp((int) Math.round(k * maxScroll()), 0, maxScroll());
    }

    // --- Crafteo libre ----------------------------------------------------------------------------------------------

    // El botón de arriba (a la derecha del libro): pasa al crafteo libre y, estando en él, vuelve a desplegar las recetas
    private int toggleX() {
        // En el crafteo libre (sin libro) el botón se queda a la izquierda del panel, sin taparlo
        int beside = coverRightRest() + TAB_OUT + 10;
        return gridMode ? Math.min(beside, width / 2 - 104 - TOGGLE_SIZE - 8) : beside;
    }

    private static final int TOGGLE_Y = 12;
    private static final int TOGGLE_SIZE = 24;

    private boolean overToggle(double mouseX, double mouseY) {
        return mouseX >= toggleX() && mouseX < toggleX() + TOGGLE_SIZE && mouseY >= TOGGLE_Y && mouseY < TOGGLE_Y + TOGGLE_SIZE;
    }

    private void renderToggle(GuiGraphics g, int mouseX, int mouseY) {
        if (WorkshopCamera.isInspecting()) {
            return;
        }
        int x = toggleX();
        boolean over = overToggle(mouseX, mouseY);
        BookArt.fill(g, x + 1, TOGGLE_Y + 2, x + TOGGLE_SIZE + 1, TOGGLE_Y + TOGGLE_SIZE + 2, 0x50000000);
        BookArt.nine(g, over ? BookArt.BUTTON_HOVER : BookArt.BUTTON, x, TOGGLE_Y, TOGGLE_SIZE, TOGGLE_SIZE);
        g.renderItem(new ItemStack(gridMode ? Items.WRITABLE_BOOK : Items.CRAFTING_TABLE), x + 4, TOGGLE_Y + 4);
        if (over) {
            g.renderTooltip(font, Component.translatable(gridMode ? "gui.comfysworkshop.grid_close" : "gui.comfysworkshop.grid_open"), mouseX, mouseY);
        }
    }

    // --- Solo para las pruebas de desarrollo (DevBookTest) --------------------------------------------------------------

    // Pincha en la barra (a esa altura de 0 a 1) y la arrastra hasta otra, como con el ratón (sin soltar, para que se vea agarrada)
    void devDragBar(float from, float to) {
        double x = (barX() + BAR_W / 2.0 + slide()) * scale;
        double h = visibleRows() * ROW_HEIGHT;
        double y0 = (listTop() + h * from) * scale;
        double y1 = (listTop() + h * to) * scale;
        mouseClicked(x, y0, 0);
        mouseDragged(x, y1, 0, 0, y1 - y0);
    }

    void devReleaseBar() {
        mouseReleased(0, 0, 0);
    }

    // Pulsa el catalejo (abre el libro en el centro / lo cierra con la pestaña de arriba)
    void devZoom() {
        if (openT > 0.5F) {
            float[] r = closeTabRect(big());
            mouseClicked((r[0] + r[2]) / 2, (r[1] + r[3]) / 2, 0);
        } else {
            mouseClicked(toggleX() + TOGGLE_SIZE / 2.0, ZOOM_Y + TOGGLE_SIZE / 2.0, 0);
        }
    }

    // Cierra el libro abierto con Esc
    void devEscape() {
        keyPressed(256, 0, 0);
    }

    // Pasa una página (como con la flecha)
    void devTurn(int dir) {
        Big b = big();
        int lx = b.leftL() + 10;
        int rx = b.leftR() - 16;
        int cx = (lx + rx) / 2;
        float ax = dir < 0 ? cx - 44 - BookArt.ARROW.w() / 2.0F : cx + 44 + BookArt.ARROW.w() / 2.0F;
        mouseClicked(ax, b.pageBottom() - 12, 0);
    }

    // Pone el ratón "de mentira" sobre el hueco número i de la cuadrícula del libro abierto (y, si click, pincha en él)
    void devHoverGrid(int i, boolean click) {
        Big b = big();
        int cols = gridCols(b);
        devMouseOn = true;
        devMouseX = gridX(b) + (i % cols) * CELL + 9;
        devMouseY = gridY(b) + (i / cols) * CELL + 9;
        if (click) {
            mouseClicked(devMouseX, devMouseY, 0);
        }
    }

    // Aparta el ratón "de mentira" (a una esquina, donde no hay nada)
    void devMouseAway() {
        devMouseOn = true;
        devMouseX = width - 2;
        devMouseY = height - 2;
    }

    void devTab(String key) {
        for (Tab t : Tab.values()) {
            if (t.key.equals(key)) {
                setTab(t);
            }
        }
    }

    void devSearch(String text) {
        search.setValue(text);
        refilter();
    }

    // ¿Sale en la lista de la mesa (con los filtros de ahora) alguna receta que dé este objeto?
    boolean devHas(Item item) {
        for (Entry entry : craftable) {
            if (entry.result().is(item)) {
                return true;
            }
        }
        return false;
    }

    // ¿En qué pestaña va la receta de este objeto?
    String devGroup(Item item) {
        for (Entry entry : craftable) {
            if (entry.result().is(item)) {
                return entry.craft().group().name();
            }
        }
        return "-";
    }

    String devState() {
        return "scroll=" + scroll + "/" + maxScroll() + " filas=" + visibleRows() + " recetas=" + visible.size() + " (de " + craftable.size()
                + ") pagina=" + (page + 1) + "/" + pageCount() + " abierto=" + openT + " arrastrando=" + draggingBar;
    }

    void devGrid() {
        setGridMode(true);
    }

    void devShowAll(boolean value) {
        if (showAll() != value) {
            toggleShowAll();
        }
    }

    void devBigBook(boolean value) {
        if (bigBook() != value) {
            toggleBigBook();
        }
    }

    // Elige la primera receta a la que le faltan materiales
    void devSelectMissing() {
        for (Entry entry : visible) {
            if (!entry.canCraft()) {
                select(entry);
                return;
            }
        }
    }

    private void setGridMode(boolean value) {
        gridMode = value;
        WorkshopCamera.setInspect(false);
        search.setFocused(false);
    }

    // Dónde va cada hueco del menú en el crafteo libre: el resultado y la cuadrícula arriba (grandes: sus objetos van en 3D) y, debajo, tu
    // mochila y tu barra rápida
    private void layoutGrid() {
        spots.clear();
        spotsByVanilla.clear();
        int cx = width / 2;
        int top = Math.max(18, (height - BOTTOM_MARGIN - 190) / 2);
        int gridX = cx - 66;
        int gridY = top;
        int invX = cx - 90;
        int invY = top + 96;
        for (Slot slot : menu.slots) {
            int i = slot.index;
            Spot spot;
            if (i == 0) {
                spot = new Spot(gridX + 112, gridY + 21, 30);
            } else if (i >= 1 && i <= 9) {
                spot = new Spot(gridX + ((i - 1) % 3) * 24, gridY + ((i - 1) / 3) * 24, 22);
            } else if (i >= 10 && i <= 36) {
                spot = new Spot(invX + ((i - 10) % 9) * 20, invY + ((i - 10) / 9) * 20, 18);
            } else {
                spot = new Spot(invX + ((i - 37) % 9) * 20, invY + 66, 18);
            }
            spots.put(slot, spot);
            spotsByVanilla.put(((long) slot.x << 32) | (slot.y & 0xFFFFFFFFL), spot);
        }
    }

    private void renderGrid(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = width / 2;
        int top = Math.max(18, (height - BOTTOM_MARGIN - 190) / 2);
        // Panel: tapa de madera tallada con una hoja de pergamino
        BookArt.fill(g, cx - 104 + 4, top - 14 + 5, cx + 104 + 4, top + 196 + 5, 0x60000000);
        BookArt.nine(g, BookArt.COVER, cx - 106, top - 16, 212, 214);
        BookArt.nine(g, BookArt.PAGE_RIGHT, cx - 98, top - 8, 196, 198);
        // La flecha entre la cuadrícula y el resultado
        BookArt.blit(g, BookArt.ARROW, cx - 66 + 82, top + 29);
        float seconds = (System.nanoTime() - WorkshopCamera.previewStartNanos) / 1.0E9F;
        for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
            Slot slot = entry.getKey();
            Spot spot = entry.getValue();
            boolean grid = slot.index <= 9;
            BookArt.nine(g, BookArt.SEARCH, spot.x() - 1, spot.y() - 1, spot.size() + 2, spot.size() + 2);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            if (grid) {
                // Los objetos de la cuadrícula y el resultado flotan en 3D, girando despacio (cada uno a su ritmo)
                float yaw = seconds * 40.0F + slot.index * 47.0F;
                float bob = (float) Math.sin(seconds * 2.0 + slot.index) * 1.0F;
                Item3D.gui(g, stack, spot.x() + spot.size() / 2.0F, spot.y() + spot.size() / 2.0F + bob, spot.size() * (stack.getItem() instanceof net.minecraft.world.item.BlockItem ? 0.5F : 0.78F), yaw, 12.0F);
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                g.renderItemDecorations(font, stack, spot.x() + (spot.size() - 16) / 2, spot.y() + (spot.size() - 16) / 2);
                g.pose().popPose();
            } else {
                g.renderItem(stack, spot.x() + 1, spot.y() + 1);
                g.renderItemDecorations(font, stack, spot.x() + 1, spot.y() + 1);
            }
        }
        // El hueco señalado
        for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
            Spot spot = entry.getValue();
            if (mouseX >= spot.x() && mouseX < spot.x() + spot.size() && mouseY >= spot.y() && mouseY < spot.y() + spot.size()) {
                g.fill(spot.x(), spot.y(), spot.x() + spot.size(), spot.y() + spot.size(), 0x66FFFFFF);
            }
        }
        g.drawCenteredString(font, Component.translatable("gui.comfysworkshop.grid_hint"), cx, top + 206, 0xFFFFFFFF);
        // Lo de siempre de Minecraft: aviso del objeto señalado y el que llevas en el ratón
        super.render(g, mouseX, mouseY, partialTick);
    }

    // Los huecos del menú, donde los hemos puesto nosotros (y solo en el crafteo libre)
    @Override
    protected boolean isHovering(int x, int y, int w, int h, double mouseX, double mouseY) {
        Spot spot = w == 16 && h == 16 ? spotsByVanilla.get(((long) x << 32) | (y & 0xFFFFFFFFL)) : null;
        if (spot == null) {
            return false;
        }
        return gridMode && mouseX >= spot.x() && mouseX < spot.x() + spot.size() && mouseY >= spot.y() && mouseY < spot.y() + spot.size();
    }

    // Las casillas, los brillos y el texto de siempre no se dibujan: lo hace renderGrid
    @Override
    protected void renderSlot(GuiGraphics g, Slot slot) {
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics g, Slot slot, int mouseX, int mouseY, float partialTick) {
    }

    // Soltar fuera del panel no tira el objeto
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        return false;
    }

    // --- Ratón y teclado (propios: no se usan las casillas del inventario) -----------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Libro abierto en el centro: sus propios botones (mientras se abre o se cierra no se puede tocar nada)
        if (openT > 0) {
            if (openT < 1 || button != 0) {
                return true;
            }
            return clickBig(mouseX, mouseY);
        }
        if (button == 0 && !WorkshopCamera.isInspecting() && overToggle(mouseX, mouseY)) {
            setGridMode(!gridMode);
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.6F);
            return true;
        }
        // El catalejo: abre el libro en el centro
        if (button == 0 && !gridMode && !WorkshopCamera.isInspecting() && overZoom(mouseX, mouseY)) {
            toggleBigBook();
            return true;
        }
        // Crafteo libre: los clics son los de siempre de Minecraft (coger, soltar, repartir, mayúsculas...)
        if (gridMode) {
            return gridEased() > 0.9F && super.mouseClicked(mouseX, mouseY, button);
        }
        if (button != 0) {
            return false;
        }
        if (craftActive && overCraft(mouseX, mouseY)) {
            craft();
            return true;
        }
        // Inspeccionando: hacer clic y arrastrar gira el objeto
        if (WorkshopCamera.isInspecting()) {
            WorkshopCamera.dragging = true;
            return true;
        }
        // Pestañas (asoman por la derecha de la tapa: en píxeles de la pantalla)
        for (int i = 0; i < Tab.values().length; i++) {
            float[] r = smallTabRect(i);
            if (mouseX >= r[0] + 8 && mouseX < r[2] && mouseY >= r[1] && mouseY < r[3]) {
                setTab(Tab.values()[i]);
                return true;
            }
        }
        double vmx = mouseX / scale - slide();
        double vmy = mouseY / scale;
        int bx = bookX();
        // El interruptor "Todo"
        if (overSwitch(vmx, vmy)) {
            toggleShowAll();
            return true;
        }
        // La barra de desplazamiento: se agarra (y la lista salta a donde se ha pinchado)
        if (overBar(vmx, vmy)) {
            draggingBar = true;
            scrollToMouse(vmy);
            return true;
        }
        boolean overSearch = vmx >= bx + 14 && vmx < bx + BOOK_WIDTH - 12 && vmy >= bookY() + 21 && vmy < bookY() + 39;
        search.setFocused(overSearch);
        if (overSearch) {
            return true;
        }
        // Filas
        int top = listTop();
        if (vmx >= bx + 8 && vmx < bx + BOOK_WIDTH - 14 && vmy >= top && vmy < top + visibleRows() * ROW_HEIGHT) {
            int index = scroll + (int) ((vmy - top) / ROW_HEIGHT);
            if (index < visible.size()) {
                select(visible.get(index));
                return true;
            }
        }
        return false;
    }

    // Los clics en el libro abierto
    private boolean clickBig(double mouseX, double mouseY) {
        Big b = big();
        float[] close = closeTabRect(b);
        if (mouseX >= close[0] && mouseX < close[2] && mouseY >= close[1] - 2 && mouseY < close[3]) {
            toggleBigBook();
            return true;
        }
        for (int i = 0; i < Tab.values().length; i++) {
            float[] r = bigTabRect(b, i);
            if (mouseX >= r[0] && mouseX < r[2] && mouseY >= r[1] && mouseY < b.top()) {
                setTab(Tab.values()[i]);
                return true;
            }
        }
        // El interruptor "Todo" (a la derecha del buscador)
        int rx = b.leftR() - 16;
        int swX = rx - SWITCH_W;
        int swY = b.pageTop() + 9;
        int labelW = font.width(Component.translatable("gui.comfysworkshop.show_all"));
        if (mouseX >= swX - 6 - labelW && mouseX < swX + SWITCH_W + 2 && mouseY >= swY - 2 && mouseY < swY + SWITCH_H + 2) {
            toggleShowAll();
            return true;
        }
        boolean overSearch = mouseX >= b.leftL() + 10 && mouseX < swX - 10 - labelW && mouseY >= b.pageTop() + 6 && mouseY < b.pageTop() + 22;
        search.setFocused(overSearch);
        if (overSearch) {
            return true;
        }
        int arrow = arrowAt(b, mouseX, mouseY);
        if (arrow != 0) {
            turnPage(arrow);
            return true;
        }
        // Un hueco de la cuadrícula: elige la receta (se ve a la derecha, y en la mesa)
        int cols = gridCols(b);
        int rows = gridRows(b);
        int gx = gridX(b);
        int gy = gridY(b);
        if (mouseX >= gx && mouseY >= gy && turnT >= 1) {
            int col = (int) ((mouseX - gx) / CELL);
            int row = (int) ((mouseY - gy) / CELL);
            boolean inside = col < cols && row < rows && (mouseX - gx) % CELL < 18 && (mouseY - gy) % CELL < 18;
            int index = page * cols * rows + row * cols + col;
            if (inside && index < visible.size()) {
                select(visible.get(index));
                return true;
            }
        }
        if (craftActive && overCraft(mouseX, mouseY)) {
            craft();
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        WorkshopCamera.dragging = false;
        draggingBar = false;
        if (gridMode) {
            return super.mouseReleased(mouseX, mouseY, button);
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        // Arrastrando la barra: la lista sigue al ratón (pasado a píxeles del libro)
        if (draggingBar) {
            scrollToMouse(mouseY / scale);
            return true;
        }
        if (gridMode) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (WorkshopCamera.isInspecting() && WorkshopCamera.dragging) {
            WorkshopCamera.previewYaw += (float) dragX * 0.8F;
            WorkshopCamera.previewPitch = Mth.clamp(WorkshopCamera.previewPitch + (float) dragY * 0.5F, -80, 80);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // Libro abierto: la rueda pasa las páginas
        if (openT > 0) {
            if (openT >= 1 && scrollY != 0) {
                turnPage(scrollY > 0 ? -1 : 1);
            }
            return true;
        }
        if (WorkshopCamera.isInspecting() || gridMode) {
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
        boolean closeKey = minecraft.options.keyInventory.matches(keyCode, scanCode);
        // Libro abierto: Esc lo cierra (vuelve junto a la mesa); las flechas pasan las páginas; la tecla del inventario cierra la mesa
        if (bigBook() && openT > 0) {
            if (keyCode == 256) {
                toggleBigBook();
                return true;
            }
            if (keyCode == 263 || keyCode == 262) {
                if (openT >= 1) {
                    turnPage(keyCode == 263 ? -1 : 1);
                }
                return true;
            }
            if (closeKey) {
                onClose();
                return true;
            }
            return true;
        }
        // Crafteo libre: Esc vuelve a las recetas; la tecla del inventario cierra la mesa; lo demás (números de la barra, soltar...) es de Minecraft
        if (gridMode) {
            if (keyCode == 256) {
                setGridMode(false);
                return true;
            }
            if (closeKey) {
                onClose();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        // Tab: inspeccionar el objeto de la receta elegida
        if (keyCode == KEY_INSPECT && (selected != null || WorkshopCamera.isInspecting())) {
            WorkshopCamera.setInspect(!WorkshopCamera.isInspecting());
            return true;
        }
        // Esc (o la tecla del inventario, F): si se está inspeccionando, vuelve al libro; si no, cierra la mesa
        if ((keyCode == 256 || closeKey) && WorkshopCamera.isInspecting()) {
            WorkshopCamera.setInspect(false);
            return true;
        }
        if (keyCode == 256 || closeKey) {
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
