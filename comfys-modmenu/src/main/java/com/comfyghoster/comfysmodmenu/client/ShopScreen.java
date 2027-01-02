package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.comfyghoster.comfysmodmenu.Config;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.LevelResource;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.T;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clamp01;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clip;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.compact;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawButton;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawIcon;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOut;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOutBack;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.scrollbar;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.lerpColor;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.panel;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.sound;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.withAlpha;

// LA TIENDA: buscar y explorar mods de Modrinth sin salir del juego, con la misma ventana Bedrock que la lista de mods.
//  - IZQUIERDA: cómo se ordenan, la categoría y los resultados (icono, nombre, autor, descargas). Al bajar se piden más
//  - DERECHA: el mod elegido: INSTALAR, su página en Modrinth, sus fotos y su descripción
//  - Al pulsar INSTALAR sale un aviso con los archivos que se van a descargar; nada se descarga sin aceptarlo (ver Installer)
//  - Abajo: cuántos mods nuevos esperan al reinicio, y "Cerrar juego" para aplicarlos
public class ShopScreen extends Screen {
    // (la misma ventana y la misma escala que la lista de mods)
    private static final int WINDOW_W = ModMenuScreen.WINDOW_W;
    private static final int WINDOW_H = ModMenuScreen.WINDOW_H;
    private static final int ROW_H = 34;
    private static final float OPEN_MS = 220.0f;
    // Se busca cuando se deja de escribir este rato (no una pregunta por letra)
    private static final long TYPING_MS = 450;

    private final Screen parent;
    private final Shop shop = new Shop();
    private Shop.Sort sort = Shop.Sort.RELEVANCE;
    // (los filtros se recuerdan hasta cerrar el juego)
    private static final Filters FILTERS = new Filters();
    private static final int FOLDED = 10;
    private boolean filtersOpen;
    private int filtersTop;
    private double filterScroll;
    private double filterScrollTarget;
    // Grupos desplegados del todo ("Ver más")
    private final Set<String> unfolded = new HashSet<>();
    // Los mundos donde se puede poner un paquete de datos; null = no se está eligiendo
    private List<Path> worlds;
    // La portada (Explorar) o la lista con el buscador. exploring pasa a false al buscar
    private boolean exploring = true;
    // La lista enseña los favoritos
    private boolean favorites;
    private double exploreScroll;
    private double exploreScrollTarget;
    // La fila de Explorar que enseña la lista; null = es una búsqueda
    private Component listTitle;
    private ShopIcons listIcon = ShopIcons.STAR;
    private Shop.Entry selected;
    private long selectedAt;
    private EditBox search;
    private String searched = "";
    private long typedAt = -1;

    private double listScroll;
    private double listScrollTarget;
    private double detailScroll;
    private double detailScrollTarget;
    private List<Markdown.Line> pageLines;
    private String pageKey;
    private int viewer = -1;
    private boolean closeArmed;
    private long closeArmedAt;
    private final InstallDialog dialog = new InstallDialog();
    private final Shopkeeper shopkeeper = new Shopkeeper();
    // Cuándo se abrió el aviso de elegir mundo
    private long dialogAt;

    private final long openedAt = Util.getMillis();
    private long lastFrame = Util.getMillis();
    private float dt;
    private float fit = 1.0f;
    private final Map<String, Float> anim = new HashMap<>();
    private String pressedKey;
    private long pressedAt;
    private String hoverKey;
    private long lastHoverSound;

    private int left;
    private int top;
    // Donde empieza la barra del título, debajo de la carpa
    private int barTop;
    private int right;
    private int bottom;
    private int footerTop;
    private int panelTop;
    private int panelBottom;
    private int listLeft;
    private int listRight;
    private int listTop;
    private int listBottom;
    private int detailLeft;
    private int detailRight;
    private int detailTop;
    private int detailBottom;

    private record Hit(String key, int x0, int y0, int x1, int y1) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private record TextHit(FormattedCharSequence line, int x, int y) {
    }

    private final List<Hit> hits = new ArrayList<>();
    private final List<TextHit> textHits = new ArrayList<>();

    public ShopScreen(Screen parent) {
        super(Component.translatable("comfysmodmenu.shop"));
        this.parent = parent;
        Explore.open();
        Installer.scan(() -> { });
        sound(SoundEvents.UI_TOAST_IN, 1.25f, 0.45f);
    }

    @Override
    protected void init() {
        fit = ModMenuScreen.fitScale(width, height);
        left = (width - WINDOW_W) / 2;
        top = (height - WINDOW_H) / 2;
        right = left + WINDOW_W;
        bottom = top + WINDOW_H;
        footerTop = bottom - 30;
        barTop = top + AWNING;
        panelTop = barTop + 33;
        panelBottom = footerTop - 6;
        listLeft = left + 8;
        listRight = listLeft + 250;
        detailLeft = listRight + 8;
        detailRight = right - 8;
        String text = search == null ? "" : search.getValue();
        search = new EditBox(font, right - 8 - 200 + 18, barTop + 9, 178, 12, Component.translatable("comfysmodmenu.shop.search"));
        search.setBordered(false);
        search.setMaxLength(80);
        search.setValue(text);
        search.setResponder(t -> typedAt = Util.getMillis());
        addWidget(search);
    }

    private void newSearch() {
        exploring = false;
        favorites = false;
        listTitle = null;
        typedAt = -1;
        searched = search.getValue().trim();
        listScroll = 0;
        listScrollTarget = 0;
        selected = null;
        shop.search(searched, sort, FILTERS);
    }

    private void select(Shop.Entry entry) {
        selected = entry;
        selectedAt = Util.getMillis();
        detailScroll = 0;
        detailScrollTarget = 0;
        pageLines = null;
        viewer = -1;
        // (las fotos del anterior se liberan)
        RemoteImages.releaseTemporary();
    }

    // ---- Animaciones (como en la lista de mods)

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

    private float openProgress() {
        return clamp01((Util.getMillis() - openedAt) / OPEN_MS);
    }

    private float windowScale() {
        return (0.92f + 0.08f * easeOutBack(openProgress())) * fit;
    }

    private double unscaleX(double x) {
        float c = (left + right) / 2.0f;
        return c + (x - c) / windowScale();
    }

    private double unscaleY(double y) {
        float c = (top + bottom) / 2.0f;
        return c + (y - c) / windowScale();
    }

    private boolean over(String key, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
        hits.add(new Hit(key, x0, y0, x1, y1));
        return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1 || key.equals(devHovered);
    }

    private static String dots() {
        return ".".repeat((int) ((Util.getMillis() / 350) % 4));
    }

    // ---- Dibujo

    @Override
    public void render(GuiGraphics g, int screenMouseX, int screenMouseY, float partialTick) {
        long now = Util.getMillis();
        dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        RemoteImages.pump();
        if (typedAt >= 0 && now - typedAt > TYPING_MS) {
            typedAt = -1;
            if (!search.getValue().trim().equals(searched)) {
                newSearch();
            }
        }
        Shop.View view = shop.view();
        if (!exploring && selected == null && !view.entries().isEmpty()) {
            select(view.entries().get(0));
        }
        if (favorites && selected != null) {
            // (al llegar su página de Modrinth, el elegido pasa a ser el que está al día)
            Shop.Entry updated = view.entries().stream().filter(e -> e.id().equals(selected.id())).findFirst().orElse(selected);
            if (updated != selected) {
                selected = updated;
                pageLines = null;
            }
        }
        float night = approach("theme", Config.DARK_MODE.get() ? 1.0f : 0.0f, 0.3f);
        T = ModMenuScreen.Theme.lerp(ModMenuScreen.LIGHT, ModMenuScreen.DARK, night * night * (3.0f - 2.0f * night));
        exploreScroll += (exploreScrollTarget - exploreScroll) * Math.min(1.0, dt * 14.0);
        listScroll += (listScrollTarget - listScroll) * Math.min(1.0, dt * 14.0);
        filterScroll += (filterScrollTarget - filterScroll) * Math.min(1.0, dt * 14.0);
        detailScroll += (detailScrollTarget - detailScroll) * Math.min(1.0, dt * 14.0);
        renderBackground(g, screenMouseX, screenMouseY, partialTick);
        float alpha = clamp01(openProgress() * 1.8f);
        g.fill(0, 0, width, height, Math.round(0x70 * alpha) << 24 | 0x0E0B16);
        int mouseX = (int) Math.floor(unscaleX(screenMouseX));
        int mouseY = (int) Math.floor(unscaleY(screenMouseY));
        hits.clear();
        textHits.clear();
        float scale = windowScale();
        float cx = (left + right) / 2.0f;
        float cy = (top + bottom) / 2.0f;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.pose().translate(-cx, -cy, 0.0f);
        g.setColor(1.0f, 1.0f, 1.0f, alpha);
        Round.bottom(g, left + 3, top + 12, right + 3, bottom + 4, 5, 0x55000000);
        Round.bottom(g, left - 1, top + 8, right + 1, bottom + 1, 5, T.outline());
        Round.bottom(g, left, top + 8, right, bottom, 4, T.window());
        g.fill(left, top + 8, right, barTop + 26, T.bar());
        g.fill(left, barTop + 26, right, barTop + 27, T.barLine());
        Round.bottom(g, left, footerTop, right, bottom, 4, T.bar());
        g.fill(left, footerTop - 1, right, footerTop, T.barLine());
        if (exploring) {
            panel(g, listLeft, panelTop, detailRight, panelBottom);
        } else {
            panel(g, listLeft, panelTop, listRight, panelBottom);
            panel(g, detailLeft, panelTop, detailRight, panelBottom);
        }
        drawTitleBar(g, mouseX, mouseY, partialTick);
        drawAwning(g, now, night);
        if (exploring) {
            drawExplore(g, mouseX, mouseY);
        } else {
            drawList(g, view, mouseX, mouseY);
            drawDetail(g, mouseX, mouseY);
        }
        // (el tendero, detrás del mostrador: solo en Explorar)
        shopkeeper.draw(g, exploring, listLeft + 60, detailRight - 68, footerTop - 1, mouseX, mouseY, dt, night);
        drawFooter(g, mouseX, mouseY);
        if (!exploring) {
            drawFilters(g, view, mouseX, mouseY);
        }
        if (viewer >= 0) {
            drawViewer(g, mouseX, mouseY);
        }
        drawWorlds(g, mouseX, mouseY);
        drawDialog(g, mouseX, mouseY);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        g.pose().popPose();
        String hovered = keyAt(mouseX, mouseY);
        if (hovered != null && !hovered.endsWith("-bg") && !hovered.equals(hoverKey) && now - lastHoverSound > 40 && openProgress() >= 1.0f) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.07f);
            lastHoverSound = now;
        }
        hoverKey = hovered;
    }

    private String keyAt(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).contains(x, y)) {
                return hits.get(i).key();
            }
        }
        return null;
    }

    private void heading(GuiGraphics g, String text, int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD), 0, 0, color, false);
        g.pose().popPose();
    }

    // Un botón con texto. Devuelve su ancho
    private int button(GuiGraphics g, String key, Component label, int x, int y, int h, boolean primary, boolean enabled, int mouseX, int mouseY) {
        int w = font.width(label) + 14;
        boolean on = enabled && over(key, x, y, x + w, y + h, mouseX, mouseY);
        float sink = pressed(key);
        drawButton(g, x, y, w, h, hover(key, on), sink, primary && enabled, enabled);
        g.drawString(font, label, x + 7, y + (h - 8) / 2 + Math.round(2 * sink), !enabled ? T.subtext() : primary ? 0xFFFFFFFF : T.text(), false);
        return w;
    }

    // ---- La carpa de rayas de la entrada, como la de un puesto de mercado

    private static final int AWNING = 18;
    private static final int AWNING_RISE = 6;
    private static final int AWNING_OVERHANG = 4;
    private static final int STRIPES = 19;
    // Lo que se estrecha cada fila de las ondas del borde (así salen redondas)
    private static final int[] SCALLOP = { 0, 0, 1, 2, 4, 8 };

    private void drawAwning(GuiGraphics g, long now, float night) {
        // Se despliega hacia abajo al entrar
        float open = easeOut(clamp01((now - openedAt - 60) / 380.0f));
        int y0 = top - AWNING_RISE;
        int cloth = Math.max(2, Math.round((AWNING_RISE + AWNING - 7) * open));
        float light = 1.0f - 0.28f * night;
        // (todo junto en un solo envío a la gráfica: son muchos rectángulos pequeños)
        g.drawManaged(() -> {
            for (int row = 0; row < cloth; row++) {
                float k = row / (float) (AWNING_RISE + AWNING - 7);
                // La tela baja inclinada: arriba es más estrecha, y las rayas se abren hacia abajo
                float x0 = left + 9 - (9 + AWNING_OVERHANG) * k;
                float w = (right - 9 + (9 + AWNING_OVERHANG) * k - x0) / STRIPES;
                int y = y0 + row;
                g.fill(Math.round(x0) - 1, y, Math.round(x0 + w * STRIPES) + 1, y + 1, T.outline());
                if (row == 0) {
                    continue;
                }
                float shade = light * (row == 1 ? 1.12f : 1.04f - 0.16f * k);
                for (int i = 0; i < STRIPES; i++) {
                    g.fill(Math.round(x0 + w * i), y, Math.round(x0 + w * (i + 1)), y + 1, stripe(i, shade));
                }
            }
            int x0 = left - AWNING_OVERHANG;
            int w = (right - left + 2 * AWNING_OVERHANG) / STRIPES;
            int y = y0 + cloth;
            for (int i = 0; i < STRIPES; i++) {
                // Las ondas se mecen un poco, como con brisa
                int sway = Math.sin(now / 700.0 + i * 0.65) > 0.35 ? 1 : 0;
                scallop(g, x0 + i * w, y + 2, w, sway, 0x30000000);
                scallop(g, x0 + i * w, y + 1, w, sway, T.outline());
                scallop(g, x0 + i * w, y, w, sway, stripe(i, light * 0.94f));
                g.fill(x0 + i * w, y, x0 + (i + 1) * w, y + 1, stripe(i, light * 0.76f));
            }
        });
    }

    private static void scallop(GuiGraphics g, int x, int y, int w, int extra, int color) {
        for (int row = 0; row < SCALLOP.length + extra; row++) {
            int inset = SCALLOP[Math.max(0, row - extra)];
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    // El color de una raya (rojo o blanco roto), con más o menos luz
    private static int stripe(int i, float shade) {
        int color = i % 2 == 0 ? 0xC23A2E : 0xF1E9DA;
        int r = Math.min(255, Math.round((color >> 16 & 255) * shade));
        int gr = Math.min(255, Math.round((color >> 8 & 255) * shade));
        int b = Math.min(255, Math.round((color & 255) * shade));
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    // Oscurece la ventana y su carpa (detrás de las fotos y los avisos)
    private void dim(GuiGraphics g, int color) {
        g.fill(left - AWNING_OVERHANG - 1, top - AWNING_RISE, right + AWNING_OVERHANG + 1, barTop + 2, color);
        Round.bottom(g, left, barTop + 2, right, bottom, 4, color);
    }

    private void drawTitleBar(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean back = over("back", left + 6, barTop + 3, left + 28, barTop + 22, mouseX, mouseY);
        float sink = pressed("back");
        drawButton(g, left + 6, barTop + 3, 22, 19, hover("back", back), sink, false, true);
        drawIcon(g, ModMenuScreen.ARROW_LEFT, left + 13, barTop + 8 + Math.round(2 * sink), T.text());
        drawIcon(g, ModMenuScreen.STORE, left + 36, barTop + 8, T.accent());
        heading(g, title.getString(), left + 52, barTop + 9, 1.25f, T.text());
        int tabX = left + 62 + Math.round(font.width(Component.literal(title.getString().toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD)) * 1.25f);
        tabX += button(g, "tab:explore", Component.translatable("comfysmodmenu.explore"), tabX, barTop + 4, 17, exploring, true, mouseX, mouseY) + 3;
        tabX += button(g, "tab:search", Component.translatable("comfysmodmenu.explore.search"), tabX, barTop + 4, 17, !exploring && !favorites, true, mouseX,
                mouseY) + 3;
        int saved = Favorites.count();
        Component favoritesTab = Component.translatable("comfysmodmenu.shop.favorites");
        button(g, "tab:favorites", saved == 0 ? favoritesTab : favoritesTab.copy().append(" " + saved), tabX, barTop + 4, 17, favorites, true, mouseX, mouseY);
        int x0 = search.getX() - 18;
        int x1 = right - 8;
        int y0 = barTop + 5;
        int y1 = barTop + 21;
        int tx = x0 - 28;
        boolean overTheme = over("theme", tx, barTop + 3, tx + 22, barTop + 22, mouseX, mouseY);
        float tsink = pressed("theme");
        drawButton(g, tx, barTop + 3, 22, 19, hover("theme", overTheme), tsink, false, true);
        boolean dark = Config.DARK_MODE.get();
        drawIcon(g, dark ? ModMenuScreen.MOON : ModMenuScreen.SUN, tx + (dark ? 8 : 7), barTop + 7 + Math.round(2 * tsink), dark ? 0xFFC9D6FF : 0xFFF2B51F);
        boolean focused = search.isFocused();
        float h = hover("search", over("search", x0, y0, x1, y1, mouseX, mouseY));
        Round.fill(g, x0, y0, x1, y1, 2, focused ? T.accent() : T.outline());
        Round.fill(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 1, lerpColor(T.searchFace(), T.searchHover(), h));
        g.fill(x0 + 1 + 1, y0 + 1, x1 - 1 - 1, y0 + 2, T.searchShadow());
        if (focused) {
            g.fill(x0 + 1 + 1, y1 - 2, x1 - 1 - 1, y1 - 1, T.accentSoft());
        }
        drawIcon(g, ModMenuScreen.MAGNIFIER, x0 + 5, y0 + 4, focused ? T.accent() : T.subtext());
        search.setTextColor(T.text());
        search.setTextShadow(false);
        search.setHint(Component.translatable("comfysmodmenu.shop.search").withStyle(s -> s.withColor(T.subtext() & 0xFFFFFF)));
        search.render(g, mouseX, mouseY, partialTick);
    }

    // ---- Izquierda: orden, categoría y resultados

    private void drawList(GuiGraphics g, Shop.View view, int mouseX, int mouseY) {
        int x = listLeft + 4;
        int y = panelTop + 4;
        if (favorites) {
            heading(g, I18n.get("comfysmodmenu.shop.favorites"), x + 3, y + 4, 1.0f, T.text());
            drawResults(g, view, y - 2, mouseX, mouseY);
            return;
        }
        if (listTitle != null) {
            // Una fila de Explorar: en vez del orden y los filtros, de dónde viene
            Backdrop.fromTop(g, listIcon.image(), listLeft, panelTop, listRight, 40, T.panel(), 2, anim.getOrDefault("theme", 0.0f));
            button(g, "tab:explore", Component.translatable("comfysmodmenu.explore.back"), x, y, 16, false, true, mouseX, mouseY);
            listIcon.draw(g, x + 1, y + 20);
            g.drawString(font, font.plainSubstrByWidth(listTitle.copy().withStyle(ChatFormatting.BOLD).getString(), listRight - x - 24), x + 17, y + 22,
                    T.text(), false);
            drawResults(g, view, y + 18, mouseX, mouseY);
            return;
        }
        for (Shop.Sort s : Shop.Sort.values()) {
            Component label = Component.translatable("comfysmodmenu.shop.sort." + s.name().toLowerCase(Locale.ROOT));
            if (x + font.width(label) + 14 > listRight - 4) {
                x = listLeft + 4;
                y += 18;
            }
            x += button(g, "sort:" + s.name(), label, x, y, 16, s == sort, true, mouseX, mouseY) + 3;
        }
        y += 18;
        String count = view.total() > 0 ? String.format(Locale.ROOT, "%,d", view.total()) : "";
        // El botón de los filtros dice lo elegido
        int fw = listRight - 4 - (listLeft + 4) - font.width(count) - (count.isEmpty() ? 0 : 6);
        String chosen = FILTERS.summary();
        String fits = font.width(chosen) <= fw - 26 ? chosen : font.plainSubstrByWidth(chosen, fw - 32) + "...";
        fw = Math.min(fw, font.width(fits) + 24);
        boolean on = over("filters", listLeft + 4, y, listLeft + 4 + fw, y + 16, mouseX, mouseY);
        float sink = pressed("filters");
        drawButton(g, listLeft + 4, y, fw, 16, hover("filters", on), sink, filtersOpen, true);
        int filterColor = filtersOpen ? 0xFFFFFFFF : T.text();
        drawIcon(g, ModMenuScreen.FUNNEL, listLeft + 9, y + 4 + Math.round(2 * sink), filterColor);
        g.drawString(font, fits, listLeft + 21, y + 4 + Math.round(2 * sink), filterColor, false);
        filtersTop = y + 18;
        g.drawString(font, count, listRight - 7 - font.width(count), y + 4, T.subtext(), false);
        drawResults(g, view, y, mouseX, mouseY);
    }

    // La lista de resultados, debajo de los botones
    private void drawResults(GuiGraphics g, Shop.View view, int y, int mouseX, int mouseY) {
        listTop = y + 21;
        listBottom = panelBottom - 3;
        g.fill(listLeft + 3, listTop - 2, listRight - 3, listTop - 1, T.separator());
        List<Shop.Entry> entries = view.entries();
        boolean tail = view.loading() || view.error();
        int content = entries.size() * ROW_H + (tail ? ROW_H : 0);
        double max = Math.max(0, content - (listBottom - listTop));
        listScrollTarget = Mth.clamp(listScrollTarget, 0, max);
        // Cerca del final: se pide la página siguiente
        if (!tail && listScrollTarget > max - ROW_H * 6) {
            shop.more(false);
        }
        clip(g, listLeft, listTop, listRight, listBottom);
        int scroll = (int) Math.round(listScroll);
        int x0 = listLeft + 3;
        int x1 = listRight - 7;
        boolean inside = mouseY >= listTop && mouseY < listBottom;
        for (int i = Math.max(0, scroll / ROW_H); i < entries.size() && i * ROW_H - scroll < listBottom - listTop; i++) {
            Shop.Entry e = entries.get(i);
            int ry = listTop + i * ROW_H - scroll;
            boolean hot = inside && mouseX >= x0 && mouseX < x1 && mouseY >= ry && mouseY < ry + ROW_H - 2;
            hits.add(new Hit("row:" + i, x0, Math.max(ry, listTop), x1, Math.min(ry + ROW_H - 2, listBottom)));
            boolean picked = selected != null && selected.id().equals(e.id());
            float h = hover("row:" + e.id(), hot && !picked);
            if (picked) {
                Round.fill(g, x0, ry, x1, ry + ROW_H - 2, 2, T.accent());
                Round.fill(g, x0 + 1, ry + 1, x1 - 1, ry + ROW_H - 3, 1, T.accentSoft());
                g.fill(x0 + 1, ry + 1, x0 + 3, ry + ROW_H - 3, T.accent());
            } else if (h > 0.01f) {
                Round.fill(g, x0, ry, x1, ry + ROW_H - 2, 2, withAlpha(T.rowHover(), h));
            }
            drawIconOf(g, e, x0 + 5, ry + 4, 24);
            int tx = x0 + 34;
            int room = x1 - tx - 4;
            Installer.State state = Installer.state(e);
            int mark = state == Installer.State.AVAILABLE ? 0 : 13;
            g.drawString(font, font.plainSubstrByWidth(e.title(), room - mark), tx, ry + 6, picked ? T.accentText() : T.text(), false);
            if (mark > 0) {
                // (una marca: ya lo tienes; en rojo, se cargará al reiniciar)
                Round.fill(g, x1 - 14, ry + 3, x1 - 3, ry + 13, 1, state == Installer.State.INSTALLED ? T.accent() : state == Installer.State.NEXT_START ? T.restart() : T.disabled());
                drawIcon(g, CHECK, x1 - 12, ry + 5, 0xFFFFFFFF);
            }
            String line = compact(e.downloads()) + " · " + e.author();
            drawIcon(g, DOWNLOAD, tx, ry + 18, T.subtext());
            g.drawString(font, font.plainSubstrByWidth(line, room - 25), tx + 11, ry + 18, T.subtext(), false);
            drawHeart(g, e, x1 - 15, ry + 15, hot, listTop, listBottom, mouseX, mouseY);
        }
        int ty = listTop + entries.size() * ROW_H - scroll;
        int mid = (listLeft + listRight) / 2;
        if (view.loading()) {
            g.drawCenteredString(font, Component.translatable("comfysmodmenu.shop.loading").getString() + dots(), mid, ty + 12, T.subtext());
        } else if (view.error()) {
            Component retry = Component.translatable("comfysmodmenu.retry");
            g.drawString(font, Component.translatable("comfysmodmenu.offline"), listLeft + 10, ty + 5, T.restart(), false);
            if (ty + 18 < listBottom) {
                button(g, "retry", retry, listLeft + 10, ty + 16, 16, false, true, mouseX, mouseY);
            }
        } else if (entries.isEmpty() && favorites) {
            int line = ty + 24;
            drawIcon(g, ModMenuScreen.HEART_EMPTY, mid - 3, line - 12, T.subtext());
            for (FormattedCharSequence text : font.split(Component.translatable("comfysmodmenu.shop.favorites.empty"), listRight - listLeft - 40)) {
                g.drawString(font, text, mid - font.width(text) / 2, line, T.subtext(), false);
                line += 11;
            }
        } else if (entries.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("comfysmodmenu.empty"), mid, ty + 20, T.subtext());
        }
        g.disableScissor();
        scrollbar(g, listRight - 6, listTop, listBottom, content, listScroll);
    }

    // El corazón de un mod en la lista o en una tarjeta (13 x 13): lleno si está guardado; vacío, solo con el ratón encima del mod
    private void drawHeart(GuiGraphics g, Shop.Entry e, int x, int y, boolean shown, int clip0, int clip1, int mouseX, int mouseY) {
        boolean saved = Favorites.has(e.id());
        int y0 = Math.max(y, clip0);
        int y1 = Math.min(y + 13, clip1);
        if (!saved && !shown || y1 <= y0) {
            return;
        }
        float h = hover("fav:" + e.id(), over("fav:" + e.id(), x, y0, x + 13, y1, mouseX, mouseY));
        drawIcon(g, saved ? ModMenuScreen.HEART : ModMenuScreen.HEART_EMPTY, x + 3, y + 3 + Math.round(pressed("fav:" + e.id())),
                saved ? lerpColor(HEART_RED, 0xFFFF7B7B, h) : lerpColor(T.subtext(), HEART_RED, h));
    }

    private static final int HEART_RED = 0xFFE0403F;

    // ---- Explorar: un destacado grande y filas de tarjetas con foto

    private static final int CARD_H = 92;
    private static final int HERO_H = 98;
    // Lo que dice cada fila debajo de su título
    private Component rowTitle(Explore.Row row) {
        String key = "comfysmodmenu.explore." + row.id().name().toLowerCase(Locale.ROOT);
        return switch (row.id()) {
            case STYLE, THEME -> Component.translatable(key, Component.translatable("comfysmodmenu.tag." + (row.tag().isEmpty() ? "adventure" : row.tag())));
            case RESOURCEPACK, SHADER, DATAPACK -> Component.translatable("comfysmodmenu.kind." + row.id().name().toLowerCase(Locale.ROOT));
            default -> Component.translatable(key);
        };
    }

    // Los de la fila que todavía no tienes
    private static List<Shop.Entry> fresh(Explore.Row row) {
        return row.entries().stream().filter(e -> Installer.state(e) != Installer.State.INSTALLED && Installer.state(e) != Installer.State.DISABLED).toList();
    }

    private void drawExplore(GuiGraphics g, int mouseX, int mouseY) {
        List<Explore.Row> rows = Explore.rows();
        int y0 = panelTop + 3;
        int y1 = panelBottom - 3;
        int x0 = listLeft + 8;
        int x1 = detailRight - 10;
        if (rows.stream().allMatch(Explore.Row::error)) {
            int mid = (listLeft + detailRight) / 2;
            g.drawCenteredString(font, Component.translatable("comfysmodmenu.offline"), mid, panelTop + 90, T.restart());
            Component retry = Component.translatable("comfysmodmenu.retry");
            button(g, "shuffle", retry, mid - (font.width(retry) + 14) / 2, panelTop + 106, 18, true, true, mouseX, mouseY);
            return;
        }
        clip(g, listLeft, y0, detailRight, y1);
        int start = y0 + 5 - (int) Math.round(exploreScroll);
        int y = start;
        // El destacado: la primera joya oculta
        List<Shop.Entry> gems = fresh(rows.get(0));
        drawHero(g, gems.isEmpty() ? null : gems.get(0), x0, x1, y, y0, y1, mouseX, mouseY);
        y += HERO_H + 9;
        int cardW = (x1 - x0 - 18) / 4;
        for (Explore.Row row : rows) {
            List<Shop.Entry> entries = fresh(row);
            int skip = row.id() == Explore.Id.GEMS ? 1 : 0;
            if (row.error() || !row.loading() && entries.size() <= skip) {
                continue;
            }
            if (y < y1 && y + 26 + CARD_H > y0) {
                drawRowHeader(g, row, x0, x1, y, y0, y1, mouseX, mouseY);
                for (int i = 0; i < 4; i++) {
                    int cx = x0 + i * (cardW + 6);
                    if (row.loading()) {
                        drawWaiting(g, cx, y + 25, cardW, CARD_H, i);
                    } else if (i + skip < entries.size()) {
                        drawCard(g, "card:" + row.id() + ":" + entries.get(i + skip).id(), entries.get(i + skip), cx, y + 25, cardW, y0, y1, mouseX, mouseY);
                    }
                }
            }
            y += 25 + CARD_H + 10;
        }
        g.disableScissor();
        int content = y - start + 2;
        exploreScrollTarget = Mth.clamp(exploreScrollTarget, 0, Math.max(0, content - (y1 - y0)));
        scrollbar(g, detailRight - 7, y0 + 2, y1 - 2, content, exploreScroll);
    }

    // El encabezado de una fila: un recuadro con su icono y, detrás, ese mismo icono difuminado. Todo él se pulsa para abrir su lista; al pasar el ratón se
    // levanta, se ilumina, el icono da un saltito y la flecha se desliza
    private void drawRowHeader(GuiGraphics g, Explore.Row row, int x0, int x1, int y, int clip0, int clip1, int mouseX, int mouseY) {
        drawHeader(g, "all:" + row.id(), ShopIcons.of(row.id()), rowTitle(row), Component.translatable("comfysmodmenu.explore." + row.id().name().toLowerCase(Locale.ROOT)
                + ".why"), !row.loading(), x0, x1, y, clip0, clip1, mouseX, mouseY);
    }

    private void drawHeader(GuiGraphics g, String key, ShopIcons icon, Component title, Component why, boolean opens, int x0, int x1, int y, int clip0, int clip1,
            int mouseX, int mouseY) {
        int hy0 = Math.max(y - 4, clip0);
        int hy1 = Math.min(y + 23, clip1);
        boolean on = opens && hy1 > hy0 && over(key, x0, hy0, x1, hy1, mouseX, mouseY);
        float h = hover(key, on);
        float sink = pressed(key);
        int top = y - 4 - Math.round(2 * h * (1.0f - sink));
        Round.fill(g, x0, y - 2, x1, y + 24, 4, T.buttonShadow());
        Round.fill(g, x0, top, x1, top + 27, 4, h > 0.5f ? T.accent() : T.outline());
        Round.fill(g, x0 + 1, top + 1, x1 - 1, top + 26, 3, T.button());
        Backdrop.fromTop(g, icon.image(), x0 + 1, top + 1, x1 - 1, 22, T.button(), 3, anim.getOrDefault("theme", 0.0f));
        Round.fill(g, x0 + 1, top + 1, x1 - 1, top + 26, 3, withAlpha(0xFFFFFFFF, 0.16f * h));
        // (el saltito: dos botes cada vez más pequeños mientras el ratón esté encima)
        float beat = (Util.getMillis() % 900L) / 900.0f;
        int hop = Math.round(h * 2.4f * Math.abs(Mth.sin(beat * Mth.TWO_PI)) * (1.0f - beat));
        icon.draw(g, x0 + 6, top + 7 - hop);
        g.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), x0 + 23 + Math.round(2 * h), top + 5, T.text(), false);
        g.drawString(font, font.plainSubstrByWidth(why.getString(), x1 - x0 - 48), x0 + 23 + Math.round(2 * h), top + 15, lerpColor(T.subtext(), T.text(), 0.4f), false);
        if (opens) {
            int slide = Math.round(h * (2.0f + 1.5f * Mth.sin(Util.getMillis() / 130.0f)));
            drawIcon(g, ModMenuScreen.ARROW_RIGHT, x1 - 18 + slide, top + 10, lerpColor(T.subtext(), T.accentText(), h));
        }
    }

    // El hueco de una tarjeta que aún no ha llegado: late despacio
    private void drawWaiting(GuiGraphics g, int x, int y, int w, int h, int i) {
        float wave = 0.5f + 0.5f * (float) Math.sin(Util.getMillis() / 260.0 - i * 0.7);
        Round.fill(g, x, y, x + w, y + h, 3, lerpColor(T.separator(), T.window(), wave));
    }

    // La foto llena el hueco (se recorta lo que sobra). Sin foto, su icono sobre un color propio
    private void drawCover(GuiGraphics g, Shop.Entry e, int x, int y, int w, int h, int max) {
        List<Modrinth.GalleryImage> photos = photosOf(e);
        RemoteImages.Image image = photos.isEmpty() ? RemoteImages.FAILED : RemoteImages.get(fileOf(photos.get(0)), max, true);
        if (image.texture() != null) {
            Round.cover(g, image, x, y, w, h, 4);
            return;
        }
        if (image == RemoteImages.LOADING) {
            drawWaiting(g, x, y, w, h, 0);
            return;
        }
        int color = java.awt.Color.HSBtoRGB((e.id().hashCode() & 0xFFFF) / 65535.0f, 0.35f, Config.DARK_MODE.get() ? 0.32f : 0.62f);
        Round.fill(g, x, y, x + w, y + h, 4, 0xFF000000 | color);
        int size = Math.min(40, h - 10);
        drawIconOf(g, e, x + (w - size) / 2, y + (h - size) / 2, size);
    }

    private void drawCard(GuiGraphics g, String key, Shop.Entry e, int x, int y, int w, int clip0, int clip1, int mouseX, int mouseY) {
        int hy0 = Math.max(y, clip0);
        int hy1 = Math.min(y + CARD_H, clip1);
        if (hy1 <= hy0) {
            return;
        }
        boolean on = over(key, x, hy0, x + w, hy1, mouseX, mouseY);
        float h = hover(key, on);
        // Al pasar el ratón, se levanta un poco
        int lift = Math.round(2 * h);
        Round.fill(g, x, y + 2, x + w, y + CARD_H, 3, T.buttonShadow());
        Round.fill(g, x, y - lift, x + w, y + CARD_H - 1 - lift, 3, h > 0.5f ? T.accent() : T.outline());
        Round.fill(g, x + 1, y + 1 - lift, x + w - 1, y + CARD_H - 2 - lift, 2, T.button());
        drawCover(g, e, x + 3, y + 3 - lift, w - 6, 60, 256);
        drawIconOf(g, e, x + 5, y + 67 - lift, 18);
        int room = w - 32;
        g.drawString(font, cut(e.title(), room), x + 27, y + 67 - lift, T.text(), false);
        drawIcon(g, DOWNLOAD, x + 27, y + 78 - lift, T.subtext());
        g.drawString(font, cut(compact(e.downloads()) + " · " + e.author(), room - 10), x + 37, y + 78 - lift, T.subtext(), false);
        // (sobre la foto, con un fondo oscuro para que se vea en cualquiera)
        if (on || Favorites.has(e.id())) {
            Round.fill(g, x + 5, Math.max(y + 5 - lift, clip0), x + 18, Math.min(y + 18 - lift, clip1), 2, 0xB0101112);
            drawHeart(g, e, x + 5, y + 5 - lift, true, clip0, clip1, mouseX, mouseY);
        }
        if (Installer.state(e) == Installer.State.NEXT_START) {
            Round.fill(g, x + w - 16, y + 5 - lift, x + w - 5, y + 15 - lift, 1, T.restart());
            drawIcon(g, CHECK, x + w - 14, y + 7 - lift, 0xFFFFFFFF);
        }
    }

    private String cut(String text, int room) {
        return font.width(text) <= room ? text : font.plainSubstrByWidth(text, room - 6) + "...";
    }

    private void drawHero(GuiGraphics g, Shop.Entry e, int x0, int x1, int y, int clip0, int clip1, int mouseX, int mouseY) {
        if (y + HERO_H < clip0) {
            return;
        }
        if (e == null) {
            drawWaiting(g, x0, y, x1 - x0, HERO_H, 0);
            return;
        }
        Round.fill(g, x0, y + 2, x1, y + HERO_H + 1, 4, T.buttonShadow());
        Round.fill(g, x0, y, x1, y + HERO_H, 4, T.outline());
        Round.fill(g, x0 + 1, y + 1, x1 - 1, y + HERO_H - 1, 3, T.button());
        // (arriba, el icono del recomendado difuminado, como en la cabecera de un mod)
        Backdrop.fromTop(g, RemoteImages.get(e.project().iconUrl(), 96, true), x0 + 1, y + 1, x1 - 1, HERO_H / 2, T.button(), 3,
                anim.getOrDefault("theme", 0.0f));
        int photoW = 164;
        drawCover(g, e, x0 + 4, y + 4, photoW, HERO_H - 8, 512);
        int tx = x0 + photoW + 14;
        int room = x1 - tx - 8;
        ShopIcons.STAR.draw(g, tx, y + 4);
        g.drawString(font, Component.translatable("comfysmodmenu.explore.today"), tx + 16, y + 7, T.accentText(), false);
        heading(g, font.plainSubstrByWidth(e.title(), (int) (room / 1.25f * 0.8f)), tx, y + 19, 1.25f, T.text());
        g.drawString(font, cut(Component.translatable("comfysmodmenu.authors", e.author()).getString() + "  ·  "
                + Component.translatable("comfysmodmenu.stats", compact(e.downloads()), compact(e.followers())).getString(), room), tx, y + 33, T.subtext(), false);
        List<FormattedCharSequence> lines = font.split(Component.literal(e.description()), room - 8);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            int end = g.drawString(font, lines.get(i), tx, y + 46 + i * 10, T.text(), false);
            if (i == 1 && lines.size() > 2) {
                g.drawString(font, "...", end, y + 56, T.text(), false);
            }
        }
        // (solo se pueden pulsar mientras se ven)
        if (y + HERO_H - 26 < clip0) {
            return;
        }
        int by = y + HERO_H - 26;
        int bx = tx + button(g, "card:GEMS:" + e.id(), Component.translatable("comfysmodmenu.explore.see").withStyle(ChatFormatting.BOLD), tx, by, 18, true,
                true, mouseX, mouseY) + 4;
        bx += button(g, "surprise", Component.translatable("comfysmodmenu.explore.surprise"), bx, by, 18, false, true, mouseX, mouseY) + 4;
        button(g, "shuffle", Component.translatable("comfysmodmenu.explore.shuffle"), bx, by, 18, false, true, mouseX, mouseY);
    }

    // Abre una fila de Explorar en la lista, con uno elegido (null = el primero)
    private void openRow(Explore.Row row, String projectId) {
        List<Shop.Entry> entries = fresh(row);
        if (entries.isEmpty()) {
            return;
        }
        shop.show(entries);
        exploring = false;
        favorites = false;
        filtersOpen = false;
        listTitle = rowTitle(row);
        listIcon = ShopIcons.of(row.id());
        int i = 0;
        while (projectId != null && i < entries.size() - 1 && !entries.get(i).id().equals(projectId)) {
            i++;
        }
        select(entries.get(i));
        listScrollTarget = Math.max(0, (i - 1) * ROW_H);
        listScroll = listScrollTarget;
    }

    // ---- El panel de filtros, encima de la lista: las mismas opciones que la web de Modrinth

    private void drawFilters(GuiGraphics g, Shop.View view, int mouseX, int mouseY) {
        float open = approach("filters-open", filtersOpen ? 1.0f : 0.0f, 0.18f);
        if (open <= 0.001f) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        int x0 = listLeft + 4;
        int x1 = listRight - 4;
        int y0 = filtersTop;
        int y1 = y0 + Math.round((panelBottom - 2 - y0) * easeOut(open));
        hits.add(new Hit("filters-bg", x0, y0, x1, y1));
        clip(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1);
        Round.fill(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 3, T.outline());
        Round.fill(g, x0, y0, x1, y1, 2, T.window());
        int viewBottom = y1 - 24;
        g.disableScissor();
        if (viewBottom - y0 > 20) {
            clip(g, x0, y0 + 2, x1, viewBottom);
            int start = y0 + 6 - (int) Math.round(filterScroll);
            int y = start;
            // El tipo de contenido (uno solo)
            y = section(g, "comfysmodmenu.filter.kind", x0, y);
            int x = x0 + 5;
            for (Filters.Kind kind : Filters.Kind.values()) {
                int w = font.width(kind.text()) + 10;
                if (x + w > x1 - 7) {
                    x = x0 + 5;
                    y += 16;
                }
                chip(g, "kind:" + kind.name(), kind.text(), x, y, w, FILTERS.kind() == kind ? Boolean.TRUE : null, y0 + 2, viewBottom, mouseX, mouseY);
                x += w + 3;
            }
            y += 20;
            for (Filters.Group group : FILTERS.groups()) {
                y = section(g, "comfysmodmenu.filter." + group.id(), x0, y);
                y = chips(g, group, x0 + 5, x1 - 7, y, y0 + 2, viewBottom, mouseX, mouseY) + 20;
            }
            g.drawString(font, Component.translatable("comfysmodmenu.filter.hint"), x0 + 5, y, T.subtext(), false);
            y += 12;
            g.disableScissor();
            int content = y - start + 6;
            int room = viewBottom - y0 - 2;
            filterScrollTarget = Mth.clamp(filterScrollTarget, 0, Math.max(0, content - room));
            scrollbar(g, x1 - 6, y0 + 3, viewBottom, content, filterScroll);
            g.fill(x0 + 3, viewBottom, x1 - 3, viewBottom + 1, T.separator());
            button(g, "filters-reset", Component.translatable("comfysmodmenu.filter.reset"), x0 + 4, y1 - 20, 16, false, true, mouseX, mouseY);
            Component show = view.loading() ? Component.literal(dots() + " ")
                    : Component.translatable("comfysmodmenu.filter.show", String.format(Locale.ROOT, "%,d", view.total()));
            button(g, "filters-close", show, x1 - 4 - font.width(show) - 14, y1 - 20, 16, true, true, mouseX, mouseY);
        }
        g.pose().popPose();
    }

    private int section(GuiGraphics g, String key, int x0, int y) {
        g.drawString(font, Component.translatable(key).withStyle(ChatFormatting.BOLD), x0 + 5, y, T.text(), false);
        return y + 12;
    }

    // Las etiquetas de un grupo, en filas. Las listas largas salen plegadas (con lo que esté elegido siempre a la vista)
    private int chips(GuiGraphics g, Filters.Group group, int x0, int x1, int y, int clip0, int clip1, int mouseX, int mouseY) {
        boolean all = unfolded.contains(group.id()) || group.values().size() <= FOLDED + 2;
        int x = x0;
        int hidden = 0;
        List<String[]> shown = new ArrayList<>();
        for (int i = 0; i < group.values().size(); i++) {
            String key = group.id() + ":" + group.values().get(i);
            if (all || i < FOLDED || FILTERS.pick(key) != null) {
                shown.add(new String[] { "f:" + key, Filters.label(group.id(), group.values().get(i)) });
            } else {
                hidden++;
            }
        }
        if (group.values().size() > FOLDED + 2) {
            shown.add(new String[] { "fold:" + group.id(), all ? Component.translatable("comfysmodmenu.filter.less").getString()
                    : Component.translatable("comfysmodmenu.filter.more", hidden).getString() });
        }
        if (group.id().equals("version") && all) {
            shown.add(new String[] { "snapshots", Component.translatable("comfysmodmenu.filter.snapshots").getString() });
        }
        for (String[] c : shown) {
            int w = font.width(c[1]) + 10;
            if (x + w > x1 && x > x0) {
                x = x0;
                y += 16;
            }
            // (fuera de la vista no se dibuja: hay cientos de versiones)
            if (y + 14 > clip0 && y < clip1) {
                Boolean pick = c[0].startsWith("f:") ? FILTERS.pick(c[0].substring(2)) : c[0].equals("snapshots") && FILTERS.snapshots ? Boolean.TRUE : null;
                chip(g, c[0], c[1], x, y, w, pick, clip0, clip1, mouseX, mouseY);
            }
            x += w + 3;
        }
        return y;
    }

    // Verde = se pide; rojo y tachado = se excluye
    private void chip(GuiGraphics g, String key, String label, int x, int y, int w, Boolean pick, int clip0, int clip1, int mouseX, int mouseY) {
        int hy0 = Math.max(y, clip0);
        int hy1 = Math.min(y + 14, clip1);
        boolean on = hy1 > hy0 && over(key, x, hy0, x + w, hy1, mouseX, mouseY);
        float h = hover(key, on);
        boolean link = key.startsWith("fold:");
        int face = pick == null ? lerpColor(T.button(), T.buttonHover(), h) : lerpColor(pick ? T.accent() : 0xFFA8332B, 0xFFFFFFFF, 0.12f * h);
        if (!link) {
            Round.fill(g, x, y, x + w, y + 14, 2, T.outline());
            Round.fill(g, x + 1, y + 1, x + w - 1, y + 13, 1, face);
        }
        int color = link ? T.accentText() : pick == null ? T.text() : 0xFFFFFFFF;
        g.drawString(font, label, x + 5, y + 3, color, false);
        if (Boolean.FALSE.equals(pick)) {
            g.fill(x + 4, y + 7, x + w - 4, y + 8, 0xFFFFFFFF);
        }
    }

    // ---- ¿En qué mundo va el paquete de datos?

    private void install() {
        if (selected.kind() != Filters.Kind.DATAPACK) {
            Installer.plan(selected, null);
            return;
        }
        // Jugando en un mundo propio, va a ese; si no, se pregunta
        var server = minecraft.getSingleplayerServer();
        if (server != null) {
            Installer.plan(selected, server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize());
            return;
        }
        List<Path> found = new ArrayList<>();
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(minecraft.getLevelSource().getBaseDir())) {
            for (Path dir : dirs) {
                if (Files.isRegularFile(dir.resolve("level.dat"))) {
                    found.add(dir.toAbsolutePath().normalize());
                }
            }
        } catch (IOException e) {
            ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not read the list of worlds", e);
        }
        // Primero los que has jugado hace menos
        found.sort(Comparator.comparingLong((Path p) -> p.resolve("level.dat").toFile().lastModified()).reversed());
        worlds = found;
        dialogAt = Util.getMillis();
    }

    private void drawWorlds(GuiGraphics g, int mouseX, int mouseY) {
        if (worlds == null) {
            return;
        }
        float appear = easeOut(clamp01((Util.getMillis() - dialogAt) / 160.0f));
        hits.clear();
        hits.add(new Hit("dialog-bg", left, top, right, bottom));
        int shown = Math.min(8, worlds.size());
        int w = 300;
        int h = 28 + 14 + Math.max(1, shown) * 20 + 34;
        int x0 = (left + right - w) / 2;
        int y0 = (top + bottom - h) / 2 + Math.round((1.0f - appear) * 10);
        int x1 = x0 + w;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        dim(g, withAlpha(0x90000000, appear));
        Round.fill(g, x0 + 3, y0 + 4, x1 + 3, y0 + h + 4, 5, 0x55000000);
        Round.fill(g, x0 - 1, y0 - 1, x1 + 1, y0 + h + 1, 5, T.outline());
        Round.fill(g, x0, y0, x1, y0 + h, 4, T.panel());
        Round.top(g, x0, y0, x1, y0 + 20, 4, T.bar());
        g.fill(x0, y0 + 20, x1, y0 + 21, T.barLine());
        g.fill(x0 + 8, y0 + 5, x0 + 11, y0 + 15, T.accent());
        heading(g, font.plainSubstrByWidth(selected.title(), w - 60), x0 + 16, y0 + 6, 1.0f, T.text());
        g.drawString(font, Component.translatable(shown == 0 ? "comfysmodmenu.shop.no_worlds" : "comfysmodmenu.shop.which_world"), x0 + 12, y0 + 28,
                T.text(), false);
        for (int i = 0; i < shown; i++) {
            int y = y0 + 42 + i * 20;
            String key = "world:" + i;
            boolean on = over(key, x0 + 12, y, x1 - 12, y + 17, mouseX, mouseY);
            float sink = pressed(key);
            drawButton(g, x0 + 12, y, w - 24, 17, hover(key, on), sink, false, true);
            g.drawString(font, font.plainSubstrByWidth(worlds.get(i).getFileName().toString(), w - 40), x0 + 19, y + 4 + Math.round(2 * sink), T.text(), false);
        }
        Component cancel = Component.translatable("gui.cancel");
        button(g, "worlds-close", cancel, x1 - 12 - font.width(cancel) - 14, y0 + h - 28, 20, false, true, mouseX, mouseY);
        g.pose().popPose();
    }

    private void drawIconOf(GuiGraphics g, Shop.Entry e, int x, int y, int size) {
        RemoteImages.Image image = RemoteImages.get(e.project().iconUrl(), 96, true);
        if (image.texture() != null) {
            ModMenuScreen.blitFitted(g, image.texture(), image.width(), image.height(), x, y, size);
            return;
        }
        if (image == RemoteImages.LOADING) {
            Round.fill(g, x, y, x + size, y + size, Round.ofIcon(size), T.separator());
            return;
        }
        // (sin icono: su inicial sobre un color propio, como en la lista de mods)
        Round.fill(g, x, y, x + size, y + size, Round.ofIcon(size),
                0xFF000000 | java.awt.Color.HSBtoRGB((e.id().hashCode() & 0xFFFF) / 65535.0f, 0.45f, 0.75f));
        g.drawCenteredString(font, e.title().substring(0, Math.min(1, e.title().length())).toUpperCase(Locale.ROOT), x + size / 2, y + size / 2 - 4,
                0xFFFFFFFF);
    }

    // ---- Derecha: el mod elegido

    private void drawDetail(GuiGraphics g, int mouseX, int mouseY) {
        Shop.Entry e = selected;
        if (e == null) {
            return;
        }
        int shift = Math.round((1.0f - easeOut(clamp01((Util.getMillis() - selectedAt) / 200.0f))) * 12.0f);
        int x0 = detailLeft + 8 + shift;
        int x1 = detailRight - 8;
        int y = panelTop + 8;
        Installer.State state = Installer.state(e);
        clip(g, detailLeft, panelTop, detailRight, panelBottom);
        boolean backdrop = Backdrop.draw(g, RemoteImages.get(e.project().iconUrl(), 96, true), detailLeft, panelTop, detailRight,
                panelTop + 79 + (state == Installer.State.NEXT_START ? 12 : 0), anim.getOrDefault("theme", 0.0f));
        drawIconOf(g, e, x0, y, 40);
        int tx = x0 + 48;
        String name = e.title().toUpperCase(Locale.ROOT);
        float scale = font.width(Component.literal(name).withStyle(ChatFormatting.BOLD)) * 1.25f <= x1 - tx ? 1.25f : 1.0f;
        heading(g, font.plainSubstrByWidth(name, (int) ((x1 - tx) / scale * 0.85f)), tx, y + 2, scale, T.text());
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.authors", e.author()).getString(), x1 - tx), tx, y + 17,
                lerpColor(T.subtext(), T.text(), 0.4f), false);
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.stats", compact(e.downloads()), compact(e.followers()))
                .getString(), x1 - tx), tx, y + 29, T.accentText(), false);
        y += 46;
        // El botón grande: INSTALAR, o cómo está ya
        Component label = Component.translatable("comfysmodmenu.shop." + switch (state) {
            case AVAILABLE -> "install";
            case INSTALLED -> "installed";
            case DISABLED -> "disabled";
            case NEXT_START -> "undo";
        });
        if (state == Installer.State.AVAILABLE) {
            label = label.copy().withStyle(ChatFormatting.BOLD);
        }
        // (se puede mirar todo, pero solo instalar lo que funciona en este juego)
        boolean fits = e.fits() || state != Installer.State.AVAILABLE;
        if (!fits) {
            label = e.kind() == Filters.Kind.MODPACK ? Component.translatable("comfysmodmenu.shop.modpack")
                    : Component.translatable("comfysmodmenu.shop.not_for_you", (e.kind() == Filters.Kind.MOD ? "NeoForge " : "Minecraft ") + Shop.gameVersion());
        }
        boolean enabled = fits && (state == Installer.State.AVAILABLE || state == Installer.State.NEXT_START) && !Installer.busy();
        int bw = button(g, state == Installer.State.NEXT_START ? "undo" : "install", label, x0, y, 20, fits && state == Installer.State.AVAILABLE, enabled,
                mouseX, mouseY);
        int hx = x0 + bw + 8 + button(g, "modrinth", Component.translatable("comfysmodmenu.open_modrinth"), x0 + bw + 4, y, 20, false, true, mouseX, mouseY);
        boolean saved = Favorites.has(e.id());
        smallButton(g, "fav:" + e.id() + ":big", saved ? ModMenuScreen.HEART : ModMenuScreen.HEART_EMPTY, hx, y, saved ? HEART_RED : T.text(), mouseX, mouseY);
        y += 25;
        if (state == Installer.State.NEXT_START) {
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.will_load").getString(), x1 - x0), x0, y, T.restart(),
                    false);
            y += 12;
        }
        if (!backdrop) {
            g.fill(detailLeft + 4, y, detailRight - 4, y + 1, T.separator());
        }
        g.disableScissor();
        detailTop = y + 3;
        detailBottom = panelBottom - 4;
        clip(g, detailLeft, detailTop, detailRight, detailBottom);
        int start = detailTop + 3 - (int) Math.round(detailScroll);
        y = start;
        for (FormattedCharSequence line : font.split(Component.literal(e.description()), x1 - x0 - 4)) {
            g.drawString(font, line, x0, y, T.text(), false);
            y += 10;
        }
        y += 5;
        // Sus fotos, en tiras de tres
        List<Modrinth.GalleryImage> photos = photosOf(e);
        int shown = Math.min(photos.size(), 6);
        int cellW = (x1 - x0 - 4 - 12) / 3;
        int cellH = cellW * 9 / 16;
        for (int i = 0; i < shown; i++) {
            int px = x0 + (i % 3) * (cellW + 6);
            int py = y + (i / 3) * (cellH + 6);
            if (py + cellH < detailTop || py > detailBottom) {
                continue;
            }
            boolean on = over("photo:" + i, px, Math.max(py, detailTop), px + cellW, Math.min(py + cellH, detailBottom), mouseX, mouseY);
            // (el borde solo sale al pasar el ratón: así se ven redondeadas y limpias)
            if (on) {
                Round.fill(g, px - 1, py - 1, px + cellW + 1, py + cellH + 1, 5, T.accent());
            }
            Round.fill(g, px, py, px + cellW, py + cellH, 4, T.window());
            drawPhoto(g, photos.get(i), 256, px, py, cellW, cellH, true);
        }
        y += (shown + 2) / 3 * (cellH + 6) + 2;
        // (sin fotos, esta línea caería encima del difuminado)
        if (!backdrop || shown > 0) {
            g.fill(x0, y, x1, y + 1, T.separator());
        }
        y += 7;
        // La descripción de su página
        int width = x1 - (detailLeft + 8) - 4;
        String key = e.id() + "|" + width + "|" + Config.DARK_MODE.get();
        if (pageLines == null || !key.equals(pageKey)) {
            ModMenuScreen.Theme theme = Config.DARK_MODE.get() ? ModMenuScreen.DARK : ModMenuScreen.LIGHT;
            String body = e.project().body();
            pageLines = Markdown.render(body == null ? "" : body, font, width, theme.text(), theme.accentText(), theme.subtext());
            pageKey = key;
        }
        for (Markdown.Line line : pageLines) {
            if (line.separator()) {
                g.fill(x0, y + 3, x1, y + 4, T.separator());
            } else if (line.text() != null && y > detailTop - 12 && y < detailBottom + 2) {
                g.drawString(font, line.text(), x0, y, T.text(), false);
                textHits.add(new TextHit(line.text(), x0, y));
            }
            y += line.height();
        }
        y = drawCreator(g, e, x0, x1 - 4, y + 12, mouseX, mouseY);
        g.disableScissor();
        int content = y - start + 8;
        detailScrollTarget = Mth.clamp(detailScrollTarget, 0, Math.max(0, content - (detailBottom - detailTop)));
        scrollbar(g, detailRight - 6, detailTop, detailBottom, content, detailScroll);
    }

    // AL FINAL DE CADA FICHA: apoyar y seguir a quien lo hizo. El encabezado abre el primer sitio donde apoyarle (si tiene alguno); debajo, un botón por red
    private int drawCreator(GuiGraphics g, Shop.Entry e, int x0, int x1, int y, int mouseX, int mouseY) {
        List<CreatorLinks.Link> links = CreatorLinks.of(e);
        boolean support = links.get(0).network().support;
        drawHeader(g, "social:0:top", ShopIcons.CUP, Component.literal("Buy me a Coffee"),
                Component.translatable(support ? "comfysmodmenu.creator.support" : "comfysmodmenu.creator.follow", e.author()), support, x0, x1, y, detailTop, detailBottom,
                mouseX, mouseY);
        y += 29;
        int w = (x1 - x0 - 4) / 2;
        for (int i = 0; i < links.size(); i++) {
            CreatorLinks.Network network = links.get(i).network();
            int bx = x0 + i % 2 * (w + 4);
            int by = y + i / 2 * 23;
            int hy0 = Math.max(by, detailTop);
            int hy1 = Math.min(by + 20, detailBottom);
            if (hy1 <= hy0) {
                continue;
            }
            String key = "social:" + i;
            float h = hover(key, over(key, bx, hy0, bx + w, hy1, mouseX, mouseY));
            float sink = pressed(key);
            drawButton(g, bx, by, w, 20, h, sink, false, true);
            int down = Math.round(2 * sink);
            network.draw(g, bx + 5, by + 3 + down);
            String name = network.label.isEmpty() ? Component.translatable("comfysmodmenu.creator." + network.name().toLowerCase(Locale.ROOT)).getString() : network.label;
            g.drawString(font, font.plainSubstrByWidth(name, w - 28), bx + 22, by + 5 + down, T.text(), false);
        }
        return y + (links.size() + 1) / 2 * 23;
    }

    // Sus fotos, sin las WEBP (Minecraft no sabe leerlas; se ven en su página de Modrinth)
    static List<Modrinth.GalleryImage> photosOf(Shop.Entry e) {
        return e.project().gallery().stream().filter(p -> !fileOf(p).toLowerCase(Locale.ROOT).endsWith(".webp")).toList();
    }

    private static String fileOf(Modrinth.GalleryImage photo) {
        return photo.rawUrl() != null ? photo.rawUrl() : String.valueOf(photo.url());
    }

    private void drawPhoto(GuiGraphics g, Modrinth.GalleryImage photo, int max, int x, int y, int w, int h, boolean fill) {
        RemoteImages.Image image = RemoteImages.get(fileOf(photo), max, false);
        if (image.texture() != null) {
            if (fill) {
                Round.cover(g, image, x, y, w, h, 4);
            } else {
                Round.contain(g, image, x, y, w, h, 5);
            }
        } else {
            // (cargando, o no se pudo leer)
            g.drawCenteredString(font, image == RemoteImages.LOADING ? "." + dots() : "?", x + w / 2, y + h / 2 - 4, T.subtext());
        }
    }

    // Una foto en grande
    private void drawViewer(GuiGraphics g, int mouseX, int mouseY) {
        List<Modrinth.GalleryImage> photos = selected == null ? List.of() : photosOf(selected);
        if (viewer >= photos.size()) {
            viewer = -1;
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        hits.clear();
        hits.add(new Hit("viewer-bg", left, top, right, bottom));
        dim(g, 0xE8101112);
        drawPhoto(g, photos.get(viewer), 1024, left + 30, top + 14, WINDOW_W - 60, WINDOW_H - 48, false);
        String caption = photos.get(viewer).title() == null ? "" : photos.get(viewer).title() + "  ·  ";
        g.drawCenteredString(font, font.plainSubstrByWidth(caption + (viewer + 1) + " / " + photos.size(), WINDOW_W - 60), (left + right) / 2,
                bottom - 20, 0xFFFFFFFF);
        int my = (top + bottom) / 2 - 10;
        smallButton(g, "prev", ModMenuScreen.ARROW_LEFT, left + 4, my, mouseX, mouseY);
        smallButton(g, "next", ModMenuScreen.ARROW_RIGHT, right - 24, my, mouseX, mouseY);
        smallButton(g, "viewer-close", ModMenuScreen.CROSS, right - 24, top + 4, mouseX, mouseY);
        g.pose().popPose();
    }

    private void smallButton(GuiGraphics g, String key, String[] icon, int x, int y, int mouseX, int mouseY) {
        smallButton(g, key, icon, x, y, T.text(), mouseX, mouseY);
    }

    private void smallButton(GuiGraphics g, String key, String[] icon, int x, int y, int color, int mouseX, int mouseY) {
        boolean on = over(key, x, y, x + 20, y + 20, mouseX, mouseY);
        drawButton(g, x, y, 20, 20, hover(key, on), pressed(key), false, true);
        drawIcon(g, icon, x + 6, y + 6 + Math.round(2 * pressed(key)), color);
    }

    // ---- Abajo: de dónde salen los mods, los que esperan al reinicio, y los botones

    private void drawFooter(GuiGraphics g, int mouseX, int mouseY) {
        int waiting = Installer.count();
        int x = right - 8;
        Component done = Component.translatable("comfysmodmenu.shop.back").withStyle(ChatFormatting.BOLD);
        x -= font.width(done) + 14;
        button(g, "done", done, x, footerTop + 5, 20, true, true, mouseX, mouseY);
        if (waiting > 0) {
            if (closeArmed && Util.getMillis() - closeArmedAt > 4000) {
                closeArmed = false;
            }
            Component close = Component.translatable(closeArmed ? "comfysmodmenu.restart_confirm" : "comfysmodmenu.restart_now");
            x -= font.width(close) + 18;
            button(g, "close-game", close, x, footerTop + 5, 20, false, true, mouseX, mouseY);
        }
        Component status = waiting > 0 ? Component.translatable("comfysmodmenu.shop.waiting", waiting)
                : Component.translatable("comfysmodmenu.shop.source", Shop.gameVersion());
        g.drawString(font, font.plainSubstrByWidth(status.getString(), x - left - 20), left + 12, footerTop + 11,
                waiting > 0 ? T.restart() : T.subtext(), false);
    }

    // ---- El aviso de instalar: qué se va a descargar, cómo va, y el recordatorio de reiniciar

    private void drawDialog(GuiGraphics g, int mouseX, int mouseY) {
        dialog.draw(g, font, left, top, right, bottom, () -> {
            hits.clear();
            hits.add(new Hit("dialog-bg", left, top, right, bottom));
        }, color -> dim(g, color), (key, label, x, y, primary, enabled) -> button(g, key, label, x, y, 20, primary, enabled, mouseX, mouseY));
    }

    private static final String[] DOWNLOAD = { "...X....", "...X....", ".X.X.X..", "..XXX...", "...X....", "X.....X.", "XXXXXXX.", "........" };
    private static final String[] CHECK = { "......X", ".....XX", "X...XX.", "XX.XX..", ".XXX...", "..X...." };

    // ---- Ratón y teclado

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        double mx = unscaleX(screenX);
        double my = unscaleY(screenY);
        String key = keyAt(mx, my);
        if ("search".equals(key)) {
            search.setFocused(true);
            setFocused(search);
            search.mouseClicked(Math.max(mx, search.getX()), my, button);
            return true;
        }
        search.setFocused(false);
        setFocused(null);
        if (exploring && key == null) {
            return true;
        }
        if (filtersOpen && mx >= listRight) {
            filtersOpen = false;
        }
        // Botón derecho en una etiqueta: excluirla
        if (button == 1) {
            if (key != null && key.startsWith("f:") && FILTERS.groups().stream().anyMatch(gr -> gr.exclude() && key.startsWith("f:" + gr.id() + ":"))) {
                pickFilter(key.substring(2), false);
            }
            return true;
        }
        if (key == null) {
            // Enlaces de la descripción
            if (my >= detailTop && my < detailBottom) {
                for (TextHit hit : textHits) {
                    if (my >= hit.y() && my < hit.y() + 9) {
                        Style style = font.getSplitter().componentStyleAtWidth(hit.line(), (int) mx - hit.x());
                        if (style != null && style.getClickEvent() != null && style.getClickEvent().getAction() == ClickEvent.Action.OPEN_URL) {
                            openLink(style.getClickEvent().getValue());
                        }
                    }
                }
            }
            return true;
        }
        press(key);
        return true;
    }

    // Se vuelve a buscar un instante después: así se pueden marcar varias seguidas
    private void pickFilter(String key, boolean include) {
        FILTERS.toggle(key, include);
        searched = null;
        typedAt = Util.getMillis();
        sound(SoundEvents.UI_BUTTON_CLICK.value(), include ? 1.25f : 0.8f, 0.45f);
    }

    private void press(String key) {
        if (key.equals("dialog-bg") || key.equals("filters-bg")) {
            return;
        }
        pressedKey = key;
        pressedAt = Util.getMillis();
        if (key.startsWith("f:")) {
            pickFilter(key.substring(2), true);
            return;
        }
        float pitch = 1.0f;
        if (key.startsWith("row:")) {
            int i = Integer.parseInt(key.substring(4));
            List<Shop.Entry> entries = shop.view().entries();
            if (i < entries.size()) {
                select(entries.get(i));
            }
            pitch = 1.35f;
        } else if (key.startsWith("fav:")) {
            Shop.Entry entry = find(key.split(":")[1]);
            pitch = entry != null && Favorites.toggle(entry) ? 1.7f : 0.8f;
        } else if (key.startsWith("social:")) {
            // Las redes del creador: se abren en el navegador (Minecraft enseña antes la dirección)
            List<CreatorLinks.Link> links = selected == null ? List.of() : CreatorLinks.of(selected);
            int i = Integer.parseInt(key.split(":")[1]);
            if (i < links.size()) {
                openLink(links.get(i).url());
            }
            pitch = 1.35f;
        } else if (key.startsWith("sort:")) {
            sort = Shop.Sort.valueOf(key.substring(5));
            newSearch();
            pitch = 1.1f;
        } else if (key.startsWith("card:") || key.startsWith("all:")) {
            String[] part = key.split(":");
            Explore.rows().stream().filter(r -> r.id().name().equals(part[1])).findFirst().ifPresent(r -> openRow(r, part.length > 2 ? part[2] : null));
            pitch = 1.35f;
        } else if (key.startsWith("kind:")) {
            FILTERS.kind(Filters.Kind.valueOf(key.substring(5)));
            newSearch();
            pitch = 1.25f;
        } else if (key.startsWith("fold:")) {
            if (!unfolded.remove(key.substring(5))) {
                unfolded.add(key.substring(5));
            }
        } else if (key.startsWith("world:")) {
            Path world = worlds.get(Integer.parseInt(key.substring(6)));
            worlds = null;
            Installer.plan(selected, world);
        } else if (key.startsWith("photo:")) {
            viewer = Integer.parseInt(key.substring(6));
            pitch = 1.4f;
        } else {
            switch (key) {
                case "tab:favorites" -> openFavorites();
                case "tab:explore" -> {
                    exploring = true;
                    favorites = false;
                    filtersOpen = false;
                    selected = null;
                    // (lo escrito a medias en el buscador no te saca de aquí)
                    typedAt = -1;
                    searched = search.getValue().trim();
                }
                case "tab:search" -> {
                    if (exploring || favorites || listTitle != null) {
                        newSearch();
                    }
                }
                case "shuffle" -> {
                    Explore.shuffle();
                    exploreScrollTarget = 0;
                }
                case "surprise" -> {
                    // Cualquiera de los que hay en la portada
                    List<Explore.Row> rows = Explore.rows().stream().filter(r -> !fresh(r).isEmpty()).toList();
                    if (!rows.isEmpty()) {
                        Explore.Row row = rows.get((int) (Math.random() * rows.size()));
                        List<Shop.Entry> some = fresh(row);
                        openRow(row, some.get((int) (Math.random() * some.size())).id());
                    }
                }
                case "filters" -> {
                    filtersOpen = !filtersOpen;
                    Filters.loadVersions();
                }
                case "filters-close" -> filtersOpen = false;
                case "filters-reset" -> {
                    FILTERS.reset();
                    newSearch();
                }
                case "snapshots" -> FILTERS.snapshots = !FILTERS.snapshots;
                case "worlds-close" -> worlds = null;
                case "retry" -> shop.more(true);
                case "modrinth" -> openLink(selected.project().pageUrl());
                case "install" -> install();
                case "undo" -> Installer.undo(selected.id());
                case "confirm" -> Installer.confirm();
                case "dismiss" -> Installer.dismiss();
                case "close-now" -> ModToggle.closeGame();
                case "close-game" -> {
                    if (closeArmed) {
                        ModToggle.closeGame();
                    }
                    closeArmed = true;
                    closeArmedAt = Util.getMillis();
                }
                case "theme" -> {
                    Config.DARK_MODE.set(!Config.DARK_MODE.get());
                    Config.DARK_MODE.save();
                    sound(SoundEvents.AMETHYST_BLOCK_CHIME, Config.DARK_MODE.get() ? 0.7f : 1.4f, 0.6f);
                }
                case "prev", "next" -> viewer = Math.floorMod(viewer + (key.equals("next") ? 1 : -1), photosOf(selected).size());
                case "viewer-close", "viewer-bg" -> viewer = -1;
                case "back", "done" -> onClose();
                default -> {
                }
            }
        }
        sound(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.45f);
    }

    private void openFavorites() {
        exploring = false;
        favorites = true;
        filtersOpen = false;
        listTitle = null;
        typedAt = -1;
        searched = search.getValue().trim();
        selected = null;
        listScroll = 0;
        listScrollTarget = 0;
        shop.showFavorites();
    }

    // El mod con ese id, entre todo lo que se está viendo
    private Shop.Entry find(String id) {
        if (selected != null && selected.id().equals(id)) {
            return selected;
        }
        return java.util.stream.Stream.concat(shop.view().entries().stream(), Explore.rows().stream().flatMap(r -> r.entries().stream()))
                .filter(e -> e.id().equals(id)).findFirst().orElse(null);
    }

    private void openLink(String url) {
        if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
            ConfirmLinkScreen.confirmLinkNow(this, url);
        }
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        if (worlds != null || viewer >= 0 || Installer.job().phase() != Installer.Phase.IDLE) {
            return true;
        }
        if (exploring) {
            exploreScrollTarget -= scrollY * 42;
        } else if (filtersOpen && unscaleX(screenX) < listRight) {
            filterScrollTarget -= scrollY * 32;
        } else if (unscaleX(screenX) < listRight) {
            listScrollTarget -= scrollY * ROW_H * 1.5;
        } else {
            detailScrollTarget -= scrollY * 30;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean escape = keyCode == 256;
        if (Installer.job().phase() != Installer.Phase.IDLE) {
            // (con el aviso abierto, Esc lo cierra; mientras comprueba y copia los archivos, se espera)
            if (escape && Installer.job().phase() != Installer.Phase.CHECKING) {
                Installer.dismiss();
            }
            return true;
        }
        if (viewer >= 0) {
            if (escape) {
                viewer = -1;
            } else if (keyCode == 262 || keyCode == 263) {
                press(keyCode == 262 ? "next" : "prev");
            }
            return true;
        }
        if (worlds != null) {
            if (escape) {
                worlds = null;
            }
            return true;
        }
        if (escape && filtersOpen) {
            filtersOpen = false;
            return true;
        }
        if (search.isFocused()) {
            if (escape) {
                search.setFocused(false);
                setFocused(null);
                return true;
            }
            if (keyCode == 257 || keyCode == 335) {
                newSearch();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        List<Shop.Entry> entries = shop.view().entries();
        if (exploring && (keyCode == 264 || keyCode == 265)) {
            exploreScrollTarget += keyCode == 264 ? 42 : -42;
            return true;
        }
        if ((keyCode == 264 || keyCode == 265) && !entries.isEmpty()) {
            int i = Mth.clamp(entries.indexOf(selected) + (keyCode == 264 ? 1 : -1), 0, entries.size() - 1);
            select(entries.get(i));
            listScrollTarget = Mth.clamp(listScrollTarget, (i + 1) * ROW_H - (listBottom - listTop), i * ROW_H);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        sound(SoundEvents.UI_TOAST_OUT, 1.25f, 0.45f);
        RemoteImages.releaseTemporary();
        Backdrop.release();
        minecraft.setScreen(parent);
    }

    // ---- Para las pruebas de desarrollo

    // (como si el ratón estuviera encima de ese botón)
    private String devHovered;

    void devHover(String key) {
        devHovered = key;
    }

    // (al final de la ficha, y los enlaces de su creador)
    String devCreator() {
        detailScrollTarget = 1.0e5;
        return selected == null ? "nada" : selected.title() + " de " + selected.author() + ": " + CreatorLinks.of(selected);
    }

    void devPress(String key) {
        press(key);
    }

    void devShopkeeper(String what) {
        shopkeeper.devDo(what);
    }

    // Un clic de verdad en el centro de ese botón (false = no está a la vista)
    boolean devClick(String prefix) {
        for (Hit hit : hits) {
            if (hit.key().startsWith(prefix)) {
                float cx = (left + right) / 2.0f;
                float cy = (top + bottom) / 2.0f;
                double x = cx + ((hit.x0() + hit.x1()) / 2.0 - cx) * windowScale();
                double y = cy + ((hit.y0() + hit.y1()) / 2.0 - cy) * windowScale();
                return mouseClicked(x, y, 0);
            }
        }
        return false;
    }

    void devScrollExplore(double y) {
        exploreScrollTarget = y;
    }

    String devExplore() {
        return Explore.rows().stream().map(r -> r.id() + "(" + r.tag() + ") " + (r.loading() ? "cargando" : r.error() ? "error" : fresh(r).size() + "/" + r.entries().size()
                + " " + r.entries().stream().limit(5).map(e -> e.title() + ":" + e.downloads() + "/" + e.followers()).toList())).toList().toString();
    }

    void devScrollFilters(double y) {
        filterScrollTarget = y;
    }

    void devExclude(String key) {
        pickFilter(key, false);
    }

    void devSearch(String text) {
        search.setValue(text);
        newSearch();
    }

    String devState() {
        Shop.View v = shop.view();
        return "[" + FILTERS.summary() + "] resultados=" + v.entries().size() + "/" + v.total() + " cargando=" + v.loading() + " error=" + v.error() + " elegido="
                + (selected == null ? "-" : selected.title() + ":" + Installer.state(selected) + (selected.fits() ? "" : ":no-es-para-este-juego")) + " fase=" + Installer.job().phase()
                + (Installer.job().error() == null ? "" : " [" + Installer.job().error().getString() + "]") + " archivos="
                + Installer.job().items().stream().map(i -> i.fileName()).toList() + " esperando=" + Installer.count();
    }
}
