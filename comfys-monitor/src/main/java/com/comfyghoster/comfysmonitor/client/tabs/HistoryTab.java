package com.comfyghoster.comfysmonitor.client.tabs;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Compare;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.SessionJson;
import com.comfyghoster.comfysmonitor.core.History;
import com.comfyghoster.comfysmonitor.core.ReportWriter;
import com.comfyghoster.comfysmonitor.core.Session;
import com.comfyghoster.comfysmonitor.core.SessionJson.Summary;
import com.comfyghoster.comfysmonitor.core.Severity;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña HISTÓRICO: todas las sesiones guardadas, de la más nueva a la más vieja, agrupadas por día (o semana, o mes) en grupos que se
// pliegan. Cada sesión lleva una raya del color de su gravedad (rojo crítico, ámbar atención, verde bien). Pulsando en una se abre
// (solo para mirar) en las demás pestañas. Para limpiar: casillas en cada sesión y en cada grupo, "Borrar seleccionados" (pide
// confirmación con cuántas y cuántos MB), "Borrar incompletas" y "Más de X días". "Abrir carpeta" abre la carpeta de los informes.
// La lista la lee el histórico en un hilo aparte (solo los resúmenes); aquí solo se dibujan las filas que se ven
public class HistoryTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.WRITABLE_BOOK);
    private static final int GROUP_H = 20;
    private static final int ROW_H = 26;
    private static final int STICKY_H = 42;
    private static final int[] OLDER_DAYS = { 7, 30, 1 };

    // 0 = días, 1 = semanas, 2 = meses
    private int grouping;
    private boolean onlyCritical;
    private int olderIndex;
    private final Set<String> collapsed = new HashSet<>();

    // La lista montada (se rehace cuando cambian los datos, la agrupación o el filtro)
    private long builtFor = -1;
    private int builtGrouping = -1;
    private boolean builtCritical;
    private int builtCollapsedSize = -1;
    private List<Summary> entries = List.of();
    private boolean[] selected = new boolean[0];
    private final Set<String> selectedBases = new HashSet<>();
    private record Group(String key, String label, int from, int to, long bytes, int critical, int warn) {
    }

    private Group[] groups = new Group[0];
    // Las filas que se dibujan: >= 0 = una sesión (su posición en "entries"); < 0 = la cabecera de un grupo (-1 - número del grupo)
    private int[] rows = new int[0];
    private String[] line1 = new String[0];
    private String[] line2 = new String[0];
    private String[] groupInfo = new String[0];
    // (¿ya se exportó a mano? Se mira en el disco al montar la lista, no en cada fotograma)
    private boolean[] exported = new boolean[0];
    private static final String[] BOX_HOVER = new String[64];
    private static final String[] CROSS_HOVER = new String[64];
    private static final String[] STAR_HOVER = new String[64];
    private static final String[] ROW_HOVER = new String[64];

    static {
        for (int i = 0; i < 64; i++) {
            BOX_HOVER[i] = "hist-box:" + i;
            CROSS_HOVER[i] = "hist-x:" + i;
            STAR_HOVER[i] = "hist-star:" + i;
            ROW_HOVER[i] = "hist-row:" + i;
        }
    }

    private String selectionText = "";
    private int selectedCount;

    // ---- COMPARAR dos sesiones: mientras se compara, la pestaña enseña la comparación en vez de la lista
    private boolean comparing;
    private Compare.Result compareFor;
    private int compareWidth = -1;
    private String compareTitleA = "";
    private String compareTitleB = "";
    private List<net.minecraft.util.FormattedCharSequence> compareChanges = List.of();
    private static final int CMP_ROW = 12;

    private void startCompare() {
        SessionJson.Summary first = null;
        SessionJson.Summary second = null;
        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) {
                if (first == null) {
                    first = entries.get(i);
                } else {
                    second = entries.get(i);
                }
            }
        }
        if (first == null || second == null) {
            return;
        }
        ui.press("hist-cmp");
        Compare.clear();
        Compare.compareAsync(first, second);
        comparing = true;
        compareFor = null;
        ui.scrollTo(0);
    }

    private void prepareCompare(int width) {
        Compare.Result r = Compare.result;
        if (r == compareFor && width == compareWidth) {
            return;
        }
        compareFor = r;
        compareWidth = width;
        if (r == null) {
            compareChanges = List.of();
            return;
        }
        compareTitleA = Tr.fmt("comfysmonitor.compare.a", dateTime(r.a().startMs), duration(r.a().durationS), Tr.get("comfysmonitor.severity." + r.a().severity));
        compareTitleB = Tr.fmt("comfysmonitor.compare.b", dateTime(r.b().startMs), duration(r.b().durationS), Tr.get("comfysmonitor.severity." + r.b().severity));
        StringBuilder text = new StringBuilder();
        if (!r.modListsKnown()) {
            text.append(Tr.get("comfysmonitor.compare.no_modlist"));
        } else if (r.added().isEmpty() && r.removed().isEmpty() && r.updated().isEmpty()) {
            text.append(Tr.get("comfysmonitor.compare.same_mods"));
        } else {
            if (!r.added().isEmpty()) {
                text.append(Tr.fmt("comfysmonitor.compare.added", r.added().size(), String.join(", ", r.added()))).append(' ');
            }
            if (!r.removed().isEmpty()) {
                text.append(Tr.fmt("comfysmonitor.compare.removed", r.removed().size(), String.join(", ", r.removed()))).append(' ');
            }
            if (!r.updated().isEmpty()) {
                text.append(Tr.fmt("comfysmonitor.compare.updated", r.updated().size(), String.join(", ", r.updated())));
            }
        }
        compareChanges = font().split(Component.literal(text.toString()), width - 14);
    }

    private int compareHeight(int width) {
        prepareCompare(width);
        Compare.Result r = compareFor;
        if (r == null) {
            return 40;
        }
        return 2 * CMP_ROW + 8 + SECTION_H + (r.lines().size() + 1) * CMP_ROW + 8 + SECTION_H + (r.mods().size() + 1) * CMP_ROW + 8 + SECTION_H
                + noteHeight(compareChanges) + 6;
    }

    private void renderCompareSticky(int x0, int y, int x1) {
        Look.Theme t = t();
        g().fill(x0, y, x1, y + STICKY_H, t.bar);
        g().fill(x0, y + STICKY_H - 1, x1, y + STICKY_H, t.separator);
        int bw = 70;
        boolean over = ui.mouseX() >= x0 + 4 && ui.mouseX() < x0 + 4 + bw && ui.mouseY() >= y + 3 && ui.mouseY() < y + 19;
        Look.button(g(), x0 + 4, y + 3, bw, 16, ui.hover("hist-back", over), ui.pressed("hist-back"), false, true);
        Look.icon(g(), Look.ARROW_LEFT, x0 + 10, y + 8, t.text);
        g().drawString(font(), Tr.get("comfysmonitor.compare.back"), x0 + 18, y + 7, t.text, false);
        Look.heading(g(), font(), Tr.get("comfysmonitor.compare.title"), x0 + 4 + bw + 10, y + 7, 1.0f, t.header);
        g().drawString(font(), Look.fit(font(), Tr.get("comfysmonitor.compare.legend"), x1 - x0 - 12), x0 + 6, y + 27, t.subtext, false);
    }

    private boolean clickCompareSticky(double mouseX, double mouseY, int x0, int y, int x1) {
        if (mouseX >= x0 + 4 && mouseX < x0 + 74 && mouseY >= y + 3 && mouseY < y + 19) {
            ui.press("hist-back");
            comparing = false;
            Compare.clear();
            return true;
        }
        return false;
    }

    private void renderCompare(int x0, int y0, int x1) {
        prepareCompare(x1 - x0);
        Look.Theme t = t();
        Compare.Result r = compareFor;
        if (r == null) {
            g().drawString(font(), Tr.get(Compare.busy ? "comfysmonitor.compare.busy" : "comfysmonitor.compare.failed"), x0 + 6, y0 + 8, t.subtext, false);
            return;
        }
        int y = y0 + 2;
        if (visible(y, 2 * CMP_ROW)) {
            g().drawString(font(), Look.fit(font(), compareTitleA, x1 - x0 - 12), x0 + 6, y, t.text, false);
            g().drawString(font(), Look.fit(font(), compareTitleB, x1 - x0 - 12), x0 + 6, y + CMP_ROW, t.text, false);
        }
        y += 2 * CMP_ROW + 6;
        y = compareTable(Tr.get("comfysmonitor.compare.numbers"), r.lines(), x0, y, x1);
        y = compareTable(Tr.get("comfysmonitor.compare.mods"), r.mods(), x0, y, x1);
        section(Tr.get("comfysmonitor.compare.changes"), null, x0, y, x1);
        y += SECTION_H;
        note(compareChanges, x0, y, x1, false);
    }

    private int compareTable(String title, List<Compare.Line> lines, int x0, int y, int x1) {
        Look.Theme t = t();
        section(title, null, x0, y, x1);
        y += SECTION_H;
        int cDelta = x1 - 6;
        int cB = x1 - 146;
        int cA = x1 - 200;
        if (visible(y, CMP_ROW)) {
            g().drawString(font(), Tr.get("comfysmonitor.compare.col_what"), x0 + 6, y + 1, t.subtext, false);
            Look.textRight(g(), font(), "A", cA, y + 1, t.subtext);
            Look.textRight(g(), font(), "B", cB, y + 1, t.subtext);
            Look.textRight(g(), font(), Tr.get("comfysmonitor.compare.col_change"), cDelta, y + 1, t.subtext);
        }
        y += CMP_ROW;
        for (int i = 0; i < lines.size(); i++) {
            Compare.Line line = lines.get(i);
            if (visible(y, CMP_ROW)) {
                if (i % 2 == 0) {
                    g().fill(x0 + 2, y - 1, x1 - 2, y + CMP_ROW - 1, t.bar);
                }
                int color = line.better() > 0 ? t.accentText : line.better() < 0 ? t.danger : t.subtext;
                g().drawString(font(), Look.fit(font(), line.label(), cA - x0 - 40), x0 + 6, y + 1, t.text, false);
                Look.textRight(g(), font(), line.a(), cA, y + 1, t.header);
                Look.textRight(g(), font(), line.b(), cB, y + 1, t.text);
                Look.textRight(g(), font(), Look.fit(font(), line.delta(), cDelta - cB - 8), cDelta, y + 1, color);
            }
            y += CMP_ROW;
        }
        return y + 8;
    }

    // (pruebas) ¿ya está la comparación?
    public boolean devCompareReady() {
        return comparing && Compare.result != null;
    }

    public void devCompare(int a, int b) {
        rebuild();
        java.util.Arrays.fill(selected, false);
        if (a < selected.length && b < selected.length) {
            selected[a] = true;
            selected[b] = true;
        }
        updateSelectionText();
        startCompare();
    }

    public HistoryTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "history";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    @Override
    public void onSelected() {
        // (lee la carpeta en su hilo aparte, solo si hay algo nuevo)
        History.refreshAsync(ui.gameDir(), false);
    }

    @Override
    public String badge(Snapshot s) {
        return Tr.fmt("comfysmonitor.history.badge", History.entries.size());
    }

    @Override
    public String subtitle(Snapshot s) {
        return History.loading && entries.isEmpty() ? Tr.get("comfysmonitor.history.loading") : Tr.get("comfysmonitor.history.subtitle");
    }

    // ---- Montar la lista (grupos y filas) y los textos de cada fila

    private void rebuild() {
        if (builtFor == History.version && builtGrouping == grouping && builtCritical == onlyCritical && builtCollapsedSize == collapsed.size()) {
            return;
        }
        // (lo marcado se recuerda por el nombre del archivo, por si la lista ha cambiado)
        for (int i = 0; i < selected.length && i < entries.size(); i++) {
            if (selected[i]) {
                selectedBases.add(entries.get(i).base());
            } else {
                selectedBases.remove(entries.get(i).base());
            }
        }
        builtFor = History.version;
        builtGrouping = grouping;
        builtCritical = onlyCritical;
        builtCollapsedSize = collapsed.size();
        List<Summary> all = History.entries;
        List<Summary> list = new ArrayList<>();
        for (Summary e : all) {
            if (!onlyCritical || e.severity() == Severity.CRITICAL) {
                list.add(e);
            }
        }
        entries = list;
        selected = new boolean[list.size()];
        for (int i = 0; i < list.size(); i++) {
            selected[i] = selectedBases.contains(list.get(i).base());
        }
        // Grupos: las sesiones ya vienen ordenadas (la más nueva primero), así que cada grupo es un trozo seguido de la lista
        List<Group> gs = new ArrayList<>();
        int start = 0;
        while (start < list.size()) {
            String key = groupKey(list.get(start).startMs());
            int end = start;
            long bytes = 0;
            int critical = 0;
            int warn = 0;
            while (end < list.size() && groupKey(list.get(end).startMs()).equals(key)) {
                Summary e = list.get(end);
                bytes += e.sizeBytes();
                if (e.severity() == Severity.CRITICAL) {
                    critical++;
                } else if (e.severity() == Severity.WARN) {
                    warn++;
                }
                end++;
            }
            gs.add(new Group(key, groupLabel(list.get(start).startMs()), start, end, bytes, critical, warn));
            start = end;
        }
        groups = gs.toArray(new Group[0]);
        List<Integer> r = new ArrayList<>();
        groupInfo = new String[groups.length];
        for (int g = 0; g < groups.length; g++) {
            Group group = groups[g];
            r.add(-1 - g);
            groupInfo[g] = Tr.fmt("comfysmonitor.history.group_info", group.to() - group.from(), mb(group.bytes()));
            if (!collapsed.contains(group.key())) {
                for (int i = group.from(); i < group.to(); i++) {
                    r.add(i);
                }
            }
        }
        rows = r.stream().mapToInt(Integer::intValue).toArray();
        line1 = new String[list.size()];
        line2 = new String[list.size()];
        exported = new boolean[list.size()];
        String[] files = ReportWriter.exportedFolder(ui.gameDir()).list();
        Set<String> names = files == null ? Set.of() : Set.of(files);
        for (int i = 0; i < list.size(); i++) {
            Summary e = list.get(i);
            exported[i] = names.contains(e.base() + ".txt");
            String when = grouping == 0 ? time(e.startMs()) : shortDate(e.startMs()) + " · " + time(e.startMs());
            line1[i] = when + " · " + duration(e.durationS());
            String culprit = e.culprit().isEmpty() ? "" : " · " + e.culprit();
            String tps = e.tpsKnown() ? " · " + Tr.fmt("comfysmonitor.history.row_tps", Fmt.dec(e.tps(), 1)) : "";
            line2[i] = Tr.fmt("comfysmonitor.history.row_info", Fmt.dec(e.fps(), 0), e.stutters()) + tps + culprit;
        }
        updateSelectionText();
    }

    // Se acaba de exportar una sesión desde el panel: la lista se vuelve a montar (para que salga su insignia)
    public void forget() {
        builtFor = -1;
    }

    private void updateSelectionText() {
        int n = 0;
        long bytes = 0;
        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) {
                n++;
                bytes += entries.get(i).sizeBytes();
            }
        }
        selectedCount = n;
        selectionText = n == 0 ? Tr.get("comfysmonitor.history.delete_selected_none")
                : Tr.fmt("comfysmonitor.history.delete_selected", n, mb(bytes));
    }

    // ---- Fechas (en el idioma del juego)

    private static Locale locale() {
        return Fmt.comma ? Locale.forLanguageTag("es-ES") : Locale.ENGLISH;
    }

    private static LocalDate date(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private String groupKey(long ms) {
        LocalDate d = date(ms);
        return switch (grouping) {
            case 1 -> "w" + d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case 2 -> "m" + d.getYear() + "-" + d.getMonthValue();
            default -> "d" + d;
        };
    }

    private String groupLabel(long ms) {
        LocalDate d = date(ms);
        LocalDate today = LocalDate.now();
        return switch (grouping) {
            case 1 -> {
                LocalDate monday = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield monday.equals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) ? Tr.get("comfysmonitor.history.this_week")
                        : Tr.fmt("comfysmonitor.history.week_of", monday.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale())));
            }
            case 2 -> capitalize(d.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale())));
            default -> d.equals(today) ? Tr.get("comfysmonitor.history.today") : d.equals(today.minusDays(1)) ? Tr.get("comfysmonitor.history.yesterday")
                    : capitalize(d.format(DateTimeFormatter.ofPattern("EEEE d MMM yyyy", locale())));
        };
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String time(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private static String shortDate(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d", locale()));
    }

    public static String dateTime(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
    }

    public static String duration(int seconds) {
        if (seconds < 60) {
            return seconds + " s";
        }
        if (seconds < 3600) {
            return seconds / 60 + " min" + (seconds % 60 >= 30 && seconds < 600 ? " " + seconds % 60 + " s" : "");
        }
        return seconds / 3600 + " h " + (seconds % 3600) / 60 + " min";
    }

    private static String mb(long bytes) {
        return Fmt.dec(bytes / 1048576.0, bytes < 10 * 1048576L ? 2 : 1) + " MB";
    }

    // ---- Medidas

    @Override
    public int stickyHeight() {
        return STICKY_H;
    }

    @Override
    public int height(Snapshot s, int width) {
        if (comparing) {
            return compareHeight(width);
        }
        rebuild();
        int h = 4;
        for (int r : rows) {
            h += r < 0 ? GROUP_H : ROW_H;
        }
        return Math.max(h, 40);
    }

    // ---- La franja de arriba: agrupar por, solo críticos, abrir carpeta y los botones de borrar

    private static final String[] GROUP_KEYS = { "comfysmonitor.history.by_day", "comfysmonitor.history.by_week", "comfysmonitor.history.by_month" };
    private static final String[] GROUP_HOVER = { "hist-group:0", "hist-group:1", "hist-group:2" };

    @Override
    public void renderSticky(Snapshot s, int x0, int y, int x1) {
        if (comparing) {
            renderCompareSticky(x0, y, x1);
            return;
        }
        rebuild();
        Look.Theme t = t();
        g().fill(x0, y, x1, y + STICKY_H, t.bar);
        g().fill(x0, y + STICKY_H - 1, x1, y + STICKY_H, t.separator);
        int mx = ui.mouseX();
        int my = ui.mouseY();
        // Fila 1: agrupar por días / semanas / meses (un botón segmentado)
        layoutSticky(x0, x1);
        int sx = x0 + 4;
        int sy = y + 3;
        for (int i = 0; i < 3; i++) {
            int bx = sx + i * GROUP_W;
            boolean on = grouping == i;
            boolean over = mx >= bx && mx < bx + GROUP_W && my >= sy && my < sy + 16;
            Look.button(g(), bx, sy, GROUP_W, 16, ui.hover(GROUP_HOVER[i], over && !on), on ? 1.0f : ui.pressed(GROUP_HOVER[i]), on, true);
            Look.smallLabel(g(), font(), Tr.get(GROUP_KEYS[i]), bx, sy, GROUP_W, on, on ? 0xFFFFFFFF : t.text);
        }
        // Solo críticos (interruptor I / O)
        g().drawString(font(), Tr.get("comfysmonitor.history.only_critical"), criticalX, sy + 4, t.text, false);
        boolean overToggle = mx >= criticalX && mx < toggleX + Look.TOGGLE_W && my >= sy && my < sy + 16;
        Look.toggle(g(), toggleX, sy + 1, ui.animate("hist-critical", onlyCritical), true, ui.hover("hist-critical-hover", overToggle));
        // Abrir carpeta
        boolean overFolder = mx >= folderX && mx < x1 - 4 && my >= sy && my < sy + 16;
        Look.button(g(), folderX, sy, x1 - 4 - folderX, 16, ui.hover("hist-folder", overFolder), ui.pressed("hist-folder"), false, true);
        Look.smallLabel(g(), font(), Tr.get("comfysmonitor.history.open_folder"), folderX, sy, x1 - 4 - folderX, false, t.text);
        if (overFolder) {
            ui.tooltip(font().split(Component.translatable("comfysmonitor.history.open_folder.tooltip"), 260));
        }
        // Fila 2: lo que se hace con las marcadas (borrar y exportar)...
        int by = y + 22;
        boolean any = selectedCount > 0;
        boolean overDel = mx >= sx && mx < sx + deleteW && my >= by && my < by + 16;
        if (any) {
            Look.buttonColored(g(), sx, by, deleteW, 16, ui.hover("hist-del", overDel), ui.pressed("hist-del"), t.danger, 0xFF7A1F16);
        } else {
            Look.button(g(), sx, by, deleteW, 16, 0, 0, false, false);
        }
        Look.smallLabel(g(), font(), selectionText, sx, by, deleteW, false, any ? 0xFFFFFFFF : t.disabled);
        // (las copia a la carpeta "exportados")
        boolean overExport = mx >= exportX && mx < exportX + exportW && my >= by && my < by + 16;
        Look.button(g(), exportX, by, exportW, 16, any ? ui.hover("hist-export", overExport) : 0, any ? ui.pressed("hist-export") : 0, any, any);
        Look.smallLabel(g(), font(), Tr.fmt("comfysmonitor.history.export_selected", selectedCount), exportX, by, exportW, false, any ? 0xFFFFFFFF : t.disabled);
        if (overExport) {
            ui.tooltip(font().split(Component.translatable("comfysmonitor.history.export_selected.tooltip"), 240));
        }
        // ... y borrar las incompletas o las de hace más de X días. Con DOS marcadas, "Comparar" (verde) ocupa el sitio de las incompletas
        boolean overInc = mx >= incompleteX && mx < incompleteX + incompleteW && my >= by && my < by + 16;
        if (selectedCount == 2) {
            Look.button(g(), incompleteX, by, incompleteW, 16, ui.hover("hist-cmp", overInc), ui.pressed("hist-cmp"), true, true);
            Look.smallLabel(g(), font(), Tr.get("comfysmonitor.history.compare"), incompleteX, by, incompleteW, false, 0xFFFFFFFF);
            if (overInc) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.history.compare.tooltip"), 220));
            }
        } else {
            Look.button(g(), incompleteX, by, incompleteW, 16, ui.hover("hist-inc", overInc), ui.pressed("hist-inc"), false, true);
            Look.smallLabel(g(), font(), Tr.get("comfysmonitor.history.delete_incomplete"), incompleteX, by, incompleteW, false, t.text);
        }
        boolean overOld = mx >= olderX && mx < x1 - 4 && my >= by && my < by + 16;
        Look.button(g(), olderX, by, x1 - 4 - olderX, 16, ui.hover("hist-old", overOld), ui.pressed("hist-old"), false, true);
        Look.smallLabel(g(), font(), Tr.fmt("comfysmonitor.history.delete_older", OLDER_DAYS[olderIndex]), olderX, by, x1 - 4 - olderX, false, t.text);
        if (overOld) {
            ui.tooltip(font().split(Component.translatable("comfysmonitor.history.delete_older.tooltip"), 220));
        }
    }

    // Dónde cae cada botón de la barra de arriba. Lo usan el dibujo y los clics, para que nunca digan cosas distintas; los anchos salen de
    // las letras de cada idioma
    private static final int GROUP_W = 50;
    private int criticalX;
    private int toggleX;
    private int folderX;
    private int deleteW;
    private int exportX;
    private int exportW;
    private int incompleteX;
    private int incompleteW;
    private int olderX;

    private void layoutSticky(int x0, int x1) {
        criticalX = x0 + 4 + 3 * GROUP_W + 8;
        toggleX = criticalX + font().width(Tr.get("comfysmonitor.history.only_critical")) + 5;
        folderX = Math.max(toggleX + Look.TOGGLE_W + 8, x1 - 4 - font().width(Tr.get("comfysmonitor.history.open_folder")) - 12);
        olderX = x1 - 4 - font().width(Tr.fmt("comfysmonitor.history.delete_older", OLDER_DAYS[olderIndex])) - 8;
        incompleteW = font().width(Tr.get("comfysmonitor.history.delete_incomplete")) + 8;
        incompleteX = olderX - 4 - incompleteW;
        exportW = font().width(Tr.fmt("comfysmonitor.history.export_selected", selectedCount)) + 8;
        exportX = incompleteX - 4 - exportW;
        deleteW = exportX - 4 - (x0 + 4);
    }

    @Override
    public boolean clickSticky(Snapshot s, double mouseX, double mouseY, int x0, int y, int x1) {
        if (comparing) {
            return clickCompareSticky(mouseX, mouseY, x0, y, x1);
        }
        layoutSticky(x0, x1);
        int sx = x0 + 4;
        int sy = y + 3;
        if (mouseY >= sy && mouseY < sy + 16) {
            for (int i = 0; i < 3; i++) {
                int bx = sx + i * GROUP_W;
                if (mouseX >= bx && mouseX < bx + GROUP_W) {
                    if (grouping != i) {
                        grouping = i;
                        collapsed.clear();
                        ui.press(GROUP_HOVER[i]);
                    }
                    return true;
                }
            }
            if (mouseX >= criticalX && mouseX < toggleX + Look.TOGGLE_W) {
                onlyCritical = !onlyCritical;
                ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), onlyCritical ? 1.25f : 0.85f, 0.5f);
                return true;
            }
            if (mouseX >= folderX && mouseX < x1 - 4) {
                ui.press("hist-folder");
                openFolder();
                return true;
            }
        }
        int by = y + 22;
        if (mouseY >= by && mouseY < by + 16) {
            if (mouseX >= sx && mouseX < sx + deleteW) {
                deleteSelected();
                return true;
            }
            if (mouseX >= exportX && mouseX < exportX + exportW) {
                if (selectedCount > 0) {
                    ui.press("hist-export");
                    exportSelected();
                }
                return true;
            }
            if (mouseX >= incompleteX && mouseX < incompleteX + incompleteW) {
                if (selectedCount == 2) {
                    ui.press("hist-cmp");
                    startCompare();
                    return true;
                }
                ui.press("hist-inc");
                List<Summary> list = new ArrayList<>();
                for (Summary e : History.entries) {
                    if (!e.complete() && !History.isKept(ui.gameDir(), e.base())) {
                        list.add(e);
                    }
                }
                askDelete(list);
                return true;
            }
            if (mouseX >= olderX && mouseX < x1 - 4) {
                ui.press("hist-old");
                long limit = System.currentTimeMillis() - OLDER_DAYS[olderIndex] * 86_400_000L;
                List<Summary> list = new ArrayList<>();
                for (Summary e : History.entries) {
                    if (e.startMs() < limit && !History.isKept(ui.gameDir(), e.base())) {
                        list.add(e);
                    }
                }
                askDelete(list);
                return true;
            }
        }
        return false;
    }

    // Clic derecho en "Más de X días": cambia los días (7, 30, 1) en vez de borrar
    @Override
    public boolean clickSticky(Snapshot s, double mouseX, double mouseY, int x0, int y, int x1, int button) {
        int by = y + 22;
        layoutSticky(x0, x1);
        if (button == 1 && mouseY >= by && mouseY < by + 16 && mouseX >= olderX && mouseX < x1 - 4) {
            olderIndex = (olderIndex + 1) % OLDER_DAYS.length;
            ui.press("hist-old");
            return true;
        }
        return button == 0 && clickSticky(s, mouseX, mouseY, x0, y, x1);
    }

    // Copia el informe de cada sesión marcada a comfysmonitor/exportados y abre esa carpeta
    private void exportSelected() {
        int done = 0;
        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) {
                try {
                    if (ReportWriter.exportSession(ui.gameDir(), entries.get(i).base()) != null) {
                        exported[i] = true;
                        done++;
                    }
                } catch (Throwable ex) {
                    // (si una falla, se sigue con las demás)
                }
            }
        }
        ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.5f);
        if (done > 0) {
            try {
                Util.getPlatform().openFile(ReportWriter.exportedFolder(ui.gameDir()));
            } catch (Throwable ex) {
                // (si el sistema no deja abrirla, no pasa nada)
            }
        }
    }

    private void openFolder() {
        try {
            java.io.File dir = ReportWriter.folder(ui.gameDir());
            java.nio.file.Files.createDirectories(dir.toPath());
            Util.getPlatform().openFile(dir);
        } catch (Throwable t) {
            // (si el sistema no deja abrirla, no pasa nada)
        }
    }

    public void deleteSelected() {
        ui.press("hist-del");
        List<Summary> list = new ArrayList<>();
        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) {
                list.add(entries.get(i));
            }
        }
        askDelete(list);
    }

    // La ventana de "¿Seguro?" con cuántas sesiones y cuántos MB
    private void askDelete(List<Summary> list) {
        if (list.isEmpty()) {
            ui.playSound(SoundEvents.VILLAGER_NO, 1.4f, 0.3f);
            return;
        }
        long bytes = 0;
        for (Summary e : list) {
            bytes += e.sizeBytes();
        }
        ui.confirm(Tr.get("comfysmonitor.history.confirm_title"), Tr.fmt("comfysmonitor.history.confirm_text", list.size(), mb(bytes)), () -> {
            for (Summary e : list) {
                selectedBases.remove(e.base());
            }
            java.util.Arrays.fill(selected, false);
            History.deleteAsync(list, ui.gameDir(), null);
        });
    }

    // ---- Las filas

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        if (comparing) {
            renderCompare(x0, y0, x1);
            return;
        }
        rebuild();
        Look.Theme t = t();
        if (entries.isEmpty()) {
            String text = Tr.get(History.loading ? "comfysmonitor.history.loading" : onlyCritical ? "comfysmonitor.history.no_critical"
                    : "comfysmonitor.history.empty");
            for (var line : font().split(Component.literal(text), x1 - x0 - 12)) {
                g().drawString(font(), line, x0 + 6, y0 + 8, t.subtext, false);
                y0 += 10;
            }
            return;
        }
        int y = y0;
        for (int r : rows) {
            int h = r < 0 ? GROUP_H : ROW_H;
            if (visible(y, h)) {
                if (r < 0) {
                    drawGroup(-1 - r, x0, y, x1);
                } else {
                    drawEntry(r, x0, y, x1);
                }
            }
            y += h;
        }
    }

    private boolean groupAllSelected(Group g) {
        for (int i = g.from(); i < g.to(); i++) {
            if (!selected[i]) {
                return false;
            }
        }
        return g.to() > g.from();
    }

    private void drawGroup(int gi, int x0, int y, int x1) {
        Look.Theme t = t();
        Group group = groups[gi];
        boolean open = !collapsed.contains(group.key());
        g().fill(x0, y + 1, x1, y + GROUP_H - 1, t.tabHover);
        Look.icon(g(), open ? Look.ARROW_OPEN : Look.ARROW_RIGHT, x0 + 4, y + 8, t.subtext);
        boolean overBox = over(x0 + 12, y + 4, x0 + 24, y + 16);
        Look.checkbox(g(), x0 + 13, y + 5, groupAllSelected(group), ui.hover("hist-gbox:" + gi, overBox));
        // A la derecha: cuántas críticas (punto rojo) y cuántas de atención (punto ámbar)
        int rx = x1 - 6;
        if (group.warn() > 0) {
            String w = Tr.fmt("comfysmonitor.history.count_warn", group.warn());
            rx -= font().width(w);
            g().drawString(font(), w, rx, y + 6, t.warn, false);
            g().fill(rx - 8, y + 7, rx - 3, y + 12, t.warn);
            rx -= 14;
        }
        if (group.critical() > 0) {
            String c = Tr.fmt("comfysmonitor.history.count_critical", group.critical());
            rx -= font().width(c);
            g().drawString(font(), c, rx, y + 6, t.danger, false);
            g().fill(rx - 8, y + 7, rx - 3, y + 12, t.danger);
            rx -= 14;
        }
        // El día y, detrás, cuántas sesiones y cuánto ocupan: solo en el sitio que queda libre (antes se montaba encima de las cuentas)
        int lx = x0 + 29;
        Look.heading(g(), font(), group.label(), lx, y + 6, 1.0f, t.header);
        lx += Look.headingWidth(font(), group.label()) + 6;
        String info = Look.fit(font(), groupInfo[gi], rx - lx - 2);
        if (rx - lx > 24) {
            g().drawString(font(), info, lx, y + 6, t.subtext, false);
        }
        // (si no cabe entero, al pasar el ratón)
        if (!info.equals(groupInfo[gi]) && over(lx, y, x1, y + GROUP_H)) {
            ui.tooltip(font().split(Component.literal(group.label() + " " + groupInfo[gi]), 220));
        }
    }

    private void drawEntry(int i, int x0, int y, int x1) {
        Look.Theme t = t();
        Summary e = entries.get(i);
        boolean inside = over(x0, y, x1, y + ROW_H - 1);
        rowHover(ROW_HOVER[i & 63], inside, x0, y, x1, ROW_H - 1);
        if (!inside) {
            g().fill(x0 + 4, y + ROW_H - 1, x1 - 4, y + ROW_H, t.separator);
        }
        // La raya del color de su gravedad
        g().fill(x0 + 1, y + 2, x0 + 4, y + ROW_H - 2, MonitorScreen.severityColor(e.severity()));
        boolean overBox = over(x0 + 8, y + 6, x0 + 22, y + 20);
        Look.checkbox(g(), x0 + 10, y + 8, selected[i], ui.hover(BOX_HOVER[i & 63], overBox));
        int tx = x0 + 28;
        g().drawString(font(), line1[i], tx, y + 4, t.text, false);
        int bx = tx + font().width(line1[i]) + 6;
        // Insignias: AUTO / EN DIRECTO e "incompleta"
        boolean live = e.type() == Session.LIVE;
        String badge = Tr.get(live ? "comfysmonitor.history.badge_live" : "comfysmonitor.history.badge_auto");
        int bw = font().width(badge) + 6;
        g().fill(bx, y + 3, bx + bw, y + 13, live ? t.dangerSoft : t.accentSoft);
        g().drawString(font(), badge, bx + 3, y + 4, live ? t.danger : t.accentText, false);
        bx += bw + 4;
        // Ya exportada a mano
        if (exported[i]) {
            String ex = Tr.get("comfysmonitor.history.badge_exported");
            int ew = font().width(ex) + 6;
            g().fill(bx, y + 3, bx + ew, y + 13, t.accent);
            g().drawString(font(), ex, bx + 3, y + 4, 0xFFFFFFFF, false);
            bx += ew + 4;
        }
        if (e.interrupted()) {
            // Se cortó de golpe (crash, cierre o cuelgue): insignia roja maciza, para que se vea enseguida
            String inc = Tr.get(e.crashFile() != null ? "comfysmonitor.history.badge_crash" : "comfysmonitor.history.badge_interrupted");
            int iw = font().width(inc) + 6;
            g().fill(bx, y + 3, bx + iw, y + 13, t.danger);
            g().drawString(font(), inc, bx + 3, y + 4, 0xFFFFFFFF, false);
        } else if (!e.complete()) {
            String inc = Tr.get("comfysmonitor.history.incomplete");
            int iw = font().width(inc) + 6;
            g().fill(bx, y + 3, bx + iw, y + 13, t.warnSoft);
            g().drawString(font(), inc, bx + 3, y + 4, t.warn, false);
        }
        g().drawString(font(), Look.fit(font(), line2[i], x1 - tx - 58), tx, y + 15, t.subtext, false);
        // La crucecita para borrar solo esta
        int dx = x1 - 20;
        boolean overX = over(dx, y + 6, dx + 14, y + 20);
        Look.button(g(), dx, y + 5, 14, 15, ui.hover(CROSS_HOVER[i & 63], overX), 0, false, true);
        Look.icon(g(), Look.CROSS, dx + 5, y + 9, overX ? t.danger : t.subtext);
        // La estrella: conservarla siempre (las demás se borran solas al pasar de History.MAX_SESSIONS)
        int sx = x1 - 38;
        boolean overStar = over(sx, y + 6, sx + 14, y + 20);
        Look.button(g(), sx, y + 5, 14, 15, ui.hover(STAR_HOVER[i & 63], overStar), 0, false, true);
        Look.icon(g(), Look.STAR, sx + 4, y + 9, History.isKept(ui.gameDir(), e.base()) ? 0xFFE0A21A : t.disabled);
        if (overStar) {
            ui.tooltip(font().split(Component.literal(Tr.fmt("comfysmonitor.history.keep.tooltip", History.MAX_SESSIONS)), 200));
        } else if (inside && !overX && !overBox) {
            ui.tooltip(tooltip(e));
        } else if (overX) {
            ui.tooltip(font().split(Component.translatable("comfysmonitor.history.delete_one.tooltip"), 200));
        }
    }

    private List<net.minecraft.util.FormattedCharSequence> tooltip(Summary e) {
        List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
        ChatFormatting color = e.severity() == Severity.CRITICAL ? ChatFormatting.RED : e.severity() == Severity.WARN ? ChatFormatting.GOLD
                : ChatFormatting.GREEN;
        lines.add(Component.literal(Tr.get("comfysmonitor.severity." + e.severity())).withStyle(color, ChatFormatting.BOLD).getVisualOrderText());
        String reason = Tr.fmt("comfysmonitor.history.reason", Fmt.dec(e.stuttersPerMin(), 1), Fmt.dec(e.worstStutter(), 0), Fmt.dec(e.low1(), 0))
                + (e.culprit().isEmpty() ? "" : Tr.fmt("comfysmonitor.history.reason_culprit", e.culprit()));
        lines.addAll(font().split(Component.literal(reason).withStyle(ChatFormatting.GRAY), 240));
        if (e.interrupted()) {
            lines.addAll(font().split(Component.literal(Tr.fmt("comfysmonitor.history.interrupted_reason", e.reason())).withStyle(ChatFormatting.RED), 240));
            lines.addAll(font().split(Component.literal(e.crashFile() != null ? Tr.fmt("comfysmonitor.history.crash_file", e.crashFile())
                    : Tr.get("comfysmonitor.history.no_crash_file")).withStyle(ChatFormatting.GRAY), 240));
        } else if (!e.complete()) {
            lines.addAll(font().split(Component.literal(Tr.fmt("comfysmonitor.history.incomplete_reason", e.reason())).withStyle(ChatFormatting.GOLD), 240));
        }
        lines.add(Component.literal(Tr.get("comfysmonitor.history.click_open")).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        return lines;
    }

    @Override
    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        if (comparing) {
            return false;
        }
        rebuild();
        int y = y0;
        for (int r : rows) {
            int h = r < 0 ? GROUP_H : ROW_H;
            if (mouseY >= y && mouseY < y + h) {
                if (r < 0) {
                    Group group = groups[-1 - r];
                    if (mouseX >= x0 + 12 && mouseX < x0 + 24) {
                        // La casilla del grupo: marca (o desmarca) todas las sesiones del día / semana / mes
                        boolean all = groupAllSelected(group);
                        for (int i = group.from(); i < group.to(); i++) {
                            selected[i] = !all;
                        }
                        updateSelectionText();
                        ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), all ? 0.85f : 1.25f, 0.5f);
                    } else {
                        if (!collapsed.remove(group.key())) {
                            collapsed.add(group.key());
                        }
                        ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.4f);
                    }
                    return true;
                }
                Summary e = entries.get(r);
                if (mouseX >= x0 + 8 && mouseX < x0 + 22) {
                    selected[r] = !selected[r];
                    updateSelectionText();
                    ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), selected[r] ? 1.25f : 0.85f, 0.5f);
                } else if (mouseX >= x1 - 38 && mouseX < x1 - 24) {
                    boolean kept = History.toggleKept(ui.gameDir(), e.base());
                    ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), kept ? 1.25f : 0.85f, 0.5f);
                } else if (mouseX >= x1 - 20 && mouseX < x1 - 6) {
                    askDelete(List.of(e));
                } else {
                    ui.press("hist-open");
                    History.openAsync(e);
                }
                return true;
            }
            y += h;
        }
        return false;
    }

    // ---- Para las pruebas de desarrollo

    public void devGrouping(int g) {
        grouping = g;
        collapsed.clear();
    }

    public void devOnlyCritical(boolean v) {
        onlyCritical = v;
    }

    public void devSelectGroup(int gi) {
        rebuild();
        if (gi < groups.length) {
            for (int i = groups[gi].from(); i < groups[gi].to(); i++) {
                selected[i] = true;
            }
            updateSelectionText();
        }
    }

    public void devOpen(int index) {
        rebuild();
        if (index < entries.size()) {
            History.openAsync(entries.get(index));
        }
    }

    // La primera sesión (en el orden de la lista) con esa gravedad y ese tipo, o -1
    public int devFind(int severity, byte type) {
        rebuild();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).severity() == severity && entries.get(i).type() == type) {
                return i;
            }
        }
        return -1;
    }

    // La primera sesión interrumpida (con informe de error o sin él), o -1
    public int devFindInterrupted(boolean withCrash) {
        rebuild();
        for (int i = 0; i < entries.size(); i++) {
            Summary e = entries.get(i);
            if (e.interrupted() && (e.crashFile() != null) == withCrash) {
                return i;
            }
        }
        return -1;
    }

    public Summary devEntry(int i) {
        rebuild();
        return i >= 0 && i < entries.size() ? entries.get(i) : null;
    }

    public void devDelete(int i) {
        rebuild();
        if (i >= 0 && i < entries.size()) {
            askDelete(List.of(entries.get(i)));
        }
    }

    public int devCount() {
        rebuild();
        return entries.size();
    }

    public String devDescribe() {
        rebuild();
        StringBuilder b = new StringBuilder();
        for (Group g : groups) {
            b.append(g.label()).append(" (").append(g.to() - g.from()).append(", ").append(g.critical()).append(" críticas, ").append(g.warn())
                    .append(" atención); ");
        }
        return b.toString();
    }
}
