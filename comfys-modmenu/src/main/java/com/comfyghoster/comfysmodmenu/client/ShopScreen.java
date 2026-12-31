package com.comfyghoster.comfysmodmenu.client;

import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.T;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clamp01;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clip;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.compact;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawButton;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawIcon;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOut;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOutBack;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.lerpColor;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.panel;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.sound;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.withAlpha;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.comfyghoster.comfysmodmenu.Config;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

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
    private Shop.Category category;
    private boolean categoriesOpen;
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
    private Installer.Phase lastPhase = Installer.Phase.IDLE;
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
        Installer.scan();
        shop.search("", sort, null);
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
        typedAt = -1;
        searched = search.getValue().trim();
        listScroll = 0;
        listScrollTarget = 0;
        selected = null;
        shop.search(searched, sort, category);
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
        return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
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
        if (selected == null && !view.entries().isEmpty()) {
            select(view.entries().get(0));
        }
        float night = approach("theme", Config.DARK_MODE.get() ? 1.0f : 0.0f, 0.3f);
        T = ModMenuScreen.Theme.lerp(ModMenuScreen.LIGHT, ModMenuScreen.DARK, night * night * (3.0f - 2.0f * night));
        listScroll += (listScrollTarget - listScroll) * Math.min(1.0, dt * 14.0);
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
        panel(g, listLeft, panelTop, listRight, panelBottom);
        panel(g, detailLeft, panelTop, detailRight, panelBottom);
        drawTitleBar(g, mouseX, mouseY, partialTick);
        drawAwning(g, now, night);
        drawList(g, view, mouseX, mouseY);
        drawDetail(g, mouseX, mouseY);
        drawFooter(g, mouseX, mouseY);
        drawCategories(g, mouseX, mouseY);
        if (viewer >= 0) {
            drawViewer(g, mouseX, mouseY);
        }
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
        for (Shop.Sort s : Shop.Sort.values()) {
            Component label = Component.translatable("comfysmodmenu.shop.sort." + s.name().toLowerCase(Locale.ROOT));
            if (x + font.width(label) + 14 > listRight - 4) {
                x = listLeft + 4;
                y += 18;
            }
            x += button(g, "sort:" + s.name(), label, x, y, 16, s == sort, true, mouseX, mouseY) + 3;
        }
        y += 18;
        Component cat = Component.translatable("comfysmodmenu.shop.category",
                Component.translatable(category == null ? "comfysmodmenu.shop.cat.all" : category.text));
        int cw = font.width(cat) + 24;
        boolean on = over("category", listLeft + 4, y, listLeft + 4 + cw, y + 16, mouseX, mouseY);
        float sink = pressed("category");
        drawButton(g, listLeft + 4, y, cw, 16, hover("category", on), sink, category != null, true);
        int catColor = category != null ? 0xFFFFFFFF : T.text();
        drawIcon(g, ModMenuScreen.FUNNEL, listLeft + 9, y + 4 + Math.round(2 * sink), catColor);
        g.drawString(font, cat, listLeft + 21, y + 4 + Math.round(2 * sink), catColor, false);
        categoryBottom = y + 18;
        if (view.total() > 0) {
            String count = Component.translatable("comfysmodmenu.count", String.format(Locale.ROOT, "%,d", view.total())).getString();
            g.drawString(font, count, listRight - 7 - font.width(count), y + 4, T.subtext(), false);
        }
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
        int x1 = listRight - 6;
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
            Installer.State state = Installer.state(e.id());
            int mark = state == Installer.State.AVAILABLE ? 0 : 13;
            g.drawString(font, font.plainSubstrByWidth(e.title(), room - mark), tx, ry + 6, picked ? T.accentText() : T.text(), false);
            if (mark > 0) {
                // (una marca: ya lo tienes; en rojo, se cargará al reiniciar)
                Round.fill(g, x1 - 14, ry + 3, x1 - 3, ry + 13, 1, state == Installer.State.INSTALLED ? T.accent() : state == Installer.State.NEXT_START ? T.restart() : T.disabled());
                drawIcon(g, CHECK, x1 - 12, ry + 5, 0xFFFFFFFF);
            }
            String line = compact(e.downloads()) + " · " + e.author();
            drawIcon(g, DOWNLOAD, tx, ry + 18, T.subtext());
            g.drawString(font, font.plainSubstrByWidth(line, room - 11), tx + 11, ry + 18, T.subtext(), false);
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
        } else if (entries.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("comfysmodmenu.empty"), mid, ty + 20, T.subtext());
        }
        g.disableScissor();
        scrollbar(g, listRight - 4, listTop, listBottom, content, listScroll);
    }

    private int categoryBottom;

    // El desplegable de categorías, encima de la lista
    private void drawCategories(GuiGraphics g, int mouseX, int mouseY) {
        float open = approach("categories", categoriesOpen ? 1.0f : 0.0f, 0.15f);
        if (open <= 0.001f) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        int x0 = listLeft + 4;
        int x1 = listRight - 4;
        int rows = (Shop.Category.values().length + 2) / 2;
        int full = rows * 18 + 8;
        int y1 = categoryBottom + Math.round(full * easeOut(open));
        hits.add(new Hit("categories-bg", x0, categoryBottom, x1, y1));
        clip(g, x0 - 1, categoryBottom - 1, x1 + 1, y1 + 1);
        Round.fill(g, x0 - 1, categoryBottom - 1, x1 + 1, y1 + 1, 3, T.outline());
        Round.fill(g, x0, categoryBottom, x1, y1, 2, T.window());
        int w = (x1 - x0 - 11) / 2;
        for (int i = 0; i <= Shop.Category.values().length; i++) {
            Shop.Category c = i == 0 ? null : Shop.Category.values()[i - 1];
            String key = "cat:" + (c == null ? "" : c.name());
            int bx = x0 + 4 + (i % 2) * (w + 3);
            int by = categoryBottom + 4 + (i / 2) * 18;
            boolean on = open >= 0.99f && over(key, bx, by, bx + w, by + 16, mouseX, mouseY);
            float sink = pressed(key);
            drawButton(g, bx, by, w, 16, hover(key, on), sink, c == category, true);
            g.drawString(font, font.plainSubstrByWidth(Component.translatable(c == null ? "comfysmodmenu.shop.cat.all" : c.text).getString(), w - 10),
                    bx + 6, by + 4 + Math.round(2 * sink), c == category ? 0xFFFFFFFF : T.text(), false);
        }
        g.disableScissor();
        g.pose().popPose();
    }

    private void drawIconOf(GuiGraphics g, Shop.Entry e, int x, int y, int size) {
        RemoteImages.Image image = RemoteImages.get(e.project().iconUrl(), 96, true);
        if (image.texture() != null) {
            ModMenuScreen.blitFitted(g, image.texture(), image.width(), image.height(), x, y, size);
            return;
        }
        if (image == RemoteImages.LOADING) {
            g.fill(x, y, x + size, y + size, T.separator());
            return;
        }
        // (sin icono: su inicial sobre un color propio, como en la lista de mods)
        g.fill(x, y, x + size, y + size, T.outline());
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1,
                0xFF000000 | java.awt.Color.HSBtoRGB((e.id().hashCode() & 0xFFFF) / 65535.0f, 0.45f, 0.75f));
        g.drawCenteredString(font, e.title().substring(0, Math.min(1, e.title().length())).toUpperCase(Locale.ROOT), x + size / 2, y + size / 2 - 4,
                0xFFFFFFFF);
    }

    private void scrollbar(GuiGraphics g, int x, int y0, int y1, int content, double scroll) {
        int view = y1 - y0;
        if (content > view) {
            int knob = Math.max(14, view * view / content);
            int ky = y0 + (int) ((view - knob) * (scroll / (content - view)));
            g.fill(x, ky, x + 2, ky + knob, T.buttonShadow());
        }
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
        clip(g, detailLeft, panelTop, detailRight, panelBottom);
        drawIconOf(g, e, x0, y, 40);
        int tx = x0 + 48;
        String name = e.title().toUpperCase(Locale.ROOT);
        float scale = font.width(Component.literal(name).withStyle(ChatFormatting.BOLD)) * 1.25f <= x1 - tx ? 1.25f : 1.0f;
        heading(g, font.plainSubstrByWidth(name, (int) ((x1 - tx) / scale * 0.85f)), tx, y + 2, scale, T.text());
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.authors", e.author()).getString(), x1 - tx), tx, y + 17,
                T.subtext(), false);
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.stats", compact(e.downloads()), compact(e.followers()))
                .getString(), x1 - tx), tx, y + 29, T.accentText(), false);
        y += 46;
        // El botón grande: INSTALAR, o cómo está ya
        Installer.State state = Installer.state(e.id());
        Component label = Component.translatable("comfysmodmenu.shop." + switch (state) {
            case AVAILABLE -> "install";
            case INSTALLED -> "installed";
            case DISABLED -> "disabled";
            case NEXT_START -> "undo";
        });
        if (state == Installer.State.AVAILABLE) {
            label = label.copy().withStyle(ChatFormatting.BOLD);
        }
        boolean enabled = (state == Installer.State.AVAILABLE || state == Installer.State.NEXT_START) && !Installer.busy();
        int bw = button(g, state == Installer.State.NEXT_START ? "undo" : "install", label, x0, y, 20, state == Installer.State.AVAILABLE, enabled,
                mouseX, mouseY);
        button(g, "modrinth", Component.translatable("comfysmodmenu.open_modrinth"), x0 + bw + 4, y, 20, false, true, mouseX, mouseY);
        y += 25;
        if (state == Installer.State.NEXT_START) {
            g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfysmodmenu.will_load").getString(), x1 - x0), x0, y, T.restart(),
                    false);
            y += 12;
        }
        g.fill(detailLeft + 4, y, detailRight - 4, y + 1, T.separator());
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
            g.fill(px - 1, py - 1, px + cellW + 1, py + cellH + 1, on ? T.accent() : T.outline());
            g.fill(px, py, px + cellW, py + cellH, T.window());
            drawPhoto(g, photos.get(i), 256, px, py, cellW, cellH);
        }
        y += (shown + 2) / 3 * (cellH + 6) + 2;
        g.fill(x0, y, x1, y + 1, T.separator());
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
        g.disableScissor();
        int content = y - start + 8;
        detailScrollTarget = Mth.clamp(detailScrollTarget, 0, Math.max(0, content - (detailBottom - detailTop)));
        scrollbar(g, detailRight - 4, detailTop, detailBottom, content, detailScroll);
    }

    // Sus fotos, sin las WEBP (Minecraft no sabe leerlas; se ven en su página de Modrinth)
    private static List<Modrinth.GalleryImage> photosOf(Shop.Entry e) {
        return e.project().gallery().stream().filter(p -> !fileOf(p).toLowerCase(Locale.ROOT).endsWith(".webp")).toList();
    }

    private static String fileOf(Modrinth.GalleryImage photo) {
        return photo.rawUrl() != null ? photo.rawUrl() : String.valueOf(photo.url());
    }

    private void drawPhoto(GuiGraphics g, Modrinth.GalleryImage photo, int max, int x, int y, int w, int h) {
        RemoteImages.Image image = RemoteImages.get(fileOf(photo), max, false);
        if (image.texture() != null) {
            float k = Math.min(w / (float) image.width(), h / (float) image.height());
            int dw = Math.max(1, Math.round(image.width() * k));
            int dh = Math.max(1, Math.round(image.height() * k));
            g.blit(image.texture(), x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, 0, 0, image.width(), image.height(), image.width(), image.height());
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
        drawPhoto(g, photos.get(viewer), 1024, left + 30, top + 14, WINDOW_W - 60, WINDOW_H - 48);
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
        boolean on = over(key, x, y, x + 20, y + 20, mouseX, mouseY);
        drawButton(g, x, y, 20, 20, hover(key, on), pressed(key), false, true);
        drawIcon(g, icon, x + 6, y + 6, T.text());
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
        Installer.Job job = Installer.job();
        Installer.Phase phase = job.phase();
        if (phase != lastPhase) {
            if (lastPhase == Installer.Phase.IDLE) {
                dialogAt = Util.getMillis();
            }
            lastPhase = phase;
            if (phase == Installer.Phase.DONE) {
                sound(SoundEvents.PLAYER_LEVELUP, 1.4f, 0.35f);
            } else if (phase == Installer.Phase.ERROR) {
                sound(SoundEvents.VILLAGER_NO, 1.0f, 0.4f);
            }
        }
        if (phase == Installer.Phase.IDLE) {
            return;
        }
        float appear = easeOut(clamp01((Util.getMillis() - dialogAt) / 160.0f));
        hits.clear();
        hits.add(new Hit("dialog-bg", left, top, right, bottom));
        int w = 380;
        int inner = w - 24;
        // Los textos, según el momento
        Component text = switch (phase) {
            case PLANNING -> Component.translatable("comfysmodmenu.shop.planning");
            case CONFIRM -> Component.translatable("comfysmodmenu.shop.confirm");
            case DOWNLOADING -> Component.translatable("comfysmodmenu.shop.downloading");
            case CHECKING -> Component.translatable("comfysmodmenu.shop.checking");
            case DONE -> Component.translatable("comfysmodmenu.shop.done");
            default -> job.error();
        };
        List<FormattedCharSequence> lines = font.split(text, inner);
        int files = phase == Installer.Phase.PLANNING || phase == Installer.Phase.ERROR ? 0 : Math.min(7, job.items().size());
        boolean more = files < job.items().size() && files > 0;
        int h = 30 + lines.size() * 10 + 8 + files * 12 + (more ? 12 : 0) + (phase == Installer.Phase.DOWNLOADING ? 16 : 0) + 34;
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
        g.fill(x0 + 8, y0 + 5, x0 + 11, y0 + 15, phase == Installer.Phase.ERROR ? T.restart() : T.accent());
        heading(g, font.plainSubstrByWidth(job.title(), inner - 40), x0 + 16, y0 + 6, 1.0f, T.text());
        int y = y0 + 28;
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x0 + 12, y, T.text(), false);
            y += 10;
        }
        if (phase == Installer.Phase.PLANNING || phase == Installer.Phase.CHECKING) {
            g.drawString(font, dots(), x0 + 12 + font.width(lines.get(lines.size() - 1)), y - 10, T.text(), false);
        }
        y += 6;
        for (int i = 0; i < files; i++) {
            Installer.Item item = job.items().get(i);
            String size = String.format(Locale.ROOT, "%.1f MB", item.size() / 1048576.0);
            String type = "release".equals(item.type()) ? "" : " (" + item.type() + ")";
            g.fill(x0 + 13, y + 2, x0 + 17, y + 6, item.main() ? T.accent() : T.buttonShadow());
            g.drawString(font, font.plainSubstrByWidth(item.title() + "  " + item.version() + type, inner - 60), x0 + 22, y,
                    item.main() ? T.text() : T.subtext(), false);
            g.drawString(font, size, x1 - 12 - font.width(size), y, T.subtext(), false);
            y += 12;
        }
        if (more) {
            g.drawString(font, "+" + (job.items().size() - files), x0 + 22, y, T.subtext(), false);
        }
        if (phase == Installer.Phase.DOWNLOADING) {
            int by = y0 + h - 46;
            Round.fill(g, x0 + 12, by, x1 - 12, by + 8, 2, T.outline());
            Round.fill(g, x0 + 13, by + 1, x1 - 13, by + 7, 1, T.toggleOff());
            Round.fill(g, x0 + 13, by + 1, x0 + 13 + Math.round((inner - 2) * Installer.progress()), by + 7, 1, T.accent());
        }
        // Los botones
        int by = y0 + h - 28;
        switch (phase) {
            case CONFIRM -> {
                Component install = Component.translatable("comfysmodmenu.shop.install").withStyle(ChatFormatting.BOLD);
                int bx = x1 - 12 - font.width(install) - 14;
                button(g, "confirm", install, bx, by, 20, true, true, mouseX, mouseY);
                Component cancel = Component.translatable("gui.cancel");
                button(g, "dismiss", cancel, bx - 4 - font.width(cancel) - 14, by, 20, false, true, mouseX, mouseY);
            }
            case DONE -> {
                Component keep = Component.translatable("comfysmodmenu.shop.keep").withStyle(ChatFormatting.BOLD);
                int bx = x1 - 12 - font.width(keep) - 14;
                button(g, "dismiss", keep, bx, by, 20, true, true, mouseX, mouseY);
                Component close = Component.translatable("comfysmodmenu.restart_now");
                button(g, "close-now", close, bx - 4 - font.width(close) - 14, by, 20, false, true, mouseX, mouseY);
            }
            default -> {
                Component label = Component.translatable(phase == Installer.Phase.ERROR ? "gui.ok" : "gui.cancel");
                button(g, "dismiss", label, x1 - 12 - font.width(label) - 14, by, 20, false, phase != Installer.Phase.CHECKING, mouseX, mouseY);
            }
        }
        g.pose().popPose();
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
        if (categoriesOpen && (key == null || !key.startsWith("cat"))) {
            categoriesOpen = false;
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

    private void press(String key) {
        if (key.equals("dialog-bg") || key.equals("categories-bg")) {
            return;
        }
        pressedKey = key;
        pressedAt = Util.getMillis();
        float pitch = 1.0f;
        if (key.startsWith("row:")) {
            int i = Integer.parseInt(key.substring(4));
            List<Shop.Entry> entries = shop.view().entries();
            if (i < entries.size()) {
                select(entries.get(i));
            }
            pitch = 1.35f;
        } else if (key.startsWith("sort:")) {
            sort = Shop.Sort.valueOf(key.substring(5));
            newSearch();
            pitch = 1.1f;
        } else if (key.startsWith("cat:")) {
            category = key.length() == 4 ? null : Shop.Category.valueOf(key.substring(4));
            categoriesOpen = false;
            newSearch();
            pitch = 1.25f;
        } else if (key.startsWith("photo:")) {
            viewer = Integer.parseInt(key.substring(6));
            pitch = 1.4f;
        } else {
            switch (key) {
                case "category" -> categoriesOpen = !categoriesOpen;
                case "retry" -> shop.more(true);
                case "modrinth" -> openLink(selected.project().pageUrl());
                case "install" -> Installer.plan(selected);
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

    private void openLink(String url) {
        if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
            ConfirmLinkScreen.confirmLinkNow(this, url);
        }
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        if (viewer >= 0 || Installer.job().phase() != Installer.Phase.IDLE) {
            return true;
        }
        if (unscaleX(screenX) < listRight) {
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
        if (escape && categoriesOpen) {
            categoriesOpen = false;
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
        minecraft.setScreen(parent);
    }

    // ---- Para las pruebas de desarrollo

    void devPress(String key) {
        press(key);
    }

    void devSearch(String text) {
        search.setValue(text);
        newSearch();
    }

    String devState() {
        Shop.View v = shop.view();
        return "resultados=" + v.entries().size() + "/" + v.total() + " cargando=" + v.loading() + " error=" + v.error() + " elegido="
                + (selected == null ? "-" : selected.title() + ":" + Installer.state(selected.id())) + " fase=" + Installer.job().phase()
                + (Installer.job().error() == null ? "" : " [" + Installer.job().error().getString() + "]") + " archivos="
                + Installer.job().items().stream().map(i -> i.fileName()).toList() + " esperando=" + Installer.count();
    }
}
