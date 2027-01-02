package com.comfyghoster.comfysatlas.client.screen;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.client.AtlasKeys;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

// LA VISTA COMPLETA DEL ATLAS (tecla M o clic derecho con el libro): un libro grande abierto en el centro de la pantalla, a doble página.
// Se abre con una pequeña animación (la tapa gira y aparecen las páginas) y con sonido de libro. A la derecha, marcapáginas de tela para
// cambiar de sección: "Mapa", "Misiones", "Logros" y un hueco para las secciones futuras. Al cambiar de sección, se pasa una hoja.
// Cada sección (Tab) dibuja su contenido sobre las dos páginas
public class AtlasScreen extends Screen {
    // Las secciones. Para añadir una nueva: una clase que implemente Tab y una línea en el constructor
    public interface Tab {
        Component name();

        int color();

        default boolean enabled() {
            return true;
        }

        default void init(AtlasScreen screen) {
        }

        void render(GuiGraphics g, int mouseX, int mouseY, float partialTick);

        default boolean mouseClicked(double x, double y, int button) {
            return false;
        }

        default boolean mouseReleased(double x, double y, int button) {
            return false;
        }

        default boolean mouseDragged(double x, double y, int button, double dx, double dy) {
            return false;
        }

        default boolean mouseScrolled(double x, double y, double amount) {
            return false;
        }

        default boolean keyPressed(int key, int scan, int mods) {
            return false;
        }

        default boolean charTyped(char c, int mods) {
            return false;
        }

        default void tick() {
        }

        default void removed() {
        }
    }

    // Una sección por llegar (se ve el marcapáginas apagado)
    private record FutureTab(Component name, int color) implements Tab {
        @Override
        public boolean enabled() {
            return false;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        }
    }

    private static final int OPEN_TICKS = 9;
    private static final int TURN_TICKS = 8;
    private static int lastTab;

    final List<Tab> tabs = new ArrayList<>();
    public final MapTab mapTab;
    public final QuestTab questTab;
    private int current;
    private int previous = -1;
    private float openAge;
    // CERRÁNDOSE: lo mismo que al abrir, hacia atrás y algo más deprisa; ya cerrado, el libro baja y se guarda (openAge sigue bajando hasta -AWAY)
    private boolean closing;
    private static final float CLOSE_SPEED = 1.5f;
    private static final float OPEN_SPEED = 1.5f;
    private static final float AWAY = 4.5f;
    // El libro ya estaba abierto en las manos: sin tapa. Las manos se lo acercan a la cara (HandBook) y este aparece encima con un fundido borroso; al cerrar,
    // al revés
    private boolean fromHands;
    private static final float HANDS_SIZE = 1.04f;
    private static final float HANDS_BLUR = 11.0f;
    // (lo que mide ahora mismo, para los recortes)
    private static float drawnScale = 1.0f;
    private int turnAge = TURN_TICKS;
    private boolean turnForward = true;
    private int openTicks;

    // Medidas del libro (se calculan en init)
    public int bx, by, bw, bh;
    public int leftX, rightX, pageY, pageW, pageH;

    public AtlasScreen() {
        this(lastTab);
    }

    public AtlasScreen(int startTab) {
        super(Component.translatable("comfysatlas.screen.title"));
        mapTab = new MapTab(this);
        questTab = new QuestTab(this);
        tabs.add(mapTab);
        tabs.add(questTab);
        tabs.add(new FeatTab(this));
        tabs.add(new FutureTab(Component.translatable("comfysatlas.tab.journal"), 0x4F6FA8));
        current = Mth.clamp(startTab, 0, 2);
    }

    // Lo visible que es ahora el libro entero (apareciendo o yéndose), y el color de lo que se dibuja en él: siempre con tint, que lo tiene en cuenta
    private static float drawnAlpha = 1.0f;

    public static void tint(GuiGraphics g, float r, float green, float b, float a) {
        g.setColor(r, green, b, a * drawnAlpha);
    }

    public AtlasScreen fromHands() {
        fromHands = true;
        return this;
    }

    // Recorta el dibujo a un rectángulo del libro. (El recorte de Minecraft no sigue el tamaño con el que se está dibujando: se le aplica aquí)
    static void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f, s = drawnScale;
        g.enableScissor(Mth.floor(cx + (x0 - cx) * s), Mth.floor(cy + (y0 - cy) * s), Mth.ceil(cx + (x1 - cx) * s), Mth.ceil(cy + (y1 - cy) * s));
    }

    @Override
    protected void init() {
        // El libro lo más grande posible dejando sitio a los marcapáginas a la derecha (y el mismo margen a la izquierda)
        BookArt.Size size = size(width, height);
        bw = size.width();
        bh = size.height();
        // (un poco a la izquierda del centro: los marcapáginas sobresalen por la derecha)
        bx = Math.max(10, (width - bw - 54) / 2);
        by = (height - bh) / 2;
        pageY = by + size.pageY();
        pageH = size.pageH();
        pageW = bw / 2 - size.pageX();
        leftX = bx + size.pageX();
        rightX = bx + bw / 2;
        for (Tab tab : tabs) {
            tab.init(this);
        }
        if (openTicks == 0) {
            com.comfyghoster.comfysatlas.client.map.HandMap.refresh();
            if (!fromHands) {
                play(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.1f, 0.6f);
            }
            play(SoundEvents.BOOK_PAGE_TURN, 1.0f, 1.0f);
        }
    }

    // Lo que mide el libro en una ventana de ese tamaño
    private static BookArt.Size size(int width, int height) {
        int w = Math.min(width - 96, 540) & ~1;
        int h = Math.min(height - 38, Math.round(w * 0.64f));
        w = Math.min(w, Math.round(h / 0.58f)) & ~1;
        BookArt.Size size = new BookArt.Size(w, h, 9, 7, h - 21);
        BookArt.prepare(size);
        return size;
    }

    // Ya en el mundo, el libro se va pintando en otro hilo: al abrirlo está listo
    public static void prepare(net.minecraft.client.Minecraft mc) {
        size(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    // Para que el editor de texto de las misiones funcione: los widgets se añaden desde la sección
    public <T extends net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry> T addTabWidget(T widget) {
        return super.addRenderableWidget(widget);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        openTicks++;
        if (closing) {
            openAge -= CLOSE_SPEED;
            if (openAge <= (fromHands ? 0.0f : -AWAY)) {
                super.onClose();
            }
            return;
        }
        if (openAge < OPEN_TICKS) {
            openAge = Math.min(OPEN_TICKS, openAge + OPEN_SPEED);
        }
        if (turnAge < TURN_TICKS) {
            turnAge++;
        }
        tabs.get(current).tick();
    }

    public float openProgress(float partialTick) {
        float t = Mth.clamp((openAge + partialTick * (closing ? -CLOSE_SPEED : OPEN_SPEED)) / OPEN_TICKS, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public boolean isOpen() {
        return !closing && openAge >= OPEN_TICKS;
    }

    public int ticksOpen() {
        return openTicks;
    }

    public boolean isClosing() {
        return closing;
    }

    public int currentTab() {
        return current;
    }

    public void switchTo(int index) {
        if (index == current || index < 0 || index >= tabs.size() || !tabs.get(index).enabled()) {
            return;
        }
        mapTab.closeMenu();
        turnForward = index > current;
        previous = current;
        current = index;
        lastTab = index;
        turnAge = 0;
        play(SoundEvents.BOOK_PAGE_TURN, 0.9f + minecraft.level.random.nextFloat() * 0.2f, 1.0f);
    }

    // Abre la sección del mapa centrada en un lugar (desde una misión)
    public void showOnMap(BlockPos pos) {
        switchTo(0);
        mapTab.centerOn(pos.getX() + 0.5, pos.getZ() + 0.5);
    }

    void play(SoundEvent sound, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ---------- dibujo ----------

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // El mundo de detrás, desenfocado como en los menús de Minecraft (con la fuerza de su opción «Desenfoque del fondo del menú»), y una penumbra cálida que
        // se oscurece hacia los bordes. Crece al abrirse y se va al cerrarse
        float p = openProgress(partialTick);
        if (p > 0.0f) {
            var blur = ((com.comfyghoster.comfysatlas.mixin.BlurAccessor) minecraft.gameRenderer).comfysatlas$blur();
            float radius = p * minecraft.options.getMenuBackgroundBlurriness();
            if (fromHands) {
                // (las manos y el libro se desenfocan más mientras uno se convierte en el otro)
                radius = Math.max(radius, HANDS_BLUR * Mth.sin(p * Mth.PI));
            }
            if (blur != null && radius >= 1.0f) {
                g.flush();
                com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
                blur.setUniform("Radius", radius);
                blur.process(partialTick);
                minecraft.getMainRenderTarget().bindWrite(false);
            }
        }
        int a = (int) (p * 150);
        g.fillGradient(0, 0, width, height, (a / 2) << 24 | 0x1A0F06, a << 24 | 0x0A0603);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        float near = openProgress(partialTick);
        float p = fromHands ? 1.0f : near;
        boolean showPages = fromHands || isOpen();
        int half = bw / 2;
        int spine = bx + half;
        g.pose().pushPose();
        // Aparece un poco más pequeño y crece
        float s = fromHands ? Mth.lerp(near, HANDS_SIZE, 1.0f) : 0.92f + 0.08f * p;
        drawnScale = s;
        if (fromHands) {
            drawnAlpha = near;
            tint(g, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        g.pose().translate(width / 2f, height / 2f, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-width / 2f, -height / 2f, 0);
        if (closing && !fromHands) {
            float away = Mth.clamp((CLOSE_SPEED * partialTick - openAge) / AWAY, 0.0f, 1.0f);
            g.pose().translate(0, away * away * height, 0);
        }
        renderRibbons(g, mouseX, mouseY, p);
        // Mitad derecha (tapa y página)
        BookArt.book(g, bx, by, false);
        if (p < 0.5f) {
            // La tapa delantera, girando: tapa la página derecha y se va estrechando hacia el lomo
            int w = Math.round(half * (1 - p * 2));
            if (w > 2) {
                BookArt.front(g, spine, by, w);
            }
        } else {
            // Se abre la mitad izquierda desde el lomo
            float k = (p - 0.5f) * 2;
            int w = Math.max(1, Math.round(half * k));
            g.pose().pushPose();
            g.pose().translate(spine, 0, 0);
            g.pose().scale(w / (float) half, 1, 1);
            g.pose().translate(-spine, 0, 0);
            BookArt.book(g, bx, by, true);
            if (!showPages) {
                BookArt.foliage(g, bx, by, true);
            }
            g.pose().popPose();
        }
        if (!showPages) {
            BookArt.foliage(g, bx, by, false);
        }
        if (showPages) {
            tabs.get(current).render(g, mouseX, mouseY, partialTick);
            // (por delante de los objetos dibujados en la página)
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            renderTurn(g, partialTick);
            g.pose().popPose();
        }
        g.pose().popPose();
        if (fromHands) {
            drawnAlpha = 1.0f;
            tint(g, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        drawnScale = 1.0f;
        // Los botones/campos de texto que la sección haya añadido
        if (isOpen()) {
            for (var renderable : this.renderables) {
                renderable.render(g, mouseX, mouseY, partialTick);
            }
        }
        if (isOpen()) {
            Component tip = ribbonTooltip(mouseX, mouseY);
            if (tip != null) {
                g.renderTooltip(font, tip, mouseX, mouseY);
            }
        }
    }

    // La enredadera: cada sección la dibuja sobre lo suyo y debajo de sus textos y menús
    void renderFoliage(GuiGraphics g) {
        BookArt.foliage(g, bx, by, true);
        BookArt.foliage(g, bx, by, false);
    }

    // La hoja que pasa al cambiar de sección (de derecha a izquierda si vas hacia delante)
    private void renderTurn(GuiGraphics g, float partialTick) {
        if (turnAge >= TURN_TICKS || previous < 0) {
            return;
        }
        float t = Mth.clamp((turnAge + partialTick) / TURN_TICKS, 0, 1);
        int spine = bx + bw / 2;
        float lift = Mth.sin(t * Mth.PI);
        // Adelante: la hoja empieza sobre la página derecha y acaba sobre la izquierda
        float side = turnForward ? 1 - t * 2 : t * 2 - 1;
        if (side > 0) {
            int w = Math.round(pageW * side);
            BookArt.turningSheet(g, spine, pageY - (int) (lift * 3), w, pageH + (int) (lift * 3), lift, false);
        } else {
            int w = Math.round(pageW * -side);
            BookArt.turningSheet(g, spine - w, pageY - (int) (lift * 3), w, pageH + (int) (lift * 3), lift, true);
        }
    }

    private int ribbonX() {
        return bx + bw - 6;
    }

    private int ribbonY(int i) {
        return by + 42 + i * 22;
    }

    private void renderRibbons(GuiGraphics g, int mouseX, int mouseY, float p) {
        for (int i = 0; i < tabs.size(); i++) {
            Tab tab = tabs.get(i);
            boolean active = i == current;
            boolean hover = tab.enabled() && mouseX >= ribbonX() && mouseX < ribbonX() + 72 && mouseY >= ribbonY(i) && mouseY < ribbonY(i) + 16;
            int w = Math.round((active ? 72 : hover ? 70 : 66) * Math.min(1, p * 1.3f));
            if (w > 12) {
                BookArt.ribbon(g, font, ribbonX(), ribbonY(i), w, tab.color(), tab.name(), active, tab.enabled());
            }
        }
    }

    @Nullable
    private Component ribbonTooltip(int mouseX, int mouseY) {
        for (int i = 0; i < tabs.size(); i++) {
            if (!tabs.get(i).enabled() && mouseX >= ribbonX() && mouseX < ribbonX() + 72 && mouseY >= ribbonY(i) && mouseY < ribbonY(i) + 16) {
                return Component.translatable("comfysatlas.tab.soon");
            }
        }
        return null;
    }

    // ---------- entrada ----------

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (!isOpen()) {
            return true;
        }
        for (int i = 0; i < tabs.size(); i++) {
            if (x >= ribbonX() + 10 && x < ribbonX() + 72 && y >= ribbonY(i) && y < ribbonY(i) + 16) {
                switchTo(i);
                return true;
            }
        }
        if (super.mouseClicked(x, y, button)) {
            return true;
        }
        if (tabs.get(current).mouseClicked(x, y, button)) {
            return true;
        }
        // Un clic fuera del libro (y de sus marcapáginas) lo cierra
        if (button == 0 && !onBook(x, y)) {
            onClose();
            return true;
        }
        return false;
    }

    // (con un poco de margen: las hojas y las esquinas de metal sobresalen)
    private boolean onBook(double x, double y) {
        boolean book = x >= bx - 6 && x < bx + bw + 6 && y >= by - 6 && y < by + bh + 6;
        boolean ribbons = x >= bx && x < ribbonX() + 76 && y >= ribbonY(0) - 4 && y < ribbonY(tabs.size() - 1) + 20;
        return book || ribbons;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        tabs.get(current).mouseReleased(x, y, button);
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (tabs.get(current).mouseDragged(x, y, button, dx, dy)) {
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (isOpen() && tabs.get(current).mouseScrolled(x, y, scrollY)) {
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!closing && tabs.get(current).keyPressed(key, scan, mods)) {
            return true;
        }
        if (super.keyPressed(key, scan, mods)) {
            return true;
        }
        // La misma tecla que lo abre lo cierra, y también la del inventario, como en los cofres (si no se está escribiendo)
        if ((AtlasKeys.OPEN.matches(key, scan) || minecraft.options.keyInventory.matches(key, scan)) && !(getFocused() instanceof net.minecraft.client.gui.components.EditBox box && box.isFocused())) {
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (tabs.get(current).charTyped(c, mods)) {
            return true;
        }
        return super.charTyped(c, mods);
    }

    @Override
    public void onClose() {
        if (closing) {
            // (con prisa: pulsar otra vez lo quita ya)
            super.onClose();
            return;
        }
        mapTab.closeMenu();
        com.comfyghoster.comfysatlas.client.map.HandMap.refresh();
        closing = true;
        openAge = Math.min(openAge, OPEN_TICKS);
        play(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.7f);
        if (!fromHands) {
            play(SoundEvents.BOOK_PUT, 1.0f, 0.8f);
        }
    }

    @Override
    public void removed() {
        for (Tab tab : tabs) {
            tab.removed();
        }
    }
}
