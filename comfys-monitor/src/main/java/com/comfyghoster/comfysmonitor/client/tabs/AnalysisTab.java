package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.ModAnalysis;
import com.comfyghoster.comfysmonitor.core.ModAnalysis.Mod;
import com.comfyghoster.comfysmonitor.core.ModrinthLookup;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña ANÁLISIS: qué hace cada mod del modpack (lo que añade, dónde engancha su código, qué partes de Minecraft cambia, de qué
// depende y lo que cuesta), con cuatro vistas:
// - RESUMEN: los totales del modpack y los mods agrupados por zonas ("Mods que cambian el dibujo del mundo (34)")
// - MODS: la lista, con buscador y filtros (zona, "cada tick", "coste alto"); pulsando uno se abre su ficha
// - DEPENDENCIAS: las librerías más usadas, las que no usa nadie y las integraciones opcionales que faltan
// - CARGA: cuánto tarda en arrancar el juego, por fases y por mod
// El análisis se hace en un hilo aparte (con una barra de progreso) la primera vez que se abre la pestaña
public class AnalysisTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.SPYGLASS);
    private static final int STICKY_H = 42;
    // (lo que mide el botón de cada vista: "Dependencias" necesita más que los demás)
    private static final int[] VIEW_W = { 64, 52, 82, 62 };
    private static final int VIEWS_W = 260;
    private static final int SEARCH_W = 108;
    private static final int AREA_W = 126;
    private static final int ROW_H = 22;
    private static final int LINE = 10;
    private static final String[] VIEW_KEYS = { "comfysmonitor.analysis.view.overview", "comfysmonitor.analysis.view.mods",
            "comfysmonitor.analysis.view.deps", "comfysmonitor.analysis.view.load" };
    private static final String[] VIEW_HOVER = { "an-view:0", "an-view:1", "an-view:2", "an-view:3" };
    private static final String[] ROW_HOVER = new String[64];

    static {
        for (int i = 0; i < ROW_HOVER.length; i++) {
            ROW_HOVER[i] = "an-row:" + i;
        }
    }

    private int view;
    private Mod detail;
    private final LoadTab load;
    // Filtros de la lista de mods
    private String search = "";
    private boolean searchFocused;
    private int areaFilter = -1;
    private boolean tickFilter;
    private boolean heavyFilter;
    private int filterVersion;
    // Lo preparado
    private ModAnalysis.Result cachedFor;
    private int cachedWidth = -1;
    private int cachedFilter = -1;
    private final List<Mod> filtered = new ArrayList<>();
    private String[] rowSummary = new String[0];
    private List<FormattedCharSequence> overviewContent = List.of();
    private String[] areaRows = new String[0];
    private String[] areaKeys = new String[0];
    private List<FormattedCharSequence> tickLines = List.of();
    private List<FormattedCharSequence> frameLines = List.of();
    private List<FormattedCharSequence> unusedLines = List.of();
    private String[] missingRows = new String[0];
    private String[] ovLabels = new String[4];
    private String[] ovValues = new String[4];
    private String[] ovSubs = new String[4];
    // La ficha de un mod, ya cortada en líneas: [título de sección o null, línea]
    private Mod detailFor;
    private int detailWidth = -1;
    private final List<Object[]> detailLines = new ArrayList<>();

    public AnalysisTab(MonitorScreen ui) {
        super(ui);
        load = new LoadTab(ui);
    }

    @Override
    public String key() {
        return "analysis";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    @Override
    public void onSelected() {
        ModAnalysis.analyzeAsync(false);
    }

    @Override
    public String badge(Snapshot s) {
        ModAnalysis.Result r = ModAnalysis.result;
        if (ModAnalysis.busy) {
            return Tr.fmt("comfysmonitor.analysis.badge_busy", percent());
        }
        return r == null ? Tr.get("comfysmonitor.analysis.badge_none") : Tr.fmt("comfysmonitor.analysis.badge", r.mods().size());
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.analysis.subtitle");
    }

    private static int percent() {
        return ModAnalysis.total <= 0 ? 0 : Math.min(100, ModAnalysis.progress * 100 / ModAnalysis.total);
    }

    // =====================================================================================================================
    // La franja de arriba
    @Override
    public int stickyHeight() {
        return STICKY_H;
    }

    @Override
    public void renderSticky(Snapshot s, int x0, int y, int x1) {
        Look.Theme t = t();
        int mx = ui.mouseX();
        int my = ui.mouseY();
        g().fill(x0, y, x1, y + STICKY_H, t.bar);
        g().fill(x0, y + STICKY_H - 1, x1, y + STICKY_H, t.separator);
        // Las cuatro vistas (botón segmentado)
        int sy = y + 3;
        int bx = x0 + 4;
        for (int i = 0; i < 4; i++) {
            int bw = VIEW_W[i];
            boolean on = view == i && detail == null;
            boolean over = mx >= bx && mx < bx + bw && my >= sy && my < sy + 16;
            Look.button(g(), bx, sy, bw, 16, ui.hover(VIEW_HOVER[i], over && !on), on ? 1.0f : ui.pressed(VIEW_HOVER[i]), on, true);
            Look.smallLabel(g(), font(), Tr.get(VIEW_KEYS[i]), bx, sy, bw, on, on ? 0xFFFFFFFF : t.text);
            bx += bw;
        }
        // Exportar el mapa
        int ew = x1 - 4 - (x0 + 4 + VIEWS_W + 8);
        int ex = x1 - 4 - ew;
        boolean canExport = ModAnalysis.result != null;
        boolean overExport = mx >= ex && mx < ex + ew && my >= sy && my < sy + 16;
        Look.button(g(), ex, sy, ew, 16, ui.hover("an-export", overExport && canExport), ui.pressed("an-export"), false, canExport);
        Look.smallLabel(g(), font(), Tr.get("comfysmonitor.analysis.export"), ex, sy, ew, false, canExport ? t.text : t.disabled);
        if (overExport) {
            ui.tooltip(font().split(Component.translatable("comfysmonitor.analysis.export.tooltip"), 220));
        }
        // Fila 2: depende de la vista
        int by = y + 22;
        if (detail != null) {
            boolean over = mx >= x0 + 4 && mx < x0 + 74 && my >= by && my < by + 16;
            Look.button(g(), x0 + 4, by, 70, 16, ui.hover("an-back", over), ui.pressed("an-back"), false, true);
            Look.icon(g(), Look.ARROW_LEFT, x0 + 10, by + 5, t.text);
            g().drawString(font(), Tr.get("comfysmonitor.compare.back"), x0 + 18, by + 4, t.text, false);
            Look.heading(g(), font(), Look.fit(font(), detail.name(), x1 - x0 - 100), x0 + 84, by + 4, 1.0f, t.header);
            return;
        }
        if (view == 0) {
            int bw = 150;
            boolean busy = ModrinthLookup.busy || ModAnalysis.result == null;
            boolean over = mx >= x0 + 4 && mx < x0 + 4 + bw && my >= by && my < by + 16;
            Look.button(g(), x0 + 4, by, bw, 16, ui.hover("an-online", over && !busy), ui.pressed("an-online"), false, !busy);
            Look.smallLabel(g(), font(), Tr.get("comfysmonitor.analysis.online"), x0 + 4, by, bw, false, busy ? t.disabled : t.text);
            if (over) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.analysis.online.tooltip"), 260));
            }
            ModAnalysis.Result r = ModAnalysis.result;
            String status = r != null && r.onlineStatus() != null ? r.onlineStatus() : Tr.get("comfysmonitor.analysis.online_off");
            g().drawString(font(), Look.fit(font(), status, x1 - x0 - bw - 16), x0 + bw + 10, by + 4, t.subtext, false);
        } else if (view == 1) {
            // Buscador
            int sw = SEARCH_W;
            Look.card(g(), x0 + 4, by, x0 + 4 + sw, by + 16);
            if (searchFocused) {
                g().fill(x0 + 4, by + 15, x0 + 4 + sw, by + 16, t.accent);
            }
            boolean caret = searchFocused && (Util.getMillis() / 500) % 2 == 0;
            String text = search.isEmpty() && !searchFocused ? Tr.get("comfysmonitor.analysis.search") : search + (caret ? "_" : "");
            g().drawString(font(), Look.fit(font(), text, sw - 8), x0 + 8, by + 4, search.isEmpty() && !searchFocused ? t.disabled : t.text, false);
            // Zona, cada tick, coste alto
            int fx = x0 + 4 + sw + 6;
            int fw = AREA_W;
            boolean overArea = mx >= fx && mx < fx + fw && my >= by && my < by + 16;
            Look.button(g(), fx, by, fw, 16, ui.hover("an-area", overArea), ui.pressed("an-area"), areaFilter >= 0, true);
            String area = Tr.fmt("comfysmonitor.analysis.filter_area",
                    areaFilter < 0 ? Tr.get("comfysmonitor.analysis.all") : Tr.get("comfysmonitor.analysis.area." + ModAnalysis.AREAS[areaFilter]));
            g().drawString(font(), Look.fit(font(), area, fw - 6), fx + 4, by + 4, areaFilter >= 0 ? 0xFFFFFFFF : t.text, false);
            if (overArea) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.analysis.filter_area.tooltip"), 220));
            }
            int tx = fx + fw + 6;
            int tw = (x1 - 4 - tx - 6) / 2;
            chip(tx, by, tw, "an-tick", Tr.get("comfysmonitor.analysis.filter_tick"), tickFilter);
            chip(tx + tw + 6, by, tw, "an-heavy", Tr.get("comfysmonitor.analysis.filter_heavy"), heavyFilter);
        } else {
            String note = Tr.get(view == 2 ? "comfysmonitor.analysis.deps_note" : "comfysmonitor.analysis.load_note");
            g().drawString(font(), Look.fit(font(), note, x1 - x0 - 12), x0 + 6, by + 4, t.subtext, false);
        }
    }

    private void chip(int x, int y, int w, String key, String label, boolean on) {
        boolean over = ui.mouseX() >= x && ui.mouseX() < x + w && ui.mouseY() >= y && ui.mouseY() < y + 16;
        Look.button(g(), x, y, w, 16, ui.hover(key, over), ui.pressed(key), on, true);
        Look.smallLabel(g(), font(), label, x, y, w, false, on ? 0xFFFFFFFF : t().text);
    }

    @Override
    public boolean clickSticky(Snapshot s, double mouseX, double mouseY, int x0, int y, int x1) {
        int sy = y + 3;
        if (mouseY >= sy && mouseY < sy + 16) {
            int bx = x0 + 4;
            for (int i = 0; i < 4; i++) {
                int left = bx;
                bx += VIEW_W[i];
                if (mouseX >= left && mouseX < bx) {
                    view = i;
                    detail = null;
                    searchFocused = false;
                    ui.press(VIEW_HOVER[i]);
                    ui.scrollTo(0);
                    return true;
                }
            }
            int ew = x1 - 4 - (x0 + 4 + VIEWS_W + 8);
            if (mouseX >= x1 - 4 - ew && ModAnalysis.result != null) {
                ui.press("an-export");
                ModAnalysis.exportAsync();
                ui.notice(Tr.get("comfysmonitor.analysis.exporting"), true);
                return true;
            }
            return false;
        }
        int by = y + 22;
        if (mouseY < by || mouseY >= by + 16) {
            return false;
        }
        if (detail != null) {
            if (mouseX >= x0 + 4 && mouseX < x0 + 74) {
                ui.press("an-back");
                detail = null;
                ui.scrollTo(0);
            }
            return true;
        }
        if (view == 0) {
            if (mouseX >= x0 + 4 && mouseX < x0 + 154 && !ModrinthLookup.busy && ModAnalysis.result != null) {
                ui.press("an-online");
                ui.confirm(Tr.get("comfysmonitor.analysis.online_confirm_title"), Tr.get("comfysmonitor.analysis.online.tooltip"),
                        "comfysmonitor.analysis.online_yes", ModrinthLookup::fetchAsync);
            }
            return true;
        }
        if (view == 1) {
            int sw = SEARCH_W;
            searchFocused = mouseX >= x0 + 4 && mouseX < x0 + 4 + sw;
            int fx = x0 + 4 + sw + 6;
            int fw = AREA_W;
            if (mouseX >= fx && mouseX < fx + fw) {
                areaFilter = areaFilter + 1 >= ModAnalysis.AREAS.length ? -1 : areaFilter + 1;
                filterVersion++;
                ui.press("an-area");
                return true;
            }
            int tx = fx + fw + 6;
            int tw = (x1 - 4 - tx - 6) / 2;
            if (mouseX >= tx && mouseX < tx + tw) {
                tickFilter = !tickFilter;
                filterVersion++;
                ui.press("an-tick");
            } else if (mouseX >= tx + tw + 6 && mouseX < tx + 2 * tw + 6) {
                heavyFilter = !heavyFilter;
                filterVersion++;
                ui.press("an-heavy");
            }
            return true;
        }
        return false;
    }

    // ---- El buscador: mientras está activo, las teclas son suyas
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!searchFocused || view != 1 || detail != null) {
            return false;
        }
        if (keyCode == 259 && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            filterVersion++;
        } else if (keyCode == 256 || keyCode == 257 || keyCode == 335) {
            searchFocused = false;
        }
        return true;
    }

    @Override
    public boolean charTyped(char c) {
        if (!searchFocused || view != 1 || detail != null) {
            return false;
        }
        if (c >= 32 && search.length() < 30) {
            search += c;
            filterVersion++;
            ui.scrollTo(0);
        }
        return true;
    }

    // =====================================================================================================================
    private void prepare(int width) {
        ModAnalysis.Result r = ModAnalysis.result;
        if (r == cachedFor && width == cachedWidth && filterVersion == cachedFilter) {
            return;
        }
        boolean full = r != cachedFor || width != cachedWidth;
        cachedFor = r;
        cachedWidth = width;
        cachedFilter = filterVersion;
        if (r == null) {
            return;
        }
        // La lista filtrada
        filtered.clear();
        String needle = search.toLowerCase(Locale.ROOT);
        for (Mod m : r.mods()) {
            if (!needle.isEmpty() && !m.name().toLowerCase(Locale.ROOT).contains(needle) && !m.id().contains(needle)) {
                continue;
            }
            if (areaFilter >= 0 && !m.areas().containsKey(ModAnalysis.AREAS[areaFilter])) {
                continue;
            }
            if (tickFilter && !m.hooks().containsKey("server_tick") && !m.hooks().containsKey("client_tick") && !m.hooks().containsKey("frame")) {
                continue;
            }
            if (heavyFilter && m.perf().level() < 2) {
                continue;
            }
            filtered.add(m);
        }
        rowSummary = new String[filtered.size()];
        if (!full) {
            return;
        }
        // El resumen
        ModAnalysis.Overview o = r.overview();
        ovLabels = new String[] { Tr.get("comfysmonitor.analysis.tile_mods"), Tr.get("comfysmonitor.analysis.tile_libs"),
                Tr.get("comfysmonitor.analysis.tile_tick"), Tr.get("comfysmonitor.analysis.tile_size") };
        ovValues = new String[] { String.valueOf(o.mods()), String.valueOf(o.libraries()), String.valueOf(o.everyTick().size()),
                Fmt.dec(o.jarBytes() / 1048576.0, 0) + " MB" };
        ovSubs = new String[] { Tr.fmt("comfysmonitor.analysis.tile_mods_sub", o.clientOnly()), Tr.fmt("comfysmonitor.analysis.tile_libs_sub",
                o.unusedLibraries().size()), Tr.fmt("comfysmonitor.analysis.tile_tick_sub", o.everyFrame().size()),
                Tr.fmt("comfysmonitor.analysis.tile_size_sub", Fmt.dec(r.tookMs() / 1000.0, 1)) };
        overviewContent = wrap(Tr.fmt("comfysmonitor.analysis.content_line", content(o.content())), width - 14);
        areaRows = new String[o.byArea().size()];
        areaKeys = new String[o.byArea().size()];
        int i = 0;
        for (Map.Entry<String, List<String>> e : o.byArea().entrySet()) {
            areaKeys[i] = e.getKey();
            areaRows[i] = Tr.fmt("comfysmonitor.analysis.area_row", Tr.get("comfysmonitor.analysis.area." + e.getKey()), e.getValue().size(),
                    String.join(", ", e.getValue()));
            i++;
        }
        tickLines = wrap(o.everyTick().isEmpty() ? "-" : String.join(", ", o.everyTick()), width - 14);
        frameLines = wrap(o.everyFrame().isEmpty() ? "-" : String.join(", ", o.everyFrame()), width - 14);
        unusedLines = wrap((o.unusedLibraries().isEmpty() ? Tr.get("comfysmonitor.analysis.unused_none") : String.join(", ", o.unusedLibraries())) + "  "
                + Tr.get("comfysmonitor.analysis.unused_note"), width - 14);
        missingRows = new String[o.missingOptional().size()];
        for (int k = 0; k < missingRows.length; k++) {
            missingRows[k] = Tr.fmt("comfysmonitor.analysis.missing_row", o.missingOptional().get(k)[0], o.missingOptional().get(k)[1]);
        }
    }

    private static String content(Map<String, Integer> content) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Integer> e : content.entrySet()) {
            parts.add(Fmt.dec(e.getValue(), 0) + " " + Tr.get("comfysmonitor.analysis.content." + e.getKey()).toLowerCase(Locale.ROOT));
        }
        return parts.isEmpty() ? "-" : String.join(", ", parts);
    }

    // La ficha de un mod: todo en líneas ya cortadas
    private void prepareDetail(int width) {
        if (detail == detailFor && width == detailWidth) {
            return;
        }
        detailFor = detail;
        detailWidth = width;
        detailLines.clear();
        Mod m = detail;
        if (m == null) {
            return;
        }
        int w = width - 16;
        add(null, m.summary(), w);
        if (!m.description().isEmpty()) {
            add(Tr.get("comfysmonitor.analysis.description"), m.description(), w);
        }
        StringBuilder info = new StringBuilder();
        info.append(Tr.fmt("comfysmonitor.analysis.info_line", m.version(), m.file().isEmpty() ? "-" : m.file(), Fmt.dec(m.jarBytes() / 1048576.0, 1)));
        if (!m.license().isEmpty()) {
            info.append(" · ").append(m.license());
        }
        if (!m.authors().isEmpty()) {
            info.append(" · ").append(m.authors());
        }
        if (m.clientOnly()) {
            info.append(" · ").append(Tr.get("comfysmonitor.analysis.client_only"));
        }
        add(Tr.get("comfysmonitor.analysis.info"), info.toString(), w);
        add(Tr.get("comfysmonitor.analysis.adds"), m.content().isEmpty() ? Tr.get("comfysmonitor.analysis.nothing") : content(m.content()), w);
        if (!m.hooks().isEmpty()) {
            List<String> hooks = new ArrayList<>();
            for (Map.Entry<String, Integer> e : m.hooks().entrySet()) {
                hooks.add(Tr.get("comfysmonitor.analysis.hook." + e.getKey()) + " ×" + e.getValue());
            }
            add(Tr.get("comfysmonitor.analysis.hooks"), String.join(", ", hooks) + (m.hookEvents().isEmpty() ? "" : "  (" + String.join(", ",
                    m.hookEvents().subList(0, Math.min(8, m.hookEvents().size()))) + ")"), w);
        } else {
            add(Tr.get("comfysmonitor.analysis.hooks"), Tr.get("comfysmonitor.analysis.hooks_none"), w);
        }
        if (m.mixins() > 0) {
            List<String> areas = new ArrayList<>();
            for (String a : m.areas().keySet()) {
                areas.add(Tr.get("comfysmonitor.analysis.area." + a));
            }
            add(Tr.get("comfysmonitor.analysis.patches"), Tr.fmt("comfysmonitor.analysis.patches_line", m.mixins(), String.join(", ", areas),
                    String.join(", ", m.mixinTargets())), w);
        }
        List<String> needs = new ArrayList<>();
        List<String> optional = new ArrayList<>();
        for (ModAnalysis.Dep d : m.deps()) {
            (d.required() ? needs : optional).add(d.name() + (d.installed() ? "" : " (" + Tr.get("comfysmonitor.analysis.not_installed") + ")"));
        }
        add(Tr.get("comfysmonitor.analysis.needs"), needs.isEmpty() ? "-" : String.join(", ", needs), w);
        if (!optional.isEmpty()) {
            add(Tr.get("comfysmonitor.analysis.optional"), String.join(", ", optional), w);
        }
        add(Tr.get("comfysmonitor.analysis.used_by"), m.dependents().isEmpty() ? Tr.get("comfysmonitor.analysis.used_by_none") : String.join(", ",
                m.dependents()), w);
        List<String> other = new ArrayList<>();
        if (!m.keybinds().isEmpty()) {
            other.add(Tr.get("comfysmonitor.analysis.keys") + ": " + String.join(", ", m.keybinds()));
        }
        if (!m.configs().isEmpty()) {
            other.add(Tr.get("comfysmonitor.analysis.configs") + ": " + String.join(", ", m.configs()));
        }
        if (!m.commands().isEmpty()) {
            other.add(Tr.get("comfysmonitor.analysis.commands") + ": " + String.join(", ", m.commands()));
        }
        if (!m.channels().isEmpty()) {
            other.add(Tr.get("comfysmonitor.analysis.channels") + ": " + String.join(", ", m.channels()));
        }
        if (!other.isEmpty()) {
            add(Tr.get("comfysmonitor.analysis.other"), String.join(" · ", other), w);
        }
        add(Tr.get("comfysmonitor.analysis.cost"), m.perf().level() < 0 ? Tr.get("comfysmonitor.analysis.cost_none")
                : Tr.fmt("comfysmonitor.analysis.cost_line", Tr.get("comfysmonitor.analysis.cost." + m.perf().level()), Fmt.dec(m.perf().cpuPct(), 1),
                        m.perf().stutters(), Fmt.dec(m.perf().particlesPerSec(), 0), Fmt.dec(m.perf().logPerMin(), 0)), w);
        if (m.online() != null) {
            String online = m.online().title() + " · " + String.join(", ", m.online().categories()) + (m.online().update()
                    ? " · " + Tr.fmt("comfysmonitor.analysis.update", m.online().latest()) : " · " + Tr.get("comfysmonitor.analysis.up_to_date"));
            add("Modrinth", online + (m.online().description().isEmpty() ? "" : "  " + m.online().description()), w);
        }
        if (!m.url().isEmpty() || !m.issues().isEmpty()) {
            add(Tr.get("comfysmonitor.analysis.links"), (m.url() + "  " + m.issues()).trim(), w);
        }
    }

    private void add(String title, String text, int width) {
        if (title != null) {
            detailLines.add(new Object[] { title, null });
        }
        for (FormattedCharSequence line : font().split(Component.literal(text), width)) {
            detailLines.add(new Object[] { null, line });
        }
        detailLines.add(new Object[] { null, null });
    }

    // =====================================================================================================================
    @Override
    public int height(Snapshot s, int width) {
        if (view == 3 && detail == null) {
            return load.height(s, width);
        }
        prepare(width);
        ModAnalysis.Result r = cachedFor;
        if (r == null || ModAnalysis.busy) {
            return 60;
        }
        if (detail != null) {
            prepareDetail(width);
            int h = 4;
            for (Object[] line : detailLines) {
                h += line[0] != null ? 14 : line[1] == null ? 4 : LINE;
            }
            return h + 10;
        }
        if (view == 0) {
            return TILE_H + 8 + noteHeight(overviewContent) + 6 + SECTION_H + areaRows.length * 12 + 8 + SECTION_H + tickLines.size() * LINE + 8 + SECTION_H
                    + frameLines.size() * LINE + 8;
        }
        if (view == 1) {
            return 4 + Math.max(1, filtered.size()) * ROW_H + 8;
        }
        return SECTION_H + Math.max(1, r.overview().topLibraries().size()) * 12 + 8 + SECTION_H + noteHeight(unusedLines) + 8 + SECTION_H
                + Math.max(1, missingRows.length) * 12 + 8;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        if (view == 3 && detail == null) {
            load.render(s, x0, y0, x1);
            return;
        }
        prepare(x1 - x0);
        Look.Theme t = t();
        ModAnalysis.Result r = cachedFor;
        if (ModAnalysis.busy || r == null) {
            // Analizando: barra de progreso
            String text = ModAnalysis.busy ? Tr.fmt("comfysmonitor.analysis.busy", ModAnalysis.total, percent()) : Tr.get("comfysmonitor.analysis.starting");
            g().drawString(font(), text, x0 + 6, y0 + 10, t.text, false);
            Look.meter(g(), x0 + 6, y0 + 24, x1 - x0 - 12, 6, percent() / 100.0f, t.accent);
            return;
        }
        if (detail != null) {
            renderDetail(x0, y0, x1);
        } else if (view == 0) {
            renderOverview(r, x0, y0, x1);
        } else if (view == 1) {
            renderList(x0, y0, x1);
        } else {
            renderDeps(r, x0, y0, x1);
        }
    }

    private void renderOverview(ModAnalysis.Result r, int x0, int y, int x1) {
        Look.Theme t = t();
        ModAnalysis.Overview o = r.overview();
        for (int i = 0; i < 4; i++) {
            int tx = tileX(x0, x1, 4, i);
            tile(tx, y, tx + tileW(x0, x1, 4), ovLabels[i], ovValues[i], t.text, ovSubs[i], -1, 0);
        }
        y += TILE_H + 8;
        note(overviewContent, x0, y, x1, false);
        y += noteHeight(overviewContent) + 6;
        section(Tr.get("comfysmonitor.analysis.by_area"), Tr.get("comfysmonitor.analysis.by_area_note"), x0, y, x1);
        y += SECTION_H;
        for (int i = 0; i < areaRows.length; i++) {
            if (visible(y, 12)) {
                boolean over = over(x0, y, x1, y + 12);
                if (over) {
                    g().fill(x0 + 2, y, x1 - 2, y + 12, t.rowHover);
                    ui.tooltip(font().split(Component.literal(areaRows[i]), 280));
                }
                g().drawString(font(), Look.fit(font(), areaRows[i], x1 - x0 - 12), x0 + 6, y + 2, t.text, false);
            }
            y += 12;
        }
        y += 8;
        section(Tr.fmt("comfysmonitor.analysis.every_tick_n", o.everyTick().size()), null, x0, y, x1);
        y += SECTION_H;
        y = lines(tickLines, x0, y, t.header);
        y += 8;
        section(Tr.fmt("comfysmonitor.analysis.every_frame_n", o.everyFrame().size()), null, x0, y, x1);
        y += SECTION_H;
        lines(frameLines, x0, y, t.header);
    }

    private int lines(List<FormattedCharSequence> list, int x0, int y, int color) {
        for (FormattedCharSequence line : list) {
            if (visible(y, LINE)) {
                g().drawString(font(), line, x0 + 6, y, color, false);
            }
            y += LINE;
        }
        return y;
    }

    private void renderList(int x0, int y0, int x1) {
        Look.Theme t = t();
        int y = y0 + 4;
        if (filtered.isEmpty() && visible(y, ROW_H)) {
            g().drawString(font(), Tr.get("comfysmonitor.analysis.no_match"), x0 + 6, y + 6, t.subtext, false);
        }
        for (int i = 0; i < filtered.size(); i++) {
            if (visible(y, ROW_H)) {
                Mod m = filtered.get(i);
                boolean inside = over(x0, y, x1, y + ROW_H - 1);
                rowHover(ROW_HOVER[i & 63], inside, x0, y, x1, ROW_H - 1);
                if (!inside) {
                    g().fill(x0 + 4, y + ROW_H - 1, x1 - 4, y + ROW_H, t.separator);
                }
                // La etiqueta de coste (a la derecha)
                int level = m.perf().level();
                String cost = Tr.get("comfysmonitor.analysis.cost." + level);
                int cw = font().width(cost) + 8;
                int cx = x1 - 6 - cw;
                int color = level == 2 ? t.danger : level == 1 ? t.warn : level == 0 ? t.accentText : t.subtext;
                int soft = level == 2 ? t.dangerSoft : level == 1 ? t.warnSoft : level == 0 ? t.accentSoft : t.bar;
                // (en la misma línea que el nombre: así no tapa el resumen de debajo)
                g().fill(cx, y + 1, cx + cw, y + 11, soft);
                g().drawString(font(), cost, cx + 4, y + 2, color, false);
                // Marcas: cada tick / cada fotograma / librería
                int mx = cx - 4;
                if (m.hooks().containsKey("frame")) {
                    mx = mark(mx, y, Tr.get("comfysmonitor.analysis.mark_frame"), t.warn);
                }
                if (m.hooks().containsKey("server_tick") || m.hooks().containsKey("client_tick")) {
                    mx = mark(mx, y, Tr.get("comfysmonitor.analysis.mark_tick"), t.warn);
                }
                if (m.library()) {
                    mx = mark(mx, y, Tr.get("comfysmonitor.analysis.mark_lib"), t.subtext);
                }
                String title = m.name() + "  " + m.version();
                g().drawString(font(), Look.fit(font(), title, mx - x0 - 12), x0 + 6, y + 2, t.text, false);
                if (rowSummary[i] == null) {
                    rowSummary[i] = Look.fit(font(), m.summary(), x1 - x0 - 16);
                }
                g().drawString(font(), rowSummary[i], x0 + 6, y + 12, t.subtext, false);
                if (inside) {
                    ui.tooltip(font().split(Component.literal(m.summary()), 280));
                }
            }
            y += ROW_H;
        }
    }

    private int mark(int right, int y, String text, int color) {
        int w = font().width(text);
        g().drawString(font(), text, right - w, y + 2, color, false);
        return right - w - 6;
    }

    private void renderDeps(ModAnalysis.Result r, int x0, int y, int x1) {
        Look.Theme t = t();
        ModAnalysis.Overview o = r.overview();
        section(Tr.get("comfysmonitor.analysis.top_libs"), Tr.get("comfysmonitor.analysis.top_libs_note"), x0, y, x1);
        y += SECTION_H;
        int max = 1;
        for (String[] lib : o.topLibraries()) {
            max = Math.max(max, Integer.parseInt(lib[1]));
        }
        if (o.topLibraries().isEmpty() && visible(y, 12)) {
            g().drawString(font(), "-", x0 + 6, y + 2, t.subtext, false);
        }
        for (String[] lib : o.topLibraries()) {
            if (visible(y, 12)) {
                int n = Integer.parseInt(lib[1]);
                g().drawString(font(), Look.fit(font(), lib[0], (x1 - x0) / 2 - 10), x0 + 6, y + 2, t.text, false);
                Look.meter(g(), x0 + (x1 - x0) / 2, y + 4, x1 - x0 - (x1 - x0) / 2 - 70, 4, n / (float) max, t.accent);
                Look.textRight(g(), font(), Tr.fmt("comfysmonitor.analysis.used_by_n", n), x1 - 6, y + 2, t.subtext);
            }
            y += 12;
        }
        if (o.topLibraries().isEmpty()) {
            y += 12;
        }
        y += 8;
        section(Tr.fmt("comfysmonitor.analysis.unused_libs_n", o.unusedLibraries().size()), null, x0, y, x1);
        y += SECTION_H;
        note(unusedLines, x0, y, x1, !o.unusedLibraries().isEmpty());
        y += noteHeight(unusedLines) + 8;
        section(Tr.fmt("comfysmonitor.analysis.missing_optional_n", missingRows.length), null, x0, y, x1);
        y += SECTION_H;
        if (missingRows.length == 0 && visible(y, 12)) {
            g().drawString(font(), "-", x0 + 6, y + 2, t.subtext, false);
        }
        for (String row : missingRows) {
            if (visible(y, 12)) {
                g().drawString(font(), Look.fit(font(), row, x1 - x0 - 12), x0 + 6, y + 2, t.header, false);
                if (over(x0, y, x1, y + 12)) {
                    ui.tooltip(font().split(Component.literal(row), 280));
                }
            }
            y += 12;
        }
    }

    private void renderDetail(int x0, int y0, int x1) {
        prepareDetail(x1 - x0);
        Look.Theme t = t();
        int y = y0 + 4;
        // (la etiqueta de coste arriba a la derecha)
        for (Object[] line : detailLines) {
            if (line[0] != null) {
                if (visible(y, 14)) {
                    Look.heading(g(), font(), (String) line[0], x0 + 6, y + 3, 1.0f, t.header);
                }
                y += 14;
            } else if (line[1] == null) {
                y += 4;
            } else {
                if (visible(y, LINE)) {
                    g().drawString(font(), (FormattedCharSequence) line[1], x0 + 10, y, t.text, false);
                }
                y += LINE;
            }
        }
    }

    @Override
    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        searchFocused = false;
        if (detail != null) {
            // Pulsar en la ficha: se copian los enlaces del mod
            if (!detail.url().isEmpty()) {
                Minecraft.getInstance().keyboardHandler.setClipboard(detail.url());
                ui.notice(Tr.get("comfysmonitor.analysis.link_copied"), true);
                return true;
            }
            return false;
        }
        if (view == 1) {
            int y = y0 + 4;
            int index = (int) ((mouseY - y) / ROW_H);
            if (mouseY >= y && index >= 0 && index < filtered.size()) {
                detail = filtered.get(index);
                ui.press(ROW_HOVER[index & 63]);
                ui.scrollTo(0);
                return true;
            }
        }
        if (view == 0 && cachedFor != null) {
            // Pulsar en una zona: la lista de mods filtrada por ella
            int y = y0 + TILE_H + 8 + noteHeight(overviewContent) + 6 + SECTION_H;
            int index = (int) ((mouseY - y) / 12);
            if (mouseY >= y && index >= 0 && index < areaKeys.length) {
                for (int a = 0; a < ModAnalysis.AREAS.length; a++) {
                    if (ModAnalysis.AREAS[a].equals(areaKeys[index])) {
                        areaFilter = a;
                    }
                }
                view = 1;
                filterVersion++;
                ui.press(VIEW_HOVER[1]);
                ui.scrollTo(0);
                return true;
            }
        }
        return false;
    }

    // ---- (pruebas)
    public void devView(int v) {
        view = v;
        detail = null;
    }

    public void devDetail(String modId) {
        ModAnalysis.Result r = ModAnalysis.result;
        if (r == null) {
            return;
        }
        for (Mod m : r.mods()) {
            if (m.id().equals(modId)) {
                detail = m;
                view = 1;
            }
        }
    }

    public void devSearch(String text) {
        search = text;
        filterVersion++;
    }
}
