package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.CallTree;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.ModResolver;
import com.comfyghoster.comfysmonitor.core.Snapshot;
import com.comfyghoster.comfysmonitor.core.Snapshot.ModRow;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña MODS: todos los mods que han hecho algo, ordenados. Cada uno con sus barras: Dibujo (% del hilo de dibujo), Servidor (% del
// hilo del servidor), Tirones (veces que fue el culpable y ms) y Memoria (basura que crea, con JFR). Pulsando en la cabecera de una
// columna se ordena por ella; pulsando en un mod se despliegan sus 5 métodos que más gastan ("clase.método", para los que saben más)
public class ModsTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.CRAFTING_TABLE);
    private static final int ROW_H = 24;
    private static final int METHOD_H = 11;
    // Ancho de cada columna (Dibujo, Servidor, Tirones, Memoria); Tirones es más ancha porque lleva dos números
    private static final int[] COL_W = { 56, 62, 76, 56 };
    private static final int COLS_W = 56 + 62 + 76 + 56;
    private static final int STICKY_H = 16;
    private static final String[] SORT_KEYS = { "modsort:0", "modsort:1", "modsort:2", "modsort:3", "modsort:4" };
    private static final String[] TITLE_KEYS = { "comfysmonitor.mods.col_mod", "comfysmonitor.mods.col_render", "comfysmonitor.mods.col_server",
            "comfysmonitor.mods.col_stutters", "comfysmonitor.mods.col_memory" };

    // Orden: 0 = sospecha (puntuación), 1 = dibujo, 2 = servidor, 3 = tirones, 4 = memoria
    private int sort;
    // Ventana: false = últimos 10 s, true = último minuto
    private boolean minute;
    private final Set<Integer> expanded = new HashSet<>();
    private int focusMod = -1;

    private Snapshot cachedFor;
    private boolean cachedMinute;
    private int[] order60;
    private float[] maxCol = new float[4];
    // ---- Árbol de llamadas del mod desplegado (solo en directo)
    private static final int TREE_H = 10;
    private static final int TREE_HEAD = 14;
    private final Set<Integer> collapsedNodes = new HashSet<>();
    private int treeVersion;
    private CallTree.View treeFor;
    private int treeForVersion = -1;
    private final List<CallTree.Row> treeRows = new ArrayList<>();
    private String treeNote = "";
    private boolean live;

    public ModsTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "mods";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    // Abre un mod (desde el Resumen): se despliega y la lista baja hasta él
    public void focus(int modIndex) {
        expanded.add(modIndex);
        setTreeFocus(modIndex);
        focusMod = modIndex;
        sort = 0;
    }

    @Override
    public void onSnapshot(Snapshot s) {
        cachedFor = null;
    }

    private void prepare(Snapshot s) {
        live = !s.session && !ui.viewingPast();
        if (cachedFor == s && cachedMinute == minute) {
            return;
        }
        cachedFor = s;
        cachedMinute = minute;
        order60 = null;
        java.util.Arrays.fill(maxCol, 0.01f);
        for (ModRow m : s.mods) {
            maxCol[0] = Math.max(maxCol[0], minute ? m.render60 : m.render10);
            maxCol[1] = Math.max(maxCol[1], minute ? m.server60 : m.server10);
            maxCol[2] = Math.max(maxCol[2], m.stutterMs);
            maxCol[3] = Math.max(maxCol[3], m.allocMBs);
            m.cacheLine = kindText(m);
            m.cacheRender = Fmt.pct(minute ? m.render60 : m.render10);
            m.cacheServer = s.server ? Fmt.pct(minute ? m.server60 : m.server10) : "-";
            m.cacheStutter = m.stutterTop + " · " + (m.stutterMs < 1000 ? Fmt.dec(m.stutterMs, 0) + " ms" : Fmt.dec(m.stutterMs / 1000.0, 1) + " s");
            m.cacheAlloc = "on".equals(s.jfrStatus) ? Fmt.mbs(m.allocMBs) : "-";
            m.cacheKey = "mod:" + m.index;
        }
    }

    private static String kindText(ModRow m) {
        if (m.index == ModResolver.VANILLA) {
            return Tr.get("comfysmonitor.mods.kind_vanilla");
        }
        if (m.index < ModResolver.FIRST_MOD) {
            return Tr.get("comfysmonitor.mods.kind_pseudo." + m.id.substring(1));
        }
        String base = switch (m.kind) {
            case ModResolver.KIND_LIBRARY, ModResolver.KIND_LIBRARY_MOD -> Tr.get("comfysmonitor.mods.kind_library");
            default -> m.id;
        };
        return m.parent != null ? base + " · " + Tr.fmt("comfysmonitor.mods.inside", m.parent) : base;
    }

    private int[] order(Snapshot s) {
        if (minute && (sort == 1 || sort == 2)) {
            if (order60 == null) {
                Integer[] idx = new Integer[s.mods.length];
                for (int i = 0; i < idx.length; i++) {
                    idx[i] = i;
                }
                boolean render = sort == 1;
                java.util.Arrays.sort(idx, (a, b) -> Float.compare(render ? s.mods[b].render60 : s.mods[b].server60,
                        render ? s.mods[a].render60 : s.mods[a].server60));
                order60 = new int[idx.length];
                for (int i = 0; i < idx.length; i++) {
                    order60[i] = idx[i];
                }
            }
            return order60;
        }
        return switch (sort) {
            case 1 -> s.sortRender;
            case 2 -> s.sortServer;
            case 3 -> s.sortStutter;
            case 4 -> s.sortAlloc;
            default -> s.sortScore;
        };
    }

    @Override
    public String badge(Snapshot s) {
        return s.ready ? Tr.fmt("comfysmonitor.mods.badge", s.modsActive) : "...";
    }

    @Override
    public String subtitle(Snapshot s) {
        if (s.session) {
            return Tr.fmt("comfysmonitor.mods.subtitle_session", s.modsActive, s.modsInstalled);
        }
        return Tr.fmt(minute ? "comfysmonitor.mods.subtitle_60" : "comfysmonitor.mods.subtitle_10", s.modsActive, s.modsInstalled);
    }

    private int rowHeight(ModRow m) {
        if (!expanded.contains(m.index)) {
            return ROW_H;
        }
        return ROW_H + methodsHeight(m) + 6 + treeHeight(m);
    }

    private static int methodsHeight(ModRow m) {
        return m.methods.length * METHOD_H + (m.methods.length == 0 ? METHOD_H : 0);
    }

    // ---- El árbol de llamadas: lo recoge el muestreador para el ÚLTIMO mod desplegado (en directo)
    private void setTreeFocus(int modIndex) {
        if (CallTree.focus != modIndex) {
            CallTree.focus = modIndex;
            collapsedNodes.clear();
            treeVersion++;
        }
    }

    private boolean showTree(ModRow m) {
        return live && m.index == CallTree.focus && m.index >= ModResolver.FIRST_MOD;
    }

    private int treeHeight(ModRow m) {
        if (!showTree(m)) {
            return 0;
        }
        visibleTree();
        return TREE_HEAD + Math.max(1, treeRows.size()) * TREE_H + 4;
    }

    // Las filas que se ven (sin las de las ramas plegadas). Se rehace solo si llega un árbol nuevo o se pliega algo
    private void visibleTree() {
        CallTree.View view = CallTree.view;
        if (view == treeFor && treeVersion == treeForVersion) {
            return;
        }
        treeFor = view;
        treeForVersion = treeVersion;
        treeRows.clear();
        if (view == null || view.mod() != CallTree.focus) {
            treeNote = Tr.get("comfysmonitor.mods.tree_wait");
            return;
        }
        treeNote = Tr.fmt("comfysmonitor.mods.tree_note", view.samples());
        int skipDepth = Integer.MAX_VALUE;
        for (CallTree.Row row : view.rows()) {
            if (row.depth() > skipDepth) {
                continue;
            }
            skipDepth = Integer.MAX_VALUE;
            treeRows.add(row);
            if (row.children() && collapsedNodes.contains(row.id())) {
                skipDepth = row.depth();
            }
        }
    }

    private void drawTree(int x0, int y, int x1) {
        Look.Theme t = t();
        if (visible(y, TREE_HEAD)) {
            Look.heading(g(), font(), Tr.get("comfysmonitor.mods.tree"), x0 + 16, y + 3, 1.0f, t.header);
            int hw = Look.headingWidth(font(), Tr.get("comfysmonitor.mods.tree"));
            g().drawString(font(), Look.fit(font(), treeNote, x1 - x0 - hw - 30), x0 + 22 + hw, y + 3, t.subtext, false);
        }
        y += TREE_HEAD;
        if (treeRows.isEmpty() && visible(y, TREE_H)) {
            g().drawString(font(), Tr.get("comfysmonitor.mods.tree_empty"), x0 + 18, y, t.subtext, false);
        }
        for (CallTree.Row row : treeRows) {
            if (visible(y, TREE_H)) {
                int ix = x0 + 16 + Math.min(row.depth(), 14) * 7;
                if (row.children()) {
                    Look.icon(g(), collapsedNodes.contains(row.id()) ? Look.ARROW_RIGHT : Look.ARROW_OPEN, ix, y + 3, t.subtext);
                }
                String pct = Fmt.dec(row.pct(), 1) + " %";
                int barW = 36;
                int textRoom = x1 - ix - 8 - barW - font().width(pct) - 14;
                boolean entry = row.depth() == 0;
                g().drawString(font(), Look.fit(font(), row.label(), textRoom), ix + 7, y, entry ? t.text : t.header, false);
                Look.meter(g(), x1 - barW - 8 - font().width(pct) - 4, y + 3, barW, 3, row.pct() / 100.0f, row.selfPct() > row.pct() * 0.5f ? t.danger : t.accent);
                Look.textRight(g(), font(), pct, x1 - 6, y, t.subtext);
                if (over(x0, y, x1, y + TREE_H)) {
                    ui.tooltip(font().split(Component.translatable("comfysmonitor.mods.tree_tooltip", row.label(), Fmt.dec(row.pct(), 1),
                            Fmt.dec(row.selfPct(), 1)), 260));
                }
            }
            y += TREE_H;
        }
    }

    // (pruebas) el árbol tal y como se ve
    public int devTreeRows() {
        visibleTree();
        return treeRows.size();
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(s);
        int h = 4;
        for (ModRow m : s.mods) {
            h += rowHeight(m);
        }
        return Math.max(h, 30);
    }

    @Override
    public int stickyHeight() {
        return STICKY_H;
    }

    private int nameRight(int x1) {
        return x1 - COLS_W;
    }

    private int colLeft(int x1, int c) {
        int x = nameRight(x1);
        for (int k = 0; k < c; k++) {
            x += COL_W[k];
        }
        return x;
    }

    @Override
    public void renderSticky(Snapshot s, int x0, int y, int x1) {
        Look.Theme t = t();
        g().fill(x0, y, x1, y + STICKY_H, t.bar);
        g().fill(x0, y + STICKY_H - 1, x1, y + STICKY_H, t.separator);
        for (int c = 0; c < 5; c++) {
            int cx0 = c == 0 ? x0 : colLeft(x1, c - 1);
            int cx1 = c == 0 ? nameRight(x1) : cx0 + COL_W[c - 1];
            boolean over = ui.mouseX() >= cx0 && ui.mouseX() < cx1 && ui.mouseY() >= y && ui.mouseY() < y + STICKY_H;
            float h = ui.hover(SORT_KEYS[c], over);
            if (h > 0.01f) {
                g().fill(cx0, y, cx1, y + STICKY_H - 1, Look.withAlpha(t.tabHover, h));
            }
            boolean active = sort == c;
            int color = active ? t.accentText : t.header;
            String title = Tr.get(TITLE_KEYS[c]);
            if (c == 0) {
                Look.heading(g(), font(), title, cx0 + 6, y + 4, 1.0f, color);
                if (active) {
                    Look.icon(g(), Look.ARROW_DOWN, cx0 + 8 + Look.headingWidth(font(), title), y + 6, color);
                }
            } else {
                // (la columna por la que se ordena va en verde y subrayada)
                int w = Look.headingWidth(font(), title);
                Look.heading(g(), font(), title, cx1 - 4 - w, y + 4, 1.0f, color);
                if (active) {
                    g().fill(cx1 - 4 - w, y + 13, cx1 - 4, y + 14, t.accent);
                }
            }
            if (over) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.mods.col_tooltip." + c), 220));
            }
        }
    }

    @Override
    public boolean clickSticky(Snapshot s, double mouseX, double mouseY, int x0, int y, int x1) {
        for (int c = 0; c < 5; c++) {
            int cx0 = c == 0 ? x0 : colLeft(x1, c - 1);
            int cx1 = c == 0 ? nameRight(x1) : cx0 + COL_W[c - 1];
            if (mouseX >= cx0 && mouseX < cx1) {
                if (sort != c) {
                    sort = c;
                    order60 = null;
                    ui.press(SORT_KEYS[c]);
                }
                return true;
            }
        }
        return false;
    }

    // El interruptor "10 s | 60 s" junto al título
    @Override
    public void renderHeaderExtra(Snapshot s, int right, int y) {
        if (s.session) {
            // (una sesión guardada no tiene "10 s" ni "60 s": todo es de la sesión entera)
            return;
        }
        Look.Theme t = t();
        String a = "10 s";
        String b = "60 s";
        int w = 34;
        int x = right - 2 * w - 2;
        for (int i = 0; i < 2; i++) {
            int bx = x + i * w;
            boolean on = (i == 1) == minute;
            boolean over = ui.mouseX() >= bx && ui.mouseX() < bx + w && ui.mouseY() >= y && ui.mouseY() < y + 16;
            String key = i == 0 ? "window:10" : "window:60";
            Look.button(g(), bx, y, w, 16, ui.hover(key, over && !on), on ? 1.0f : ui.pressed(key), on, true);
            String label = i == 0 ? a : b;
            g().drawString(font(), label, bx + (w - font().width(label)) / 2, y + 6, on ? 0xFFFFFFFF : t.text, false);
        }
    }

    @Override
    public boolean clickHeaderExtra(double mouseX, double mouseY, int right, int y) {
        if (ui.viewingPast()) {
            return false;
        }
        int w = 34;
        int x = right - 2 * w - 2;
        if (mouseY < y || mouseY >= y + 16 || mouseX < x || mouseX >= x + 2 * w) {
            return false;
        }
        boolean wantMinute = mouseX >= x + w;
        if (wantMinute != minute) {
            minute = wantMinute;
            ui.press(minute ? "window:60" : "window:10");
        }
        return true;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(s);
        Look.Theme t = t();
        if (s.mods.length == 0) {
            g().drawString(font(), Tr.get("comfysmonitor.mods.empty"), x0 + 6, y0 + 8, t.subtext, false);
            return;
        }
        int[] order = order(s);
        if (focusMod >= 0) {
            // (viene del Resumen: baja hasta ese mod)
            int y = 0;
            for (int i : order) {
                if (s.mods[i].index == focusMod) {
                    ui.scrollTo(y);
                    break;
                }
                y += rowHeight(s.mods[i]);
            }
            focusMod = -1;
        }
        int y = y0;
        int rank = 0;
        for (int i : order) {
            ModRow m = s.mods[i];
            rank++;
            int h = rowHeight(m);
            if (visible(y, h)) {
                drawRow(s, m, rank, x0, y, x1, h);
            }
            y += h;
        }
    }

    private void drawRow(Snapshot s, ModRow m, int rank, int x0, int y, int x1, int h) {
        Look.Theme t = t();
        boolean open = expanded.contains(m.index);
        boolean inside = over(x0, y, x1, y + ROW_H);
        rowHover(m.cacheKey, inside, x0, y, x1, ROW_H - 1);
        if (!inside) {
            g().fill(x0 + 4, y + ROW_H - 1, x1 - 4, y + ROW_H, t.separator);
        }
        // Flechita (desplegar), puesto y nombre
        Look.icon(g(), open ? Look.ARROW_OPEN : Look.ARROW_RIGHT, x0 + 4, y + 7, m.methods.length > 0 ? t.subtext : t.separator);
        String num = rank + ".";
        g().drawString(font(), num, x0 + 12, y + 4, t.subtext, false);
        int nx = x0 + 14 + font().width(num) + 2;
        int room = nameRight(x1) - nx - 4;
        boolean pseudo = m.index < ModResolver.FIRST_MOD;
        if (m.cacheRoom != room) {
            // (los textos ya recortados se guardan en la fila: solo se recortan otra vez si cambia el espacio)
            m.cacheRoom = room;
            m.cacheNameFit = Look.fit(font(), MonitorScreen.modName(m), room);
            m.cacheLineFit = Look.fit(font(), m.cacheLine, room);
        }
        g().drawString(font(), m.cacheNameFit, nx, y + 4, pseudo ? t.header : t.text, false);
        g().drawString(font(), m.cacheLineFit, nx, y + 14, t.subtext, false);
        // Las cuatro columnas: valor arriba y barra debajo
        for (int c = 0; c < 4; c++) {
            int cx = colLeft(x1, c);
            String text = c == 0 ? m.cacheRender : c == 1 ? m.cacheServer : c == 2 ? m.cacheStutter : m.cacheAlloc;
            float value = c == 0 ? cached(m, 0) : c == 1 ? cached(m, 1) : c == 2 ? m.stutterMs : m.allocMBs;
            int color = c == 0 ? t.accent : c == 1 ? t.cpuBar : c == 2 ? t.danger : t.warn;
            Look.textRight(g(), font(), text, cx + COL_W[c] - 4, y + 4, sort == c + 1 ? t.text : t.header);
            Look.meter(g(), cx + 6, y + 15, COL_W[c] - 10, 3, value / maxCol[c], color);
        }
        // Desplegado: los métodos que más gastan
        if (open) {
            int my = y + ROW_H + 2;
            g().fill(x0 + 10, y + ROW_H, x0 + 11, y + h - 4, t.accent);
            if (m.methods.length == 0) {
                g().drawString(font(), Tr.get("comfysmonitor.mods.no_methods"), x0 + 16, my, t.subtext, false);
            }
            for (Snapshot.MethodRow method : m.methods) {
                String pct = Fmt.pct(method.pct());
                int mw = 40;
                int textRoom = x1 - x0 - 16 - mw - font().width(pct) - 16;
                g().drawString(font(), Look.fit(font(), method.name(), textRoom), x0 + 16, my, t.header, false);
                Look.meter(g(), x1 - mw - 8 - font().width(pct) - 4, my + 3, mw, 3, method.pct() / 100.0f, t.accent);
                Look.textRight(g(), font(), pct, x1 - 6, my, t.subtext);
                my += METHOD_H;
            }
            if (showTree(m)) {
                if (m.methods.length == 0) {
                    my += METHOD_H;
                }
                drawTree(x0, my + 2, x1);
            }
        }
        if (inside) {
            ui.tooltip(font().split(Component.translatable(m.methods.length > 0 ? "comfysmonitor.mods.row_tooltip" : "comfysmonitor.mods.row_tooltip_plain",
                    m.stutterTop, m.stutterAny), 220));
        }
    }

    private float cached(ModRow m, int column) {
        if (column == 0) {
            return minute ? m.render60 : m.render10;
        }
        return minute ? m.server60 : m.server10;
    }

    @Override
    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        int y = y0;
        for (int i : order(s)) {
            ModRow m = s.mods[i];
            int h = rowHeight(m);
            if (mouseY >= y && mouseY < y + ROW_H) {
                if (!expanded.remove(m.index)) {
                    expanded.add(m.index);
                    if (live) {
                        setTreeFocus(m.index);
                    }
                } else if (CallTree.focus == m.index) {
                    setTreeFocus(-1);
                }
                ui.press(m.cacheKey);
                return true;
            }
            // Una fila del árbol de llamadas: se pliega o se despliega su rama
            if (expanded.contains(m.index) && showTree(m)) {
                int treeTop = y + ROW_H + 2 + methodsHeight(m) + 2 + TREE_HEAD;
                if (mouseY >= treeTop && mouseY < treeTop + treeRows.size() * TREE_H) {
                    CallTree.Row row = treeRows.get((int) ((mouseY - treeTop) / TREE_H));
                    if (row.children()) {
                        if (!collapsedNodes.remove(row.id())) {
                            collapsedNodes.add(row.id());
                        }
                        treeVersion++;
                        ui.press(m.cacheKey);
                    }
                    return true;
                }
            }
            y += h;
        }
        return false;
    }

    // (pruebas) despliega el primer mod de la lista
    public void devExpandTop(Snapshot s) {
        for (int i : s.sortScore) {
            ModRow m = s.mods[i];
            if (m.index >= ModResolver.FIRST_MOD) {
                expanded.add(m.index);
                setTreeFocus(m.index);
                return;
            }
        }
    }
}
