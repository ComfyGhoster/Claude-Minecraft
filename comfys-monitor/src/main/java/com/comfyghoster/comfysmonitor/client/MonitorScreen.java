package com.comfyghoster.comfysmonitor.client;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysmonitor.Config;
import com.comfyghoster.comfysmonitor.MonitorEvents;
import com.comfyghoster.comfysmonitor.client.tabs.AdviceTab;
import com.comfyghoster.comfysmonitor.client.tabs.AnalysisTab;
import com.comfyghoster.comfysmonitor.client.tabs.EntitiesTab;
import com.comfyghoster.comfysmonitor.client.tabs.GpuTab;
import com.comfyghoster.comfysmonitor.client.tabs.HistoryTab;
import com.comfyghoster.comfysmonitor.core.GameInfo;
import com.comfyghoster.comfysmonitor.core.L;
import com.comfyghoster.comfysmonitor.core.History;
import com.comfyghoster.comfysmonitor.core.Session;
import com.comfyghoster.comfysmonitor.core.SessionManager;
import com.comfyghoster.comfysmonitor.core.Severity;
import com.comfyghoster.comfysmonitor.client.tabs.MemoryTab;
import com.comfyghoster.comfysmonitor.client.tabs.ModsTab;
import com.comfyghoster.comfysmonitor.client.tabs.StuttersTab;
import com.comfyghoster.comfysmonitor.client.tabs.SummaryTab;
import com.comfyghoster.comfysmonitor.client.tabs.Tab;
import com.comfyghoster.comfysmonitor.client.tabs.WorldTab;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.FrameTimer;
import com.comfyghoster.comfysmonitor.core.ModResolver;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.ReportWriter;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

// El PANEL del monitor (tecla Y), con el estilo de la pantalla de ajustes de Comfy's (Minecraft Bedrock): barra de título arriba con el
// botón del modo claro / noche, pestañas a la izquierda, el contenido a la derecha y abajo los botones (Pausar, Reiniciar, Exportar
// informe, Listo). La ventana se diseña a un tamaño fijo y, si no cabe con la escala de interfaz del juego, se encoge ENTERA (en
// proporción y en píxeles enteros, para que el texto se vea nítido).
// No pausa el juego (así se puede medir mientras está abierto) y no difumina el fondo (el difuminado cuesta mucho a la gráfica).
// Todo lo que enseña viene ya calculado en el resumen (Snapshot): aquí solo se dibuja
public class MonitorScreen extends Screen {
    private static final int WINDOW_W = 560;
    private static final int WINDOW_H = 340;
    // (el alto de cada pestaña se calcula al abrir: 26 si caben, menos si hay muchas)
    private int tabH = 26;
    private static final float OPEN_MS = 260.0f;
    private static final float CLOSE_MS = 150.0f;
    private static final float SECTION_MS = 200.0f;

    private final Tab[] tabs;
    // (las claves de textos y animaciones, preparadas una vez: así no se crean textos nuevos en cada fotograma)
    private final String[] TAB_TITLE;
    private final String[] tabHOVER;
    private static final String[] SIDE_KEYS = { "side:0", "side:1" };
    private static final String[] SIDE_KNOBS = { "knob:side:0", "knob:side:1" };
    private static final String[] BTN_HOVER = { "btn:done", "btn:export", "btn:reset", "btn:pause" };
    private Snapshot liveStatusFor;
    private String liveStatus = "";
    private Snapshot badgesFor;
    private long badgesVersion = -1;
    private final String[] badges;
    private static int lastTab;
    private static final double[] LAST_SCROLL = new double[16];

    // Una sesión guardada abierta desde el histórico (o null si se ve el directo). Se ve "solo para mirar", con un aviso arriba
    private Snapshot past;
    // (si se abrió con el panel en pausa: el resumen que estaba quieto, para volver a él)
    private Snapshot beforePast;
    private String pastBanner = "";
    // El texto del estado de las sesiones (arriba): se rehace una vez por segundo
    private long stateSecond = -1;
    private String stateText = "";
    private int stateColor;
    private String recText = "";
    private String autoSub = "";
    private double autoSubFor = -1;
    // Ventana de "¿Seguro?" (para borrar): mientras está abierta, solo se puede pulsar en ella
    private String confirmTitle;
    private List<FormattedCharSequence> confirmLines = List.of();
    private Runnable confirmYes;
    private long confirmAt;
    private int selected;
    private double scroll;
    private double scrollTarget;
    private float fit = 1.0f;

    // Datos: el resumen que se enseña (si está en pausa, se queda quieto)
    private Snapshot snap = Snapshot.EMPTY;
    private boolean paused;

    // Animaciones
    private final long openedAt = Util.getMillis();
    private long closingAt = -1;
    private long sectionChangedAt = Long.MIN_VALUE / 2;
    private long lastFrame = Util.getMillis();
    private float dt;
    private float themeT = -1.0f;
    private float tabMarkerY = Float.NaN;
    private final Map<String, Float> hoverAnim = new HashMap<>();
    private String pressedKey;
    private long pressedAt;
    private String hoverKey;
    private long lastHoverSound;
    private String hovered;
    private List<FormattedCharSequence> tooltip;

    // Medidas
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int tabsLeft;
    private int tabsRight;
    private int tabsTop;
    private int tabsBottom;
    private int contentLeft;
    private int contentRight;
    private int contentTop;
    private int contentBottom;
    private int listLeft;
    private int listRight;
    private int listTop;
    private int listBottom;
    private int footerTop;

    // Lo que necesitan las pestañas mientras se dibuja
    private GuiGraphics graphics;
    private int mouseX;
    private int mouseY;
    private boolean mouseInList;
    private int listViewTop;

    // Textos que no cambian en cada fotograma
    private String statusText = "";
    private long statusUntil;
    private int statusColorKind;
    private long lastExportSeen;
    private String gameInfo;

    // (pruebas) cuánto tardó el primer dibujo del panel
    public static volatile float devFirstFrameMs = -1;
    public static volatile long devOpenedAtFrame;
    private boolean firstFrame = true;

    public MonitorScreen() {
        super(Component.translatable("comfysmonitor.panel.title"));
        tabs = new Tab[] { new SummaryTab(this), new AdviceTab(this), new ModsTab(this), new StuttersTab(this), new EntitiesTab(this),
                new WorldTab(this), new MemoryTab(this), new GpuTab(this), new AnalysisTab(this), new HistoryTab(this) };
        // (orden: Resumen, Consejos, Mods, Tirones, Entidades, Mundo, Memoria, Gráfica, Análisis (con la Carga dentro), Histórico)
        TAB_TITLE = new String[tabs.length];
        tabHOVER = new String[tabs.length];
        badges = new String[tabs.length];
        for (int i = 0; i < tabs.length; i++) {
            TAB_TITLE[i] = "comfysmonitor.tab." + tabs[i].key();
            tabHOVER[i] = "tab:" + i;
        }
        selected = Mth.clamp(lastTab, 0, tabs.length - 1);
        tabs[selected].onSelected();
        Fmt.comma = L.spanish();
        // (una sesión pedida justo antes de cerrar el panel la última vez: ya no se abre sola)
        History.opened = null;
        lastExportSeen = ReportWriter.lastAtMs;
        // (el histórico se lee en su hilo aparte, para que la pestaña ya sepa cuántas sesiones hay)
        History.refreshAsync(Minecraft.getInstance().gameDirectory, false);
        devOpenedAtFrame = FrameTimer.frames;
        sound(SoundEvents.UI_TOAST_IN, 1.25f, 0.45f);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        fit = fitScale();
        left = (width - WINDOW_W) / 2;
        top = (height - WINDOW_H) / 2;
        right = left + WINDOW_W;
        bottom = top + WINDOW_H;
        footerTop = bottom - 30;
        tabsLeft = left + 8;
        tabsRight = tabsLeft + 140;
        tabsTop = top + 34;
        tabsBottom = footerTop - 6;
        contentLeft = tabsRight + 8;
        contentRight = right - 8;
        contentTop = top + 34;
        contentBottom = footerTop - 6;
        listLeft = contentLeft + 6;
        listRight = contentRight - 6;
        listTop = contentTop + 36;
        listBottom = contentBottom - 4;
        // Las pestañas: 26 px si caben todas encima de los dos interruptores; si no, más juntas (como poco 18)
        tabH = Math.max(18, Math.min(26, (toggleRowY(0) - 6 - (tabsTop + 3)) / tabs.length));
        // (init() también se llama al cambiar el tamaño de la ventana: ahí se sigue donde se estaba)
        if (!placed) {
            placed = true;
            scroll = LAST_SCROLL[selected];
            scrollTarget = scroll;
        }
        tabMarkerY = Float.NaN;
    }

    private boolean placed;

    // ---- Lo que usan las pestañas

    public GuiGraphics graphics() {
        return graphics;
    }

    public Font font() {
        return font;
    }

    public int mouseX() {
        return mouseX;
    }

    public int mouseY() {
        return mouseY;
    }

    public boolean mouseInList() {
        return mouseInList;
    }

    public boolean visible(int y, int h) {
        return y + h >= listViewTop && y <= listBottom;
    }

    public float hover(String key, boolean over) {
        if (over) {
            hovered = key;
        }
        return approach(key, over ? 1.0f : 0.0f, 0.12f);
    }

    // Un valor que se desliza de 0 a 1 (la bolita de un interruptor)
    public float animate(String key, boolean on) {
        return approach(key, on ? 1.0f : 0.0f, 0.14f);
    }

    public float pressed(String key) {
        if (!key.equals(pressedKey)) {
            return 0.0f;
        }
        return 1.0f - clamp01((Util.getMillis() - pressedAt) / 150.0f);
    }

    public void press(String key) {
        pressedKey = key;
        pressedAt = Util.getMillis();
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.5f);
    }

    public void tooltip(List<FormattedCharSequence> lines) {
        tooltip = lines;
    }

    public void select(String key) {
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i].key().equals(key)) {
                selectTab(i);
            }
        }
    }

    public Tab tab(String key) {
        for (Tab tab : tabs) {
            if (tab.key().equals(key)) {
                return tab;
            }
        }
        return null;
    }

    public void scrollTo(double y) {
        scrollTarget = Math.max(0, y);
    }

    public void playSound(SoundEvent event, float pitch, float volume) {
        sound(event, pitch, volume);
    }

    // ---- Sesiones guardadas: abrir una (solo para mirar) y volver al directo

    public boolean viewingPast() {
        return past != null;
    }

    public void viewPast(Snapshot s) {
        if (past == null) {
            beforePast = snap;
        }
        past = s;
        snap = s;
        stateSecond = -1;
        pastBanner = Tr.fmt("comfysmonitor.history.banner", HistoryTab.dateTime(s.startMs), HistoryTab.duration(s.durationS),
                Tr.get(s.sessionType == Session.LIVE ? "comfysmonitor.history.type_live" : "comfysmonitor.history.type_auto"),
                Tr.get("comfysmonitor.severity." + s.severity), s.interrupted
                        ? " · " + Tr.get(s.crashFile != null ? "comfysmonitor.history.badge_crash" : "comfysmonitor.history.badge_interrupted")
                        : s.complete ? "" : " · " + Tr.get("comfysmonitor.history.incomplete"));
        for (Tab tab : tabs) {
            tab.onSnapshot(snap);
        }
        selectTab(0);
        sound(SoundEvents.BOOK_PAGE_TURN, 0.9f, 0.8f);
    }

    public void backToLive() {
        past = null;
        snap = paused && beforePast != null ? beforePast : Monitor.snapshot;
        beforePast = null;
        stateSecond = -1;
        for (Tab tab : tabs) {
            tab.onSnapshot(snap);
        }
        sound(SoundEvents.BOOK_PAGE_TURN, 1.3f, 0.8f);
    }

    // El color de una gravedad (verde, ámbar, rojo) y su versión suave (fondos)
    public static int severityColor(int severity) {
        return severity == Severity.CRITICAL ? Look.T.danger : severity == Severity.WARN ? Look.T.warn : Look.T.accent;
    }

    public static int severitySoft(int severity) {
        return severity == Severity.CRITICAL ? Look.T.dangerSoft : severity == Severity.WARN ? Look.T.warnSoft : Look.T.note;
    }

    // Abre la ventana de "¿Seguro?". "onYes" se ejecuta si se pulsa "Borrar"
    // (el texto del botón rojo: "Borrar" por defecto)
    private String confirmYesKey = "comfysmonitor.history.delete";

    public void confirm(String title, String text, String yesKey, Runnable onYes) {
        confirm(title, text, onYes);
        confirmYesKey = yesKey;
    }

    public void confirm(String title, String text, Runnable onYes) {
        confirmYesKey = "comfysmonitor.history.delete";
        confirmTitle = title;
        confirmLines = font.split(Component.literal(text), 230);
        confirmYes = onYes;
        confirmAt = Util.getMillis();
        sound(SoundEvents.UI_TOAST_IN, 1.6f, 0.4f);
    }

    public boolean confirmOpen() {
        return confirmYes != null;
    }

    public File gameDir() {
        return Minecraft.getInstance().gameDirectory;
    }

    // (para las pruebas) pulsar el botón de la ventana "¿Seguro?"
    public void devConfirm(boolean yes) {
        Runnable r = confirmYes;
        confirmYes = null;
        if (yes && r != null) {
            r.run();
        }
    }

    // El nombre de un mod para enseñar (los que no son mods de verdad, traducidos)
    public static String modName(int index) {
        if (index == ModResolver.VANILLA) {
            return "Minecraft";
        }
        if (index >= 0 && index < ModResolver.FIRST_MOD) {
            return Tr.get("comfysmonitor.pseudo." + ModResolver.id(index).substring(1));
        }
        return ModResolver.name(index);
    }

    // El nombre del mod número "i" de un tirón (en una sesión guardada, si el mod ya no está, el que quedó escrito)
    public static String stutterModName(Snapshot.Stutter st, int i) {
        int idx = st.mods()[i];
        return idx >= 0 ? modName(idx) : st.name(i);
    }

    public static String modName(Snapshot.ModRow row) {
        return row.index < ModResolver.FIRST_MOD ? modName(row.index) : row.name;
    }

    // ---- Animaciones

    private static float clamp01(float v) {
        return Mth.clamp(v, 0.0f, 1.0f);
    }

    private static float easeOut(float t) {
        float q = 1.0f - t;
        return 1.0f - q * q * q;
    }

    private static float easeOutBack(float t) {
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

    private float windowAlpha() {
        return clamp01(openProgress() * 1.8f) * (1.0f - closeProgress());
    }

    // Cuánto hay que encoger la ventana para que quepa (redondeado para que cada píxel caiga en píxeles enteros de la pantalla)
    private float fitScale() {
        float wanted = Math.min(1.0f, Math.min((width - 16) / (float) WINDOW_W, (height - 16) / (float) WINDOW_H));
        if (wanted >= 1.0f || minecraft == null) {
            return 1.0f;
        }
        double gui = minecraft.getWindow().getGuiScale();
        if (wanted * gui < 1.0) {
            // (ventana más pequeña que el panel a tamaño mínimo: mejor un texto menos nítido que un panel cortado)
            return wanted;
        }
        float rounded = (float) (Math.max(1.0, Math.round(wanted * gui)) / gui);
        if (rounded > wanted + 0.01f) {
            rounded = (float) (Math.max(1.0, Math.floor(wanted * gui)) / gui);
        }
        return Math.min(1.0f, rounded);
    }

    private float approach(String key, float target, float seconds) {
        float current = hoverAnim.getOrDefault(key, target);
        float step = dt / seconds;
        current = current < target ? Math.min(target, current + step) : Math.max(target, current - step);
        hoverAnim.put(key, current);
        return current;
    }

    private double unscaleX(double x) {
        float cx = (left + right) / 2.0f;
        return cx + (x - cx) / windowScale();
    }

    private double unscaleY(double y) {
        float cy = (top + bottom) / 2.0f;
        return cy + (y - cy) / windowScale();
    }

    private static boolean darkMode() {
        return Config.DARK_MODE.get();
    }

    // ---- Dibujo

    @Override
    public void render(GuiGraphics g, int screenMouseX, int screenMouseY, float partialTick) {
        drawStartNs = System.nanoTime();
        long startNs = drawStartNs;
        long now = Util.getMillis();
        dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        graphics = g;
        tooltip = null;
        hovered = null;
        // El tema: se desliza hacia el elegido (claro u oscuro) en 0,3 s, mezclando los colores
        float themeTarget = darkMode() ? 1.0f : 0.0f;
        themeT = themeT < 0.0f ? themeTarget
                : themeT < themeTarget ? Math.min(themeTarget, themeT + dt / 0.3f) : Math.max(themeTarget, themeT - dt / 0.3f);
        float smooth = themeT * themeT * (3.0f - 2.0f * themeT);
        Look.T = smooth <= 0.0f ? Look.LIGHT : smooth >= 1.0f ? Look.DARK : Look.Theme.lerp(Look.LIGHT, Look.DARK, smooth);
        // Un resumen nuevo (si no está en pausa)
        // Una sesión del histórico que se acaba de cargar (en su hilo aparte): se abre
        Snapshot opened = History.opened;
        if (opened != null) {
            History.opened = null;
            viewPast(opened);
        }
        Snapshot latest = Monitor.snapshot;
        if (past == null && !paused && latest != snap) {
            snap = latest;
            for (Tab tab : tabs) {
                tab.onSnapshot(snap);
            }
        }
        updateStateText();
        renderBackground(g, screenMouseX, screenMouseY, partialTick);
        mouseX = (int) Math.floor(unscaleX(screenMouseX));
        mouseY = (int) Math.floor(unscaleY(screenMouseY));
        float alpha = windowAlpha();
        float scale = windowScale();
        float cx = (left + right) / 2.0f;
        float cy = (top + bottom) / 2.0f;

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.pose().translate(-cx, -cy, 0.0f);
        g.setColor(1.0f, 1.0f, 1.0f, alpha);

        // "drawManaged": todo lo de la ventana se junta y se manda a la gráfica de golpe (si no, Minecraft manda cada rectángulo y cada
        // texto por separado: cientos de envíos por fotograma, que es lo que hacía lento el panel)
        g.drawManaged(() -> {
            drawWindow(g);
            drawTitleBar(g);
            drawTabs(g, alpha);
            drawContent(g);
            drawFooter(g);
            drawToast(g);
            drawConfirm(g);
        });

        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        g.pose().popPose();

        hoverTick(hovered);
        if (tooltip != null && confirmYes == null && closingAt < 0) {
            // (al mismo tamaño que las letras de la ventana: con la escala de interfaz grande, tapaba medio panel)
            float ts = Math.min(1.0f, fit);
            int sw = (int) (width / ts);
            int sh = (int) (height / ts);
            g.pose().pushPose();
            g.pose().scale(ts, ts, 1.0f);
            g.renderTooltip(font, tooltip, (w, h, x, y, tw, th) -> {
                int px = x + 12 + tw + 4 > sw ? x - 16 - tw : x + 12;
                int py = y - 12 + th + 4 > sh ? sh - th - 4 : y - 12;
                return new org.joml.Vector2i(Math.max(4, px), Math.max(4, py));
            }, (int) (screenMouseX / ts), (int) (screenMouseY / ts));
            g.pose().popPose();
        }
        if (closingAt >= 0 && closeProgress() >= 1.0f) {
            finishClose();
        }
        // Lo que tarda el propio panel en dibujarse (media suavizada): sale en el informe, para ser honestos con lo que cuesta
        long endNs = System.nanoTime();
        float ms = (endNs - drawStartNs) / 1_000_000.0f;
        drawMs = drawMs <= 0 ? ms : drawMs + (ms - drawMs) * 0.05f;
        if (firstFrame) {
            firstFrame = false;
            devFirstFrameMs = (endNs - startNs) / 1_000_000.0f;
        }
        // (pruebas) el primer dibujo después de cambiar de pestaña: lo más que tarda una pestaña nueva
        if (tabChanged) {
            tabChanged = false;
            devTabFirstFrameMs = ms;
            devTabFirstKey = tabs[selected].key();
        }
    }

    private boolean tabChanged;
    public static volatile float devTabFirstFrameMs = -1;
    public static volatile String devTabFirstKey = "";

    // Lo que tarda el panel en dibujarse cada fotograma (ms, media suavizada)
    public static volatile float drawMs;
    private long drawStartNs;

    // Un "tic" muy suave al pasar el ratón por algo que se puede pulsar (una vez al entrar)
    private void hoverTick(String key) {
        boolean clickable = key != null && !key.startsWith("row-static");
        if (clickable && !key.equals(hoverKey) && Util.getMillis() - lastHoverSound > 40 && openProgress() >= 1.0f && closingAt < 0) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.07f);
            lastHoverSound = Util.getMillis();
        }
        hoverKey = key;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Solo oscurece un poco lo de detrás (sin difuminar: el difuminado gasta mucha gráfica y estropearía la medida)
        int dim = Math.round(0x60 * windowAlpha());
        g.fill(0, 0, width, height, dim << 24 | 0x0E0F10);
    }

    private void drawWindow(GuiGraphics g) {
        Look.Theme t = Look.T;
        Round.fill(g, left + 3, top + 4, right + 3, bottom + 4, 5, 0x55000000);
        Round.fill(g, left - 1, top - 1, right + 1, bottom + 1, 5, t.outline);
        Round.fill(g, left, top, right, bottom, 4, t.window);
        Round.top(g, left, top, right, top + 26, 4, t.bar);
        g.fill(left, top + 26, right, top + 27, t.barLine);
        Round.bottom(g, left, footerTop, right, bottom, 4, t.bar);
        g.fill(left, footerTop - 1, right, footerTop, t.barLine);
        Look.panel(g, tabsLeft, tabsTop, tabsRight, tabsBottom);
        Look.panel(g, contentLeft, contentTop, contentRight, contentBottom);
    }

    private int themeX() {
        return right - 8 - 22;
    }

    private boolean overTheme(double mx, double my) {
        return mx >= themeX() && mx < themeX() + 22 && my >= top + 3 && my < top + 22;
    }

    private static final int REC_W = 86;

    private int recX() {
        return themeX() - 6 - REC_W;
    }

    private boolean overRec(double mx, double my) {
        return mx >= recX() && mx < recX() + REC_W && my >= top + 3 && my < top + 22;
    }

    // El texto del estado de arriba (y el tiempo del botón REC): se rehace solo una vez por segundo
    private void updateStateText() {
        long second = Util.getMillis() / 1000;
        if (second == stateSecond && (themeT <= 0.0f || themeT >= 1.0f)) {
            return;
        }
        stateSecond = second;
        Look.Theme t = Look.T;
        recText = "REC " + clock(SessionManager.elapsedMs());
        if (past != null) {
            stateText = Tr.get("comfysmonitor.panel.state_past");
            stateColor = t.warn;
        } else if (paused) {
            stateText = Tr.get("comfysmonitor.panel.paused");
            stateColor = t.warn;
        } else if (SessionManager.live()) {
            stateText = Tr.get("comfysmonitor.panel.state_live");
            stateColor = t.danger;
        } else if (SessionManager.recording()) {
            stateText = Tr.fmt("comfysmonitor.panel.state_auto", clock(SessionManager.autoRemainingMs()));
            stateColor = t.accentText;
        } else if (SessionManager.nextAutoInMs() >= 0) {
            stateText = Tr.fmt("comfysmonitor.panel.state_next", clock(SessionManager.nextAutoInMs()));
            stateColor = t.subtext;
        } else {
            stateText = Tr.get("comfysmonitor.panel.state_idle");
            stateColor = t.subtext;
        }
    }

    // "3:07" (minutos:segundos)
    public static String clock(long ms) {
        long s = Math.max(0, ms / 1000);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    // Arriba: la rayita verde, el título, el estado (en directo / en pausa) y el botón del modo claro / noche
    private void drawTitleBar(GuiGraphics g) {
        Look.Theme t = Look.T;
        g.fill(left + 8, top + 7, left + 11, top + 20, t.accent);
        Look.heading(g, font, title.getString(), left + 16, top + 9, 1.25f, t.text);
        // El botón REC ("En directo"): empieza o para una sesión en directo. Encendido, rojo con un punto que late y el tiempo
        boolean live = SessionManager.live();
        int rx = recX();
        boolean overRec = overRec(mouseX, mouseY);
        float recSink = pressed("rec");
        float recHover = hover("rec", overRec);
        if (live) {
            Look.buttonColored(g, rx, top + 3, REC_W, 19, recHover, recSink, t.danger, 0xFF7A1F16);
        } else {
            Look.button(g, rx, top + 3, REC_W, 19, recHover, recSink, false, true);
        }
        int ry = top + 9 + Math.round(2 * recSink);
        g.fill(rx + 7, ry, rx + 12, ry + 5, live ? Overlay.recDotColor(1.0f) | 0xFF000000 : t.glyphOff);
        if (live) {
            g.fill(rx + 7, ry, rx + 12, ry + 5, 0xFFFFFFFF);
            g.fill(rx + 8, ry + 1, rx + 11, ry + 4, Overlay.recDotColor(1.0f));
        }
        Component recLabel = Component.literal(live ? recText : Tr.get("comfysmonitor.panel.rec_off")).withStyle(ChatFormatting.BOLD);
        g.drawString(font, recLabel, rx + 16, ry - 1, live ? 0xFFFFFFFF : t.text, false);
        if (overRec && closingAt < 0) {
            tooltip = font.split(Component.translatable(live ? "comfysmonitor.panel.rec_on.tooltip" : "comfysmonitor.panel.rec_off.tooltip"), 230);
        }
        // El estado de las sesiones (sesión automática y cuánto le queda, la próxima, en pausa, sesión guardada...)
        int sw = Look.headingWidth(font, stateText);
        int sx = rx - 10 - sw;
        int dotColor = stateColor;
        if (past == null && !paused) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(Util.getMillis() / 260.0);
            dotColor = Look.withAlpha(stateColor, pulse);
        }
        g.fill(sx - 10, top + 10, sx - 4, top + 16, dotColor);
        Look.heading(g, font, stateText, sx, top + 10, 1.0f, stateColor);
        // Sol / luna
        boolean over = overTheme(mouseX, mouseY);
        float sink = pressed("theme");
        Look.button(g, themeX(), top + 3, 22, 19, hover("theme", over), sink, false, true);
        int iy = top + 7 + Math.round(2 * sink);
        float night = themeT * themeT * (3.0f - 2.0f * themeT);
        if (night < 0.5f) {
            Look.icon(g, Look.SUN, themeX() + 7, iy, Look.withAlpha(0xFFF2B51F, 1.0f - night * 2.0f));
        } else {
            Look.icon(g, Look.MOON, themeX() + 8, iy, Look.withAlpha(0xFFC9D6FF, night * 2.0f - 1.0f));
        }
        if (over && closingAt < 0) {
            tooltip = font.split(Component.translatable(darkMode() ? "comfysmonitor.panel.theme_light" : "comfysmonitor.panel.theme_dark"), 200);
        }
    }

    // ---- Pestañas (y, abajo, dos interruptores: el mini panel y grabar siempre)

    private int toggleRowY(int i) {
        return tabsBottom - 2 - (2 - i) * 26;
    }

    private void drawTabs(GuiGraphics g, float alpha) {
        Look.Theme t = Look.T;
        int x0 = tabsLeft + 3;
        int x1 = tabsRight - 3;
        int y0 = tabsTop + 3;
        Look.clip(g, tabsLeft, tabsTop + 1, tabsRight, tabsBottom - 1);
        float target = y0 + selected * tabH;
        tabMarkerY = Float.isNaN(tabMarkerY) ? target : tabMarkerY + (target - tabMarkerY) * Math.min(1.0f, dt * 16.0f);
        int my = Math.round(tabMarkerY);
        // (con pestañas juntas, el marco llega un píxel más abajo para que quepa la segunda línea)
        int markH = tabH >= 24 ? tabH - 2 : tabH - 1;
        Round.fill(g, x0, my, x1, my + markH, 2, t.accent);
        Round.fill(g, x0 + 1, my + 1, x1 - 1, my + markH - 1, 1, t.accentSoft);
        g.fill(x0 + 1, my + 1, x0 + 3, my + markH - 1, t.accent);
        for (int i = 0; i < tabs.length; i++) {
            Tab tab = tabs[i];
            int y = y0 + i * tabH;
            boolean over = mouseX >= x0 && mouseX < x1 && mouseY >= y && mouseY < y + tabH - 2;
            float h = hover(tabHOVER[i], over && i != selected);
            if (h > 0.01f) {
                Round.fill(g, x0, y, x1, y + tabH - 2, 2, Look.withAlpha(t.tabHover, h));
            }
            boolean sel = i == selected;
            int textX = x0 + 26;
            int room = x1 - textX - 3;
            g.drawString(font, Look.fit(font, Tr.get(TAB_TITLE[i]), room), textX, y + (tabH >= 24 ? 4 : 1), sel ? t.accentText : t.text, false);
            if (badgesFor != snap) {
                // (los textos pequeños de las pestañas se preparan una vez por resumen, ya recortados)
                for (int k = 0; k < tabs.length; k++) {
                    badges[k] = Look.fit(font, tabs[k].badge(snap), room);
                }
                badgesFor = snap;
            }
            g.drawString(font, badges[i], textX, y + (tabH >= 24 ? 14 : 10), t.subtext, false);
        }
        // (los iconos de las pestañas no se pueden hacer transparentes: salen cuando la ventana ya es casi opaca)
        if (alpha > 0.9f) {
            drawTabIcons(g, x0, y0);
        }
        // Los dos interruptores de abajo
        int sepY = toggleRowY(0) - 4;
        g.fill(x0 + 2, sepY, x1 - 2, sepY + 1, t.separator);
        drawSideToggle(g, 0, Tr.get("comfysmonitor.panel.overlay_toggle"), Tr.get("comfysmonitor.panel.overlay_toggle.sub"),
                Monitor.overlayVisible(), x0, x1);
        if (autoSubFor != SessionManager.intervalMinutes + SessionManager.sessionMinutes * 1000) {
            autoSubFor = SessionManager.intervalMinutes + SessionManager.sessionMinutes * 1000;
            autoSub = Tr.fmt("comfysmonitor.panel.auto_toggle.sub", Fmt.smart(SessionManager.intervalMinutes));
        }
        drawSideToggle(g, 1, Tr.get("comfysmonitor.panel.auto_toggle"), autoSub,
                                Config.AUTO_SESSIONS.get(), x0, x1);
        g.disableScissor();
    }

    // Los iconos (objetos de Minecraft) de las pestañas. g.renderItem() manda cada objeto a la gráfica por separado; aquí se juntan:
    // primero todos los que llevan luz de bloque (3D) y luego los planos, así son 2 envíos en vez de 6
    private BakedModel[] tabModels;

    private void drawTabIcons(GuiGraphics g, int x0, int y0) {
        try {
            ItemRenderer items = Minecraft.getInstance().getItemRenderer();
            if (tabModels == null) {
                tabModels = new BakedModel[tabs.length];
                for (int i = 0; i < tabs.length; i++) {
                    tabModels[i] = items.getModel(tabs[i].icon(), null, null, 0);
                }
            }
            g.flush();
            for (int pass = 0; pass < 2; pass++) {
                boolean flat = pass == 1;
                boolean any = false;
                for (int i = 0; i < tabs.length; i++) {
                    if (tabModels[i].usesBlockLight() == flat) {
                        continue;
                    }
                    if (!any && flat) {
                        Lighting.setupForFlatItems();
                    }
                    any = true;
                    g.pose().pushPose();
                    g.pose().translate(x0 + 5 + 8, y0 + i * tabH + (tabH >= 24 ? 4 : 1) + 8, 150.0f);
                    g.pose().scale(16.0f, -16.0f, 16.0f);
                    items.render(tabs[i].icon(), ItemDisplayContext.GUI, false, g.pose(), g.bufferSource(), 0xF000F0, OverlayTexture.NO_OVERLAY,
                            tabModels[i]);
                    g.pose().popPose();
                }
                if (any) {
                    g.flush();
                    if (flat) {
                        Lighting.setupFor3DItems();
                    }
                }
            }
        } catch (Throwable t) {
            // (si un icono falla, la pestaña se queda sin icono, pero el panel sigue)
        }
    }

    private void drawSideToggle(GuiGraphics g, int i, String label, String sub, boolean on, int x0, int x1) {
        Look.Theme t = Look.T;
        int y = toggleRowY(i);
        int tx = x1 - 2 - Look.TOGGLE_W;
        boolean over = mouseX >= x0 && mouseX < x1 && mouseY >= y && mouseY < y + 24;
        String key = SIDE_KEYS[i];
        float knob = approach(SIDE_KNOBS[i], on ? 1.0f : 0.0f, 0.14f);
        Look.toggle(g, tx, y + 5, knob, true, hover(key, over));
        int room = tx - x0 - 6;
        g.drawString(font, Look.fit(font, label, room), x0 + 3, y + 3, t.text, false);
        g.drawString(font, Look.fit(font, sub, room), x0 + 3, y + 13, t.subtext, false);
        if (over && closingAt < 0) {
            tooltip = font.split(Component.translatable(i == 0 ? "comfysmonitor.panel.overlay_toggle.tooltip"
                    : "comfysmonitor.panel.auto_toggle.tooltip"), 220);
        }
    }

    // ---- Contenido de la pestaña elegida

    private int stickyH() {
        return tabs[selected].stickyHeight();
    }

    private double maxScroll() {
        int view = listBottom - (listTop + stickyH());
        return Math.max(0, tabs[selected].height(snap, listRight - 6 - listLeft) - view);
    }

    private void drawContent(GuiGraphics g) {
        Look.Theme t = Look.T;
        Tab tab = tabs[selected];
        float section = easeOut(clamp01((Util.getMillis() - sectionChangedAt) / SECTION_MS));
        int shift = Math.round((1.0f - section) * 14.0f);
        // El título de la pestaña (grande, en mayúsculas gruesas) y debajo una línea que explica lo que se ve
        Look.clip(g, contentLeft, contentTop, contentRight, contentBottom);
        String heading = Tr.get(TAB_TITLE[selected]);
        Look.heading(g, font, heading, listLeft + 2 + shift, contentTop + 7, 1.5f, t.text);
        if (past != null && !tab.key().equals("history")) {
            // Mirando una sesión guardada: un aviso bien visible, del color de su gravedad
            int by0 = contentTop + 19;
            int by1 = contentTop + 32;
            g.fill(listLeft, by0, listRight, by1, severitySoft(past.severity));
            g.fill(listLeft, by0, listLeft + 3, by1, severityColor(past.severity));
            g.drawString(font, Look.fit(font, pastBanner, listRight - listLeft - 12), listLeft + 7 + shift, contentTop + 22, t.text, false);
        } else {
            String sub = snap.ready ? tab.subtitle(snap) : Tr.get("comfysmonitor.panel.collecting");
            g.drawString(font, Look.fit(font, sub, listRight - listLeft - 8), listLeft + 2 + shift, contentTop + 22, t.subtext, false);
        }
        tab.renderHeaderExtra(snap, listRight, contentTop + 5);
        g.fill(listLeft, listTop - 3, listRight, listTop - 2, t.separator);
        g.disableScissor();

        // Desplazamiento suave
        scrollTarget = Mth.clamp(scrollTarget, 0.0, maxScroll());
        scroll += (scrollTarget - scroll) * Math.min(1.0, dt * 15.0);
        if (Math.abs(scrollTarget - scroll) < 0.3) {
            scroll = scrollTarget;
        }
        int sticky = stickyH();
        listViewTop = listTop + sticky;
        int x0 = listLeft + shift;
        int x1 = listRight - 6;
        if (sticky > 0) {
            mouseInList = mouseX >= listLeft && mouseX < listRight && mouseY >= listTop && mouseY < listTop + sticky;
            Look.clip(g, listLeft, listTop, listRight, listTop + sticky);
            tab.renderSticky(snap, x0, listTop, x1);
            g.disableScissor();
        }
        mouseInList = mouseX >= listLeft && mouseX < listRight - 5 && mouseY >= listViewTop && mouseY < listBottom;
        Look.clip(g, listLeft, listViewTop, listRight, listBottom);
        int y0 = listViewTop - (int) Math.round(scroll);
        if (!snap.ready) {
            Look.heading(g, font, Tr.get("comfysmonitor.panel.collecting_big"), x0 + 4, listViewTop + 10, 1.0f, t.subtext);
        } else {
            tab.render(snap, x0, y0, x1);
        }
        if (section < 1.0f) {
            g.fill(listLeft, listViewTop, listRight, listBottom, Look.withAlpha(t.panel, 1.0f - section));
        }
        g.disableScissor();
        // La barra de desplazamiento (estilo Bedrock: un botón alargado)
        double max = maxScroll();
        if (max > 0) {
            int track = listBottom - listViewTop;
            int knob = Math.max(18, (int) (track * (track / (double) (track + max))));
            int ky = listViewTop + (int) ((track - knob) * (scroll / max));
            g.fill(listRight - 4, listViewTop, listRight, listBottom, t.scrollTrack);
            g.fill(listRight - 4, ky, listRight, ky + knob, t.outline);
            g.fill(listRight - 3, ky + 1, listRight - 1, ky + knob - 1, t.buttonShadow);
        }
    }

    // ---- Abajo: el estado a la izquierda y los botones a la derecha

    private static final int BTN_H = 20;
    private static final int[] BTN_W = { 60, 108, 72, 70 };
    private static final String[] BTN_KEYS = { "done", "export", "reset", "pause" };

    private int buttonX(int i) {
        int x = right - 8;
        for (int k = 0; k <= i; k++) {
            x -= BTN_W[k] + (k > 0 ? 6 : 0);
        }
        return x;
    }

    private int buttonAt(double mx, double my) {
        int by = footerTop + 5;
        if (my < by || my >= by + BTN_H) {
            return -1;
        }
        for (int i = 0; i < BTN_W.length; i++) {
            int bx = buttonX(i);
            if (mx >= bx && mx < bx + BTN_W[i]) {
                return i;
            }
        }
        return -1;
    }

    private void drawFooter(GuiGraphics g) {
        Look.Theme t = Look.T;
        // Estado: un aviso reciente (informe guardado...) o, si no, qué se está midiendo
        long nowMs = Util.getMillis();
        if (ReportWriter.lastAtMs != lastExportSeen) {
            lastExportSeen = ReportWriter.lastAtMs;
            if (ReportWriter.lastError == null && ReportWriter.lastPath != null) {
                // Dónde ha quedado, desde la carpeta del juego (la ruta entera lleva el nombre de usuario: saldría en las capturas) y un aviso
                String path = ReportWriter.lastPath.replace('\\', '/');
                toastFile = path.substring(path.lastIndexOf('/') + 1);
                setStatus("comfysmonitor/" + toastFile, 3, 20000);
                toastAt = nowMs;
                sound(SoundEvents.PLAYER_LEVELUP, 1.6f, 0.25f);
            } else {
                setStatus(Tr.get("comfysmonitor.panel.export_failed"), 2, 6000);
            }
        }
        String status;
        int color;
        if (nowMs < statusUntil) {
            status = statusText;
            color = statusColorKind == 1 || statusColorKind == 3 ? t.accentText : statusColorKind == 2 ? t.danger : t.text;
        } else if (paused) {
            status = Tr.get("comfysmonitor.panel.status_paused");
            color = t.warn;
        } else {
            status = liveStatus();
            color = t.subtext;
        }
        int room = buttonX(BTN_W.length - 1) - left - 20;
        boolean isPath = nowMs < statusUntil && statusColorKind == 3;
        if (!status.equals(statusFitFor)) {
            statusFitFor = status;
            statusFit = isPath ? Look.fitMiddle(font, status, room) : Look.fit(font, status, room);
        }
        g.drawString(font, statusFit, left + 12, footerTop + 11, color, false);
        if (isPath && mouseX >= left + 8 && mouseX < left + 12 + room && mouseY >= footerTop && mouseY < bottom && closingAt < 0) {
            tooltip = font.split(Component.translatable("comfysmonitor.panel.exported", status), 300);
        }
        int hit = buttonAt(mouseX, mouseY);
        for (int i = 0; i < BTN_W.length; i++) {
            int bx = buttonX(i);
            int by = footerTop + 5;
            String key = BTN_HOVER[i];
            boolean primary = i == 1;
            // (mirando una sesión guardada no hay nada que reiniciar)
            boolean enabled = i != 2 || past == null;
            float sink = enabled ? pressed(key) : 0.0f;
            Look.button(g, bx, by, BTN_W[i], BTN_H, hover(key, hit == i && enabled), sink, primary, enabled);
            String label = switch (i) {
                case 0 -> Tr.get("comfysmonitor.panel.done");
                case 1 -> Tr.get("comfysmonitor.panel.export");
                case 2 -> Tr.get("comfysmonitor.panel.reset");
                default -> Tr.get(past != null ? "comfysmonitor.panel.back_live" : paused ? "comfysmonitor.panel.resume" : "comfysmonitor.panel.pause");
            };
            int ty = by + 6 + Math.round(2 * sink);
            if (i == 3) {
                // (el botón de pausa lleva su icono)
                int tw = font.width(label) + 11;
                int ix = bx + (BTN_W[i] - tw) / 2;
                Look.icon(g, paused || past != null ? Look.PLAY : Look.PAUSE, ix, ty, t.text);
                g.drawString(font, label, ix + 11, ty, t.text, false);
            } else {
                Component text = primary ? Component.literal(label).withStyle(ChatFormatting.BOLD) : Component.literal(label);
                int tw = font.width(text);
                g.drawString(font, text, bx + (BTN_W[i] - tw) / 2, ty, primary ? 0xFFFFFFFF : enabled ? t.text : t.disabled, false);
            }
            if (hit == i && enabled && closingAt < 0) {
                tooltip = font.split(Component.translatable("comfysmonitor.panel." + BTN_KEYS[i] + ".tooltip"), 220);
            }
        }
    }

    // "Muestras cada 10 ms · el monitor gasta 0,4 %" (se rehace solo cuando llega un resumen nuevo)
    private String liveStatus() {
        if (liveStatusFor != snap) {
            liveStatusFor = snap;
            liveStatus = Tr.fmt("comfysmonitor.panel.status_live", snap.intervalMs, Fmt.dec(snap.samplerCostPct, 1));
        }
        return liveStatus;
    }

    // Un aviso corto en la barra de abajo (verde si "good", rojo si no) para las pestañas
    public void notice(String text, boolean good) {
        setStatus(text, good ? 1 : 2, 4000);
    }

    private void setStatus(String text, int kind, long durationMs) {
        statusText = text;
        statusColorKind = kind;
        statusUntil = Util.getMillis() + durationMs;
    }

    // ---- La ventana "¿Seguro?": título, el texto y dos botones (Cancelar y Borrar, en rojo). Aparece creciendo un poco
    private int confirmX;
    private int confirmY;
    private int confirmW;
    private int confirmH;

    private void drawConfirm(GuiGraphics g) {
        if (confirmYes == null) {
            return;
        }
        Look.Theme t = Look.T;
        float a = easeOut(clamp01((Util.getMillis() - confirmAt) / 150.0f));
        // (los iconos de las pestañas se dibujan a profundidad 150: esta ventana va por delante de ellos)
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 300.0f);
        Round.fill(g, left, top, right, bottom, 4, Look.withAlpha(0xFF000000, 0.4f * a));
        confirmW = 260;
        confirmH = 26 + confirmLines.size() * 10 + 36;
        confirmX = (left + right) / 2 - confirmW / 2;
        confirmY = (top + bottom) / 2 - confirmH / 2 + Math.round((1.0f - a) * 8.0f);
        int x = confirmX;
        int y = confirmY;
        Round.fill(g, x + 3, y + 4, x + confirmW + 3, y + confirmH + 4, 5, 0x55000000);
        Round.fill(g, x - 1, y - 1, x + confirmW + 1, y + confirmH + 1, 5, t.outline);
        Round.fill(g, x, y, x + confirmW, y + confirmH, 4, t.window);
        Round.top(g, x, y, x + confirmW, y + 20, 4, t.bar);
        g.fill(x, y + 20, x + confirmW, y + 21, t.barLine);
        g.fill(x + 6, y + 5, x + 9, y + 15, t.danger);
        Look.heading(g, font, confirmTitle, x + 14, y + 6, 1.0f, t.text);
        int ly = y + 28;
        for (FormattedCharSequence line : confirmLines) {
            g.drawString(font, line, x + 10, ly, t.header, false);
            ly += 10;
        }
        int by = y + confirmH - 26;
        boolean overNo = mouseX >= x + confirmW - 168 && mouseX < x + confirmW - 90 && mouseY >= by && mouseY < by + 20;
        boolean overYes = mouseX >= x + confirmW - 84 && mouseX < x + confirmW - 8 && mouseY >= by && mouseY < by + 20;
        Look.button(g, x + confirmW - 168, by, 78, 20, hover("confirm:no", overNo), pressed("confirm:no"), false, true);
        String no = Tr.get("comfysmonitor.history.cancel");
        g.drawString(font, no, x + confirmW - 168 + (78 - font.width(no)) / 2, by + 6, t.text, false);
        Look.buttonColored(g, x + confirmW - 84, by, 76, 20, hover("confirm:yes", overYes), pressed("confirm:yes"), t.danger, 0xFF7A1F16);
        Component yes = Component.literal(Tr.get(confirmYesKey)).withStyle(ChatFormatting.BOLD);
        g.drawString(font, yes, x + confirmW - 84 + (76 - font.width(yes)) / 2, by + 6, 0xFFFFFFFF, false);
        g.pose().popPose();
    }

    // Un clic con la ventana "¿Seguro?" abierta: solo cuentan sus dos botones
    private boolean clickConfirm(double mx, double my) {
        int by = confirmY + confirmH - 26;
        if (my >= by && my < by + 20) {
            if (mx >= confirmX + confirmW - 168 && mx < confirmX + confirmW - 90) {
                press("confirm:no");
                confirmYes = null;
            } else if (mx >= confirmX + confirmW - 84 && mx < confirmX + confirmW - 8) {
                press("confirm:yes");
                Runnable r = confirmYes;
                confirmYes = null;
                r.run();
                sound(SoundEvents.ITEM_BREAK, 1.4f, 0.4f);
            }
        }
        return true;
    }

    private String statusFitFor;
    private String statusFit = "";
    private long toastAt = -1;
    private String toastFile = "";

    // ---- El aviso "Informe guardado": baja desde la barra de título, se queda 3,5 s y se desvanece
    private void drawToast(GuiGraphics g) {
        if (toastAt < 0) {
            return;
        }
        long age = Util.getMillis() - toastAt;
        if (age > 4000) {
            toastAt = -1;
            return;
        }
        Look.Theme t = Look.T;
        float in = easeOut(clamp01(age / 250.0f));
        float out = age > 3500 ? clamp01((age - 3500) / 500.0f) : 0.0f;
        float a = in * (1.0f - out);
        int w = 190;
        int h = 30;
        int x = right - 8 - w;
        int y = top + 30 - Math.round((1.0f - in) * 10.0f);
        Round.fill(g, x + 2, y + 3, x + w + 2, y + h + 3, 2, Look.withAlpha(0x55000000, a));
        Round.fill(g, x, y, x + w, y + h, 2, Look.withAlpha(t.outline, a));
        Round.fill(g, x + 1, y + 1, x + w - 1, y + h - 1, 1, Look.withAlpha(t.bar, a));
        g.fill(x + 1, y + 1, x + 4, y + h - 1, Look.withAlpha(t.accent, a));
        int textAlpha = Math.max(5, Math.round(255 * a));
        Look.heading(g, font, Tr.get("comfysmonitor.panel.toast"), x + 10, y + 6, 1.0f, textAlpha << 24 | (t.accentText & 0xFFFFFF));
        g.drawString(font, Look.fitMiddle(font, toastFile, w - 16), x + 10, y + 18, textAlpha << 24 | (t.subtext & 0xFFFFFF), false);
    }

    // ---- Ratón y teclado

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        if (closingAt >= 0) {
            return true;
        }
        double mx = unscaleX(screenX);
        double my = unscaleY(screenY);
        if (confirmYes != null) {
            return clickConfirm(mx, my);
        }
        if (overRec(mx, my)) {
            press("rec");
            boolean wasLive = SessionManager.live();
            SessionManager.toggleLive();
            stateSecond = -1;
            sound(SoundEvents.NOTE_BLOCK_BELL.value(), wasLive ? 0.8f : 1.5f, 0.5f);
            if (wasLive) {
                setStatus(Tr.get("comfysmonitor.panel.live_saved"), 1, 6000);
            }
            return true;
        }
        if (overTheme(mx, my)) {
            press("theme");
            boolean dark = !darkMode();
            MonitorEvents.setDarkMode(dark);
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, dark ? 0.7f : 1.4f, 0.6f);
            return true;
        }
        int b = buttonAt(mx, my);
        if (b == 2 && past != null) {
            return true;
        }
        if (b >= 0) {
            press(BTN_HOVER[b]);
            switch (b) {
                case 0 -> onClose();
                case 1 -> {
                    if (past != null) {
                        openPastReport();
                    } else {
                        exportReport();
                    }
                }
                case 2 -> {
                    Monitor.requestReset();
                    setStatus(Tr.get("comfysmonitor.panel.reset_done"), 0, 3000);
                }
                default -> {
                    if (past != null) {
                        backToLive();
                    } else {
                        setPaused(!paused);
                    }
                }
            }
            return true;
        }
        // Pestañas
        int x0 = tabsLeft + 3;
        int x1 = tabsRight - 3;
        if (mx >= x0 && mx < x1 && my >= tabsTop + 3 && my < tabsTop + 3 + tabs.length * tabH) {
            int index = (int) ((my - tabsTop - 3) / tabH);
            if (index >= 0 && index < tabs.length && index != selected) {
                selectTab(index);
            }
            return true;
        }
        for (int i = 0; i < 2; i++) {
            int y = toggleRowY(i);
            if (mx >= x0 && mx < x1 && my >= y && my < y + 24) {
                boolean on = i == 0 ? Monitor.overlayVisible() : Config.AUTO_SESSIONS.get();
                if (i == 0) {
                    MonitorEvents.toggleOverlay();
                } else {
                    MonitorEvents.setAutoSessions(!on);
                }
                sound(SoundEvents.UI_BUTTON_CLICK.value(), on ? 0.85f : 1.25f, 0.5f);
                return true;
            }
        }
        // Lo de arriba del contenido (botones pequeños junto al título)
        if (my >= contentTop && my < listTop - 3 && tabs[selected].clickHeaderExtra(mx, my, listRight, contentTop + 5)) {
            return true;
        }
        int sticky = stickyH();
        if (sticky > 0 && mx >= listLeft && mx < listRight && my >= listTop && my < listTop + sticky) {
            return tabs[selected].clickSticky(snap, mx, my, listLeft, listTop, listRight - 6, button);
        }
        if (snap.ready && mx >= listLeft && mx < listRight - 5 && my >= listTop + sticky && my < listBottom) {
            int y0 = listTop + sticky - (int) Math.round(scroll);
            return tabs[selected].click(snap, mx, my, listLeft, y0, listRight - 6, button);
        }
        return false;
    }

    private void selectTab(int index) {
        LAST_SCROLL[selected] = scrollTarget;
        selected = index;
        lastTab = index;
        tabs[index].onSelected();
        scroll = LAST_SCROLL[index];
        scrollTarget = scroll;
        tabChanged = true;
        sectionChangedAt = Util.getMillis();
        sound(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.8f);
    }

    private void setPaused(boolean value) {
        paused = value;
        FrameGraph.freeze(value);
        if (!value) {
            snap = Monitor.snapshot;
            for (Tab tab : tabs) {
                tab.onSnapshot(snap);
            }
        }
    }

    private void exportReport() {
        if (!snap.ready) {
            setStatus(Tr.get("comfysmonitor.panel.collecting"), 0, 3000);
            return;
        }
        setStatus(Tr.get("comfysmonitor.panel.exporting"), 0, 3000);
        ReportWriter.export(snap, Minecraft.getInstance().gameDirectory,
                gameInfo() + "\nEl panel del monitor tarda " + Fmt.dec(drawMs, 2, true) + " ms por fotograma en dibujarse (mientras está abierto).");
    }

    // Exporta la sesión que se está mirando (copia su informe a comfysmonitor/exportados) y lo abre con el programa del sistema
    private void openPastReport() {
        File txt = null;
        try {
            txt = com.comfyghoster.comfysmonitor.core.ReportWriter.exportSession(gameDir(), past.fileBase);
        } catch (java.io.IOException ex) {
            // (se avisa abajo)
        }
        if (txt != null && txt.exists()) {
            Util.getPlatform().openFile(txt);
            if (tab("history") instanceof HistoryTab history) {
                history.forget();
            }
            setStatus(Tr.get("comfysmonitor.history.exported_status"), 0, 4000);
        } else {
            setStatus(Tr.get("comfysmonitor.history.missing"), 2, 4000);
        }
    }

    private String gameInfo() {
        if (gameInfo == null) {
            gameInfo = GameInfo.describe();
        }
        return gameInfo;
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        scrollTarget = Mth.clamp(scrollTarget - scrollY * 36, 0.0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (confirmYes != null && keyCode == 256) {
            // (Esc con la ventana "¿Seguro?" abierta: la cierra sin borrar nada)
            confirmYes = null;
            return true;
        }
        // (si la pestaña tiene un cuadro de texto activo, las teclas son para él: así escribir una "y" no cierra el panel)
        if (confirmYes == null && tabs[selected].keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (MonitorEvents.PANEL_KEY.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (confirmYes == null && tabs[selected].charTyped(c)) {
            return true;
        }
        return super.charTyped(c, modifiers);
    }

    @Override
    public void onClose() {
        if (closingAt >= 0) {
            return;
        }
        LAST_SCROLL[selected] = scrollTarget;
        closingAt = Util.getMillis();
        sound(SoundEvents.UI_TOAST_OUT, 1.25f, 0.45f);
    }

    private void finishClose() {
        if (minecraft != null && minecraft.screen == this) {
            minecraft.setScreen(null);
        }
    }

    // Al MOSTRARSE (no al crearse): si otra pantalla lo tapa y luego se vuelve a él, la medición se enciende otra vez
    @Override
    public void added() {
        super.added();
        Monitor.setPanel(true);
        if (paused) {
            FrameGraph.freeze(true);
        }
    }

    @Override
    public void removed() {
        if (paused) {
            FrameGraph.freeze(false);
        }
        Monitor.setPanel(false);
        // (sin panel, no hace falta seguir recogiendo el árbol de llamadas)
        com.comfyghoster.comfysmonitor.core.CallTree.focus = -1;
    }

    private static void sound(SoundEvent event, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    // ---- Solo para las pruebas de desarrollo

    public void devSelect(String key) {
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i].key().equals(key)) {
                selected = i;
                tabs[i].onSelected();
                lastTab = i;
                scroll = 0;
                scrollTarget = 0;
                sectionChangedAt = Util.getMillis() - 1000;
                tabChanged = true;
            }
        }
    }

    public void devScroll(double amount) {
        scrollTarget = Mth.clamp(scrollTarget + amount, 0.0, maxScroll());
        scroll = scrollTarget;
    }

    public void devPause(boolean value) {
        setPaused(value);
    }

    public void devExport() {
        exportReport();
    }

    public Snapshot devSnapshot() {
        return snap;
    }

    public long devAge() {
        return Util.getMillis() - openedAt;
    }
}
