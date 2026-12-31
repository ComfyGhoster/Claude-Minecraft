package com.comfyghoster.comfystales.client.gallery;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.PanoramaBackdrop;
import com.comfyghoster.comfystales.client.TalesClientConfig;
import com.comfyghoster.comfystales.client.gallery.GalleryUi.Look;
import com.comfyghoster.comfystales.client.gallery.ScreenshotStore.Change;
import com.comfyghoster.comfystales.client.gallery.ScreenshotStore.Key;
import com.comfyghoster.comfystales.client.gallery.ScreenshotStore.Picture;
import com.comfyghoster.comfystales.client.gallery.ScreenshotStore.Shot;
import com.comfyghoster.comfystales.mixin.EditBoxAccessor;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import static com.comfyghoster.comfystales.client.gallery.GalleryUi.T;
import static com.comfyghoster.comfystales.client.gallery.GalleryUi.clamp01;
import static com.comfyghoster.comfystales.client.gallery.GalleryUi.easeOut;
import static com.comfyghoster.comfystales.client.gallery.GalleryUi.fade;
import static com.comfyghoster.comfystales.client.gallery.GalleryUi.fit;
import static com.comfyghoster.comfystales.client.gallery.GalleryUi.round;
import static com.comfyghoster.comfystales.client.gallery.GalleryUi.sound;

// LA GALERÍA (Ajustes > Galería): las capturas de pantalla del juego, en una ventana estilo Bedrock con modo claro y noche.
// - La CUADRÍCULA: miniaturas con su fecha y su nombre, las más nuevas primero
// - Al pulsar una, la ventana crece y se ve GRANDE: flechas, rueda o botones para pasar; cambiar el nombre, copiar, abrir la carpeta y
//   eliminar
// - Eliminar la manda a la PAPELERA de la galería (ShotBin), y un aviso deja deshacerlo. La papelera es esta misma pantalla en otro modo
//   (inBin): restaurar, eliminar para siempre y vaciarla, estas dos con pregunta. Nada se borra solo
// Las imágenes las lleva ScreenshotStore (en segundo plano y sin llenar la memoria)
public class GalleryScreen extends Screen {
    // Medidas: la ventana se adapta a la pantalla entre estos tamaños. Por debajo del mínimo, se encoge entera
    private static final int MIN_W = 300;
    private static final int MIN_H = 218;
    private static final int MAX_W = 660;
    private static final int MAX_H = 400;
    private static final int BAR = 26;
    private static final int FOOTER = 30;
    private static final int CARD_W = 136;
    private static final int GAP = 6;
    private static final float OPEN_MS = 240.0f;

    private final Screen parent;
    private final Path folder;
    private ScreenshotStore store;
    // ¿Se está viendo la papelera?
    private boolean inBin;

    // La que se ve en grande (null = la cuadrícula). shownLast: la última, para dibujarla mientras la ventana encoge
    private Shot viewing;
    private int slideDir;
    private long slideAt;
    // La que se quiere eliminar (con la pregunta en pantalla), o toda la papelera
    private Shot confirming;
    private boolean emptying;
    private long confirmAt;
    // La que está cambiando de nombre (con su caja de texto) y el último aviso del disco ("ya existe"...)
    private Shot renaming;
    private EditBox nameBox;
    private String nameProblem;
    private long renameAt;
    private boolean busy;
    private Component message;
    private boolean messageBad;
    private long messageAt;
    // La última eliminada, mientras el aviso ofrece deshacerlo, y dónde está
    private Shot undoShot;
    private Path undoFile;

    private double scroll;
    private double scrollTarget;
    private double maxScroll;
    private double wheel;
    private boolean dragging;

    private final long openedAt = Util.getMillis();
    private long shownAt = openedAt;
    private long lastFrame = openedAt;
    private float dt;
    private int ticks;
    private final Map<String, Float> anim = new HashMap<>();
    private String pressedKey;
    private long pressedAt;
    private String hoverKey;

    // La ventana de la cuadrícula (fija) y la que se dibuja (crece al ver una foto)
    private float shrink = 1.0f;
    private int gridLeft, gridTop, gridRight, gridBottom;
    private int left, top, right, bottom;
    private int columns, cardW, photoH, cardH;

    private record Hit(String key, int x0, int y0, int x1, int y1) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private final List<Hit> hits = new ArrayList<>();

    public GalleryScreen(Screen parent) {
        this(parent, Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize().resolve(Screenshot.SCREENSHOT_DIR));
    }

    // (otra carpeta: para las pruebas)
    GalleryScreen(Screen parent, Path folder) {
        super(Component.translatable("menu.comfystales.opt_gallery"));
        this.parent = parent;
        this.folder = folder;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("menu.comfystales.gallery_" + key, args);
    }

    @Override
    protected void init() {
        if (store == null) {
            store = newStore();
            sound(SoundEvents.UI_TOAST_IN, 1.25f, 0.45f);
        }
        if (nameBox != null) {
            // (al cambiar el tamaño de la ventana, Minecraft quita las cajas: se vuelve a poner con lo escrito)
            addWidget(nameBox);
            setFocused(nameBox);
        }
        shrink = Math.min(1.0f, Math.min((width - 8) / (float) MIN_W, (height - 8) / (float) MIN_H));
        int w = Mth.clamp(width - 16, MIN_W, MAX_W);
        int h = Mth.clamp(height - 16, MIN_H, MAX_H);
        gridLeft = (width - w) / 2;
        gridTop = (height - h) / 2;
        gridRight = gridLeft + w;
        gridBottom = gridTop + h;
        int inner = gridInnerRight() - gridInnerLeft();
        columns = Math.max(2, Math.round((inner + GAP) / (float) (CARD_W + GAP)));
        cardW = (inner - GAP * (columns - 1)) / columns;
        photoH = Math.round((cardW - 6) * 9 / 16.0f);
        cardH = photoH + 31;
    }

    private ScreenshotStore newStore() {
        return new ScreenshotStore(inBin ? ShotBin.of(folder) : folder, inBin);
    }

    // Pasa de la galería a la papelera y al revés (solo hay un almacén a la vez: las imágenes del otro se sueltan)
    private void show(boolean bin) {
        if (busy) {
            return;
        }
        store.close();
        inBin = bin;
        store = newStore();
        viewing = null;
        message = null;
        undoShot = null;
        scroll = 0.0;
        scrollTarget = 0.0;
        shownAt = Util.getMillis();
        sound(bin ? SoundEvents.UI_TOAST_IN : SoundEvents.UI_TOAST_OUT, 1.35f, 0.4f);
    }

    private int gridInnerLeft() {
        return gridLeft + 8 + 6;
    }

    private int gridInnerRight() {
        return gridRight - 8 - 10;
    }

    private int viewTop() {
        return gridTop + BAR + 8;
    }

    private int viewBottom() {
        return gridBottom - FOOTER - 7;
    }

    // ---- Animaciones

    private float approach(String key, float target, float seconds) {
        float current = anim.getOrDefault(key, target);
        float step = dt / seconds;
        current = current < target ? Math.min(target, current + step) : Math.max(target, current - step);
        anim.put(key, current);
        return current;
    }

    private float hover(String key, boolean over) {
        anim.putIfAbsent("h:" + key, 0.0f);
        return approach("h:" + key, over ? 1.0f : 0.0f, 0.12f);
    }

    private float pressed(String key) {
        return key.equals(pressedKey) ? 1.0f - clamp01((Util.getMillis() - pressedAt) / 150.0f) : 0.0f;
    }

    private float openProgress() {
        return clamp01((Util.getMillis() - openedAt) / OPEN_MS);
    }

    private float windowScale() {
        return (0.92f + 0.08f * GalleryUi.easeOutBack(openProgress())) * shrink;
    }

    private double unscale(double v, int size) {
        return size / 2.0 + (v - size / 2.0) / windowScale();
    }

    private boolean over(String key, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
        Hit hit = new Hit(key, x0, y0, x1, y1);
        hits.add(hit);
        return hit.contains(mouseX, mouseY);
    }

    private String keyAt(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).contains(x, y)) {
                return hits.get(i).key();
            }
        }
        return null;
    }

    // ---- Dibujo

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Lo dibujo yo en render (sin el desenfoque de Minecraft)
    }

    @Override
    public void render(GuiGraphics g, int screenMouseX, int screenMouseY, float partialTick) {
        long now = Util.getMillis();
        dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        store.pump();
        List<Shot> shots = store.shots();
        if (viewing != null && !shots.contains(viewing)) {
            // (la han borrado desde fuera, o ha cambiado: se busca por su archivo)
            Path file = viewing.file();
            viewing = shots.stream().filter(s -> s.file().equals(file)).findFirst().orElse(null);
            confirming = null;
        }
        if (confirming != null && !shots.contains(confirming)) {
            confirming = null;
        }

        if (renaming != null && !shots.contains(renaming)) {
            closeRename();
            say("rename_gone", true);
        }

        float night = approach("theme", dark() ? 1.0f : 0.0f, 0.3f);
        T = GalleryUi.Theme.lerp(GalleryUi.LIGHT, GalleryUi.DARK, night * night * (3.0f - 2.0f * night));
        float grow = easeOut(approach("grow", viewing != null ? 1.0f : 0.0f, 0.22f));
        int margin = 4;
        int fullW = Math.max(MIN_W, width - 2 * margin);
        int fullH = Math.max(MIN_H, height - 2 * margin);
        left = Math.round(Mth.lerp(grow, gridLeft, (width - fullW) / 2));
        top = Math.round(Mth.lerp(grow, gridTop, (height - fullH) / 2));
        right = Math.round(Mth.lerp(grow, gridRight, (width + fullW) / 2));
        bottom = Math.round(Mth.lerp(grow, gridBottom, (height + fullH) / 2));

        if (minecraft.level == null) {
            PanoramaBackdrop.menu().render(g, width, height, (now % 10000000L) / 1000.0f, dt);
        }
        float alpha = clamp01(openProgress() * 1.8f);
        g.fill(0, 0, width, height, Math.round(0x80 * alpha) << 24 | 0x0A0D0A);

        int mouseX = (int) Math.floor(unscale(screenMouseX, width));
        int mouseY = (int) Math.floor(unscale(screenMouseY, height));
        hits.clear();
        g.pose().pushPose();
        g.pose().translate(width / 2.0f, height / 2.0f, 0.0f);
        g.pose().scale(windowScale(), windowScale(), 1.0f);
        g.pose().translate(-width / 2.0f, -height / 2.0f, 0.0f);
        g.setColor(1.0f, 1.0f, 1.0f, alpha);
        round(g, left + 3, top + 4, right + 3, bottom + 4, 5, 0x55000000);
        round(g, left - 1, top - 1, right + 1, bottom + 1, 5, T.outline());
        round(g, left, top, right, bottom, 4, T.window());
        round(g, left, top, right, top + BAR, 4, 0, T.bar());
        g.fill(left, top + BAR, right, top + BAR + 1, T.barLine());
        round(g, left, bottom - FOOTER, right, bottom, 0, 4, T.bar());
        g.fill(left, bottom - FOOTER - 1, right, bottom - FOOTER, T.barLine());
        if (viewing != null) {
            drawViewer(g, shots, alpha, mouseX, mouseY);
        } else {
            drawGrid(g, shots, alpha, mouseX, mouseY);
        }
        drawMessage(g, now, mouseX, mouseY);
        if (confirming != null || emptying) {
            drawConfirm(g, mouseX, mouseY);
        }
        if (renaming != null) {
            drawRename(g, mouseX, mouseY, partialTick);
        }
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        g.pose().popPose();

        String hovered = keyAt(mouseX, mouseY);
        if (hovered != null && !hovered.endsWith("-bg") && !hovered.equals(hoverKey) && openProgress() >= 1.0f && !dragging) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.07f);
        }
        hoverKey = hovered;
    }

    private int textButton(GuiGraphics g, String key, String[] icon, Component label, int x, int y, Look look, boolean enabled, int mouseX, int mouseY) {
        int w = buttonWidth(icon, label);
        boolean on = enabled && over(key, x, y, x + w, y + 20, mouseX, mouseY);
        float sink = pressed(key);
        GalleryUi.button(g, x, y, w, 20, hover(key, on), sink, look, enabled);
        int color = !enabled ? T.disabled() : look == Look.NORMAL ? T.text() : 0xFFFFFFFF;
        int ty = y + 5 + Math.round(2 * sink);
        if (icon != null) {
            GalleryUi.icon(g, icon, x + 7, ty, color);
        }
        g.drawString(font, label, x + (icon != null ? 19 : 8), ty, color, false);
        return w;
    }

    private int buttonWidth(String[] icon, Component label) {
        return font.width(label) + (icon != null ? 27 : 16);
    }

    private void iconButton(GuiGraphics g, String key, String[] icon, int x, int y, int w, int h, int color, boolean enabled, int mouseX, int mouseY) {
        boolean on = enabled && over(key, x, y, x + w, y + h, mouseX, mouseY);
        float sink = pressed(key);
        GalleryUi.button(g, x, y, w, h, hover(key, on), sink, Look.NORMAL, enabled);
        GalleryUi.icon(g, icon, x + (w - 7) / 2, y + (h - 9) / 2 + Math.round(2 * sink), enabled ? color : T.disabled());
    }

    private void themeButton(GuiGraphics g, int x, int mouseX, int mouseY) {
        boolean dark = dark();
        iconButton(g, "theme", dark ? GalleryUi.MOON : GalleryUi.SUN, x, top + 3, 22, 19, dark ? 0xFFC9D6FF : 0xFFF2B51F, true, mouseX, mouseY);
    }

    // ---- La cuadrícula

    private void drawGrid(GuiGraphics g, List<Shot> shots, float alpha, int mouseX, int mouseY) {
        g.fill(left + 8, top + 7, left + 11, top + 20, T.accent());
        GalleryUi.heading(g, font, (inBin ? text("bin") : title).getString(), left + 16, top + 9, 1.25f, T.text());
        themeButton(g, right - 8 - 22, mouseX, mouseY);

        // Abajo: cuántas hay y los botones
        int y = bottom - FOOTER + 5;
        Component back = text("back").copy().withStyle(ChatFormatting.BOLD);
        int x = right - 8 - buttonWidth(null, back);
        textButton(g, "back", null, back, x, y, Look.PRIMARY, true, mouseX, mouseY);
        Component count = shots.size() == 1 ? text("count_one") : text("count", shots.size());
        if (inBin) {
            x -= buttonWidth(GalleryUi.TRASH, text("bin_empty_all")) + 4;
            textButton(g, "empty", GalleryUi.TRASH, text("bin_empty_all"), x, y, Look.DANGER, !busy && !shots.isEmpty(), mouseX, mouseY);
        } else {
            x -= buttonWidth(GalleryUi.FOLDER, text("folder")) + 4;
            textButton(g, "folder", GalleryUi.FOLDER, text("folder"), x, y, Look.NORMAL, true, mouseX, mouseY);
            // La papelera, con cuántas tiene. Si no cabe entera, solo el dibujito y el número
            int binCount = store.binCount();
            Component full = text("bin").copy().append(binCount > 0 ? "  " + binCount : "");
            Component small = Component.literal(binCount > 0 ? Integer.toString(binCount) : "");
            boolean fits = x - 4 - buttonWidth(GalleryUi.TRASH, full) >= left + 18 + font.width(count);
            if (fits || binCount > 0) {
                x -= buttonWidth(GalleryUi.TRASH, fits ? full : small) + 4;
                textButton(g, "bin", GalleryUi.TRASH, fits ? full : small, x, y, Look.NORMAL, !busy, mouseX, mouseY);
            } else {
                x -= 22 + 4;
                iconButton(g, "bin", GalleryUi.TRASH, x, y, 22, 20, T.text(), !busy, mouseX, mouseY);
            }
        }
        if (!shots.isEmpty()) {
            g.drawString(font, fit(font, count.getString(), x - left - 18), left + 12, y + 6, T.subtext(), false);
        }

        GalleryUi.panel(g, left + 8, top + BAR + 7, right - 8, bottom - FOOTER - 6);
        int y0 = viewTop();
        int y1 = viewBottom();
        if (shots.isEmpty()) {
            store.want(List.of());
            store.keepBig(List.of());
            drawEmpty(g, (y0 + y1) / 2);
            return;
        }
        int rowH = cardH + GAP;
        int rows = (shots.size() + columns - 1) / columns;
        int content = rows * rowH - GAP + 8;
        maxScroll = Math.max(0, content - (y1 - y0));
        scrollTarget = Mth.clamp(scrollTarget, 0.0, maxScroll);
        scroll = Mth.clamp(scroll + (scrollTarget - scroll) * Math.min(1.0, dt * 14.0), 0.0, maxScroll);
        if (Math.abs(scroll - scrollTarget) < 0.2) {
            scroll = scrollTarget;
        }

        // Se piden solo las filas que se ven, y después la de encima y la de debajo
        int first = Math.max(0, (int) ((scroll - 4) / rowH));
        int last = Math.min(rows - 1, (int) ((scroll + y1 - y0) / rowH));
        List<Key> wanted = new ArrayList<>();
        for (int row = first; row <= last; row++) {
            wantRow(wanted, shots, row);
        }
        wantRow(wanted, shots, last + 1);
        wantRow(wanted, shots, first - 1);
        store.want(wanted);
        store.keepBig(List.of());

        // (el desplazamiento va a píxeles de la pantalla, no de la interfaz: se mueve más suave)
        double gui = minecraft.getWindow().getGuiScale();
        float offset = (float) (Math.round(scroll * gui) / gui);
        boolean inside = mouseX >= left + 8 && mouseX < right - 8 && mouseY >= y0 && mouseY < y1;
        GalleryUi.clip(g, left + 8, y0 - 1, right - 8, y1 + 1);
        g.pose().pushPose();
        g.pose().translate(0.0f, -offset, 0.0f);
        for (int row = first; row <= last; row++) {
            for (int col = 0; col < columns && row * columns + col < shots.size(); col++) {
                int i = row * columns + col;
                int cx = gridInnerLeft() + col * (cardW + GAP);
                int cy = y0 + 4 + row * rowH;
                int sy = Math.round(cy - offset);
                Hit hit = new Hit("card:" + i, cx, Math.max(y0, sy), cx + cardW, Math.min(y1, sy + cardH));
                if (hit.y1() > hit.y0()) {
                    hits.add(hit);
                }
                // Al abrir la galería, las filas entran una detrás de otra
                float in = easeOut((Util.getMillis() - shownAt - 60 - Math.min(8, row - first) * 45) / 220.0f);
                drawCard(g, shots.get(i), "card:" + i, cx, cy + Math.round((1.0f - in) * 10), alpha, inside && hit.contains(mouseX, mouseY));
            }
        }
        g.pose().popPose();
        g.disableScissor();
        if (maxScroll > 0) {
            int track = y1 - y0 - 4;
            int knob = Math.max(16, (int) (track * (double) (y1 - y0) / content));
            int ky = y0 + 2 + (int) Math.round((track - knob) * (scroll / maxScroll));
            boolean on = over("scroll", right - 16, y0, right - 8, y1, mouseX, mouseY);
            float h = hover("scroll", on || dragging);
            round(g, right - 13, y0 + 2, right - 10, y1 - 2, 1, T.photo());
            round(g, right - 13, ky, right - 10, ky + knob, 1, GalleryUi.mix(T.buttonShadow(), T.accent(), h));
        }
    }

    private void wantRow(List<Key> wanted, List<Shot> shots, int row) {
        for (int i = Math.max(0, row * columns); row >= 0 && i < Math.min(shots.size(), (row + 1) * columns); i++) {
            wanted.add(new Key(shots.get(i), false));
        }
    }

    private void drawCard(GuiGraphics g, Shot shot, String key, int x, int y, float alpha, boolean on) {
        float h = hover(key, on);
        int lift = Math.round(h * 2 - pressed(key) * 2);
        y -= lift;
        // Una ficha con relieve; bajo el ratón sube un poco y su borde se pone verde
        round(g, x, y, x + cardW, y + cardH + lift, 3, GalleryUi.mix(T.outline(), T.accent(), h));
        round(g, x + 1, y + 1, x + cardW - 1, y + cardH + lift - 1, 2, T.buttonShadow());
        round(g, x + 1, y + 1, x + cardW - 1, y + cardH - 3, 2, GalleryUi.mix(T.button(), T.buttonHover(), h));
        int pw = cardW - 6;
        round(g, x + 3, y + 3, x + 3 + pw, y + 3 + photoH, 2, T.photo());
        Picture picture = store.get(shot, false);
        if (picture == null) {
            // (todavía no ha llegado: una cámara que late)
            float beat = 0.35f + 0.2f * Mth.sin(Util.getMillis() / 260.0f);
            GalleryUi.icon(g, GalleryUi.CAMERA, x + (cardW - 13) / 2, y + 3 + (photoH - 10) / 2, fade(T.subtext(), beat));
        } else if (picture.failed()) {
            GalleryUi.icon(g, GalleryUi.BROKEN, x + (cardW - 13) / 2, y + photoH / 2 - 9, T.subtext());
            String broken = fit(font, text("broken").getString(), pw - 6);
            g.drawString(font, broken, x + (cardW - font.width(broken)) / 2, y + photoH / 2 + 6, T.subtext(), false);
        } else {
            GalleryUi.cover(g, picture, x + 3, y + 3, pw, photoH, 2, clamp01((Util.getMillis() - picture.bornAt()) / 180.0f));
        }
        if (inBin) {
            // (en la papelera, la fecha es la de cuando se eliminó)
            GalleryUi.icon(g, GalleryUi.TRASH, x + 5, y + photoH + 7, T.subtext());
        }
        g.drawString(font, fit(font, shot.date(), pw - 4 - (inBin ? 12 : 0)), x + (inBin ? 17 : 5), y + photoH + 7, T.text(), false);
        g.drawString(font, fit(font, shot.name(), pw - 4), x + 5, y + photoH + 17, T.subtext(), false);
    }

    private void drawEmpty(GuiGraphics g, int middle) {
        int cx = (left + right) / 2;
        if (!store.listed()) {
            g.drawCenteredString(font, text("loading"), cx, middle - 4, T.subtext());
            return;
        }
        float bob = Mth.sin(Util.getMillis() / 700.0f) * 1.5f;
        g.pose().pushPose();
        g.pose().translate(cx - 26.0f, middle - 52 + bob, 0.0f);
        g.pose().scale(4.0f, 4.0f, 1.0f);
        GalleryUi.icon(g, inBin ? GalleryUi.TRASH : GalleryUi.CAMERA, inBin ? 2 : 0, inBin ? 2 : 0, T.accent());
        g.pose().popPose();
        int w = Math.min(right - left - 50, 300);
        String heading = text(inBin ? "bin_none" : "empty").getString();
        Component hint = inBin ? text("bin_none_hint") : text("empty_hint", minecraft.options.keyScreenshot.getTranslatedKeyMessage());
        float size = Math.min(1.25f, w / (float) Math.max(1, font.width(Component.literal(heading.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD))));
        int hw = Math.round(font.width(Component.literal(heading.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD)) * size);
        GalleryUi.heading(g, font, heading, cx - hw / 2, middle + 2, size, T.text());
        int y = middle + 18;
        for (FormattedCharSequence line : font.split(hint, w)) {
            g.drawString(font, line, cx - font.width(line) / 2, y, T.subtext(), false);
            y += 10;
        }
    }

    // ---- La foto grande

    private void drawViewer(GuiGraphics g, List<Shot> shots, float alpha, int mouseX, int mouseY) {
        long now = Util.getMillis();
        int index = shots.indexOf(viewing);
        boolean hasPrev = index > 0;
        boolean hasNext = index < shots.size() - 1;
        // La grande, las vecinas (para pasar sin esperar) y la miniatura, que se enseña mientras llega la grande
        List<Key> wanted = new ArrayList<>();
        List<Shot> keep = new ArrayList<>();
        wanted.add(new Key(viewing, false));
        for (int step : new int[] { 0, slideDir >= 0 ? 1 : -1, slideDir >= 0 ? -1 : 1 }) {
            if (index + step >= 0 && index + step < shots.size()) {
                keep.add(shots.get(index + step));
                wanted.add(new Key(shots.get(index + step), true));
            }
        }
        store.want(wanted);
        store.keepBig(keep);
        Picture big = store.get(viewing, true);
        Picture small = store.get(viewing, false);

        // Arriba: volver, la fecha, el nombre y cuál es
        iconButton(g, "close", GalleryUi.ARROW_LEFT, left + 6, top + 3, 22, 19, T.text(), true, mouseX, mouseY);
        themeButton(g, right - 8 - 22, mouseX, mouseY);
        String place = (index + 1) + " / " + shots.size();
        int px = right - 8 - 22 - 8 - font.width(place);
        g.drawString(font, place, px, top + 9, T.subtext(), false);
        String date = fit(font, inBin ? text("bin_date", viewing.date()).getString() : viewing.date(), px - left - 46);
        g.drawString(font, date, left + 36, top + 9, T.text(), false);
        int nx = left + 36 + font.width(date) + 8;
        if (px - 8 - nx > 40) {
            g.drawString(font, fit(font, viewing.name(), px - 8 - nx), nx, top + 9, T.subtext(), false);
        }

        // La foto, entera y centrada. Al pasar de una a otra entra deslizándose
        int x0 = left + 30;
        int x1 = right - 30;
        int y0 = top + BAR + 7;
        int y1 = bottom - FOOTER - 7;
        float slide = easeOut((now - slideAt) / 200.0f);
        Picture shape = big != null ? big : small;
        if (shape == null || shape.failed()) {
            int cx = (x0 + x1) / 2;
            int cy = (y0 + y1) / 2;
            if (shape == null) {
                g.drawCenteredString(font, text("loading"), cx, cy - 4, T.subtext());
            } else {
                int bw = Math.min(x1 - x0, 260);
                GalleryUi.panel(g, cx - bw / 2, cy - 34, cx + bw / 2, cy + 34);
                GalleryUi.icon(g, GalleryUi.BROKEN, cx - 6, cy - 24, T.danger());
                int ty = cy - 6;
                for (FormattedCharSequence line : font.split(text("broken_hint"), bw - 16)) {
                    g.drawString(font, line, cx - font.width(line) / 2, ty, T.text(), false);
                    ty += 10;
                }
            }
        } else {
            float k = Math.min((x1 - x0) / (float) shape.width(), (y1 - y0) / (float) shape.height());
            int w = Math.max(8, Math.round(shape.width() * k));
            int h = Math.max(8, Math.round(shape.height() * k));
            int x = (x0 + x1 - w) / 2 + Math.round((1.0f - slide) * 26 * slideDir);
            int y = (y0 + y1 - h) / 2;
            float a = 0.25f + 0.75f * slide;
            g.setColor(1.0f, 1.0f, 1.0f, alpha * a);
            round(g, x + 2, y + 3, x + w + 2, y + h + 3, 5, 0x40000000);
            round(g, x - 1, y - 1, x + w + 1, y + h + 1, 5, T.outline());
            float sharp = big == null ? 0.0f : clamp01((now - big.bornAt()) / 150.0f);
            if (small != null && !small.failed() && sharp < 1.0f) {
                GalleryUi.photo(g, small.texture(), x, y, w, h, 0.0f, 0.0f, 1.0f, 1.0f, 4, 1.0f);
            }
            if (big != null) {
                GalleryUi.photo(g, big.texture(), x, y, w, h, 0.0f, 0.0f, 1.0f, 1.0f, 4, sharp);
            }
            g.setColor(1.0f, 1.0f, 1.0f, alpha);
        }
        int my = (y0 + y1) / 2 - 14;
        iconButton(g, "prev", GalleryUi.ARROW_LEFT, left + 5, my, 20, 28, T.text(), hasPrev, mouseX, mouseY);
        iconButton(g, "next", GalleryUi.ARROW_RIGHT, right - 25, my, 20, 28, T.text(), hasNext, mouseX, mouseY);

        // Abajo: las medidas (si caben) y los botones
        boolean readable = big != null && !big.failed();
        int y = bottom - FOOTER + 5;
        int x = right - 8;
        if (inBin) {
            x -= buttonWidth(GalleryUi.TRASH, text("delete_forever"));
            textButton(g, "delete", GalleryUi.TRASH, text("delete_forever"), x, y, Look.DANGER, !busy, mouseX, mouseY);
            x -= buttonWidth(GalleryUi.RESTORE, text("restore")) + 4;
            textButton(g, "restore", GalleryUi.RESTORE, text("restore"), x, y, Look.PRIMARY, !busy, mouseX, mouseY);
        } else {
            x = shotButtons(g, x, y, readable, mouseX, mouseY);
        }
        String info = String.format(Locale.ROOT, "%.1f MB", viewing.size() / 1048576.0);
        if (readable) {
            info = big.width() + " x " + big.height() + "  ·  " + info;
        }
        if (left + 12 + font.width(info) < x - 6) {
            g.drawString(font, info, left + 12, y + 6, T.subtext(), false);
        }
    }

    // Los botones de una captura, de derecha a izquierda. Devuelve dónde empieza el último
    private int shotButtons(GuiGraphics g, int x, int y, boolean readable, int mouseX, int mouseY) {
        x -= buttonWidth(GalleryUi.TRASH, text("delete"));
        textButton(g, "delete", GalleryUi.TRASH, text("delete"), x, y, Look.DANGER, !busy, mouseX, mouseY);
        int others = buttonWidth(GalleryUi.PENCIL, text("rename")) + 4 + (WindowsDesk.available() ? buttonWidth(GalleryUi.COPY, text("copy")) + 4 : 0);
        int folderW = buttonWidth(GalleryUi.FOLDER, text("folder"));
        if (x - 4 - folderW - others >= left + 8) {
            x -= folderW + 4;
            textButton(g, "folder", GalleryUi.FOLDER, text("folder"), x, y, Look.NORMAL, true, mouseX, mouseY);
        } else {
            // (en ventanas estrechas, la carpeta se queda en su dibujito)
            x -= 22 + 4;
            iconButton(g, "folder", GalleryUi.FOLDER, x, y, 22, 20, T.text(), true, mouseX, mouseY);
        }
        x -= buttonWidth(GalleryUi.PENCIL, text("rename")) + 4;
        textButton(g, "rename", GalleryUi.PENCIL, text("rename"), x, y, Look.NORMAL, !busy, mouseX, mouseY);
        if (WindowsDesk.available()) {
            x -= buttonWidth(GalleryUi.COPY, text("copy")) + 4;
            textButton(g, "copy", GalleryUi.COPY, text("copy"), x, y, Look.NORMAL, readable && !busy, mouseX, mouseY);
        }
        return x;
    }

    // ---- La pregunta antes de borrar

    private void drawConfirm(GuiGraphics g, int mouseX, int mouseY) {
        int w = Math.min(290, right - left - 20);
        int inner = w - 24;
        Picture small = emptying ? null : store.get(confirming, false);
        boolean photo = small != null && !small.failed();
        int pw = photo ? 80 : 0;
        List<FormattedCharSequence> lines = font.split(emptying ? text("confirm_empty_text", store.shots().size()) : text(inBin ? "confirm_forever" : "confirm_text"), inner - (photo ? pw + 10 : 0));
        int body = Math.max(photo ? 45 : 0, 12 + lines.size() * 10);
        int h = 22 + 8 + body + 8 + 28;
        int x0 = (left + right - w) / 2;
        int x1 = x0 + w;
        g.pose().pushPose();
        int y0 = dialog(g, text(emptying ? "confirm_empty" : inBin ? "confirm_forever_title" : "confirm"), T.danger(), x0, w, h, confirmAt);
        int y = y0 + 30;
        int tx = x0 + 12;
        if (photo) {
            round(g, tx - 1, y - 1, tx + pw + 1, y + 46, 3, T.outline());
            GalleryUi.cover(g, small, tx, y, pw, 45, 2, 1.0f);
            tx += pw + 10;
        }
        if (!emptying) {
            g.drawString(font, fit(font, confirming.name(), x1 - 12 - tx), tx, y, T.subtext(), false);
        }
        int ty = emptying ? y : y + 12;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, tx, ty, T.text(), false);
            ty += 10;
        }
        int by = y0 + h - 27;
        Component yes = text(emptying ? "bin_empty_all" : inBin ? "delete_forever" : "delete");
        int bx = x1 - 10 - buttonWidth(GalleryUi.TRASH, yes);
        textButton(g, "confirm-yes", GalleryUi.TRASH, yes, bx, by, Look.DANGER, true, mouseX, mouseY);
        bx -= buttonWidth(null, text("cancel")) + 4;
        textButton(g, "confirm-no", null, text("cancel"), bx, by, Look.NORMAL, true, mouseX, mouseY);
        g.pose().popPose();
    }

    // El marco de las preguntas: oscurece la ventana y tapa sus botones. Devuelve dónde empieza (y). Quien lo llama abre y cierra la "pose"
    private int dialog(GuiGraphics g, Component heading, int color, int x0, int w, int h, long since) {
        float in = easeOut((Util.getMillis() - since) / 170.0f);
        hits.clear();
        hits.add(new Hit("dialog-bg", 0, 0, width, height));
        round(g, left, top, right, bottom, 4, fade(0xA0080A08, in));
        int y0 = (top + bottom - h) / 2 + Math.round((1.0f - in) * 10);
        int x1 = x0 + w;
        g.pose().translate(0.0f, 0.0f, 300.0f);
        round(g, x0 + 3, y0 + 4, x1 + 3, y0 + h + 4, 5, 0x55000000);
        round(g, x0 - 1, y0 - 1, x1 + 1, y0 + h + 1, 5, T.outline());
        round(g, x0, y0, x1, y0 + h, 4, T.panel());
        round(g, x0, y0, x1, y0 + 21, 4, 0, T.bar());
        g.fill(x0, y0 + 21, x1, y0 + 22, T.barLine());
        g.fill(x0 + 8, y0 + 5, x0 + 11, y0 + 16, color);
        GalleryUi.heading(g, font, heading.getString(), x0 + 16, y0 + 7, 1.0f, T.text());
        return y0;
    }

    // ---- Cambiar el nombre

    // Qué le pasa al nombre escrito (null = vale). Lo que se puede saber sin tocar el disco se dice mientras se escribe
    private String problemNow() {
        String name = ShotName.clean(nameBox.getValue());
        if (name.equals(renaming.name())) {
            return null;
        }
        String problem = ShotName.problem(name);
        if (problem == null && store.shots().stream().anyMatch(s -> s != renaming && !s.equals(renaming) && s.name().equalsIgnoreCase(name))) {
            return "rename_exists";
        }
        return problem != null ? problem : nameProblem;
    }

    // (si otro programa la estaba usando, se puede volver a intentar con el mismo nombre)
    private static boolean canAccept(String problem) {
        return problem == null || problem.equals("rename_locked");
    }

    private void drawRename(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        String problem = problemNow();
        int w = Math.min(290, right - left - 20);
        int x0 = (left + right - w) / 2;
        int x1 = x0 + w;
        List<FormattedCharSequence> lines = font.split(text(problem != null ? problem : "rename_hint"), w - 24);
        // (el hueco del aviso es siempre de dos líneas, para que la ventanita no salte al escribir)
        int h = 22 + 10 + 18 + 6 + 20 + 6 + 28;
        g.pose().pushPose();
        int y0 = dialog(g, text("rename_title"), T.accent(), x0, w, h, renameAt);
        int y = y0 + 31;
        int end = x1 - 12 - font.width(".png") - 5;
        over("name-bg", x0 + 12, y, end, y + 18, mouseX, mouseY);
        round(g, x0 + 12, y, end, y + 18, 2, problem != null ? T.danger() : T.accent());
        round(g, x0 + 13, y + 1, end - 1, y + 17, 1, T.photo());
        nameBox.setX(x0 + 18);
        nameBox.setY(y + 5);
        nameBox.setWidth(end - x0 - 24);
        nameBox.setTextColor(T.text());
        drawNameBox(g, mouseX, mouseY, partialTick);
        g.drawString(font, ".png", end + 5, y + 5, T.subtext(), false);
        int ty = y + 24;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(font, lines.get(i), x0 + 13, ty, problem != null ? GalleryUi.mix(T.danger(), T.text(), 0.25f) : T.subtext(), false);
            ty += 10;
        }
        int by = y0 + h - 27;
        int bx = x1 - 10 - buttonWidth(null, text("accept"));
        textButton(g, "rename-yes", null, text("accept"), bx, by, Look.PRIMARY, canAccept(problem) && !busy, mouseX, mouseY);
        bx -= buttonWidth(null, text("cancel")) + 4;
        textButton(g, "rename-no", null, text("cancel"), bx, by, Look.NORMAL, !busy, mouseX, mouseY);
        g.pose().popPose();
    }

    // La caja de texto, con lo elegido en verde. (La de Minecraft lo marca en azul: se le esconde la selección mientras se dibuja)
    private void drawNameBox(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        EditBoxAccessor box = (EditBoxAccessor) nameBox;
        int cursor = nameBox.getCursorPosition();
        int mark = box.comfystales$highlightPos();
        int shown = box.comfystales$displayPos();
        String visible = font.plainSubstrByWidth(nameBox.getValue().substring(shown), nameBox.getInnerWidth());
        int from = Mth.clamp(Math.min(cursor, mark) - shown, 0, visible.length());
        int to = Mth.clamp(Math.max(cursor, mark) - shown, 0, visible.length());
        if (from < to) {
            int x = nameBox.getX();
            g.fill(x + font.width(visible.substring(0, from)) - 1, nameBox.getY() - 2, x + font.width(visible.substring(0, to)), nameBox.getY() + 10,
                    GalleryUi.mix(T.photo(), T.accentHover(), 0.6f));
        }
        box.comfystales$highlightPos(cursor);
        nameBox.render(g, mouseX, mouseY, partialTick);
        box.comfystales$highlightPos(mark);
    }

    private void startRename() {
        renaming = viewing;
        renameAt = Util.getMillis();
        nameProblem = null;
        nameBox = new EditBox(font, 0, 0, 100, 10, text("rename_title"));
        nameBox.setBordered(false);
        nameBox.setTextShadow(false);
        nameBox.setMaxLength(Math.max(ShotName.MAX + 4, renaming.name().length()));
        nameBox.setValue(renaming.name());
        nameBox.setResponder(typed -> nameProblem = null);
        // Todo elegido: al empezar a escribir se sustituye
        nameBox.moveCursorToEnd(false);
        nameBox.setHighlightPos(0);
        addWidget(nameBox);
        setFocused(nameBox);
        sound(SoundEvents.UI_TOAST_IN, 1.1f, 0.4f);
    }

    private void closeRename() {
        setFocused(null);
        if (nameBox != null) {
            removeWidget(nameBox);
        }
        nameBox = null;
        renaming = null;
        nameProblem = null;
    }

    private void acceptRename() {
        if (renaming == null || busy || !canAccept(problemNow())) {
            return;
        }
        Shot shot = renaming;
        String name = ShotName.clean(nameBox.getValue());
        if (name.equals(shot.name())) {
            closeRename();
            return;
        }
        busy = true;
        store.rename(shot, name, change -> {
            String problem = change.problem();
            busy = false;
            if (problem == null) {
                if (shot.equals(viewing)) {
                    viewing = change.added();
                }
                closeRename();
                say("renamed", false);
            } else if (problem.equals("rename_gone")) {
                closeRename();
                say(problem, true);
                store.refresh();
            } else {
                // (se queda abierta, con el aviso, para probar otro nombre)
                nameProblem = problem;
                sound(SoundEvents.VILLAGER_NO, 1.0f, 0.4f);
            }
        });
    }

    // Un avisito que sale un momento encima de los botones ("Imagen copiada"...). Tras eliminar dura más y lleva el botón de deshacer
    private void drawMessage(GuiGraphics g, long now, int mouseX, int mouseY) {
        long time = undoShot != null ? 7000L : 2600L;
        if (message == null || now - messageAt > time) {
            message = null;
            undoShot = null;
            return;
        }
        float in = easeOut((now - messageAt) / 180.0f) * clamp01((time - (now - messageAt)) / 250.0f);
        if (in < 0.05f) {
            return;
        }
        Component undo = text("undo");
        int extra = undoShot != null ? font.width(undo) + 14 : 0;
        String shown = fit(font, message.getString(), right - left - 50 - extra);
        int w = font.width(shown) + 22 + extra;
        int x = (left + right - w) / 2;
        int y = bottom - FOOTER - 26 + Math.round((1.0f - in) * 8);
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 200.0f);
        round(g, x, y, x + w, y + 18, 4, fade(T.outline(), in));
        round(g, x + 1, y + 1, x + w - 1, y + 17, 3, fade(T.bar(), in));
        g.fill(x + 6, y + 5, x + 9, y + 13, fade(messageBad ? T.danger() : T.accent(), in));
        g.drawString(font, shown, x + 14, y + 5, fade(T.text(), in), false);
        if (undoShot != null) {
            int ux = x + w - extra + 2;
            boolean on = !busy && over("undo", ux - 4, y, x + w, y + 18, mouseX, mouseY);
            float h = hover("undo", on);
            round(g, ux - 4, y + 2, x + w - 2, y + 16, 2, fade(GalleryUi.mix(T.accent(), T.accentHover(), h), in));
            g.drawString(font, undo, ux + 1, y + 5, fade(0xFFFFFFFF, in), false);
        }
        g.pose().popPose();
    }

    private void say(String key, boolean bad) {
        say(text(key), bad);
    }

    private void say(Component what, boolean bad) {
        message = what;
        undoShot = null;
        messageBad = bad;
        messageAt = Util.getMillis();
        if (bad) {
            sound(SoundEvents.VILLAGER_NO, 1.0f, 0.4f);
        }
    }

    // ---- Lo que hace cada botón

    void press(String key) {
        pressedKey = key;
        pressedAt = Util.getMillis();
        if (key.startsWith("card:")) {
            int index = Integer.parseInt(key.substring(5));
            if (index < store.shots().size()) {
                open(store.shots().get(index), 0);
                sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.25f);
                sound(SoundEvents.UI_TOAST_IN, 1.5f, 0.4f);
            }
            return;
        }
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.25f);
        switch (key) {
            case "back" -> {
                if (inBin) {
                    show(false);
                } else {
                    onClose();
                }
            }
            case "bin" -> show(true);
            case "empty" -> {
                emptying = true;
                confirmAt = Util.getMillis();
                sound(SoundEvents.UI_TOAST_IN, 1.1f, 0.4f);
            }
            case "restore" -> restore();
            case "undo" -> undo();
            case "close" -> closeViewer();
            case "theme" -> toggleTheme();
            case "prev" -> step(-1);
            case "next" -> step(1);
            case "folder" -> openFolder();
            case "copy" -> copy();
            case "delete" -> ask();
            case "rename" -> startRename();
            case "rename-no" -> closeRename();
            case "rename-yes" -> acceptRename();
            case "confirm-no" -> {
                confirming = null;
                emptying = false;
            }
            case "confirm-yes" -> {
                if (emptying) {
                    empty();
                } else {
                    delete();
                }
            }
            default -> {
            }
        }
    }

    private void open(Shot shot, int dir) {
        viewing = shot;
        slideDir = dir;
        slideAt = Util.getMillis();
        wheel = 0.0;
    }

    private void step(int dir) {
        int next = store.shots().indexOf(viewing) + dir;
        if (viewing != null && next >= 0 && next < store.shots().size()) {
            open(store.shots().get(next), dir);
        }
    }

    // Vuelve a la cuadrícula, con la foto que se estaba viendo a la vista
    private void closeViewer() {
        int row = Math.max(0, store.shots().indexOf(viewing)) / columns;
        int y = row * (cardH + GAP);
        int room = viewBottom() - viewTop();
        if (y < scrollTarget || y + cardH + 8 > scrollTarget + room) {
            scrollTarget = Math.max(0, y - (room - cardH) / 2.0);
            scroll = scrollTarget;
        }
        viewing = null;
        sound(SoundEvents.UI_TOAST_OUT, 1.5f, 0.4f);
    }

    private static boolean dark() {
        return TalesClientConfig.SPEC.isLoaded() && TalesClientConfig.GALLERY_DARK.get();
    }

    private void toggleTheme() {
        if (TalesClientConfig.SPEC.isLoaded()) {
            TalesClientConfig.GALLERY_DARK.set(!dark());
            TalesClientConfig.SPEC.save();
        }
    }

    private void openFolder() {
        try {
            Files.createDirectories(folder);
            Util.getPlatform().openPath(folder);
        } catch (java.io.IOException e) {
            ComfysTales.LOGGER.warn("Gallery: the screenshots folder cannot be opened", e);
            say("failed", true);
        }
    }

    private void copy() {
        Path file = viewing.file();
        long window = GLFWNativeWin32.glfwGetWin32Window(minecraft.getWindow().getWindow());
        busy = true;
        store.run(() -> WindowsDesk.copy(file, window), ok -> {
            busy = false;
            say(ok ? "copied" : "failed", !ok);
        });
    }

    private void ask() {
        confirming = viewing;
        confirmAt = Util.getMillis();
        sound(SoundEvents.UI_TOAST_IN, 1.1f, 0.4f);
    }

    private void delete() {
        Shot shot = confirming;
        confirming = null;
        busy = true;
        if (inBin) {
            store.destroy(shot, leaving(shot, () -> say("deleted", false)));
            return;
        }
        Path[] moved = new Path[1];
        store.dispose(shot, to -> moved[0] = to, leaving(shot, () -> {
            say("trashed", false);
            undoShot = shot;
            undoFile = moved[0];
        }));
    }

    private void restore() {
        Shot shot = viewing;
        Path[] back = new Path[1];
        busy = true;
        store.restore(shot, to -> back[0] = to, leaving(shot, () -> {
            String name = shot.at(back[0]).name();
            say(name.equals(shot.name()) ? text("restored") : text("restored_as", name), false);
        }));
    }

    // Lo común cuando una captura se va de la lista: si se estaba viendo, se pasa a la siguiente (si era la última, a la anterior; si no
    // queda ninguna, a la cuadrícula). Si algo falla, lo dice y no cambia nada
    private Consumer<Change> leaving(Shot shot, Runnable done) {
        List<Shot> shots = store.shots();
        int index = shots.indexOf(shot);
        Shot next = index + 1 < shots.size() ? shots.get(index + 1) : index > 0 ? shots.get(index - 1) : null;
        int dir = index + 1 < shots.size() ? 1 : -1;
        return change -> {
            busy = false;
            if (change.problem() != null) {
                say(change.problem(), true);
                store.refresh();
                return;
            }
            if (shot.equals(viewing)) {
                if (next != null) {
                    open(next, dir);
                } else {
                    viewing = null;
                }
            }
            done.run();
            sound(SoundEvents.UI_TOAST_OUT, 0.9f, 0.5f);
        };
    }

    // Deshacer: vuelve de la papelera, y si se estaba viendo en grande, vuelve a verse
    private void undo() {
        Shot shot = undoShot;
        if (shot == null || busy) {
            return;
        }
        busy = true;
        store.bringBack(shot, undoFile, change -> {
            busy = false;
            if (change.problem() != null) {
                say(change.problem(), true);
                return;
            }
            if (viewing != null) {
                open(change.added(), -1);
            }
            say("restored", false);
            sound(SoundEvents.UI_TOAST_IN, 1.35f, 0.4f);
        });
    }

    private void empty() {
        emptying = false;
        busy = true;
        store.empty(ok -> {
            busy = false;
            say(ok ? "bin_emptied" : "bin_some_left", !ok);
            if (ok) {
                sound(SoundEvents.UI_TOAST_OUT, 0.8f, 0.5f);
            }
        });
    }

    // ---- Ratón y teclado

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        double x = unscale(screenX, width);
        double y = unscale(screenY, height);
        String key = keyAt(x, y);
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || key == null) {
            return true;
        }
        if (key.equals("scroll")) {
            dragging = true;
            dragTo(y);
        } else if (key.equals("name-bg")) {
            nameBox.mouseClicked(Math.max(x, nameBox.getX()), nameBox.getY() + 1, button);
        } else if (!key.endsWith("-bg")) {
            press(key);
        }
        return true;
    }

    private void dragTo(double y) {
        scrollTarget = Mth.clamp((y - viewTop() - 10) / (viewBottom() - viewTop() - 20.0), 0.0, 1.0) * maxScroll;
    }

    @Override
    public boolean mouseDragged(double screenX, double screenY, int button, double dragX, double dragY) {
        if (dragging) {
            dragTo(unscale(screenY, height));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double screenX, double screenY, int button) {
        dragging = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        if (confirming != null || emptying || renaming != null) {
            return true;
        }
        if (viewing == null) {
            scrollTarget = Mth.clamp(scrollTarget - scrollY * (cardH + GAP) * 0.6, 0.0, maxScroll);
            return true;
        }
        // (los paneles táctiles mandan trocitos: se pasa de foto al juntar uno entero)
        wheel += scrollY;
        if (Math.abs(wheel) >= 1.0) {
            int dir = wheel > 0 ? -1 : 1;
            wheel = 0.0;
            step(dir);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (renaming != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                pressIfShown("rename-no");
            } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                pressIfShown("rename-yes");
            } else if (!busy) {
                nameBox.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        if (confirming != null || emptying) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                press("confirm-no");
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_Z && hasControlDown()) {
            pressIfShown("undo");
            return true;
        }
        if (viewing != null) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_ESCAPE -> closeViewer();
                case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_PAGE_UP -> pressIfShown("prev");
                case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_PAGE_DOWN -> pressIfShown("next");
                case GLFW.GLFW_KEY_DELETE -> pressIfShown("delete");
                case GLFW.GLFW_KEY_C -> {
                    if (hasControlDown()) {
                        pressIfShown("copy");
                    }
                }
                default -> {
                }
            }
            return true;
        }
        if (inBin && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            press("back");
            return true;
        }
        int page = viewBottom() - viewTop() - 20;
        double move = switch (keyCode) {
            case GLFW.GLFW_KEY_DOWN -> cardH + GAP;
            case GLFW.GLFW_KEY_UP -> -cardH - GAP;
            case GLFW.GLFW_KEY_PAGE_DOWN -> page;
            case GLFW.GLFW_KEY_PAGE_UP -> -page;
            case GLFW.GLFW_KEY_HOME -> -maxScroll;
            case GLFW.GLFW_KEY_END -> maxScroll;
            default -> 0.0;
        };
        if (move != 0.0) {
            scrollTarget = Mth.clamp(scrollTarget + move, 0.0, maxScroll);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Una tecla hace lo mismo que su botón, si el botón está y se puede pulsar
    private void pressIfShown(String key) {
        if (hits.stream().anyMatch(hit -> hit.key().equals(key))) {
            press(key);
        }
    }

    @Override
    public void tick() {
        if (++ticks % 30 == 0) {
            store.refresh();
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    // Al salir se sueltan todas las imágenes (si esta pantalla vuelve a abrirse, init crea otro almacén)
    @Override
    public void removed() {
        if (store != null) {
            store.close();
            store = null;
        }
        viewing = null;
        confirming = null;
        emptying = false;
        undoShot = null;
        closeRename();
        busy = false;
        super.removed();
    }

    // (para las pruebas)
    ScreenshotStore devStore() {
        return store;
    }

    // Un clic de verdad en el centro de un botón (false = ese botón no está o no se puede pulsar)
    boolean devClick(String key) {
        for (Hit hit : hits) {
            if (hit.key().equals(key)) {
                double x = width / 2.0 + ((hit.x0() + hit.x1()) / 2.0 - width / 2.0) * windowScale();
                double y = height / 2.0 + ((hit.y0() + hit.y1()) / 2.0 - height / 2.0) * windowScale();
                mouseClicked(x, y, 0);
                mouseReleased(x, y, 0);
                return true;
            }
        }
        return false;
    }

    String devState() {
        return "viewing=" + (viewing == null ? "-" : viewing.name()) + " confirm=" + (confirming != null) + (renaming == null ? "" : " renombrando=[" + nameBox.getValue()
                + "] problema=" + problemNow()) + " papelera=" + inBin + "/" + (store == null ? -1 : store.binCount()) + " vaciando=" + emptying + " shots="
                + (store == null ? -1 : store.shots().size()) + " message=" + (message == null ? "-" : message.getString()) + " window="
                + width + "x" + height;
    }

    void devView(String name) {
        store.shots().stream().filter(s -> s.name().equals(name)).findFirst().ifPresent(s -> open(s, 0));
    }

    Shot devViewing() {
        return viewing;
    }

    void devScroll(double to) {
        scrollTarget = to < 0 ? maxScroll : to;
    }
}
