package com.comfyghoster.comfysworkshop.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;
import com.comfyghoster.comfysworkshop.ComfysWorkshopClient;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;

// El LIBRO DE RECETAS del jugador (tecla J, o el botón de la libreta del inventario de Comfy's HUD): enseña TODAS las recetas de fabricación
// del juego, se puedan fabricar ahora o no (las que puedes fabricar ahora ya las enseña la mesa de trabajo del taller).
// - Libro abierto, algo más pequeño y con letra pequeña. Arriba y abajo, las pestañas POR MOD (como el inventario creativo; con flechas si
//   hay muchas), y dentro: buscador y la lista a la izquierda; a la derecha, la receta elegida con su cuadrícula de 3x3
// - Al elegir una receta, el libro se hace aún más pequeño y se desliza hacia la izquierda y a la derecha, FUERA del libro, flota el objeto
//   (girando despacio, también en 3D): con F se inspecciona (el libro se va del todo, se centra y se gira arrastrando), como en la mesa
// - El estado (búsqueda, pestaña, posición de la lista y receta elegida) se CONSERVA al ir a ver una receta con R y volver, o al
//   cerrar y abrir el libro
// - Los consejos de teclas van abajo, fuera del libro, con un efecto de aparecer y desaparecer como el texto del menú principal de Tales
public class RecipeBookScreen extends Screen {
    private static final int INK = 0xFF3B2A14;
    private static final int INK_SOFT = 0xFF7A6A4A;
    private static final int GOOD = 0xFF2E6B1E;
    private static final int BAD = 0xFFB03A2E;
    private static final float TEXT_SCALE = 0.75F;
    private static final int ROW_HEIGHT = 19;
    // Medidas del libro abierto (píxeles del propio libro: la textura es de 360 x 232)
    private static final int BOOK_W = 360;
    private static final int BOOK_H = 232;
    private static final int LEFT_X = 24;
    private static final int LEFT_W = 142;
    private static final int RIGHT_CENTER = 264;
    private static final int LIST_TOP = 58;
    private static final int LIST_BOTTOM = BOOK_H - 36;
    // Las pestañas por mod: 26 de ancho, a 28 de distancia, 11 por fila (arriba y abajo)
    private static final int TAB_W = 26;
    private static final int TAB_PITCH = 28;
    private static final int TAB_X0 = 20;
    private static final int TABS_PER_ROW = 11;
    private static final int TABS_PER_PAGE = TABS_PER_ROW * 2;

    private static ResourceLocation gui(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysWorkshop.MODID, "textures/gui/" + name + ".png");
    }

    private static final ResourceLocation BOOK = gui("book");
    private static final ResourceLocation SLOT = gui("slot");
    private static final ResourceLocation RIBBON_GRAY = gui("ribbon_gray");
    private static final ResourceLocation TAB_TOP = gui("modtab_top");
    private static final ResourceLocation TAB_BOTTOM = gui("modtab_bottom");

    // Una receta del libro (sacada del índice compartido con la mesa), y si se puede fabricar ahora con lo que lleva el jugador
    private record Entry(RecipeIndex.Craft craft, ItemStack result, String name, String namespace, boolean craftable) {
        RecipeHolder<CraftingRecipe> holder() {
            return craft.holder();
        }
    }

    // Una pestaña: un mod (namespace null = todos), su icono y su nombre
    private record ModTab(String namespace, ItemStack icon, String name) {
    }

    // El estado que se conserva
    private static String savedSearch = "";
    private static String savedNamespace;
    private static int savedScroll;
    private static int savedTabPage;
    private static ResourceLocation savedSelected;

    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> visible = new ArrayList<>();
    private final List<ModTab> tabs = new ArrayList<>();
    private Entry selected;
    private String namespace;
    private int tabPage;
    private int scroll;
    private EditBox search;
    private int hoveredRow = -1;
    private ItemStack hoveredItem = ItemStack.EMPTY;
    private ModTab hoveredTab;
    // Animaciones: cuánto está elegida una receta (libro pequeño a la izquierda) y cuánto se inspecciona (libro fuera)
    private float focus;
    private float inspect;
    private boolean inspecting;
    // El pasar de página al cambiar de pestaña (0 = empieza, 1 = acabó) y cuánto se tarda (segundos)
    private float turn = 1.0F;
    private static final float TURN_SECONDS = 0.55F;
    private long lastNanos = System.nanoTime();
    // El objeto flotante: giro y arrastre
    private float spinYaw;
    private float spinPitch = -14.0F;
    private boolean dragging;
    private boolean draggingBar;
    // La colocación del libro en este fotograma (para el ratón)
    private float scale = 1.0F;
    private float originX;
    private float originY;
    private float itemX;
    private float itemY;
    private float itemSize;

    public RecipeBookScreen() {
        super(Component.translatable("gui.comfysworkshop.recipe_book"));
    }

    // ¿Se está escribiendo en el buscador? (entonces R y U son letras, no abren el visor de recetas)
    public boolean isTyping() {
        return search != null && search.isFocused();
    }

    // Lo abre la tecla J y el botón de la libreta del inventario de Comfy's HUD (por reflexión: NO renombrar)
    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            mc.setScreen(new RecipeBookScreen());
        }
    }

    // El objeto bajo el ratón (de la lista o de la cuadrícula): lo usa el visor de recetas (R / U)
    public ItemStack hoveredStack() {
        if (!hoveredItem.isEmpty()) {
            return hoveredItem;
        }
        return hoveredRow >= 0 && hoveredRow < visible.size() ? visible.get(hoveredRow).result() : ItemStack.EMPTY;
    }

    @Override
    protected void init() {
        search = new EditBox(font, 0, 0, Math.round(LEFT_W - 12), 12, Component.translatable("gui.comfysworkshop.search"));
        search.setHint(Component.translatable("gui.comfysworkshop.search").withStyle(ChatFormatting.GRAY));
        search.setBordered(false);
        search.setTextColor(INK);
        build();
        // Se recupera lo que había (búsqueda, pestaña, posición de la lista y receta elegida)
        namespace = savedNamespace;
        tabPage = savedTabPage;
        search.setResponder(text -> {
            refilter();
            scroll = 0;
        });
        search.setValue(savedSearch);
        refilter();
        scroll = Mth.clamp(savedScroll, 0, maxScroll());
        selected = null;
        if (savedSelected != null) {
            for (Entry entry : all) {
                if (entry.holder().id().equals(savedSelected)) {
                    selected = entry;
                }
            }
        }
        focus = selected == null ? 0.0F : 1.0F;
        inspect = 0.0F;
        inspecting = false;
        lastNanos = System.nanoTime();
    }

    // Solo para la prueba de desarrollo (DevBookTest): elegir la receta número n, inspeccionar y cambiar de pestaña
    void devSelect(int n) {
        selected = visible.isEmpty() ? null : visible.get(Math.min(n, visible.size() - 1));
    }

    void devInspect(boolean on) {
        inspecting = on;
    }

    void devTab(int n) {
        if (n < tabs.size()) {
            namespace = tabs.get(n).namespace();
            scroll = 0;
            refilter();
            startTurn();
        }
    }

    ItemStack devHovered() {
        return visible.isEmpty() ? ItemStack.EMPTY : visible.get(0).result();
    }

    // ¿Hay en el libro (en la lista completa, sin filtros) alguna receta que dé este objeto?
    boolean devHas(net.minecraft.world.item.Item item) {
        for (Entry entry : all) {
            if (entry.result().is(item)) {
                return true;
            }
        }
        return false;
    }

    int devTotal() {
        return all.size();
    }

    // Elige la receta de este objeto en la lista de ahora y la deja arriba (se ve su cuadrícula en la hoja derecha)
    boolean devSelectItem(net.minecraft.world.item.Item item) {
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).result().is(item)) {
                selected = visible.get(i);
                scroll = Mth.clamp(i - 2, 0, maxScroll());
                return true;
            }
        }
        return false;
    }

    // Escribe en el buscador (como si lo hiciera el jugador) y vuelve a la pestaña "Todos"
    void devSearch(String text) {
        namespace = null;
        search.setValue(text);
        refilter();
    }

    @Override
    public void removed() {
        // Al irse (a ver una receta con R, o al cerrar) se guarda dónde estaba
        savedSearch = search == null ? "" : search.getValue();
        savedNamespace = namespace;
        savedScroll = scroll;
        savedTabPage = tabPage;
        savedSelected = selected == null ? null : selected.holder().id();
        super.removed();
    }

    // Todas las recetas de fabricar de la mesa (las de 3x3 como mucho). Las da el índice compartido con la mesa de trabajo (RecipeIndex):
    // así los dos libros enseñan exactamente las mismas recetas (antes cada uno las filtraba a su manera y se perdían algunas, como el
    // cofre de Quark, que es una receta "especial")
    private void build() {
        Minecraft mc = Minecraft.getInstance();
        all.clear();
        tabs.clear();
        if (mc.level == null || mc.player == null) {
            return;
        }
        StackedContents contents = new StackedContents();
        mc.player.getInventory().fillStackedContents(contents);
        for (RecipeIndex.Craft craft : RecipeIndex.crafting()) {
            boolean can;
            try {
                can = contents.canCraft(craft.holder().value(), null);
            } catch (RuntimeException e) {
                can = false;
            }
            all.add(new Entry(craft, craft.result(), craft.result().getHoverName().getString(), craft.namespace(), can));
        }
        all.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        // Las pestañas: todos, Minecraft y luego cada mod por orden alfabético (con un objeto suyo de icono)
        Map<String, ItemStack> icons = new LinkedHashMap<>();
        for (Entry entry : all) {
            icons.putIfAbsent(entry.namespace(), entry.result().copyWithCount(1));
        }
        tabs.add(new ModTab(null, new ItemStack(Items.KNOWLEDGE_BOOK), Component.translatable("gui.comfysworkshop.tab.all").getString()));
        if (icons.containsKey("minecraft")) {
            tabs.add(new ModTab("minecraft", new ItemStack(Items.CRAFTING_TABLE), "Minecraft"));
        }
        icons.keySet().stream().filter(ns -> !ns.equals("minecraft")).sorted().forEach(ns -> tabs.add(new ModTab(ns, icons.get(ns), modName(ns))));
    }

    private static String modName(String namespace) {
        return ModList.get().getModContainerById(namespace).map(c -> c.getModInfo().getDisplayName()).orElse(namespace);
    }

    private void refilter() {
        visible.clear();
        String text = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        for (Entry entry : all) {
            if (namespace != null && !namespace.equals(entry.namespace())) {
                continue;
            }
            if (!text.isEmpty() && !entry.name().toLowerCase(Locale.ROOT).contains(text)) {
                continue;
            }
            visible.add(entry);
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private int visibleRows() {
        return Math.max(1, (LIST_BOTTOM - LIST_TOP) / ROW_HEIGHT);
    }

    private int maxScroll() {
        return Math.max(0, visible.size() - visibleRows());
    }

    // Empieza la animación de pasar de página (con su sonido)
    private void startTurn() {
        turn = 0.0F;
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F));
    }

    private int tabPages() {
        return Math.max(1, (tabs.size() + TABS_PER_PAGE - 1) / TABS_PER_PAGE);
    }

    // --- Dibujo ---
    private static float ease(float x) {
        float c = Mth.clamp(x, 0.0F, 1.0F);
        return c * c * (3.0F - 2.0F * c);
    }

    // Texto pequeño (el libro lleva letra más pequeña que el resto del juego)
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

    private String fit(String value, float maxWidth) {
        return font.plainSubstrByWidth(value, Math.round(maxWidth / TEXT_SCALE));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long nowNanos = System.nanoTime();
        float dt = Math.min(0.1F, (nowNanos - lastNanos) / 1.0E9F);
        lastNanos = nowNanos;
        focus += ((selected != null ? 1.0F : 0.0F) - focus) * Math.min(1.0F, dt * 8.0F);
        inspect += ((inspecting && selected != null ? 1.0F : 0.0F) - inspect) * Math.min(1.0F, dt * 7.0F);
        turn = Math.min(1.0F, turn + dt / TURN_SECONDS);
        if (!dragging) {
            spinYaw += dt * (inspecting ? 18.0F : 34.0F);
        }

        // Colocación: el libro centrado, más pequeño y a la izquierda al elegir una receta, y fuera de la pantalla al inspeccionar
        float fe = ease(focus);
        float ie = ease(inspect);
        float baseScale = Math.min(0.82F, Math.min((height - 24) / (BOOK_H + 58.0F), (width - 16) / (BOOK_W + 16.0F)));
        scale = baseScale * (1.0F - 0.10F * fe);
        float bookW = BOOK_W * scale;
        float centerX = (width - bookW) / 2.0F;
        // Al elegir una receta, el libro y el objeto flotante forman un grupo pegado al centro de la pantalla (no a los bordes)
        float itemArea = Math.max(70.0F, bookW * 0.46F);
        float gap = 6.0F;
        float groupW = bookW + gap + itemArea;
        float leftX = Math.max(8.0F, (width - groupW) / 2.0F);
        originX = Mth.lerp(ie, Mth.lerp(fe, centerX, leftX), -bookW - 60.0F);
        originY = (height - BOOK_H * scale) / 2.0F;
        float freeLeft = leftX + bookW + gap;
        itemX = Mth.lerp(ie, freeLeft + itemArea / 2.0F, width / 2.0F);
        itemY = Mth.lerp(ie, height * 0.46F, height * 0.48F);
        itemSize = Mth.lerp(ie, Math.min(itemArea, height) * 0.46F, Math.min(width, height) * 0.30F);

        renderBackground(g, mouseX, mouseY, partialTick);
        hoveredRow = -1;
        hoveredItem = ItemStack.EMPTY;
        hoveredTab = null;
        float vmx = (mouseX - originX) / scale;
        float vmy = (mouseY - originY) / scale;
        if (ie < 0.98F) {
            g.pose().pushPose();
            g.pose().translate(originX, originY, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            renderTabs(g, vmx, vmy);
            g.blit(BOOK, 0, 0, 0.0F, 0.0F, BOOK_W, BOOK_H, BOOK_W, BOOK_H);
            renderList(g, vmx, vmy, partialTick);
            renderRecipe(g, vmx, vmy);
            renderTurn(g);
            g.pose().popPose();
        }
        // El objeto, flotando fuera del libro (con un vaivén suave)
        if (selected != null && fe > 0.02F) {
            float bob = Mth.sin(Util.getMillis() / 1000.0F * 2.0F) * itemSize * 0.04F;
            renderItem3D(g, selected.result(), itemX, itemY + bob, itemSize * fe, spinYaw, spinPitch);
            String name = selected.name();
            int alpha = Mth.clamp(Math.round(255.0F * fe), 4, 255);
            g.drawCenteredString(font, name, Math.round(itemX), Math.round(itemY + itemSize * 0.95F), (alpha << 24) | 0xFFFFFF);
        }
        renderTips(g);

        if (ie < 0.5F) {
            if (hoveredRow >= 0 && hoveredRow < visible.size()) {
                g.renderTooltip(font, visible.get(hoveredRow).result(), mouseX, mouseY);
            } else if (!hoveredItem.isEmpty()) {
                g.renderTooltip(font, hoveredItem, mouseX, mouseY);
            } else if (hoveredTab != null) {
                g.renderTooltip(font, Component.literal(hoveredTab.name()), mouseX, mouseY);
            }
        }
    }

    // El objeto en 3D, girado por yaw y pitch (como lo dibuja el juego en un hueco, pero libre y grande)
    private void renderItem3D(GuiGraphics g, ItemStack stack, float cx, float cy, float size, float yaw, float pitch) {
        Item3D.gui(g, stack, cx, cy, size, yaw, pitch);
    }

    // Los consejos de teclas, abajo y fuera del libro, centrados, al 90 % y con el fundido del menú principal (aparecen, se quedan, se van)
    private static final float TIP_CYCLE_SECONDS = 5.0F;

    private static float tipAlpha(float t) {
        float c = (t % TIP_CYCLE_SECONDS) / TIP_CYCLE_SECONDS;
        if (c < 0.30F) {
            return ease(c / 0.30F);
        }
        if (c < 0.655F) {
            return 1.0F;
        }
        if (c < 0.955F) {
            return 1.0F - ease((c - 0.655F) / 0.30F);
        }
        return 0.0F;
    }

    private void renderTips(GuiGraphics g) {
        float alpha = tipAlpha(Util.getMillis() / 1000.0F);
        if (alpha <= 0.01F) {
            return;
        }
        Component tip = Component.translatable(selected == null ? "gui.comfysworkshop.tip.book" : "gui.comfysworkshop.tip.book_selected");
        int color = (Math.max(5, Math.round(Mth.clamp(alpha * 0.9F, 0.0F, 1.0F) * 255.0F)) << 24) | 0xE9E6DA;
        // (si no cabe en una línea, se parte en varias, todas centradas)
        float ts = 0.65F;
        var lines = font.split(tip, Math.round(width * 0.92F / ts));
        float y = height - 8 - lines.size() * 9 * ts;
        for (var line : lines) {
            g.pose().pushPose();
            g.pose().translate((width - font.width(line) * ts) / 2.0F, y, 0.0F);
            g.pose().scale(ts, ts, 1.0F);
            g.drawString(font, line, 0, 0, color, true);
            g.pose().popPose();
            y += 9 * ts;
        }
    }

    // Las pestañas por mod: la mitad arriba y la mitad abajo, pegadas al borde del libro (con flechas si hay más de una página)
    private void renderTabs(GuiGraphics g, float mx, float my) {
        int first = tabPage * TABS_PER_PAGE;
        for (int i = 0; i < TABS_PER_PAGE && first + i < tabs.size(); i++) {
            ModTab tab = tabs.get(first + i);
            boolean top = i < TABS_PER_ROW;
            int col = top ? i : i - TABS_PER_ROW;
            int x = TAB_X0 + col * TAB_PITCH;
            boolean on = java.util.Objects.equals(tab.namespace(), namespace);
            int y = top ? (on ? -26 : -23) : (on ? BOOK_H - 5 + 3 : BOOK_H - 5);
            g.blit(top ? TAB_TOP : TAB_BOTTOM, x, y, on ? TAB_W : 0, 0.0F, TAB_W, 28, 52, 28);
            int iconY = top ? y + (on ? 8 : 6) : y + (on ? 4 : 6);
            g.renderItem(tab.icon(), x + 5, iconY);
            if (mx >= x && mx < x + TAB_W && my >= y && my < y + 28) {
                hoveredTab = tab;
            }
        }
        if (tabPages() > 1) {
            String page = (tabPage + 1) + "/" + tabPages();
            float cx = BOOK_W / 2.0F;
            float ay = BOOK_H + 33;
            textCentered(g, page, cx, ay, 0xFFE9E6DA);
            // (flechas con zona de clic de 24 x 16, debajo de las pestañas de abajo)
            for (int dir = -1; dir <= 1; dir += 2) {
                float ax = cx + dir * 36.0F;
                boolean over = mx >= ax - 12 && mx < ax + 12 && my >= ay - 5 && my < ay + 11;
                boolean enabled = dir < 0 ? tabPage > 0 : tabPage < tabPages() - 1;
                int tint = !enabled ? 0x66E9E6DA : over ? 0xFFFFD27A : 0xFFE9E6DA;
                textCentered(g, dir < 0 ? "<" : ">", ax, ay, tint);
            }
        }
    }

    // La hoja que pasa: sale del lomo hacia el lado derecho (se encoge al levantarse) y cae hacia el izquierdo (se ensancha), tapando las dos
    // hojas mientras gira. Detrás, la lista nueva se va revelando fila a fila (ver renderList)
    private void renderTurn(GuiGraphics g) {
        if (turn >= 1.0F) {
            return;
        }
        boolean first = turn < 0.5F;
        float k = first ? 1.0F - turn * 2.0F : (turn - 0.5F) * 2.0F;
        float w = Math.max(1.0F, 158.0F * ease(k));
        int x0 = first ? 180 : Math.round(180 - w);
        int x1 = first ? Math.round(180 + w) : 180;
        int top = 14;
        int bottom = BOOK_H - 32;
        g.fill(x0, top, x1, bottom, 0xFFEADAAE);
        // el borde que va por delante (más oscuro) y una sombra suave hacia el lomo
        int edge = first ? x1 - 2 : x0;
        g.fill(edge, top, edge + 2, bottom, 0xFFB89A62);
        int shadow = Math.min(18, Math.round(w * 0.25F));
        for (int i = 0; i < shadow; i++) {
            int alpha = Math.round(70.0F * (1.0F - i / (float) shadow));
            int sx = first ? 180 + i : 180 - i - 1;
            g.fill(sx, top, sx + 1, bottom, (alpha << 24) | 0x6A4C28);
        }
    }

    // La opacidad de la fila "i" de la lista: al pasar de página aparecen una tras otra, con fundido
    private float rowAlpha(int i) {
        if (turn >= 1.0F) {
            return 1.0F;
        }
        return ease((turn - 0.45F) / 0.55F * 2.0F - i * 0.14F);
    }

    // Hoja izquierda: título en una cinta, buscador y la lista (las que se pueden fabricar ahora llevan una marca verde)
    private void renderList(GuiGraphics g, float mx, float my, float partialTick) {
        int lx = LEFT_X;
        g.blit(RIBBON_GRAY, lx + (LEFT_W - 112) / 2, 16, 0.0F, 0.0F, 112, 20, 112, 20);
        textCentered(g, title.getString(), lx + LEFT_W / 2.0F, 23, 0xFFF4ECD8);
        g.fill(lx, 40, lx + LEFT_W, 55, 0xFF4A331B);
        g.fill(lx + 1, 41, lx + LEFT_W - 1, 54, 0xFFF6EBCB);
        g.fill(lx + 1, 41, lx + LEFT_W - 1, 42, 0xFFD9C48F);
        search.setX(lx + 6);
        search.setY(43);
        search.render(g, (int) mx, (int) my, partialTick);

        int rows = visibleRows();
        // (el recorte va en píxeles reales de la pantalla: se convierte con la colocación)
        g.enableScissor(Math.round(originX + lx * scale), Math.round(originY + LIST_TOP * scale),
                Math.round(originX + (lx + LEFT_W) * scale), Math.round(originY + (LIST_TOP + rows * ROW_HEIGHT) * scale));
        for (int i = 0; i < rows && scroll + i < visible.size(); i++) {
            Entry entry = visible.get(scroll + i);
            int ry = LIST_TOP + i * ROW_HEIGHT;
            boolean over = mx >= lx && mx < lx + LEFT_W - 6 && my >= ry && my < ry + ROW_HEIGHT;
            if (over) {
                hoveredRow = scroll + i;
            }
            if (entry == selected) {
                g.fill(lx, ry, lx + LEFT_W - 6, ry + ROW_HEIGHT - 1, 0xFF8A4A12);
                g.fill(lx + 1, ry + 1, lx + LEFT_W - 7, ry + ROW_HEIGHT - 2, 0xFFEBB45E);
            } else if (over) {
                g.fill(lx, ry, lx + LEFT_W - 6, ry + ROW_HEIGHT - 1, 0x50B07A30);
            }
            g.renderItem(entry.result(), lx + 2, ry + 1);
            g.renderItemDecorations(font, entry.result(), lx + 2, ry + 1);
            text(g, fit(entry.name(), LEFT_W - 52), lx + 22, ry + 6, INK);
            float rowFade = rowAlpha(i);
            if (rowFade < 1.0F) {
                // (aún no ha aparecido del todo: un velo del color del papel lo va descubriendo)
                g.fill(lx, ry, lx + LEFT_W - 6, ry + ROW_HEIGHT - 1, (Math.round((1.0F - rowFade) * 255.0F) << 24) | 0xEBDBAD);
            }
            if (entry.craftable()) {
                g.fill(lx + LEFT_W - 19, ry + 7, lx + LEFT_W - 12, ry + 14, 0xFF1E4418);
                g.fill(lx + LEFT_W - 18, ry + 8, lx + LEFT_W - 13, ry + 13, 0xFF7CC454);
            }
        }
        g.disableScissor();
        if (visible.isEmpty()) {
            int lineY = LIST_TOP + 6;
            for (var line : font.split(Component.translatable("gui.comfysworkshop.no_match"), Math.round((LEFT_W - 8) / TEXT_SCALE))) {
                text(g, line.toString().isEmpty() ? "" : textOf(line), lx + 4, lineY, INK_SOFT);
                lineY += 9;
            }
        }
        if (maxScroll() > 0) {
            int trackX = lx + LEFT_W - 3;
            int trackH = rows * ROW_HEIGHT;
            g.fill(trackX, LIST_TOP, trackX + 3, LIST_TOP + trackH, 0xFFC9AE74);
            int thumbH = Math.max(12, trackH * rows / visible.size());
            int thumbY = LIST_TOP + (trackH - thumbH) * scroll / maxScroll();
            g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFF5B3A1E);
            g.fill(trackX, thumbY, trackX + 1, thumbY + thumbH, 0xFF8A5A30);
        }
    }

    private static String textOf(net.minecraft.util.FormattedCharSequence sequence) {
        StringBuilder out = new StringBuilder();
        sequence.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }

    // Hoja derecha: la receta elegida
    private void renderRecipe(GuiGraphics g, float mx, float my) {
        int cx = RIGHT_CENTER;
        if (selected == null) {
            int lineY = 96;
            for (var line : font.split(Component.translatable("gui.comfysworkshop.pick"), Math.round(120 / TEXT_SCALE))) {
                String s = textOf(line);
                textCentered(g, s, cx, lineY, INK_SOFT);
                lineY += 9;
            }
            return;
        }
        g.blit(RIBBON_GRAY, cx - 56, 16, 0.0F, 0.0F, 112, 20, 112, 20);
        textCentered(g, fit(selected.name(), 96), cx, 23, 0xFFF4ECD8);
        g.blit(SLOT, cx - 11, 40, 0.0F, 0.0F, 22, 22, 22, 22);
        g.renderItem(selected.result(), cx - 8, 43);
        g.renderItemDecorations(font, selected.result(), cx - 8, 43);
        if (mx >= cx - 11 && mx < cx + 11 && my >= 40 && my < 62) {
            hoveredItem = selected.result();
        }
        // La cuadrícula de 3x3 (los ingredientes con varias opciones van cambiando de objeto cada segundo). Las casillas ya vienen
        // colocadas del índice compartido (también las de recetas con forma de otros mods)
        int gridX = cx - 35;
        int gridY = 70;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int x = gridX + col * 24;
                int y = gridY + row * 24;
                g.blit(SLOT, x, y, 0.0F, 0.0F, 22, 22, 22, 22);
                ItemStack[] options = selected.craft().cells()[row * 3 + col];
                if (options.length == 0) {
                    continue;
                }
                ItemStack shown = options[(int) ((Util.getMillis() / 1000L) % options.length)];
                g.renderItem(shown, x + 3, y + 3);
                if (mx >= x && mx < x + 22 && my >= y && my < y + 22) {
                    hoveredItem = shown;
                }
            }
        }
        boolean can = selected.craftable();
        String status = Component.translatable(can ? "gui.comfysworkshop.book_can" : "gui.comfysworkshop.book_cannot").getString();
        textCentered(g, status, cx, 148, can ? GOOD : BAD);
        int lineY = 162;
        for (var line : font.split(Component.translatable("gui.comfysworkshop.book_where"), Math.round(130 / TEXT_SCALE))) {
            textCentered(g, textOf(line), cx, lineY, INK_SOFT);
            lineY += 9;
        }
    }

    // --- Ratón y teclado ---
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // El objeto flotante se agarra para girarlo (también sin inspeccionar)
        if (selected != null && focus > 0.5F && Math.hypot(mouseX - itemX, mouseY - itemY) < itemSize * 0.9F) {
            dragging = true;
            return true;
        }
        if (inspecting || button != 0) {
            return false;
        }
        double vmx = (mouseX - originX) / scale;
        double vmy = (mouseY - originY) / scale;
        // Pestañas
        int first = tabPage * TABS_PER_PAGE;
        for (int i = 0; i < TABS_PER_PAGE && first + i < tabs.size(); i++) {
            boolean top = i < TABS_PER_ROW;
            int col = top ? i : i - TABS_PER_ROW;
            int x = TAB_X0 + col * TAB_PITCH;
            int y = top ? -26 : BOOK_H - 5;
            if (vmx >= x && vmx < x + TAB_W && vmy >= y && vmy < y + 31) {
                if (!java.util.Objects.equals(namespace, tabs.get(first + i).namespace())) {
                    namespace = tabs.get(first + i).namespace();
                    scroll = 0;
                    refilter();
                    startTurn();
                }
                return true;
            }
        }
        // Flechas de página de las pestañas
        if (tabPages() > 1 && vmy >= BOOK_H + 28 && vmy < BOOK_H + 44) {
            if (vmx >= BOOK_W / 2.0 - 48 && vmx < BOOK_W / 2.0 - 24) {
                tabPage = Math.max(0, tabPage - 1);
                return true;
            }
            if (vmx >= BOOK_W / 2.0 + 24 && vmx < BOOK_W / 2.0 + 48) {
                tabPage = Math.min(tabPages() - 1, tabPage + 1);
                return true;
            }
        }
        // Barra de desplazamiento de la lista: clic o arrastre
        if (maxScroll() > 0 && vmx >= LEFT_X + LEFT_W - 9 && vmx < LEFT_X + LEFT_W + 3 && vmy >= LIST_TOP && vmy < LIST_TOP + visibleRows() * ROW_HEIGHT) {
            draggingBar = true;
            scrollToMouse(vmy);
            return true;
        }
        boolean overSearch = vmx >= LEFT_X && vmx < LEFT_X + LEFT_W && vmy >= 40 && vmy < 55;
        search.setFocused(overSearch);
        if (overSearch) {
            return true;
        }
        if (vmx >= LEFT_X && vmx < LEFT_X + LEFT_W - 6 && vmy >= LIST_TOP && vmy < LIST_TOP + visibleRows() * ROW_HEIGHT) {
            int index = scroll + (int) ((vmy - LIST_TOP) / ROW_HEIGHT);
            if (index < visible.size()) {
                selected = visible.get(index);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        draggingBar = false;
        return false;
    }

    // Pone la lista según la altura del ratón sobre la barra (en coordenadas del libro)
    private void scrollToMouse(double vmy) {
        int trackH = visibleRows() * ROW_HEIGHT;
        int thumbH = Math.max(12, trackH * visibleRows() / Math.max(1, visible.size()));
        double k = (vmy - LIST_TOP - thumbH / 2.0) / Math.max(1, trackH - thumbH);
        scroll = Mth.clamp((int) Math.round(k * maxScroll()), 0, maxScroll());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingBar) {
            scrollToMouse((mouseY - originY) / scale);
            return true;
        }
        if (dragging) {
            spinYaw += (float) dragX * 0.8F;
            spinPitch = Mth.clamp(spinPitch + (float) dragY * 0.5F, -80.0F, 80.0F);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inspecting) {
            return true;
        }
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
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
        // Tab: inspeccionar el objeto de la receta elegida (F, la tecla del inventario, cierra; aquí vuelve primero de la inspección)
        if (keyCode == 258 && selected != null) {
            inspecting = !inspecting;
            return true;
        }
        boolean close = ComfysWorkshopClient.RECIPE_BOOK_KEY.matches(keyCode, scanCode) || minecraft.options.keyInventory.matches(keyCode, scanCode);
        // Esc (o la tecla del libro): primero se sale de la inspección, luego se vuelve al libro grande y, por último, se cierra
        if (keyCode == 256 || close) {
            if (inspecting) {
                inspecting = false;
            } else if (selected != null && keyCode == 256) {
                selected = null;
            } else {
                onClose();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return search.isFocused() && search.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}