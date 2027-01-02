package com.comfyghoster.comfysmodmenu.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysmodmenu.Config;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// LA LISTA DE MODS DE COMFY'S, con la interfaz Bedrock de los mods Comfy's (la misma que los ajustes de Comfy's HUD): barra de título con
// el título en mayúsculas gruesas, el botón del modo claro / noche y el buscador; abajo una barra con el estado y el botón "Hecho".
//  - IZQUIERDA: filtros (todos, con ajustes, Comfy's, librerías, desactivados), cuántos hay y la lista de mods con su icono, nombre y
//    versión. Solo se dibujan las filas que se ven y los iconos se cargan al verse (con 600 mods va fluida)
//  - DERECHA: el mod elegido: icono grande, nombre, versión, autores y tres pestañas:
//      INFO    lo de tu instalación: AJUSTES, carpeta de mods, su página, el interruptor para desactivarlo y su descripción
//      PÁGINA  la descripción de su página de Modrinth (solo texto: ligera)
//      GALERÍA las fotos de su página de Modrinth, en miniaturas; al pulsar una se ve grande y se pasa con las flechas
// Arriba, el botón de la TIENDA (ShopScreen): buscar mods en Modrinth e instalarlos. Con animaciones (la ventana crece al abrirse, el marcador de la fila elegida se
// desliza, el detalle entra deslizándose, los interruptores corren, todo se ilumina al pasar el ratón) y sonidos de interfaz
public class ModMenuScreen extends Screen {
    // ---- Colores: los dos temas de la interfaz Bedrock de Comfy's (claro y noche) con el verde de Bedrock
    record Theme(int outline, int window, int panel, int bar, int barLine, int button, int buttonHover, int buttonShadow, int disabledFace,
            int disabledShadow, int accent, int accentHover, int accentShadow, int accentSoft, int accentText, int rowHover, int text, int subtext,
            int disabled, int separator, int restart, int toggleOff, int searchFace, int searchHover, int searchShadow, int glyphOff, int highlight) {
        static Theme lerp(Theme a, Theme b, float t) {
            return new Theme(lerpColor(a.outline, b.outline, t), lerpColor(a.window, b.window, t), lerpColor(a.panel, b.panel, t),
                    lerpColor(a.bar, b.bar, t), lerpColor(a.barLine, b.barLine, t), lerpColor(a.button, b.button, t),
                    lerpColor(a.buttonHover, b.buttonHover, t), lerpColor(a.buttonShadow, b.buttonShadow, t),
                    lerpColor(a.disabledFace, b.disabledFace, t), lerpColor(a.disabledShadow, b.disabledShadow, t),
                    lerpColor(a.accent, b.accent, t), lerpColor(a.accentHover, b.accentHover, t), lerpColor(a.accentShadow, b.accentShadow, t),
                    lerpColor(a.accentSoft, b.accentSoft, t), lerpColor(a.accentText, b.accentText, t), lerpColor(a.rowHover, b.rowHover, t),
                    lerpColor(a.text, b.text, t), lerpColor(a.subtext, b.subtext, t), lerpColor(a.disabled, b.disabled, t),
                    lerpColor(a.separator, b.separator, t), lerpColor(a.restart, b.restart, t), lerpColor(a.toggleOff, b.toggleOff, t),
                    lerpColor(a.searchFace, b.searchFace, t), lerpColor(a.searchHover, b.searchHover, t),
                    lerpColor(a.searchShadow, b.searchShadow, t), lerpColor(a.glyphOff, b.glyphOff, t), lerpColor(a.highlight, b.highlight, t));
        }
    }

    // (claro: piedra cálida con un punto de verde, no blanco puro, para que no canse la vista; lo más claro son los botones)
    static final Theme LIGHT = new Theme(0xFF23261F, 0xFFB4B8AB, 0xFFCACDC1, 0xFFBFC3B6, 0xFF8C9184, 0xFFD8DACF, 0xFFE4E6DB,
            0xFF8A8F81, 0xFFBABEB1, 0xFF9EA395, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFFB2CF9F, 0xFF22561A, 0xFFBBC0B1, 0xFF20231D,
            0xFF4A4F45, 0xFF7F8577, 0xFFADB2A4, 0xFF8A2217, 0xFFBDC1B4, 0xFFD5D8CC, 0xFFDEE0D5, 0xFFADB1A4, 0xFF585D52, 0x48FFFFFF);
    static final Theme DARK = new Theme(0xFF0C0C0D, 0xFF262728, 0xFF323334, 0xFF3B3C3D, 0xFF161617, 0xFF4A4B4D, 0xFF5B5C5E,
            0xFF1F2021, 0xFF3A3B3C, 0xFF262728, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFF2E4727, 0xFF8FD16E, 0xFF3D3E40, 0xFFF2F2F2,
            0xFFB1B2B5, 0xFF6A6B6E, 0xFF434446, 0xFFFF6B5B, 0xFF242526, 0xFF27292A, 0xFF2F3130, 0xFF151516, 0xFF9C9DA0, 0x30FFFFFF);
    static Theme T = LIGHT;
    private float themeT = -1.0f;

    // ---- Medidas
    // (600 x 340, casi como los ajustes de Comfy's HUD: con 360 de alto, a escala de interfaz 3 en 1080p no cabía y la ventana se
    // encogía a 2/3, viéndose muy pequeña)
    static final int WINDOW_W = 600;
    static final int WINDOW_H = 340;
    private static final int ROW_H = 24;
    static final int TOGGLE_W = 30;
    static final int TOGGLE_H = 14;
    private static final int DONE_W = 90;
    private static final int DONE_H = 20;
    private static final float OPEN_MS = 260.0f;
    private static final float CLOSE_MS = 150.0f;

    // (UPDATES: solo los mods con una versión nueva en Modrinth; no sale si la comprobación está desactivada en los ajustes)
    enum Filter {
        ALL, CONFIG, COMFY, LIBS, DISABLED, UPDATES
    }

    // (VERSIONS: la versión nueva, si la hay, y todas las demás con sus cambios; solo sale si el mod está en Modrinth)
    enum Tab {
        INFO, PAGE, GALLERY, VERSIONS
    }

    private final CreatorSection creator = new CreatorSection(new CreatorSection.Ui() {
        @Override
        public boolean over(String key, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
            return ModMenuScreen.this.over(key, x0, y0, x1, y1, mouseX, mouseY);
        }

        @Override
        public float hover(String key, boolean over) {
            return ModMenuScreen.this.hover(key, over);
        }

        @Override
        public float pressed(String key) {
            return ModMenuScreen.this.pressed(key);
        }
    });
    private final Screen parent;
    private final List<ModEntry> loaded;
    private final List<ModEntry> disabled;
    private List<ModEntry> shown = List.of();
    private ModEntry selected;
    private Filter filter = Filter.ALL;
    private Tab tab = Tab.INFO;
    private EditBox search;
    // El panel de categorías (botón del embudo junto al buscador): las marcadas (vale cualquiera de ellas), si está abierto y cuántos mods
    // hay de cada una en la lista actual
    private final java.util.EnumSet<Categories.Category> activeCats = java.util.EnumSet.noneOf(Categories.Category.class);
    private boolean filtersOpen;
    private final int[] catCounts = new int[Categories.Category.values().length];
    private int seenCatVersion = -1;
    private int filterPanelBottom;

    private double listScroll;
    private double listScrollTarget;
    private double detailScroll;
    private double detailScrollTarget;
    private int detailContentH;
    private float markerY = Float.NaN;
    private long selectedAt = Long.MIN_VALUE / 2;
    // La foto de la galería que se ve en grande (-1 = ninguna)
    private int viewer = -1;
    private long viewerAt;

    private float fit = 1.0f;
    private final long openedAt = Util.getMillis();
    private long closingAt = -1;
    private long lastFrame = Util.getMillis();
    private float dt;
    private final Map<String, Float> anim = new HashMap<>();
    private String pressedKey;
    private long pressedAt;
    private String hoverKey;
    private long lastHoverSound;

    private int left;
    private int top;
    private int right;
    private int bottom;
    private int footerTop;
    private int listPanelLeft;
    private int listPanelRight;
    private int panelTop;
    private int panelBottom;
    private int detailLeft;
    private int detailRight;
    private int listTop;
    private int listBottom;
    private int chipsBottom;

    // Lo que se puede pulsar, apuntado al dibujar (en medidas de la ventana sin escalar)
    private record Hit(String key, int x0, int y0, int x1, int y1) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    // Líneas de texto con enlaces (para saber qué enlace se pulsa)
    private record TextHit(FormattedCharSequence line, int x, int y) {
    }

    private final List<TextHit> textHits = new ArrayList<>();
    // La descripción de Modrinth ya partida en líneas (se rehace si cambia el ancho, el mod o el tema)
    private List<Markdown.Line> pageLines;
    private String pageKey;
    // Lo mismo para el registro de cambios de la versión abierta
    private List<Markdown.Line> changelogLines;
    private String changelogKey;
    // Las actualizaciones: cuántos mods tienen (sin repetir los que van en el mismo jar) y la última vez que se miró
    private int updateCount;
    private final InstallDialog dialog = new InstallDialog();
    private int seenUpdatesVersion = -1;

    public ModMenuScreen(Screen parent) {
        super(Component.translatable("comfysmodmenu.title"));
        this.parent = parent;
        this.loaded = ModEntry.loadedMods();
        this.disabled = ModEntry.disabledMods();
        List<ModEntry> all = new ArrayList<>(loaded);
        all.addAll(disabled);
        Categories.start(all);
        // (una sola vez por partida, en segundo plano)
        Updates.start(all);
        sound(SoundEvents.UI_TOAST_IN, 1.25f, 0.45f);
    }

    @Override
    protected void init() {
        fit = fitScale(width, height);
        left = (width - WINDOW_W) / 2;
        top = (height - WINDOW_H) / 2;
        right = left + WINDOW_W;
        bottom = top + WINDOW_H;
        footerTop = bottom - 30;
        panelTop = top + 34;
        panelBottom = footerTop - 6;
        listPanelLeft = left + 8;
        listPanelRight = listPanelLeft + 250;
        detailLeft = listPanelRight + 8;
        detailRight = right - 8;
        String query = search == null ? "" : search.getValue();
        int searchW = 170;
        search = new EditBox(font, right - 8 - searchW + 18 - 24, top + 9, searchW - 22, 12, Component.translatable("comfysmodmenu.search"));
        search.setBordered(false);
        search.setValue(query);
        search.setResponder(text -> refresh());
        addWidget(search);
        refresh();
    }

    // ---- La lista: filtro + búsqueda

    private void refresh() {
        String query = ModEntry.normalize(search == null ? "" : search.getValue().trim());
        // Las actualizaciones: si se desactivó la comprobación, su filtro deja de existir
        seenUpdatesVersion = Updates.version();
        if (filter == Filter.UPDATES && Updates.state() == Updates.State.DISABLED) {
            filter = Filter.ALL;
        }
        List<ModEntry> withUpdate = updatedMods();
        updateCount = withUpdate.size();
        List<ModEntry> source = filter == Filter.DISABLED ? disabledView() : filter == Filter.UPDATES ? withUpdate : loaded;
        int[] counts = new int[catCounts.length];
        List<ModEntry> out = new ArrayList<>();
        for (ModEntry entry : source) {
            boolean ok = switch (filter) {
                case CONFIG -> entry.hasConfig();
                case COMFY -> entry.comfy;
                case LIBS -> entry.library;
                default -> true;
            };
            if (ok && (query.isEmpty() || entry.searchKey.contains(query))) {
                // Las categorías: se cuentan sobre lo que deja el filtro y la búsqueda; y si hay alguna marcada, vale con tener una de ellas
                java.util.Set<Categories.Category> cats = Categories.of(entry);
                for (Categories.Category c : cats) {
                    counts[c.ordinal()]++;
                }
                if (activeCats.isEmpty() || cats.stream().anyMatch(activeCats::contains)) {
                    out.add(entry);
                }
            }
        }
        System.arraycopy(counts, 0, catCounts, 0, counts.length);
        seenCatVersion = Categories.version();
        shown = out;
        if (selected == null && !shown.isEmpty()) {
            select(shown.get(0), false);
        }
        listScrollTarget = Mth.clamp(listScrollTarget, 0, maxListScroll());
    }

    // Desactivados: los archivos .jar.disabled y los mods cargados que se apagarán al reiniciar
    private List<ModEntry> disabledView() {
        List<ModEntry> out = new ArrayList<>(disabled);
        for (ModEntry entry : loaded) {
            if (!ModToggle.isOn(entry.info)) {
                out.add(entry);
            }
        }
        return out;
    }

    // Los mods con actualización (cargados y desactivados). Si varios van en el mismo jar, sale solo el primero (la actualización es del archivo)
    private List<ModEntry> updatedMods() {
        List<ModEntry> out = new ArrayList<>();
        java.util.Set<Updates.Update> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        List<ModEntry> all = new ArrayList<>(loaded);
        all.addAll(disabled);
        for (ModEntry entry : all) {
            Updates.Update update = Updates.of(entry);
            if (update != null && seen.add(update)) {
                out.add(entry);
            }
        }
        return out;
    }

    private void select(ModEntry entry, boolean withSound) {
        if (entry == selected) {
            return;
        }
        selected = entry;
        selectedAt = Util.getMillis();
        detailScroll = 0;
        detailScrollTarget = 0;
        viewer = -1;
        pageLines = null;
        changelogLines = null;
        openVersion = null;
        // En la lista de actualizaciones se ve directamente la versión nueva y sus cambios
        if (filter == Filter.UPDATES && Updates.of(entry) != null) {
            tab = Tab.VERSIONS;
        }
        // (las fotos del mod anterior se liberan)
        RemoteImages.releaseTemporary();
        Modrinth.ensure(entry);
        if (withSound) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.35f, 0.35f);
        }
    }

    private int listHeight() {
        return shown.size() * ROW_H;
    }

    private double maxListScroll() {
        return Math.max(0, listHeight() - (listBottom - listTop));
    }

    // ---- Animaciones

    static float clamp01(float v) {
        return Mth.clamp(v, 0.0f, 1.0f);
    }

    static float easeOut(float t) {
        float q = 1.0f - t;
        return 1.0f - q * q * q;
    }

    static float easeOutBack(float t) {
        float c1 = 1.4f;
        float c3 = c1 + 1.0f;
        float q = t - 1.0f;
        return 1.0f + c3 * q * q * q + c1 * q * q;
    }

    private float openProgress() {
        return clamp01((Util.getMillis() - openedAt) / OPEN_MS);
    }

    private float closeProgress() {
        return closingAt < 0 ? 0.0f : clamp01((Util.getMillis() - closingAt) / CLOSE_MS);
    }

    private float windowScale() {
        float open = 0.9f + 0.1f * easeOutBack(openProgress());
        return open * (1.0f - 0.06f * easeOut(closeProgress())) * fit;
    }

    // La escala para que la ventana quepa siempre, a píxeles enteros (letra nítida). La usan la lista de mods y la tienda: miden lo mismo
    static float fitScale(int width, int height) {
        float wanted = Math.min(1.0f, Math.min((width - 16) / (float) WINDOW_W, (height - 16) / (float) WINDOW_H));
        if (wanted >= 1.0f) {
            return 1.0f;
        }
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        float rounded = (float) (Math.max(1.0, Math.round(wanted * gui)) / gui);
        if (rounded > wanted + 0.01f) {
            rounded = (float) (Math.max(1.0, Math.floor(wanted * gui)) / gui);
        }
        return Math.min(1.0f, rounded);
    }

    private float windowAlpha() {
        return clamp01(openProgress() * 1.8f) * (1.0f - closeProgress());
    }

    private float approach(String key, float target, float seconds) {
        float current = anim.getOrDefault(key, target);
        float step = dt / seconds;
        current = current < target ? Math.min(target, current + step) : Math.max(target, current - step);
        anim.put(key, current);
        return current;
    }

    private float hover(String key, boolean over) {
        return approach("h:" + key, over ? 1.0f : 0.0f, 0.12f);
    }

    private float pressed(String key) {
        return key.equals(pressedKey) ? 1.0f - clamp01((Util.getMillis() - pressedAt) / 150.0f) : 0.0f;
    }

    private void press(String key) {
        pressedKey = key;
        pressedAt = Util.getMillis();
    }

    private double unscaleX(double mouseX) {
        float cx = (left + right) / 2.0f;
        return cx + (mouseX - cx) / windowScale();
    }

    private double unscaleY(double mouseY) {
        float cy = (top + bottom) / 2.0f;
        return cy + (mouseY - cy) / windowScale();
    }

    private boolean over(String key, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
        hits.add(new Hit(key, x0, y0, x1, y1));
        return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
    }

    // ---- Dibujo

    @Override
    public void render(GuiGraphics g, int screenMouseX, int screenMouseY, float partialTick) {
        long now = Util.getMillis();
        dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        ModIcons.pump();
        if (Categories.version() != seenCatVersion || Updates.version() != seenUpdatesVersion) {
            refresh();
        }
        RemoteImages.pump();
        float themeTarget = Config.DARK_MODE.get() ? 1.0f : 0.0f;
        themeT = themeT < 0.0f ? themeTarget
                : themeT < themeTarget ? Math.min(themeTarget, themeT + dt / 0.3f) : Math.max(themeTarget, themeT - dt / 0.3f);
        T = Theme.lerp(LIGHT, DARK, themeT * themeT * (3.0f - 2.0f * themeT));
        renderBackground(g, screenMouseX, screenMouseY, partialTick);
        int mouseX = (int) Math.floor(unscaleX(screenMouseX));
        int mouseY = (int) Math.floor(unscaleY(screenMouseY));
        float scale = windowScale();
        float cx = (left + right) / 2.0f;
        float cy = (top + bottom) / 2.0f;
        hits.clear();
        textHits.clear();
        listScroll += (listScrollTarget - listScroll) * Math.min(1.0, dt * 14.0);
        detailScroll += (detailScrollTarget - detailScroll) * Math.min(1.0, dt * 14.0);

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.pose().translate(-cx, -cy, 0.0f);
        g.setColor(1.0f, 1.0f, 1.0f, windowAlpha());

        drawWindow(g);
        drawTitleBar(g, mouseX, mouseY, partialTick);
        drawFilterPanel(g, mouseX, mouseY);
        drawList(g, mouseX, mouseY);
        drawDetail(g, mouseX, mouseY);
        drawFooter(g, mouseX, mouseY);
        if (viewer >= 0) {
            drawViewer(g, mouseX, mouseY);
        }
        // El aviso de actualizar (el mismo que el de la tienda)
        dialog.draw(g, font, selected != null && !CreatorLinks.of(selected).isEmpty(), left, top, right, bottom, () -> {
            hits.clear();
            hits.add(new Hit("dialog-bg", left, top, right, bottom));
        }, color -> Round.fill(g, left, top, right, bottom, 4, color), (key, label, x, y, primary, enabled) -> {
            int w = font.width(label) + 14;
            float sink = pressed(key);
            drawButton(g, x, y, w, 20, hover(key, enabled && over(key, x, y, x + w, y + 20, mouseX, mouseY)), sink, primary, enabled);
            g.drawString(font, label, x + 7, y + 6 + Math.round(2 * sink), !enabled ? T.subtext() : primary ? 0xFFFFFFFF : T.text(), false);
        });

        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        g.pose().popPose();

        String hovered = null;
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).contains(mouseX, mouseY)) {
                hovered = hits.get(i).key();
                break;
            }
        }
        hoverTick(hovered);
        if ("theme".equals(hovered) && closingAt < 0) {
            g.renderTooltip(font, Component.translatable(Config.DARK_MODE.get() ? "comfysmodmenu.theme_light" : "comfysmodmenu.theme_dark"),
                    screenMouseX, screenMouseY);
        }
        if ("filters".equals(hovered) && closingAt < 0 && !filtersOpen) {
            g.renderTooltip(font, Component.translatable("comfysmodmenu.filters"), screenMouseX, screenMouseY);
        }
        if (hovered != null && hovered.startsWith("rowupd:") && closingAt < 0) {
            int index = Integer.parseInt(hovered.substring(7));
            Updates.Update update = index < shown.size() ? Updates.of(shown.get(index)) : null;
            if (update != null) {
                g.renderTooltip(font, Component.translatable(Installer.staged(shown.get(index)) ? "comfysmodmenu.updates.ready_tooltip"
                        : "comfysmodmenu.updates.tooltip", versionOf(shown.get(index), update), update.newNumber()),
                        screenMouseX, screenMouseY);
            }
        }
        if (closingAt >= 0 && closeProgress() >= 1.0f) {
            finishClose();
        }
    }

    private void hoverTick(String key) {
        if (key != null && !key.equals(hoverKey) && Util.getMillis() - lastHoverSound > 40 && openProgress() >= 1.0f && closingAt < 0) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.07f);
            lastHoverSound = Util.getMillis();
        }
        hoverKey = key;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(0, 0, width, height, Math.round(0x70 * windowAlpha()) << 24 | 0x0E0B16);
    }

    private void drawWindow(GuiGraphics g) {
        Round.fill(g, left + 3, top + 4, right + 3, bottom + 4, 5, 0x55000000);
        Round.fill(g, left - 1, top - 1, right + 1, bottom + 1, 5, T.outline());
        Round.fill(g, left, top, right, bottom, 4, T.window());
        Round.top(g, left, top, right, top + 26, 4, T.bar());
        g.fill(left, top + 26, right, top + 27, T.barLine());
        Round.bottom(g, left, footerTop, right, bottom, 4, T.bar());
        g.fill(left, footerTop - 1, right, footerTop, T.barLine());
        panel(g, listPanelLeft, panelTop, listPanelRight, panelBottom);
        panel(g, detailLeft, panelTop, detailRight, panelBottom);
    }

    static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Round.fill(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 3, T.barLine());
        Round.fill(g, x0, y0, x1, y1, 2, T.panel());
    }

    private int themeX() {
        return search.getX() - 18 - 28;
    }

    // El botón de la TIENDA (a la izquierda del sol / la luna): abre el buscador de mods de Modrinth
    private void drawShopButton(GuiGraphics g, int mouseX, int mouseY) {
        if (!Config.USE_MODRINTH.get()) {
            return;
        }
        Component label = Component.translatable("comfysmodmenu.shop").withStyle(ChatFormatting.BOLD);
        int w = 11 + font.width(label) + 18;
        int x = themeX() - 4 - w;
        boolean on = over("shop", x, top + 3, x + w, top + 22, mouseX, mouseY);
        float sink = pressed("shop");
        drawButton(g, x, top + 3, w, 19, hover("shop", on), sink, true, true);
        int y = top + 7 + Math.round(2 * sink);
        drawIcon(g, STORE, x + 6, y, 0xFFFFFFFF);
        g.drawString(font, label, x + 22, y + 1, 0xFFFFFFFF, false);
    }

    private void drawTitleBar(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawShopButton(g, mouseX, mouseY);
        g.fill(left + 8, top + 7, left + 11, top + 20, T.accent());
        heading(g, title.getString(), left + 16, top + 9, 1.25f, T.text());
        int tx = themeX();
        boolean overTheme = over("theme", tx, top + 3, tx + 22, top + 22, mouseX, mouseY);
        float sink = pressed("theme");
        drawButton(g, tx, top + 3, 22, 19, hover("theme", overTheme), sink, false, true);
        int iy = top + 7 + Math.round(2 * sink);
        float night = themeT * themeT * (3.0f - 2.0f * themeT);
        if (night < 0.5f) {
            drawIcon(g, SUN, tx + 7, iy, withAlpha(0xFFF2B51F, 1.0f - night * 2.0f));
        } else {
            drawIcon(g, MOON, tx + 8, iy, withAlpha(0xFFC9D6FF, night * 2.0f - 1.0f));
        }
        search.setTextColor(T.text());
        search.setHint(Component.translatable("comfysmodmenu.search").withStyle(s -> s.withColor(T.subtext() & 0xFFFFFF)));
        int x0 = search.getX() - 18;
        int x1 = search.getX() + search.getWidth() + 4;
        int y0 = top + 5;
        int y1 = top + 21;
        boolean focused = search.isFocused();
        float h = hover("search", over("search", x0, y0, x1, y1, mouseX, mouseY));
        Round.fill(g, x0, y0, x1, y1, 2, focused ? T.accent() : T.outline());
        Round.fill(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 1, lerpColor(T.searchFace(), T.searchHover(), h));
        g.fill(x0 + 1 + 1, y0 + 1, x1 - 1 - 1, y0 + 2, T.searchShadow());
        if (focused) {
            g.fill(x0 + 1 + 1, y1 - 2, x1 - 1 - 1, y1 - 1, T.accentSoft());
        }
        drawIcon(g, MAGNIFIER, x0 + 5, y0 + 4, focused ? T.accent() : T.subtext());
        search.render(g, mouseX, mouseY, partialTick);
        // El botón de los FILTROS, justo a la derecha del buscador: un embudo. Verde si hay categorías marcadas (con cuántas en un numerito)
        int fx = right - 8 - 20;
        boolean overFilters = over("filters", fx, top + 3, fx + 20, top + 22, mouseX, mouseY);
        float fsink = Math.max(pressed("filters"), filtersOpen ? 0.5f : 0.0f);
        boolean any = !activeCats.isEmpty();
        drawButton(g, fx, top + 3, 20, 19, hover("filters", overFilters), fsink, any || filtersOpen, true);
        drawIcon(g, FUNNEL, fx + 6, top + 8 + Math.round(2 * fsink), any || filtersOpen ? 0xFFFFFFFF : T.text());
        if (any) {
            String n = String.valueOf(activeCats.size());
            int bw = Math.max(9, font.width(n) + 4);
            int bx = fx + 20 - bw + 3;
            int by = top + 1;
            Round.fill(g, bx, by, bx + bw, by + 9, 1, T.outline());
            Round.fill(g, bx + 1, by + 1, bx + bw - 1, by + 8, 1, T.restart());
            g.pose().pushPose();
            g.pose().translate(0.0f, 0.0f, 10.0f);
            g.drawString(font, n, bx + (bw - font.width(n)) / 2 + 1, by + 1, 0xFFFFFFFF, false);
            g.pose().popPose();
        }
    }

    // ---- El panel de categorías: se despliega desde arriba sobre la lista, con un chip por categoría (y cuántos mods tiene)

    private void drawFilterPanel(GuiGraphics g, int mouseX, int mouseY) {
        float open = approach("filters-panel", filtersOpen ? 1.0f : 0.0f, 0.18f);
        if (open <= 0.001f) {
            filterPanelBottom = panelTop - 2;
            return;
        }
        float e = easeOut(open);
        int x0 = listPanelLeft;
        int x1 = listPanelRight;
        // Primero se calcula la altura que necesitan los chips
        Categories.Category[] cats = Categories.Category.values();
        int y = panelTop + 22;
        int x = x0 + 6;
        int[] chipX = new int[cats.length];
        int[] chipY = new int[cats.length];
        int[] chipW = new int[cats.length];
        for (int i = 0; i < cats.length; i++) {
            String label = catLabel(cats[i]) + " " + catCounts[i];
            int w = font.width(label) + 10;
            if (x + w > x1 - 6) {
                x = x0 + 6;
                y += 18;
            }
            chipX[i] = x;
            chipY[i] = y;
            chipW[i] = w;
            x += w + 3;
        }
        int fullH = y + 16 + 28 - panelTop;
        int h = Math.round(fullH * e);
        int y1 = panelTop + h;
        filterPanelBottom = y1;
        // (todo lo que hay debajo del panel queda tapado: sus clics no llegan a la lista)
        hits.add(new Hit("filters-bg", x0, panelTop, x1, y1));
        clip(g, x0 - 1, panelTop - 1, x1 + 1, y1 + 2);
        int slide = Math.round((1.0f - e) * -fullH);
        g.pose().pushPose();
        g.pose().translate(0.0f, slide, 0.0f);
        Round.fill(g, x0 - 1, panelTop - 1, x1 + 1, panelTop + fullH + 1, 3, T.barLine());
        Round.fill(g, x0, panelTop, x1, panelTop + fullH, 2, T.window());
        Round.bottom(g, x0, panelTop + fullH - 2, x1, panelTop + fullH, 2, T.buttonShadow());
        // Título y, mientras se analizan los mods, el progreso
        g.fill(x0 + 6, panelTop + 6, x0 + 8, panelTop + 15, T.accent());
        heading(g, Component.translatable("comfysmodmenu.filters_title").getString(), x0 + 12, panelTop + 7, 1.0f, T.text());
        String status = !Categories.finished()
                ? Component.translatable("comfysmodmenu.filters_progress", Categories.done(), Categories.total()).getString()
                : Categories.offline() ? Component.translatable("comfysmodmenu.filters_offline").getString() : "";
        if (!status.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth(status, x1 - x0 - 110), x1 - 6 - Math.min(font.width(status), x1 - x0 - 110), panelTop + 7,
                    Categories.offline() ? T.restart() : T.subtext(), false);
        }
        boolean live = open >= 0.99f;
        for (int i = 0; i < cats.length; i++) {
            String key = "cat:" + cats[i].name();
            boolean on = live && over(key, chipX[i], chipY[i], chipX[i] + chipW[i], chipY[i] + 16, mouseX, mouseY);
            boolean picked = activeCats.contains(cats[i]);
            float sink = pressed(key);
            boolean empty = catCounts[i] == 0 && !picked;
            drawButton(g, chipX[i], chipY[i], chipW[i], 16, hover(key, on), sink, picked, !empty);
            int tx = chipX[i] + 5;
            int ty = chipY[i] + 4 + Math.round(2 * sink);
            String name = catLabel(cats[i]);
            int nameColor = picked ? 0xFFFFFFFF : empty ? T.subtext() : T.text();
            g.drawString(font, name, tx, ty, nameColor, false);
            g.drawString(font, " " + catCounts[i], tx + font.width(name), ty, picked ? 0xFFDDF5D0 : T.subtext(), false);
        }
        // Abajo: "Limpiar" (quita todas) y cuántos mods quedan
        int by = y + 22;
        String clear = Component.translatable("comfysmodmenu.filters_clear").getString();
        int cw = font.width(clear) + 14;
        boolean overClear = live && !activeCats.isEmpty() && over("cats-clear", x0 + 6, by, x0 + 6 + cw, by + 16, mouseX, mouseY);
        float csink = pressed("cats-clear");
        drawButton(g, x0 + 6, by, cw, 16, hover("cats-clear", overClear), csink, false, !activeCats.isEmpty());
        g.drawString(font, clear, x0 + 13, by + 4 + Math.round(2 * csink), activeCats.isEmpty() ? T.subtext() : T.text(), false);
        String result = Component.translatable("comfysmodmenu.count", shown.size()).getString();
        g.drawString(font, result, x1 - 8 - font.width(result), by + 4, T.accentText(), false);
        g.pose().popPose();
        g.disableScissor();
    }

    static String catLabel(Categories.Category c) {
        return Component.translatable("comfysmodmenu.cat." + c.name().toLowerCase(Locale.ROOT)).getString();
    }

    private void heading(GuiGraphics g, String text, int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD), 0, 0, color, false);
        g.pose().popPose();
    }

    // ---- Columna izquierda: filtros, contador y lista

    private void drawList(GuiGraphics g, int mouseX, int mouseY) {
        // Los filtros (como botoncitos; el elegido, verde). Si no caben en una fila, pasan a la siguiente
        int x = listPanelLeft + 4;
        int y = Math.max(panelTop + 4, filterPanelBottom + 6);
        Updates.State updates = Updates.state();
        for (Filter f : Filter.values()) {
            if (f == Filter.UPDATES && updates == Updates.State.DISABLED) {
                continue;
            }
            Component label = Component.translatable("comfysmodmenu.filter." + f.name().toLowerCase(Locale.ROOT));
            // (el de actualizaciones lleva cuántas hay: "Actualizaciones (3)"; mientras se buscan, unos puntitos)
            String extra = f != Filter.UPDATES ? ""
                    : " (" + (updates == Updates.State.CHECKING || updates == Updates.State.IDLE ? "…" : updates == Updates.State.ERROR ? "!" : updateCount)
                            + ")";
            int w = font.width(label) + font.width(extra) + 10;
            if (x + w > listPanelRight - 4) {
                x = listPanelLeft + 4;
                y += 18;
            }
            String key = "filter:" + f.name();
            boolean on = over(key, x, y, x + w, y + 16, mouseX, mouseY);
            float sink = pressed(key);
            drawButton(g, x, y, w, 16, hover(key, on), sink, f == filter, true);
            int ty = y + 4 + Math.round(2 * sink);
            g.drawString(font, label, x + 5, ty, f == filter ? 0xFFFFFFFF : T.text(), false);
            if (!extra.isEmpty()) {
                int extraColor = f == filter ? 0xFFDDF5D0 : updates == Updates.State.ERROR ? T.restart() : updateCount > 0 ? T.accentText() : T.subtext();
                g.drawString(font, extra, x + 5 + font.width(label), ty, extraColor, false);
            }
            x += w + 3;
        }
        chipsBottom = y + 16;
        if (filter == Filter.UPDATES) {
            // En la lista de actualizaciones: cómo va la comprobación y el botón para volver a comprobar
            String status = switch (updates) {
                case CHECKING, IDLE -> Component.translatable("comfysmodmenu.updates.checking").getString() + ".".repeat((int) ((Util.getMillis() / 350) % 4));
                case ERROR -> Component.translatable("comfysmodmenu.updates.offline").getString();
                default -> Component.translatable("comfysmodmenu.updates.count", updateCount).getString();
            };
            Component again = Component.translatable("comfysmodmenu.updates.recheck");
            int bw = font.width(again) + 12;
            int bx = listPanelRight - 6 - bw;
            int by = chipsBottom + 3;
            boolean busy = updates == Updates.State.CHECKING;
            boolean overAgain = !busy && over("recheck", bx, by, bx + bw, by + 16, mouseX, mouseY);
            float sink = pressed("recheck");
            drawButton(g, bx, by, bw, 16, hover("recheck", overAgain), sink, false, !busy);
            g.drawString(font, again, bx + 6, by + 4 + Math.round(2 * sink), busy ? T.subtext() : T.text(), false);
            g.drawString(font, font.plainSubstrByWidth(status, bx - listPanelLeft - 10), listPanelLeft + 6, chipsBottom + 7,
                    updates == Updates.State.ERROR ? T.restart() : T.subtext(), false);
            listTop = chipsBottom + 23;
        } else {
            // Cuántos hay
            int total = filter == Filter.DISABLED ? disabledView().size() : loaded.size();
            String count = shown.size() == total ? Component.translatable("comfysmodmenu.count", total).getString()
                    : Component.translatable("comfysmodmenu.count_of", shown.size(), total).getString();
            g.drawString(font, count, listPanelLeft + 6, chipsBottom + 4, T.subtext(), false);
            listTop = chipsBottom + 15;
        }
        listBottom = panelBottom - 3;
        g.fill(listPanelLeft + 3, listTop - 2, listPanelRight - 3, listTop - 1, T.separator());

        listScrollTarget = Mth.clamp(listScrollTarget, 0, maxListScroll());
        clip(g, listPanelLeft, listTop, listPanelRight, listBottom);
        int scroll = (int) Math.round(listScroll);
        int rowLeft = listPanelLeft + 3;
        int rowRight = listPanelRight - 7;
        // El marcador del mod elegido (verde claro con borde verde), que se desliza
        int sel = shown.indexOf(selected);
        if (sel >= 0) {
            float target = listTop + sel * ROW_H - scroll;
            markerY = Float.isNaN(markerY) || Math.abs(target - markerY) > 400 ? target : markerY + (target - markerY) * Math.min(1.0f, dt * 18.0f);
            int my = Math.round(markerY);
            Round.fill(g, rowLeft, my, rowRight, my + ROW_H - 2, 2, T.accent());
            Round.fill(g, rowLeft + 1, my + 1, rowRight - 1, my + ROW_H - 3, 1, T.accentSoft());
            g.fill(rowLeft + 1, my + 1, rowLeft + 3, my + ROW_H - 3, T.accent());
        }
        // Solo las filas que se ven
        int first = Math.max(0, scroll / ROW_H);
        int last = Math.min(shown.size() - 1, (scroll + listBottom - listTop) / ROW_H);
        for (int i = first; i <= last; i++) {
            ModEntry entry = shown.get(i);
            int ry = listTop + i * ROW_H - scroll;
            boolean on = mouseY >= listTop && mouseY < listBottom && mouseX >= rowLeft && mouseX < rowRight && mouseY >= ry && mouseY < ry + ROW_H - 2;
            if (mouseY >= listTop && mouseY < listBottom) {
                hits.add(new Hit("row:" + i, rowLeft, Math.max(ry, listTop), rowRight, Math.min(ry + ROW_H - 2, listBottom)));
            }
            float h = hover("row:" + entry.id, on && entry != selected);
            if (h > 0.01f) {
                Round.fill(g, rowLeft, ry, rowRight, ry + ROW_H - 2, 2, withAlpha(T.rowHover(), h));
            }
            drawModIcon(g, entry, rowLeft + 5, ry + 3, 16);
            boolean isOff = !entry.loaded() ? entry.file.getFileName().toString().endsWith(".disabled") : !ModToggle.isOn(entry.info);
            int textX = rowLeft + 26;
            int room = rowRight - textX - 4;
            String badge = isOff ? Component.translatable("comfysmodmenu.badge_off").getString() : "";
            int badgeW = badge.isEmpty() ? 0 : font.width(badge) + 6;
            // ¿Tiene actualización? Una flecha verde a la derecha (al pasar el ratón dice cuál)
            Updates.Update update = Updates.of(entry);
            int updateW = update == null ? 0 : 11 + (badgeW > 0 ? 2 : 0);
            int nameColor = isOff ? T.disabled() : entry == selected ? T.accentText() : entry.comfy ? T.accentText() : T.text();
            g.drawString(font, font.plainSubstrByWidth(entry.name, room - badgeW - updateW), textX, ry + 3, nameColor, false);
            if (update != null && filter == Filter.UPDATES) {
                // (en la lista de actualizaciones, la versión que tienes → la nueva)
                String from = font.plainSubstrByWidth(versionOf(entry, update), room / 2 - 8);
                String to = " → " + update.newNumber();
                g.drawString(font, from, textX, ry + 13, T.subtext(), false);
                g.drawString(font, font.plainSubstrByWidth(to, room - font.width(from)), textX + font.width(from), ry + 13, T.accentText(), false);
            } else {
                g.drawString(font, font.plainSubstrByWidth(entry.version.isEmpty() ? entry.id : entry.version, room), textX, ry + 13, T.subtext(), false);
            }
            if (!badge.isEmpty()) {
                int bx = rowRight - badgeW - 2;
                Round.fill(g, bx, ry + 2, bx + badgeW, ry + 12, 1, T.restart());
                g.drawString(font, badge, bx + 3, ry + 3, 0xFFFFFFFF, false);
            }
            if (update != null) {
                int ux = rowRight - badgeW - updateW - 2;
                Round.fill(g, ux, ry + 2, ux + 11, ry + 12, 1, T.accentShadow());
                g.fill(ux + 1, ry + 2, ux + 10, ry + 11, T.accent());
                // (una marca de hecho si ya está descargada)
                drawIcon(g, Installer.staged(entry) ? CHECK : ARROW_UP, ux + 2, ry + 3, 0xFFFFFFFF);
                if (mouseY >= listTop && mouseY < listBottom) {
                    hits.add(new Hit("rowupd:" + i, ux, ry + 2, ux + 11, ry + 12));
                }
            }
        }
        if (shown.isEmpty()) {
            Component empty = Component.translatable("comfysmodmenu.empty");
            if (filter == Filter.UPDATES && search.getValue().isBlank() && activeCats.isEmpty()) {
                empty = Component.translatable(switch (updates) {
                    case CHECKING, IDLE -> "comfysmodmenu.updates.checking";
                    case ERROR -> "comfysmodmenu.updates.offline_long";
                    default -> "comfysmodmenu.updates.none";
                });
            }
            int ey = listTop + 20;
            for (FormattedCharSequence line : font.split(empty, listPanelRight - listPanelLeft - 24)) {
                g.drawCenteredString(font, line, (listPanelLeft + listPanelRight) / 2, ey, T.subtext());
                ey += 10;
            }
        }
        g.disableScissor();
        scrollbar(g, listPanelRight - 6, listTop, listBottom, listHeight(), listScroll);
    }

    // (también para la tienda y el editor de ajustes) content = lo alto que es todo lo que se desplaza. Si cabe entero, no hay barra
    static void scrollbar(GuiGraphics g, int x, int y0, int y1, int content, double scroll) {
        int view = y1 - y0;
        if (content > view) {
            ScrollBar.draw(g, x, ScrollBar.WIDTH, y0, y1, view / (double) content, scroll / (content - view), T.separator(),
                    lerpColor(T.buttonShadow(), T.subtext(), 0.55f));
        }
    }

    // El icono de un mod: su logo; si no tiene, el de Modrinth (si ya se sabe); si tampoco, su inicial sobre un color propio
    private void drawModIcon(GuiGraphics g, ModEntry entry, int x, int y, int size) {
        if (entry.id.equals("minecraft") || entry.id.equals("neoforge")) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0.0f);
            g.pose().scale(size / 16.0f, size / 16.0f, 1.0f);
            if (windowAlpha() > 0.9f) {
                g.renderItem(new ItemStack(entry.id.equals("minecraft") ? Items.GRASS_BLOCK : Items.ANVIL), 0, 0);
            }
            g.pose().popPose();
            return;
        }
        ModIcons.Icon icon = ModIcons.get(entry);
        if (icon != null && icon.texture() != null) {
            blitFitted(g, icon.texture(), icon.width(), icon.height(), x, y, size);
            return;
        }
        if (ModIcons.isLoading(icon)) {
            Round.fill(g, x, y, x + size, y + size, Round.ofIcon(size), T.separator());
            return;
        }
        String remote = Modrinth.iconUrl(entry);
        if (remote != null) {
            RemoteImages.Image image = RemoteImages.get(remote, 64, true);
            if (image.texture() != null) {
                blitFitted(g, image.texture(), image.width(), image.height(), x, y, size);
                return;
            }
        }
        int color = 0xFF000000 | java.awt.Color.HSBtoRGB((entry.id.hashCode() & 0xFFFF) / 65535.0f, 0.45f, 0.75f);
        Round.fill(g, x, y, x + size, y + size, Round.ofIcon(size), color);
        String letter = entry.name.substring(0, 1).toUpperCase(Locale.ROOT);
        float s = size / 16.0f;
        g.pose().pushPose();
        g.pose().translate(x + size / 2.0f, y + size / 2.0f - 4 * s, 0.0f);
        g.pose().scale(s, s, 1.0f);
        g.drawCenteredString(font, Component.literal(letter).withStyle(ChatFormatting.BOLD), 0, 0, 0xFFFFFFFF);
        g.pose().popPose();
    }

    // La imagen de su icono, para el fondo de la cabecera: su logo o, si no tiene, el de Modrinth (sin textura = ninguno, o aún cargando)
    private static RemoteImages.Image iconOf(ModEntry entry) {
        if (entry.id.equals("minecraft") || entry.id.equals("neoforge")) {
            return RemoteImages.FAILED;
        }
        ModIcons.Icon icon = ModIcons.get(entry);
        if (icon != null && icon.texture() != null) {
            return new RemoteImages.Image(icon.texture(), icon.width(), icon.height());
        }
        return ModIcons.isLoading(icon) ? RemoteImages.LOADING : RemoteImages.get(Modrinth.iconUrl(entry), 64, true);
    }

    static void blitFitted(GuiGraphics g, net.minecraft.resources.ResourceLocation texture, int w, int h, int x, int y, int size) {
        float k = size / (float) Math.max(w, h);
        int dw = Math.max(1, Math.round(w * k));
        int dh = Math.max(1, Math.round(h * k));
        Round.image(g, texture, x + (size - dw) / 2, y + (size - dh) / 2, dw, dh, 0, 0, w, h, w, h, Round.ofIcon(size));
    }

    // ---- Columna derecha: el mod elegido

    private void drawDetail(GuiGraphics g, int mouseX, int mouseY) {
        if (selected == null) {
            return;
        }
        ModEntry e = selected;
        float enter = easeOut(clamp01((Util.getMillis() - selectedAt) / 200.0f));
        int shift = Math.round((1.0f - enter) * 12.0f);
        int x0 = detailLeft + 8 + shift;
        int y0 = panelTop + 8;
        int x1 = detailRight - 8;
        clip(g, detailLeft, panelTop, detailRight, panelBottom);
        // Cabecera: icono grande, nombre, versión y autores, sobre su icono difuminado (como en la tienda)
        boolean backdrop = Backdrop.draw(g, iconOf(e), detailLeft, panelTop, detailRight, y0 + 62, clamp01(themeT));
        int soft = lerpColor(T.subtext(), T.text(), 0.4f);
        drawModIcon(g, e, x0, y0, 36);
        int tx = x0 + 44;
        String name = e.name.toUpperCase(Locale.ROOT);
        float scale = font.width(Component.literal(name).withStyle(ChatFormatting.BOLD)) * 1.25f <= x1 - tx ? 1.25f : 1.0f;
        heading(g, font.plainSubstrByWidth(name, (int) ((x1 - tx) / scale) - 6), tx, y0 + 1, scale, T.text());
        String line2 = (e.version.isEmpty() ? "" : Component.translatable("comfysmodmenu.version", e.version).getString() + "  ·  ") + e.id;
        g.drawString(font, font.plainSubstrByWidth(line2, x1 - tx), tx, y0 + 15, soft, false);
        if (!e.authors.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.authors", e.authors).getString(), x1 - tx), tx, y0 + 26,
                    soft, false);
        }
        // Pestañas: INFO / PÁGINA / GALERÍA / VERSIONES (si está en Modrinth)
        Updates.Update update = Updates.of(e);
        Modrinth.Result page = Modrinth.get(e);
        boolean versions = update != null || page.project() != null;
        if (tab == Tab.VERSIONS && !versions && page.status() != Modrinth.Status.LOADING) {
            tab = Tab.INFO;
        }
        int bx = x0;
        int by = y0 + 42;
        for (Tab t : Tab.values()) {
            if (t == Tab.VERSIONS && !versions) {
                continue;
            }
            Component label = Component.translatable("comfysmodmenu.tab." + t.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD);
            int w = font.width(label) + 14;
            String key = "tab:" + t.name();
            boolean on = over(key, bx, by, bx + w, by + 17, mouseX, mouseY);
            float sink = pressed(key);
            drawButton(g, bx, by, w, 17, hover(key, on), sink, t == tab, true);
            // (la de las versiones, en verde si hay una nueva aunque no esté elegida, para que se vea)
            int color = t == tab ? 0xFFFFFFFF : t == Tab.VERSIONS && update != null ? T.accentText() : T.text();
            g.drawString(font, label, bx + 7, by + 4 + Math.round(2 * sink), color, false);
            bx += w + 3;
        }
        int cTop = by + 23;
        int cBottom = panelBottom - 4;
        if (!backdrop) {
            g.fill(detailLeft + 4, cTop - 3, detailRight - 4, cTop - 2, T.separator());
        }
        g.disableScissor();
        clip(g, detailLeft, cTop, detailRight, cBottom);
        int scroll = (int) Math.round(detailScroll);
        int startY = cTop + 2 - scroll;
        int end = switch (tab) {
            case INFO -> drawInfo(g, e, x0, startY, x1, cTop, cBottom, mouseX, mouseY);
            case PAGE -> {
                int y = drawPage(g, e, x0, startY, x1, cTop, cBottom, mouseX, mouseY);
                // Al final, apoyar y seguir a su creador
                List<CreatorLinks.Link> links = CreatorLinks.of(e);
                if (links.isEmpty()) {
                    creator.none();
                    yield y;
                }
                yield creator.draw(g, font, links, e.authors.isEmpty() ? e.name : e.authors, x0, x1 - 4, y + 14, startY, cTop, cBottom, mouseX, mouseY, clamp01(themeT)) + 4;
            }
            case GALLERY -> drawGallery(g, e, x0, startY, x1, cTop, cBottom, mouseX, mouseY);
            case VERSIONS -> drawVersions(g, e, update, update != null ? update.projectId() : page.project() == null ? null : page.project().id(), x0, startY, x1, cTop, cBottom, mouseX, mouseY);
        };
        g.disableScissor();
        detailContentH = end - startY;
        double max = Math.max(0, detailContentH - (cBottom - cTop) + 4);
        detailScrollTarget = Mth.clamp(tab == Tab.PAGE ? creator.steer(detailScrollTarget, detailScroll, max) : detailScrollTarget, 0, max);
        scrollbar(g, detailRight - 6, cTop, cBottom, detailContentH + 4, detailScroll);
        this.detailTop = cTop;
        this.detailBottom = cBottom;
    }

    private int detailTop;
    private int detailBottom;

    // Un botón con texto (para la columna de la derecha). Devuelve su ancho
    private int textButton(GuiGraphics g, String key, Component label, int x, int y, boolean primary, int mouseX, int mouseY, int clipTop,
            int clipBottom) {
        int w = font.width(label) + 16;
        boolean on = mouseY >= clipTop && mouseY < clipBottom && over(key, x, Math.max(y, clipTop), x + w, Math.min(y + 20, clipBottom), mouseX, mouseY);
        float sink = pressed(key);
        drawButton(g, x, y, w, 20, hover(key, on), sink, primary, true);
        g.drawString(font, label, x + 8, y + 6 + Math.round(2 * sink), primary ? 0xFFFFFFFF : T.text(), false);
        return w;
    }

    // La versión que tienes de un mod con actualización (la de Modrinth si se sabe; si no, la del propio mod)
    private static String versionOf(ModEntry e, Updates.Update update) {
        return update.installedNumber() != null ? update.installedNumber() : e.version;
    }

    private int drawInfo(GuiGraphics g, ModEntry e, int x0, int y, int x1, int cTop, int cBottom, int mouseX, int mouseY) {
        // Si tiene actualización: un aviso verde arriba (versión que tienes → la nueva) con el botón para actualizar
        // (o, si no se puede desde aquí, para verla en Modrinth)
        Updates.Update update = Updates.of(e);
        if (update != null) {
            boolean staged = Installer.staged(e);
            boolean can = !staged && Installer.canUpdate(e);
            Component open = Component.translatable(staged ? "comfysmodmenu.updates.undo" : can ? "comfysmodmenu.updates.install" : "comfysmodmenu.updates.open");
            int bw = font.width(open) + 16;
            Round.fill(g, x0, y, x1, y + 38, 2, T.accent());
            Round.fill(g, x0 + 1, y + 1, x1 - 1, y + 37, 1, T.accentSoft());
            drawIcon(g, ARROW_UP, x0 + 7, y + 7, T.accentText());
            int room = x1 - x0 - bw - 30;
            heading(g, font.plainSubstrByWidth(Component.translatable(staged ? "comfysmodmenu.updates.ready"
                    : "comfysmodmenu.updates.available").getString(), room), x0 + 18, y + 7, 1.0f,
                    T.accentText());
            String from = font.plainSubstrByWidth(versionOf(e, update), room / 2);
            g.drawString(font, from, x0 + 7, y + 22, T.subtext(), false);
            g.drawString(font, font.plainSubstrByWidth(" → " + update.newNumber(), room + 11 - font.width(from)), x0 + 7 + font.width(from), y + 22,
                    T.text(), false);
            textButton(g, staged ? "update-undo" : can ? "update-install" : "update-page", open, x1 - 9 - bw, y + 9, !staged, mouseX, mouseY, cTop, cBottom);
            y += 46;
        }
        // Botones: AJUSTES (si tiene), carpeta de mods, su página
        int bx = x0;
        if (e.hasConfig()) {
            bx += textButton(g, "config", Component.translatable("comfysmodmenu.settings").withStyle(ChatFormatting.BOLD), bx, y, true, mouseX, mouseY,
                    cTop, cBottom) + 4;
        }
        bx += textButton(g, "folder", Component.translatable("comfysmodmenu.folder"), bx, y, false, mouseX, mouseY, cTop, cBottom) + 4;
        Modrinth.Result remote = Modrinth.get(e);
        if (remote.project() != null) {
            textButton(g, "modrinth", Component.translatable("comfysmodmenu.open_modrinth"), bx, y, false, mouseX, mouseY, cTop, cBottom);
        } else if (e.url != null && e.url.startsWith("http")) {
            textButton(g, "website", Component.translatable("comfysmodmenu.website"), bx, y, false, mouseX, mouseY, cTop, cBottom);
        }
        y += 28;
        // El interruptor: activado / desactivado
        boolean toggleable = e.loaded() ? ModToggle.canToggle(e.info) : e.file != null;
        boolean on = e.loaded() ? ModToggle.isOn(e.info) : !e.file.getFileName().toString().endsWith(".disabled");
        Round.fill(g, x0, y, x1, y + 24, 2, T.window());
        g.drawString(font, Component.translatable("comfysmodmenu.enabled").withStyle(ChatFormatting.BOLD), x0 + 6, y + 8, T.text(), false);
        if (toggleable) {
            int tx = x1 - TOGGLE_W - 6;
            boolean overToggle = mouseY >= cTop && mouseY < cBottom && over("toggle", tx - 2, y + 3, x1, y + 21, mouseX, mouseY);
            float knob = approach("knob:" + e.id + e.loaded(), on ? 1.0f : 0.0f, 0.15f);
            boolean free = !e.loaded() || !on || ModToggle.neededBy(e.info).isEmpty();
            drawToggle(g, tx, y + 5, knob, free, hover("toggle", overToggle));
        } else {
            String why = Component.translatable("comfysmodmenu.cannot").getString();
            g.drawString(font, why, x1 - 6 - font.width(why), y + 8, T.subtext(), false);
        }
        y += 28;
        // Otro mod encendido lo necesita: no se puede apagar (el juego no arrancaría)
        List<String> neededBy = toggleable && e.loaded() && on ? ModToggle.neededBy(e.info) : List.of();
        if (!neededBy.isEmpty()) {
            String who = String.join(", ", neededBy.subList(0, Math.min(4, neededBy.size()))) + (neededBy.size() > 4 ? " +" + (neededBy.size() - 4) : "");
            for (FormattedCharSequence line : font.split(Component.translatable("comfysmodmenu.needed_by", who), x1 - x0)) {
                g.drawString(font, line, x0, y, T.subtext(), false);
                y += 10;
            }
            y += 2;
        }
        // Aviso rojo: se aplicará al reiniciar
        boolean changed = e.loaded() ? !on : on;
        if (toggleable && changed) {
            for (FormattedCharSequence line : font.split(Component.translatable(e.loaded() ? "comfysmodmenu.restart" : "comfysmodmenu.will_load"),
                    x1 - x0)) {
                g.drawString(font, line, x0, y, T.restart(), false);
                y += 10;
            }
            y += 2;
        }
        if (e.loaded() && toggleable) {
            List<String> siblings = ModToggle.siblings(e.info);
            if (!siblings.isEmpty()) {
                for (FormattedCharSequence line : font.split(Component.translatable("comfysmodmenu.siblings", String.join(", ", siblings)), x1 - x0)) {
                    g.drawString(font, line, x0, y, T.subtext(), false);
                    y += 10;
                }
                y += 2;
            }
        }
        // Datos de Modrinth (si ya se saben): descargas, seguidores y categorías
        if (remote.project() != null) {
            Modrinth.Project p = remote.project();
            String stats = Component.translatable("comfysmodmenu.stats", compact(p.downloads()), compact(p.followers())).getString();
            if (!p.categories().isEmpty()) {
                stats += "  ·  " + String.join(", ", p.categories());
            }
            for (FormattedCharSequence line : font.split(Component.literal(stats), x1 - x0)) {
                g.drawString(font, line, x0, y, T.accentText(), false);
                y += 10;
            }
            y += 2;
        }
        // Sus categorías, como etiquetas (de Modrinth y de lo que trae el jar)
        java.util.Set<Categories.Category> tags = Categories.of(e);
        if (!tags.isEmpty()) {
            int tx = x0;
            for (Categories.Category c : tags) {
                String label = catLabel(c);
                int w = font.width(label) + 8;
                if (tx + w > x1) {
                    tx = x0;
                    y += 14;
                }
                Round.fill(g, tx, y, tx + w, y + 12, 2, T.accent());
                Round.fill(g, tx + 1, y + 1, tx + w - 1, y + 11, 1, T.accentSoft());
                g.drawString(font, label, tx + 4, y + 2, T.accentText(), false);
                tx += w + 3;
            }
            y += 17;
        }
        if (!e.license.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.license", e.license).getString(), x1 - x0), x0, y,
                    T.subtext(), false);
            y += 12;
        }
        if (!e.loaded()) {
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.file", e.file.getFileName().toString()).getString(),
                    x1 - x0), x0, y, T.subtext(), false);
            y += 12;
        }
        g.fill(x0, y + 2, x1, y + 3, T.separator());
        y += 8;
        // La descripción (con ajuste de línea)
        String description = e.description.isEmpty() ? Component.translatable("comfysmodmenu.no_description").getString() : e.description;
        for (FormattedCharSequence line : font.split(Component.literal(description), x1 - x0 - 4)) {
            if (y > cTop - 12 && y < cBottom + 2) {
                g.drawString(font, line, x0, y, T.text(), false);
            }
            y += 10;
        }
        return y;
    }

    static String compact(long n) {
        if (n >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", n / 1_000_000.0);
        }
        if (n >= 1_000) {
            return String.format(Locale.ROOT, "%.1fk", n / 1_000.0);
        }
        return Long.toString(n);
    }

    // Lo que pasa con Modrinth (cargando, no está, sin conexión). Devuelve dónde acaba
    private int drawRemoteStatus(GuiGraphics g, ModEntry e, Modrinth.Result remote, int x0, int y, int x1, int cTop, int cBottom, int mouseX,
            int mouseY) {
        if (remote.status() == Modrinth.Status.LOADING) {
            int dots = (int) ((Util.getMillis() / 350) % 4);
            g.drawString(font, Component.translatable("comfysmodmenu.loading").getString() + ".".repeat(dots), x0, y + 4, T.subtext(), false);
            return y + 20;
        }
        if (remote.status() == Modrinth.Status.ERROR) {
            g.drawString(font, Component.translatable("comfysmodmenu.offline"), x0, y + 4, T.restart(), false);
            textButton(g, "retry", Component.translatable("comfysmodmenu.retry"), x0, y + 18, false, mouseX, mouseY, cTop, cBottom);
            return y + 44;
        }
        for (FormattedCharSequence line : font.split(Component.translatable("comfysmodmenu.not_on_modrinth"), x1 - x0)) {
            g.drawString(font, line, x0, y + 4, T.subtext(), false);
            y += 10;
        }
        textButton(g, "curseforge", Component.translatable("comfysmodmenu.search_curseforge"), x0, y + 10, false, mouseX, mouseY, cTop, cBottom);
        return y + 36;
    }

    private int drawPage(GuiGraphics g, ModEntry e, int x0, int y, int x1, int cTop, int cBottom, int mouseX, int mouseY) {
        Modrinth.Result remote = Modrinth.get(e);
        if (remote.project() == null) {
            return drawRemoteStatus(g, e, remote, x0, y, x1, cTop, cBottom, mouseX, mouseY);
        }
        Modrinth.Project p = remote.project();
        textButton(g, "modrinth", Component.translatable("comfysmodmenu.open_modrinth"), x0, y, false, mouseX, mouseY, cTop, cBottom);
        y += 28;
        int width = x1 - x0 - 4;
        String key = p.id() + "|" + width + "|" + Config.DARK_MODE.get();
        if (pageLines == null || !key.equals(pageKey)) {
            // (con los colores del tema elegido: si cambia de modo, se rehace)
            Theme theme = Config.DARK_MODE.get() ? DARK : LIGHT;
            pageLines = Markdown.render(p.body(), font, width, theme.text(), theme.accentText(), theme.subtext());
            pageKey = key;
        }
        for (Markdown.Line line : pageLines) {
            if (line.separator()) {
                g.fill(x0, y + 3, x1, y + 4, T.separator());
            } else if (line.text() != null && y > cTop - 12 && y < cBottom + 2) {
                g.drawString(font, line.text(), x0, y, T.text(), false);
                textHits.add(new TextHit(line.text(), x0, y));
            }
            y += line.height();
        }
        return y;
    }

    // La pestaña VERSIONES. Arriba, si hay una nueva: la que tienes y la nueva, y los botones (actualizar o deshacer / verla en Modrinth).
    // Debajo, todas las de este Minecraft, como en la página de Modrinth: al pulsar una se ven sus cambios (Markdown, con enlaces que se pueden
    // pulsar) y con su botón se cambia a ella, sea más nueva o más vieja
    private int drawVersions(GuiGraphics g, ModEntry e, Updates.Update update, String projectId, int x0, int y, int x1, int cTop, int cBottom,
            int mouseX, int mouseY) {
        if (projectId == null) {
            g.drawString(font, Component.translatable("comfysmodmenu.versions.loading"), x0, y + 2, T.subtext(), false);
            return y + 14;
        }
        String staged = Installer.stagedVersion(e);
        boolean can = staged == null && Installer.canChange(e);
        if (update != null) {
            y = drawUpdate(g, e, update, staged, can, x0, y, x1, cTop, cBottom, mouseX, mouseY);
        } else if (staged != null) {
            textButton(g, "update-undo", Component.translatable("comfysmodmenu.updates.undo"), x0, y, false, mouseX, mouseY, cTop, cBottom);
            y += 26;
        }
        // Ya descargada, o por qué no se puede cambiar desde aquí
        if (!can) {
            String note = staged != null ? "ready_note" : e.loaded() && ModToggle.canToggle(e.info) || !e.loaded() ? "off_note" : "manual_note";
            for (FormattedCharSequence line : font.split(Component.translatable("comfysmodmenu.updates." + note), x1 - x0)) {
                g.drawString(font, line, x0, y, staged != null ? T.accentText() : T.subtext(), false);
                y += 10;
            }
            y += 4;
        }
        heading(g, Component.translatable("comfysmodmenu.versions.title", Shop.gameVersion()).getString(), x0, y + 2, 1.0f, T.text());
        y += 16;
        Versions.Result result = Versions.of(e, projectId);
        if (result.versions() == null || result.versions().isEmpty()) {
            g.drawString(font, Component.translatable("comfysmodmenu.versions." + (result.failed() ? "failed" : result.versions() == null ? "loading" : "none")),
                    x0, y, T.subtext(), false);
            if (result.failed()) {
                textButton(g, "versions-retry", Component.translatable("comfysmodmenu.retry"), x0, y + 14, false, mouseX, mouseY, cTop, cBottom);
                y += 26;
            }
            return y + 14;
        }
        // (al entrar, abierta la nueva; si no hay, todas cerradas)
        String open = openVersion != null ? openVersion : update != null ? update.newId() : "";
        for (Versions.Version v : result.versions()) {
            boolean ready = v.id().equals(staged);
            if (y > cTop - 28 && y < cBottom) {
                String key = "ver:" + v.id();
                boolean over = mouseY >= cTop && mouseY < cBottom && over(key, x0, Math.max(y, cTop), x1, Math.min(y + 26, cBottom), mouseX, mouseY);
                Round.fill(g, x0, y, x1, y + 26, 2, v.installed() || ready ? T.accentSoft() : lerpColor(T.window(), T.rowHover(), hover(key, over)));
                int end = x1 - 6;
                if (v.installed() || ready || !can) {
                    String label = v.installed() ? Component.translatable("comfysmodmenu.versions.installed").getString()
                            : ready ? Component.translatable("comfysmodmenu.versions.ready").getString() : "";
                    end -= font.width(label);
                    g.drawString(font, label, end, y + 9, T.accentText(), false);
                } else {
                    Component label = Component.translatable("comfysmodmenu.versions.install");
                    end -= font.width(label) + 13;
                    textButton(g, "verinst:" + v.id(), label, end, y + 3, false, mouseX, mouseY, cTop, cBottom);
                }
                int room = end - x0 - 12;
                g.drawString(font, font.plainSubstrByWidth(v.number(), room), x0 + 6, y + 4, v.installed() ? T.accentText() : T.text(), false);
                String type = "release".equals(v.type()) ? "" : v.type() + "  ·  ";
                String detail = v.published().substring(0, Math.min(10, v.published().length())) + "  ·  "
                        + Component.translatable("comfysmodmenu.versions.downloads", compact(v.downloads())).getString();
                g.drawString(font, type, x0 + 6, y + 15, T.restart(), false);
                g.drawString(font, font.plainSubstrByWidth(detail, room - font.width(type)), x0 + 6 + font.width(type), y + 15, T.subtext(), false);
            }
            y += 28;
            if (v.id().equals(open)) {
                y = drawChangelog(g, v.id(), v.changelog(), x0 + 6, y + 2, x1 - 4, cTop, cBottom) + 8;
            }
        }
        return y;
    }

    // La versión con sus cambios abiertos (null = la que toque al entrar; "" = ninguna)
    private String openVersion;

    private int drawUpdate(GuiGraphics g, ModEntry e, Updates.Update update, String staged, boolean can, int x0, int y, int x1, int cTop, int cBottom,
            int mouseX, int mouseY) {
        int half = (x1 - x0) / 2 - 4;
        g.drawString(font, Component.translatable("comfysmodmenu.updates.installed"), x0, y + 2, T.subtext(), false);
        g.drawString(font, Component.translatable("comfysmodmenu.updates.new"), x0 + half + 8, y + 2, T.subtext(), false);
        g.drawString(font, Component.literal(font.plainSubstrByWidth(versionOf(e, update), half - 8)).withStyle(ChatFormatting.BOLD), x0, y + 13,
                T.text(), false);
        drawIcon(g, ARROW_RIGHT, x0 + half - 4, y + 13, T.accent());
        g.drawString(font, Component.literal(font.plainSubstrByWidth(update.newNumber(), half - 8)).withStyle(ChatFormatting.BOLD), x0 + half + 8,
                y + 13, T.accentText(), false);
        y += 26;
        // (el nombre de la versión, si dice algo más que su número, y la fecha)
        String detail = update.newName() != null && !update.newName().equals(update.newNumber()) ? update.newName() : "";
        if (update.published() != null && update.published().length() >= 10) {
            String date = Component.translatable("comfysmodmenu.updates.published", update.published().substring(0, 10)).getString();
            detail = detail.isEmpty() ? date : detail + "  ·  " + date;
        }
        if (!detail.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth(detail, x1 - x0), x0, y, T.subtext(), false);
            y += 14;
        }
        int bx = x0;
        if (staged != null || can) {
            Component label = can ? Component.translatable("comfysmodmenu.updates.install").withStyle(ChatFormatting.BOLD)
                    : Component.translatable("comfysmodmenu.updates.undo");
            bx += textButton(g, can ? "update-install" : "update-undo", label, bx, y, can, mouseX, mouseY, cTop, cBottom) + 4;
        }
        textButton(g, "update-page", Component.translatable("comfysmodmenu.updates.open"), bx, y, staged == null && !can, mouseX, mouseY, cTop, cBottom);
        return y + 26;
    }

    private int drawChangelog(GuiGraphics g, String id, String text, int x0, int y, int x1, int cTop, int cBottom) {
        if (text == null || text.isBlank()) {
            g.drawString(font, Component.translatable("comfysmodmenu.updates.no_changelog"), x0, y, T.subtext(), false);
            return y + 12;
        }
        int width = x1 - x0;
        String key = id + "|" + width + "|" + Config.DARK_MODE.get();
        if (changelogLines == null || !key.equals(changelogKey)) {
            Theme theme = Config.DARK_MODE.get() ? DARK : LIGHT;
            changelogLines = Markdown.render(text, font, width, theme.text(), theme.accentText(), theme.subtext());
            changelogKey = key;
        }
        for (Markdown.Line line : changelogLines) {
            if (line.separator()) {
                g.fill(x0, y + 3, x1, y + 4, T.separator());
            } else if (line.text() != null && y > cTop - 12 && y < cBottom + 2) {
                g.drawString(font, line.text(), x0, y, T.text(), false);
                textHits.add(new TextHit(line.text(), x0, y));
            }
            y += line.height();
        }
        return y;
    }

    private int drawGallery(GuiGraphics g, ModEntry e, int x0, int y, int x1, int cTop, int cBottom, int mouseX, int mouseY) {
        Modrinth.Result remote = Modrinth.get(e);
        if (remote.project() == null) {
            return drawRemoteStatus(g, e, remote, x0, y, x1, cTop, cBottom, mouseX, mouseY);
        }
        List<Modrinth.GalleryImage> images = remote.project().gallery();
        if (images.isEmpty()) {
            g.drawString(font, Component.translatable("comfysmodmenu.no_gallery"), x0, y + 4, T.subtext(), false);
            return y + 20;
        }
        int gap = 6;
        int cols = 3;
        int cellW = (x1 - x0 - 4 - gap * (cols - 1)) / cols;
        int cellH = cellW * 9 / 16;
        int rowH = cellH + 14;
        for (int i = 0; i < images.size(); i++) {
            int cx = x0 + (i % cols) * (cellW + gap);
            int cy = y + (i / cols) * (rowH + gap);
            // Solo las miniaturas que se ven piden su imagen
            if (cy + rowH < cTop || cy > cBottom) {
                continue;
            }
            String key = "photo:" + i;
            boolean on = mouseY >= cTop && mouseY < cBottom && over(key, cx, Math.max(cy, cTop), cx + cellW, Math.min(cy + cellH, cBottom), mouseX, mouseY);
            float h = hover(key, on);
            // (el borde solo sale al pasar el ratón: así se ven redondeadas y limpias)
            if (on) {
                Round.fill(g, cx - 1, cy - 1, cx + cellW + 1, cy + cellH + 1, 5, T.accent());
            }
            Round.fill(g, cx, cy, cx + cellW, cy + cellH, 4, T.window());
            drawRemote(g, images.get(i), 256, cx, cy, cellW, cellH);
            if (h > 0.01f) {
                Round.fill(g, cx, cy, cx + cellW, cy + cellH, 4, withAlpha(0x40FFFFFF, h));
            }
            String caption = images.get(i).title() == null ? "" : images.get(i).title();
            g.drawString(font, font.plainSubstrByWidth(caption, cellW), cx, cy + cellH + 3, T.subtext(), false);
        }
        return y + ((images.size() + cols - 1) / cols) * (rowH + gap);
    }

    // Una foto de la galería, encajada en el recuadro (sin deformar). Mientras llega, "cargando"; si no se puede leer, un aviso
    private void drawRemote(GuiGraphics g, Modrinth.GalleryImage photo, int max, int x, int y, int w, int h) {
        RemoteImages.Image image = RemoteImages.get(photo.rawUrl() != null ? photo.rawUrl() : photo.url(), max, false);
        if (image == RemoteImages.FAILED && photo.url() != null && photo.rawUrl() != null) {
            image = RemoteImages.get(photo.url(), max, false);
        }
        if (image.texture() != null) {
            if (max <= 256) {
                Round.cover(g, image, x, y, w, h, 4);
            } else {
                Round.contain(g, image, x, y, w, h, 5);
            }
        } else if (image == RemoteImages.LOADING) {
            int dots = (int) ((Util.getMillis() / 350) % 4);
            g.drawCenteredString(font, ".".repeat(dots + 1), x + w / 2, y + h / 2 - 4, T.subtext());
        } else {
            for (FormattedCharSequence line : font.split(Component.translatable("comfysmodmenu.open_browser"), w - 6)) {
                g.drawCenteredString(font, line, x + w / 2, y + h / 2 - 4, T.subtext());
                y += 10;
            }
        }
    }

    // La foto en grande, encima de la ventana: flechas para pasar, título y descripción abajo, y una X para cerrar
    private void drawViewer(GuiGraphics g, int mouseX, int mouseY) {
        Modrinth.Result remote = selected == null ? null : Modrinth.get(selected);
        if (remote == null || remote.project() == null || viewer >= remote.project().gallery().size()) {
            viewer = -1;
            return;
        }
        List<Modrinth.GalleryImage> images = remote.project().gallery();
        Modrinth.GalleryImage photo = images.get(viewer);
        float appear = easeOut(clamp01((Util.getMillis() - viewerAt) / 180.0f));
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        hits.clear();
        Round.fill(g, left, top, right, bottom, 4, withAlpha(0xE0101112, appear));
        int pad = 30;
        int ix0 = left + pad;
        int iy0 = top + 14;
        int ix1 = right - pad;
        int iy1 = bottom - 44;
        drawRemote(g, photo, 1024, ix0, iy0, ix1 - ix0, iy1 - iy0);
        // Título y descripción
        String title = photo.title() == null ? "" : photo.title();
        g.drawCenteredString(font, Component.literal(title).withStyle(ChatFormatting.BOLD), (left + right) / 2, iy1 + 6, 0xFFFFFFFF);
        if (photo.description() != null) {
            g.drawCenteredString(font, font.plainSubstrByWidth(photo.description(), right - left - 40), (left + right) / 2, iy1 + 18, 0xFFB1B2B5);
        }
        g.drawCenteredString(font, (viewer + 1) + " / " + images.size(), (left + right) / 2, bottom - 12, 0xFF8C8D90);
        // Flechas y X
        int my = (iy0 + iy1) / 2 - 10;
        if (images.size() > 1) {
            boolean prev = over("prev", left + 4, my, left + 24, my + 20, mouseX, mouseY);
            drawButton(g, left + 4, my, 20, 20, hover("prev", prev), pressed("prev"), false, true);
            drawIcon(g, ARROW_LEFT, left + 10, my + 6, T.text());
            boolean next = over("next", right - 24, my, right - 4, my + 20, mouseX, mouseY);
            drawButton(g, right - 24, my, 20, 20, hover("next", next), pressed("next"), false, true);
            drawIcon(g, ARROW_RIGHT, right - 18, my + 6, T.text());
        }
        boolean close = over("close-viewer", right - 24, top + 4, right - 4, top + 22, mouseX, mouseY);
        drawButton(g, right - 24, top + 4, 20, 18, hover("close-viewer", close), pressed("close-viewer"), false, true);
        drawIcon(g, CROSS, right - 18, top + 9, T.text());
        boolean browser = over("photo-browser", left + 4, bottom - 24, left + 4 + font.width(Component.translatable("comfysmodmenu.open_browser")) + 16,
                bottom - 4, mouseX, mouseY);
        int bw = font.width(Component.translatable("comfysmodmenu.open_browser")) + 16;
        drawButton(g, left + 4, bottom - 24, bw, 20, hover("photo-browser", browser), pressed("photo-browser"), false, true);
        g.drawString(font, Component.translatable("comfysmodmenu.open_browser"), left + 12, bottom - 18, T.text(), false);
        g.pose().popPose();
    }

    // ---- Abajo: el estado y "Hecho"

    private int changes() {
        // (apagados, encendidos, instalados desde la tienda y actualizados)
        int n = ModToggle.pendingCount() + Installer.count() + Installer.stagedCount();
        for (ModEntry entry : disabled) {
            if (!entry.file.getFileName().toString().endsWith(".disabled")) {
                n++;
            }
        }
        return n;
    }

    // "Cerrar juego" pide un segundo clic en 4 s (el juego se cierra)
    private boolean restartArmed;
    private long restartArmedAt;

    private void drawFooter(GuiGraphics g, int mouseX, int mouseY) {
        int changes = changes();
        Component status = changes > 0 ? Component.translatable("comfysmodmenu.status_restart", changes)
                : Component.translatable("comfysmodmenu.status_idle", loaded.size(), disabled.size());
        int doneX = right - 8 - DONE_W;
        int doneY = footerTop + 5;
        boolean showRestart = changes > 0;
        int rx = doneX - 6 - DONE_W;
        int textEnd = showRestart ? rx : doneX;
        // (lleva a la sección de su creador, al final de su PÁGINA)
        if (selected != null && !CreatorLinks.of(selected).isEmpty()) {
            textEnd = creator.button(g, font, textEnd - 6, doneY, DONE_H, mouseX, mouseY);
        }
        if (restartArmed && System.currentTimeMillis() - restartArmedAt > 4000) {
            restartArmed = false;
        }
        String statusText = font.plainSubstrByWidth(status.getString(), textEnd - left - 24);
        g.drawString(font, statusText, left + 12, footerTop + 11, changes > 0 ? T.restart() : T.subtext(), false);
        // (y, en verde, cuántos mods tienen actualización)
        if (updateCount > 0) {
            String more = "  ·  " + Component.translatable("comfysmodmenu.updates.footer", updateCount).getString();
            int mx = left + 12 + font.width(statusText);
            if (mx + font.width(more) <= textEnd - 8) {
                g.drawString(font, more, mx, footerTop + 11, T.accentText(), false);
            }
        }
        // Con cambios pendientes: botón "Cerrar juego" junto a "Hecho" (al abrirlo otra vez desde el launcher ya están los cambios)
        if (showRestart) {
            boolean ron = over("restart", rx, doneY, rx + DONE_W, doneY + DONE_H, mouseX, mouseY);
            float rsink = pressed("restart");
            drawButton(g, rx, doneY, DONE_W, DONE_H, hover("restart", ron), rsink, false, true);
            g.drawCenteredString(font, Component.translatable(restartArmed ? "comfysmodmenu.restart_confirm" : "comfysmodmenu.restart_now"),
                    rx + DONE_W / 2, doneY + 6 + Math.round(2 * rsink), T.restart());
        }
        boolean on = over("done", doneX, doneY, doneX + DONE_W, doneY + DONE_H, mouseX, mouseY);
        float sink = pressed("done");
        drawButton(g, doneX, doneY, DONE_W, DONE_H, hover("done", on), sink, true, true);
        g.drawCenteredString(font, Component.translatable("comfysmodmenu.done").withStyle(ChatFormatting.BOLD), doneX + DONE_W / 2,
                doneY + 6 + Math.round(2 * sink), 0xFFFFFFFF);
    }

    // ---- Controles al estilo Bedrock

    static void drawButton(GuiGraphics g, int x, int y, int w, int h, float hover, float press, boolean primary, boolean enabled) {
        int face = !enabled ? T.disabledFace() : primary ? lerpColor(T.accent(), T.accentHover(), hover) : lerpColor(T.button(), T.buttonHover(), hover);
        int shadow = !enabled ? T.disabledShadow() : primary ? T.accentShadow() : T.buttonShadow();
        int lip = 2 - Math.round(2 * press);
        int y0 = y + (2 - lip);
        Round.fill(g, x, y0, x + w, y + h, 2, T.outline());
        Round.fill(g, x + 1, y0 + 1, x + w - 1, y + h - 1, 1, shadow);
        Round.top(g, x + 1, y0 + 1, x + w - 1, y + h - 1 - lip, 1, face);
        g.fill(x + 1 + 1, y0 + 1, x + w - 1 - 1, y0 + 2, primary ? 0x40FFFFFF : T.highlight());
    }

    static void drawToggle(GuiGraphics g, int x, int y, float t, boolean editable, float hover) {
        float e = t * t * (3.0f - 2.0f * t);
        Round.fill(g, x, y, x + TOGGLE_W, y + TOGGLE_H, 2, T.outline());
        Round.fill(g, x + 1, y + 1, x + TOGGLE_W - 1, y + TOGGLE_H - 1, 1, lerpColor(T.toggleOff(), T.accent(), e));
        int iAlpha = Math.round(255 * e);
        if (iAlpha > 4) {
            g.fill(x + 7, y + 4, x + 8, y + TOGGLE_H - 4, iAlpha << 24 | 0xFFFFFF);
        }
        int oAlpha = Math.round(255 * (1.0f - e));
        if (oAlpha > 4) {
            int ox = x + TOGGLE_W - 10;
            int color = oAlpha << 24 | (T.glyphOff() & 0xFFFFFF);
            g.fill(ox, y + 4, ox + 4, y + 5, color);
            g.fill(ox, y + TOGGLE_H - 5, ox + 4, y + TOGGLE_H - 4, color);
            g.fill(ox - 1, y + 5, ox, y + TOGGLE_H - 5, color);
            g.fill(ox + 4, y + 5, ox + 5, y + TOGGLE_H - 5, color);
        }
        int kx = x + Math.round((TOGGLE_W - TOGGLE_H) * e);
        Round.fill(g, kx, y, kx + TOGGLE_H, y + TOGGLE_H, 2, T.outline());
        Round.fill(g, kx + 1, y + 1, kx + TOGGLE_H - 1, y + TOGGLE_H - 1, 1, T.buttonShadow());
        Round.top(g, kx + 1, y + 1, kx + TOGGLE_H - 1, y + TOGGLE_H - 3, 1, editable ? lerpColor(T.button(), T.buttonHover(), hover) : T.disabledFace());
    }

    // ---- Iconos en pixel art

    // La tienda: un puesto con su toldo a rayas, la puerta y el escaparate
    static final String[] STORE = { "XXXXXXXXXXX", "X.X.X.X.X.X", "X.X.X.X.X.X", "XXXXXXXXXXX", ".X.......X.", ".X.XXX.XXX.", ".X.X.X.X.X.", ".X.X.X.XXX.", ".XXX.XXXXX." };
    static final String[] SUN = { "X..X..X.", ".X.X.X..", "..XXX...", "XXXXXXX.", "..XXX...", ".X.X.X..", "X..X..X.", "........" };
    static final String[] MOON = { "..XXX...", ".XX.....", "XX......", "XX......", "XX......", ".XX.....", "..XXX...", "........" };
    static final String[] MAGNIFIER = { ".XXX....", "X...X...", "X...X...", "X...X...", ".XXXX...", "....XX..", ".....XX.", "......X." };
    static final String[] ARROW_LEFT = { "...X....", "..XX....", ".XXXXXX.", "XXXXXXX.", ".XXXXXX.", "..XX....", "...X....", "........" };
    static final String[] ARROW_RIGHT = { "....X...", "....XX..", "XXXXXX..", "XXXXXXX.", "XXXXXX..", "....XX..", "....X...", "........" };
    static final String[] ARROW_UP = { "...X....", "..XXX...", ".XXXXX..", "XXXXXXX.", "..XXX...", "..XXX...", "..XXX...", "........" };
    static final String[] FUNNEL = { "XXXXXXXX", ".XXXXXX.", "..XXXX..", "...XX...", "...XX...", "...XX...", "...XXX..", "........" };
    static final String[] CHECK = { "........", "......X.", ".....XX.", "X...XX..", "XX.XX...", ".XXX....", "..X.....", "........" };
    static final String[] HEART = { ".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..." };
    static final String[] HEART_EMPTY = { ".XX.XX.", "X..X..X", "X.....X", ".X...X.", "..X.X..", "...X..." };
    static final String[] CROSS = { "X.....X.", ".X...X..", "..X.X...", "...X....", "..X.X...", ".X...X..", "X.....X.", "........" };

    static void drawIcon(GuiGraphics g, String[] icon, int x, int y, int color) {
        for (int row = 0; row < icon.length; row++) {
            for (int col = 0; col < icon[row].length(); col++) {
                if (icon[row].charAt(col) == 'X') {
                    g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
                }
            }
        }
    }

    static void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Matrix4f m = g.pose().last().pose();
        Vector3f a = m.transformPosition(x0, y0, 0.0f, new Vector3f());
        Vector3f b = m.transformPosition(x1, y1, 0.0f, new Vector3f());
        g.enableScissor((int) Math.floor(Math.min(a.x, b.x)), (int) Math.floor(Math.min(a.y, b.y)), (int) Math.ceil(Math.max(a.x, b.x)),
                (int) Math.ceil(Math.max(a.y, b.y)));
    }

    static int lerpColor(int a, int b, float t) {
        int aa = (a >>> 24) & 255, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24) & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 255) * clamp01(alpha));
        return a << 24 | (color & 0xFFFFFF);
    }

    static void sound(SoundEvent event, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    // ---- Ratón

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        if (closingAt >= 0) {
            return true;
        }
        double mx = unscaleX(screenX);
        double my = unscaleY(screenY);
        String key = null;
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).contains(mx, my)) {
                key = hits.get(i).key();
                break;
            }
        }
        // Con el aviso de actualizar abierto, solo valen sus botones
        if (Installer.job().phase() != Installer.Phase.IDLE) {
            if (key != null && !key.equals("dialog-bg")) {
                press(key);
                click("confirm".equals(key) ? 1.2f : 0.95f);
                dialogAction(key);
            }
            return true;
        }
        if ("search".equals(key)) {
            search.setFocused(true);
            setFocused(search);
            search.mouseClicked(Math.max(mx, search.getX()), my, button);
            return true;
        }
        search.setFocused(false);
        // El panel de categorías
        if ("filters".equals(key)) {
            press(key);
            filtersOpen = !filtersOpen;
            sound(filtersOpen ? SoundEvents.UI_TOAST_IN : SoundEvents.UI_TOAST_OUT, 1.6f, 0.4f);
            return true;
        }
        if (key != null && key.startsWith("cat:")) {
            press(key);
            Categories.Category c = Categories.Category.valueOf(key.substring(4));
            if (!activeCats.remove(c)) {
                activeCats.add(c);
            }
            listScrollTarget = 0;
            refresh();
            click(activeCats.contains(c) ? 1.25f : 0.9f);
            return true;
        }
        if ("cats-clear".equals(key)) {
            press(key);
            activeCats.clear();
            refresh();
            click(0.9f);
            return true;
        }
        if ("filters-bg".equals(key)) {
            return true;
        }
        if (filtersOpen && viewer < 0) {
            // (un clic fuera del panel lo cierra)
            filtersOpen = false;
        }
        if (viewer >= 0) {
            clickViewer(key);
            return true;
        }
        // Enlaces de la página de Modrinth
        if (key == null && (tab == Tab.PAGE || tab == Tab.VERSIONS) && my >= detailTop && my < detailBottom) {
            for (TextHit hit : textHits) {
                if (my >= hit.y() && my < hit.y() + 9) {
                    Style style = font.getSplitter().componentStyleAtWidth(hit.line(), (int) mx - hit.x());
                    if (style != null && style.getClickEvent() != null && style.getClickEvent().getAction() == ClickEvent.Action.OPEN_URL) {
                        openLink(style.getClickEvent().getValue());
                        return true;
                    }
                }
            }
        }
        if (key == null) {
            return super.mouseClicked(screenX, screenY, button);
        }
        if (key.startsWith("row:")) {
            int index = Integer.parseInt(key.substring(4));
            if (index < shown.size()) {
                select(shown.get(index), true);
            }
            return true;
        }
        if (key.startsWith("rowupd:")) {
            // (la flecha verde de una fila: elige el mod y abre su actualización)
            int index = Integer.parseInt(key.substring(7));
            if (index < shown.size()) {
                select(shown.get(index), true);
                if (tab != Tab.VERSIONS && Updates.of(selected) != null) {
                    tab = Tab.VERSIONS;
                    detailScroll = 0;
                    detailScrollTarget = 0;
                    selectedAt = Util.getMillis();
                }
            }
            return true;
        }
        press(key);
        if (key.equals("coffee")) {
            if (tab != Tab.PAGE) {
                tab = Tab.PAGE;
                detailScroll = 0;
                detailScrollTarget = 0;
                selectedAt = Util.getMillis();
            }
            creator.go();
            click(1.2f);
            return true;
        }
        if (key.startsWith("social:")) {
            List<CreatorLinks.Link> links = selected == null ? List.of() : CreatorLinks.of(selected);
            int i = Integer.parseInt(key.split(":")[1]);
            if (i < links.size()) {
                openLink(links.get(i).url());
            }
            return true;
        }
        if (key.startsWith("filter:")) {
            filter = Filter.valueOf(key.substring(7));
            listScrollTarget = 0;
            refresh();
            click(1.1f);
            return true;
        }
        if (key.startsWith("tab:")) {
            Tab next = Tab.valueOf(key.substring(4));
            if (next != tab) {
                tab = next;
                detailScroll = 0;
                detailScrollTarget = 0;
                selectedAt = Util.getMillis();
                sound(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.6f);
            }
            return true;
        }
        if (key.startsWith("ver:")) {
            Updates.Update update = Updates.of(selected);
            String id = key.substring(4);
            boolean isOpen = id.equals(openVersion) || openVersion == null && update != null && id.equals(update.newId());
            openVersion = isOpen ? "" : id;
            click(isOpen ? 0.95f : 1.15f);
            return true;
        }
        if (key.startsWith("verinst:")) {
            click(1.2f);
            Installer.planVersion(selected, key.substring(8));
            return true;
        }
        if (key.startsWith("photo:")) {
            viewer = Integer.parseInt(key.substring(6));
            viewerAt = Util.getMillis();
            sound(SoundEvents.UI_TOAST_IN, 1.5f, 0.4f);
            return true;
        }
        switch (key) {
            case "theme" -> {
                boolean dark = !Config.DARK_MODE.get();
                Config.DARK_MODE.set(dark);
                Config.DARK_MODE.save();
                sound(SoundEvents.UI_BUTTON_CLICK.value(), dark ? 0.8f : 1.3f, 0.5f);
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, dark ? 0.7f : 1.4f, 0.6f);
            }
            case "restart" -> {
                if (!restartArmed) {
                    // Primer clic: pide confirmación; el segundo, cierra el juego
                    click(1.0f);
                    restartArmed = true;
                    restartArmedAt = System.currentTimeMillis();
                } else {
                    click(0.8f);
                    ModToggle.closeGame();
                }
            }
            case "shop" -> {
                sound(SoundEvents.VILLAGER_YES, 1.15f, 0.35f);
                click(1.2f);
                minecraft.setScreen(new ShopScreen(this));
            }
            case "done" -> {
                click(1.0f);
                onClose();
            }
            case "config" -> {
                click(1.0f);
                openConfig(selected);
            }
            case "folder" -> {
                click(1.0f);
                Util.getPlatform().openFile(ModToggle.modsDir().toFile());
            }
            case "modrinth" -> {
                Modrinth.Result r = Modrinth.get(selected);
                if (r.project() != null) {
                    openLink(r.project().pageUrl());
                }
            }
            case "website" -> openLink(selected.url);
            case "curseforge" -> openLink("https://www.curseforge.com/minecraft/search?search="
                    + java.net.URLEncoder.encode(selected.name, java.nio.charset.StandardCharsets.UTF_8));
            case "retry" -> {
                click(1.0f);
                Modrinth.retry(selected);
            }
            case "toggle" -> toggle(selected);
            case "update-page" -> {
                Updates.Update update = Updates.of(selected);
                if (update != null) {
                    openLink(update.pageUrl());
                }
            }
            case "update-install" -> {
                click(1.2f);
                Installer.planUpdate(selected);
            }
            case "update-undo" -> {
                click(0.85f);
                Installer.undoUpdate(selected);
            }
            case "versions-retry" -> {
                click(1.0f);
                Modrinth.Project project = Modrinth.get(selected).project();
                Updates.Update update = Updates.of(selected);
                Versions.retry(update != null ? update.projectId() : project.id());
            }
            case "recheck" -> {
                click(1.0f);
                Updates.recheck();
            }
            default -> {
            }
        }
        return true;
    }

    private void dialogAction(String key) {
        switch (key) {
            case "confirm" -> Installer.confirm();
            case "dismiss" -> Installer.dismiss();
            case "close-now" -> ModToggle.closeGame();
            case "coffee" -> {
                Installer.dismiss();
                if (tab != Tab.PAGE) {
                    tab = Tab.PAGE;
                    detailScroll = 0;
                    detailScrollTarget = 0;
                    selectedAt = Util.getMillis();
                }
                creator.go();
            }
            default -> {
            }
        }
    }

    private void clickViewer(String key) {
        Modrinth.Result r = Modrinth.get(selected);
        int size = r.project() == null ? 0 : r.project().gallery().size();
        if (key == null || "close-viewer".equals(key)) {
            viewer = -1;
            sound(SoundEvents.UI_TOAST_OUT, 1.5f, 0.4f);
            return;
        }
        press(key);
        switch (key) {
            case "prev" -> {
                viewer = Math.floorMod(viewer - 1, Math.max(1, size));
                click(0.9f);
            }
            case "next" -> {
                viewer = Math.floorMod(viewer + 1, Math.max(1, size));
                click(1.1f);
            }
            case "photo-browser" -> {
                Modrinth.GalleryImage photo = r.project().gallery().get(viewer);
                openLink(photo.rawUrl() != null ? photo.rawUrl() : photo.url());
            }
            default -> {
            }
        }
    }

    private void click(float pitch) {
        sound(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.5f);
    }

    private void toggle(ModEntry e) {
        if (e.loaded()) {
            boolean on = ModToggle.isOn(e.info);
            if (on && !ModToggle.neededBy(e.info).isEmpty()) {
                sound(SoundEvents.VILLAGER_NO, 1.1f, 0.35f);
                return;
            }
            ModToggle.set(e.info, !on);
            sound(SoundEvents.UI_BUTTON_CLICK.value(), on ? 0.85f : 1.25f, 0.5f);
        } else {
            boolean on = !e.file.getFileName().toString().endsWith(".disabled");
            Path old = e.file;
            e.file = ModToggle.setDisabledFile(e.file, !on);
            ModIcons.rename(old.getFileName().toString(), e.file.getFileName().toString());
            sound(SoundEvents.UI_BUTTON_CLICK.value(), on ? 0.85f : 1.25f, 0.5f);
        }
    }

    private void openConfig(ModEntry e) {
        if (e == null || e.info == null || minecraft == null) {
            return;
        }
        var container = ModList.get().getModContainerById(e.id);
        if (container.isEmpty()) {
            return;
        }
        // Los mods Comfy's: su pestaña en el menú de ajustes de Comfy's HUD (el de la tecla J), si está instalado
        Screen packScreen = comfyPackSettings(e.id);
        if (packScreen != null) {
            minecraft.setScreen(packScreen);
            return;
        }
        var factory = IConfigScreenFactory.getForMod(e.info);
        if (ConfigEditorScreen.supports(e.id)) {
            // Sus archivos de ajustes con nuestro editor (estilo Bedrock). Si además tiene pantalla propia, se puede abrir con "Pantalla original"
            java.util.function.Supplier<Screen> original = factory.isPresent() ? () -> factory.get().createScreen(container.get(), this) : null;
            minecraft.setScreen(new ConfigEditorScreen(this, e.id, e.name, original));
        } else if (factory.isPresent()) {
            // Solo tiene su pantalla propia (la dibuja el mod: no se puede pintar con nuestro estilo)
            openSafely(minecraft, this, () -> factory.get().createScreen(container.get(), this));
        }
    }

    // Abre la pantalla de ajustes PROPIA de un mod sin dejar que un fallo suyo tumbe el juego: algunos mods (p. ej. Artifacts) fallan al
    // abrir sus ajustes fuera de un mundo porque su config aún no está cargada. Si falla, se vuelve a la pantalla anterior con un aviso
    static void openSafely(net.minecraft.client.Minecraft mc, Screen back, java.util.function.Supplier<Screen> make) {
        try {
            Screen screen = make.get();
            if (screen != null) {
                mc.setScreen(screen);
            }
        } catch (Throwable ex) {
            com.comfyghoster.comfysmodmenu.ComfysModMenu.LOGGER.warn("[Comfy's Mod Menu] A mod's settings screen failed to open", ex);
            mc.setScreen(back);
            net.minecraft.client.gui.components.toasts.SystemToast.add(mc.getToasts(),
                    net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    net.minecraft.network.chat.Component.translatable("comfysmodmenu.config_failed.title"),
                    net.minecraft.network.chat.Component.translatable("comfysmodmenu.config_failed.body"));
        }
    }

    // El menú de ajustes de Comfy's HUD abierto en la pestaña de ese mod (por reflexión: el menú de mods no depende de Comfy's HUD).
    // null si no es un mod Comfy's o Comfy's HUD no está
    private Screen comfyPackSettings(String modId) {
        if (!modId.startsWith("comfys") || !ModList.get().isLoaded("comfyshud")) {
            return null;
        }
        try {
            Class<?> type = Class.forName("com.comfyghoster.comfyshud.client.settings.SettingsScreen");
            try {
                // (el menú individual del mod: solo su pestaña)
                return (Screen) type.getConstructor(Screen.class, String.class, boolean.class).newInstance(this, modId, true);
            } catch (NoSuchMethodException old) {
                return (Screen) type.getConstructor(Screen.class, String.class).newInstance(this, modId);
            }
        } catch (ReflectiveOperationException | ClassCastException ex) {
            return null;
        }
    }

    private void openLink(String url) {
        if (url == null || minecraft == null) {
            return;
        }
        click(1.0f);
        ConfirmLinkScreen.confirmLinkNow(this, url);
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        if (viewer >= 0 || Installer.job().phase() != Installer.Phase.IDLE) {
            return true;
        }
        double mx = unscaleX(screenX);
        if (filtersOpen && mx < listPanelRight && unscaleY(screenY) < filterPanelBottom) {
            return true;
        }
        if (mx < listPanelRight) {
            listScrollTarget = Mth.clamp(listScrollTarget - scrollY * ROW_H * 2, 0, maxListScroll());
        } else {
            detailScrollTarget = Math.max(0, detailScrollTarget - scrollY * 30);
        }
        return true;
    }

    // ---- Teclado: flechas para moverse por la lista (o pasar fotos), Esc para cerrar la foto, dejar de buscar o salir

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        Installer.Phase phase = Installer.job().phase();
        if (phase != Installer.Phase.IDLE) {
            // (Esc cierra el aviso; mientras comprueba y copia los archivos, se espera)
            if (keyCode == 256 && phase != Installer.Phase.CHECKING) {
                Installer.dismiss();
            }
            return true;
        }
        if (viewer >= 0) {
            if (keyCode == 256) {
                viewer = -1;
                return true;
            }
            if (keyCode == 263 || keyCode == 262) {
                clickViewer(keyCode == 263 ? "prev" : "next");
                return true;
            }
        }
        if (keyCode == 256 && filtersOpen) {
            filtersOpen = false;
            sound(SoundEvents.UI_TOAST_OUT, 1.6f, 0.4f);
            return true;
        }
        if (keyCode == 256 && search.isFocused()) {
            search.setFocused(false);
            setFocused(null);
            return true;
        }
        if ((keyCode == 264 || keyCode == 265) && !shown.isEmpty()) {
            int index = Mth.clamp(shown.indexOf(selected) + (keyCode == 264 ? 1 : -1), 0, shown.size() - 1);
            select(shown.get(index), true);
            int y = index * ROW_H;
            int view = listBottom - listTop;
            if (y < listScrollTarget) {
                listScrollTarget = y;
            } else if (y + ROW_H > listScrollTarget + view) {
                listScrollTarget = y + ROW_H - view;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---- Cerrar: la ventana se encoge y se desvanece

    @Override
    public void onClose() {
        if (closingAt >= 0) {
            return;
        }
        closingAt = Util.getMillis();
        sound(SoundEvents.UI_TOAST_OUT, 1.25f, 0.45f);
    }

    private void finishClose() {
        if (minecraft != null && minecraft.screen == this) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public void removed() {
        // (al salir de verdad, no al abrir los ajustes de un mod o un enlace: entonces se vuelve aquí)
        if (closingAt >= 0) {
            RemoteImages.releaseTemporary();
            Backdrop.release();
        }
    }

    // ---- Para las pruebas de desarrollo (DevModMenuShot)

    // Un clic de verdad en el centro de ese botón (false = no está a la vista)
    boolean devClick(String key) {
        for (Hit hit : hits) {
            if (hit.key().equals(key)) {
                float cx = (left + right) / 2.0f;
                float cy = (top + bottom) / 2.0f;
                return mouseClicked(cx + ((hit.x0() + hit.x1()) / 2.0 - cx) * windowScale(), cy + ((hit.y0() + hit.y1()) / 2.0 - cy) * windowScale(), 0);
            }
        }
        return false;
    }

    void devSelect(String id) {
        for (ModEntry entry : loaded) {
            if (entry.id.equals(id)) {
                select(entry, false);
            }
        }
    }

    void devTab(Tab t) {
        tab = t;
        detailScroll = 0;
        detailScrollTarget = 0;
    }

    void devFilter(Filter f) {
        filter = f;
        refresh();
    }

    void devSearch(String text) {
        search.setValue(text);
        refresh();
    }

    void devOpenFilters(boolean open) {
        filtersOpen = open;
    }

    // Marca la categoría con más mods (que no sea Librerías)
    void devPickCategory() {
        Categories.Category best = null;
        for (Categories.Category c : Categories.Category.values()) {
            if (c != Categories.Category.LIBRARY && catCounts[c.ordinal()] > 0 && (best == null || catCounts[c.ordinal()] > catCounts[best.ordinal()])) {
                best = c;
            }
        }
        if (best != null) {
            activeCats.add(best);
            refresh();
        }
    }

    String devCategories() {
        StringBuilder out = new StringBuilder("terminado=" + Categories.finished() + " sinRed=" + Categories.offline() + " ");
        for (Categories.Category c : Categories.Category.values()) {
            out.append(c.name()).append("=").append(catCounts[c.ordinal()]).append(" ");
        }
        for (ModEntry e : loaded) {
            out.append(" | ").append(e.id).append(" -> ").append(Categories.of(e));
        }
        return out.toString();
    }

    void devViewer(int index) {
        viewer = index;
        viewerAt = Util.getMillis();
    }

    // Elige el primer mod de la lista que se ve (para la prueba de actualizaciones)
    void devSelectFirst() {
        if (!shown.isEmpty()) {
            selected = null;
            select(shown.get(0), false);
        }
    }

    // Pulsa ACTUALIZAR / deshacer en el mod elegido, o un botón del aviso
    void devUpdate(String key) {
        switch (key) {
            case "update-install" -> Installer.planUpdate(selected);
            case "update-undo" -> Installer.undoUpdate(selected);
            case "update-oldest", "update-previous" -> {
                var all = Versions.of(selected, Modrinth.get(selected).project().id()).versions();
                int mine = 0;
                while (!all.get(mine).installed()) {
                    mine++;
                }
                Installer.planVersion(selected, all.get(key.endsWith("oldest") ? all.size() - 1 : mine + 1).id());
            }
            default -> {
                if (key.startsWith("number:")) {
                    Versions.of(selected, Modrinth.get(selected).project().id()).versions().stream().filter(v -> v.number().contains(key.substring(7)))
                            .findFirst().ifPresent(v -> Installer.planVersion(selected, v.id()));
                } else {
                    dialogAction(key);
                }
            }
        }
    }

    String devJob() {
        Installer.Job job = Installer.job();
        return job.phase() + (job.error() == null ? "" : " [" + job.error().getString() + "]") + " archivos="
                + job.items().stream().map(Installer.Item::fileName).toList() + " ademas=" + job.also() + " esperando=" + Installer.stagedCount();
    }

    String devUpdates() {
        StringBuilder out = new StringBuilder("estado=" + Updates.state() + " total=" + updateCount);
        for (ModEntry e : updatedMods()) {
            Updates.Update u = Updates.of(e);
            out.append(" | ").append(e.id).append(": ").append(versionOf(e, u)).append(" -> ").append(u.newNumber());
        }
        return out.toString();
    }

    String devState() {
        return selected == null ? "-" : selected.id + " modrinth=" + Modrinth.get(selected).status();
    }
}
