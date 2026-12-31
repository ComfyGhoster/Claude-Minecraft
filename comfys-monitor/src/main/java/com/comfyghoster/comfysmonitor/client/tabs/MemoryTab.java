package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.List;

import com.comfyghoster.comfysmonitor.Config;
import com.comfyghoster.comfysmonitor.MonitorEvents;
import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.ClassHistogram;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña MEMORIA: cuánta RAM usa el juego (gráfica del último minuto), las pausas del recolector de basura, cuánta basura se crea por
// segundo y (con JFR) qué mod crea más. Lo que NO se puede medir, y se dice: cuánta RAM "guarda" cada mod
public class MemoryTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.CHEST);
    private static final int GRAPH_H = 50;
    private static final int GC_ROW = 12;
    private static final int ALLOC_ROW = 14;
    private static final int TOGGLE_ROW = 24;
    private static final int MAX_GC = 10;

    private Snapshot cachedFor;
    private int cachedWidth = -1;
    private String[] tileValue = new String[4];
    private String[] tileSub = new String[4];
    private String[][] gcCells = new String[0][];
    private String[] allocValue = new String[0];
    private List<FormattedCharSequence> jfrNote = List.of();
    private List<FormattedCharSequence> honest = List.of();
    private String graphNote = "";

    public MemoryTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "memory";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    @Override
    public void onSnapshot(Snapshot s) {
        cachedFor = null;
    }

    private void prepare(Snapshot s, int width) {
        if (cachedFor == s && cachedWidth == width) {
            return;
        }
        cachedFor = s;
        cachedWidth = width;
        tileValue[0] = Fmt.gb(s.heapUsed) + " GB";
        tileSub[0] = Tr.fmt("comfysmonitor.summary.of_gb", Fmt.dec(s.heapMax / 1073741824.0, 0));
        tileValue[1] = Fmt.mbs(s.allocMBs);
        tileSub[1] = Tr.get("comfysmonitor.memory.alloc_sub");
        tileValue[2] = String.valueOf(s.gcCount60);
        tileSub[2] = Tr.fmt("comfysmonitor.memory.gc_sub", Fmt.dec(s.gcMs60, 0));
        tileValue[3] = Fmt.ms(s.gcMax60);
        tileSub[3] = Tr.get("comfysmonitor.memory.longest_sub");
        int n = Math.min(MAX_GC, s.gc.length);
        gcCells = new String[n][];
        long now = System.currentTimeMillis();
        for (int i = 0; i < n; i++) {
            Snapshot.GcRow r = s.gc[i];
            gcCells[i] = new String[] { StuttersTab.agoText((now - r.wallMs()) / 1000), Fmt.ms(r.ms()),
                    r.name() + " · " + r.cause() + (r.pause() ? "" : " · " + Tr.get("comfysmonitor.memory.concurrent")) };
        }
        allocValue = new String[s.alloc.length];
        for (int i = 0; i < s.alloc.length; i++) {
            allocValue[i] = Fmt.mbs(s.alloc[i].mbs());
        }
        String noteKey = switch (s.jfrStatus) {
            case "on" -> s.alloc.length == 0 ? "comfysmonitor.memory.jfr_waiting" : null;
            case "starting" -> "comfysmonitor.memory.jfr_starting";
            case "unavailable" -> "comfysmonitor.memory.jfr_unavailable";
            default -> "comfysmonitor.memory.jfr_off";
        };
        jfrNote = noteKey == null ? List.of() : font().split(Component.translatable(noteKey, s.jfrError), width - 14);
        honest = font().split(Component.translatable("comfysmonitor.memory.honest"), width - 14);
        graphNote = Tr.fmt("comfysmonitor.memory.graph_note", Fmt.dec(s.heapMax / 1048576.0, 0));
    }

    @Override
    public String badge(Snapshot s) {
        return s.ready ? Fmt.gb(s.heapUsed) + " / " + Fmt.dec(s.heapMax / 1073741824.0, 0) + " GB" : "...";
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.memory.subtitle");
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(s, width);
        int h = Tab.TILE_H + 8 + 14 + GRAPH_H + 10;
        h += SECTION_H + 4 + Math.max(1, gcCells.length) * GC_ROW + 10;
        h += SECTION_H + 4 + TOGGLE_ROW + (jfrNote.isEmpty() ? 0 : noteHeight(jfrNote) + 4) + s.alloc.length * ALLOC_ROW + 10;
        h += noteHeight(honest) + 4;
        h += perModHeight(s, width);
        return h;
    }

    private int toggleY(int y0) {
        return y0 + Tab.TILE_H + 8 + 14 + GRAPH_H + 10 + SECTION_H + 4 + Math.max(1, gcCells.length) * GC_ROW + 10 + SECTION_H + 4;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(s, x1 - x0);
        Look.Theme t = t();
        int y = y0;
        String[] labels = { Tr.get("comfysmonitor.memory.used"), Tr.get("comfysmonitor.memory.alloc"), Tr.get("comfysmonitor.memory.gc_count"),
                Tr.get("comfysmonitor.memory.longest") };
        float ram = s.heapMax > 0 ? (float) s.heapUsed / s.heapMax : 0;
        int[] colors = { t.text, Look.quality(s.allocMBs, 300, 800, false), Look.quality(s.gcCount60, 30, 90, false),
                Look.quality(s.gcMax60, 20, 50, false) };
        for (int i = 0; i < 4; i++) {
            int tx = tileX(x0, x1, 4, i);
            tile(tx, y, tx + tileW(x0, x1, 4), labels[i], tileValue[i], colors[i], tileSub[i], i == 0 ? ram : -1,
                    ram > 0.85f ? t.danger : ram > 0.7f ? t.warn : t.accent);
        }
        y += Tab.TILE_H + 8;
        // ---- La gráfica de la RAM usada (último minuto). La escala es el máximo que Java puede usar
        if (visible(y, 14 + GRAPH_H)) {
            Look.heading(g(), font(), Tr.get(s.session ? "comfysmonitor.memory.graph_session" : "comfysmonitor.memory.graph"), x0 + 2, y + 2, 1.0f, t.header);
            Look.textRight(g(), font(), graphNote, x1 - 2, y + 2, t.subtext);
            int gy = y + 14;
            g().fill(x0, gy, x1, gy + GRAPH_H, t.barLine);
            g().fill(x0 + 1, gy + 1, x1 - 1, gy + GRAPH_H - 1, t.graphBg);
            float[] history = s.heapHistory;
            int w = x1 - x0 - 2;
            int h = GRAPH_H - 2;
            float maxMb = Math.max(1.0f, s.heapMax / 1048576.0f);
            int n = history.length;
            if (n > 1) {
                // (240 puntos repartidos por el ancho: cada columna toma el punto que le cae; las columnas seguidas con la misma altura se
                // dibujan juntas, en un solo rectángulo)
                int color = Look.withAlpha(t.accent, 0.6f);
                int runStart = 0;
                int runBar = -1;
                for (int c = 0; c <= w; c++) {
                    int bar = -1;
                    if (c < w) {
                        int idx = (int) ((long) c * (n - 1) / Math.max(1, w - 1));
                        bar = Math.max(1, Math.min(h, Math.round(h * history[idx] / maxMb)));
                    }
                    if (bar != runBar) {
                        if (runBar > 0) {
                            g().fill(x0 + 1 + runStart, gy + 1 + h - runBar, x0 + 1 + c, gy + 1 + h, color);
                        }
                        runStart = c;
                        runBar = bar;
                    }
                }
            }
        }
        y += 14 + GRAPH_H + 10;
        // ---- Pausas del recolector
        section(Tr.get("comfysmonitor.memory.pauses"), Tr.get("comfysmonitor.memory.pauses_note"), x0, y, x1);
        y += SECTION_H + 4;
        if (gcCells.length == 0) {
            if (visible(y, GC_ROW)) {
                g().drawString(font(), Tr.get("comfysmonitor.memory.no_pauses"), x0 + 6, y + 2, t.subtext, false);
            }
            y += GC_ROW;
        }
        for (String[] row : gcCells) {
            if (visible(y, GC_ROW)) {
                g().drawString(font(), row[0], x0 + 6, y + 2, t.subtext, false);
                Look.textRight(g(), font(), row[1], x0 + 120, y + 2, t.text);
                g().drawString(font(), Look.fit(font(), row[2], x1 - x0 - 134), x0 + 128, y + 2, t.subtext, false);
            }
            y += GC_ROW;
        }
        y += 10;
        // ---- Quién crea más basura (JFR)
        section(Tr.get("comfysmonitor.memory.by_mod"), Tr.get("comfysmonitor.memory.by_mod_note"), x0, y, x1);
        y += SECTION_H + 4;
        if (s.session && visible(y, TOGGLE_ROW)) {
            // (sesión guardada: no hay interruptor, solo si JFR estaba encendido)
            g().drawString(font(), Tr.get("comfysmonitor.memory.jfr_toggle"), x0 + 6, y + 3, t.text, false);
            g().drawString(font(), Tr.get("comfysmonitor.memory.jfr_status." + s.jfrStatus), x0 + 6, y + 13, t.subtext, false);
        } else if (visible(y, TOGGLE_ROW)) {
            boolean on = Config.JFR_ALLOCATION.get();
            int tx = x1 - 6 - Look.TOGGLE_W;
            boolean inside = over(x0, y, x1, y + TOGGLE_ROW - 2);
            rowHover("jfr-toggle", inside, x0, y, x1, TOGGLE_ROW - 2);
            float knob = ui.animate("jfr-knob", on);
            Look.toggle(g(), tx, y + 4, knob, true, ui.hover("jfr-knob-hover", inside));
            g().drawString(font(), Tr.get("comfysmonitor.memory.jfr_toggle"), x0 + 6, y + 3, t.text, false);
            g().drawString(font(), Look.fit(font(), Tr.get("comfysmonitor.memory.jfr_status." + s.jfrStatus), tx - x0 - 14), x0 + 6, y + 13, t.subtext,
                    false);
            if (inside) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.configuration.jfrAllocation.tooltip"), 220));
            }
        }
        y += TOGGLE_ROW;
        if (!jfrNote.isEmpty()) {
            note(jfrNote, x0, y, x1, "unavailable".equals(s.jfrStatus));
            y += noteHeight(jfrNote) + 4;
        }
        float maxAlloc = s.alloc.length > 0 ? Math.max(0.1f, s.alloc[0].mbs()) : 1;
        for (int i = 0; i < s.alloc.length; i++) {
            if (visible(y, ALLOC_ROW)) {
                Snapshot.AllocRow a = s.alloc[i];
                int mx = x1 - 130;
                g().drawString(font(), Look.fit(font(), a.index() < com.comfyghoster.comfysmonitor.core.ModResolver.FIRST_MOD ? MonitorScreen.modName(a.index()) : a.name(), mx - x0 - 12), x0 + 6, y + 3, t.text, false);
                Look.meter(g(), mx, y + 5, 70, 4, a.mbs() / maxAlloc, i == 0 ? t.danger : t.warn);
                Look.textRight(g(), font(), allocValue[i], x1 - 6, y + 3, t.text);
            }
            y += ALLOC_ROW;
        }
        y += 10;
        note(honest, x0, y, x1, false);
        y += noteHeight(honest) + 4;
        renderPerMod(s, x0, y, x1);
    }

    @Override
    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        if (s.session) {
            return false;
        }
        // El botón "Analizar" de la memoria por mod (al final de todo)
        int py = y0 + height(s, x1 - x0) - perModHeight(s, x1 - x0) + 4 + SECTION_H;
        if (mouseY >= py && mouseY < py + 16 && mouseX >= x0 + 4 && mouseX < x0 + 4 + PER_MOD_BTN && !ClassHistogram.busy) {
            ui.press("mem-permod");
            ui.confirm(Tr.get("comfysmonitor.memory.permod_confirm_title"), Tr.get("comfysmonitor.memory.permod_confirm"), "comfysmonitor.memory.permod_yes",
                    ClassHistogram::runAsync);
            return true;
        }
        int y = toggleY(y0);
        if (mouseY >= y && mouseY < y + TOGGLE_ROW - 2) {
            boolean on = !Config.JFR_ALLOCATION.get();
            MonitorEvents.setJfr(on);
            ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), on ? 1.25f : 0.85f, 0.5f);
            return true;
        }
        return false;
    }

    // ---- MEMORIA POR MOD (aproximada): se pide con un botón (el juego se para un momento) y se calcula en un hilo aparte
    private static final int PER_MOD_BTN = 150;
    private static final int PER_MOD_ROW = 22;
    private ClassHistogram.Result perModFor;
    private int perModWidth = -1;
    private List<FormattedCharSequence> perModNote = List.of();
    private String[] perModValue = new String[0];

    private void preparePerMod(int width) {
        ClassHistogram.Result r = ClassHistogram.result;
        if (r == perModFor && width == perModWidth) {
            return;
        }
        perModFor = r;
        perModWidth = width;
        String text = r == null ? Tr.get("comfysmonitor.memory.permod_intro")
                : r.error() != null ? Tr.fmt("comfysmonitor.memory.permod_error", r.error())
                        : Tr.fmt("comfysmonitor.memory.permod_done", Fmt.dec(r.totalBytes() / 1048576.0, 0), Fmt.dec(r.tookMs(), 0));
        perModNote = font().split(Component.literal(text), width - 14);
        perModValue = new String[r == null ? 0 : r.mods().size()];
        for (int i = 0; i < perModValue.length; i++) {
            ClassHistogram.ModMemory m = r.mods().get(i);
            perModValue[i] = Fmt.dec(m.bytes() / 1048576.0, 1) + " MB · " + Fmt.dec(m.instances(), 0);
        }
    }

    private int perModHeight(Snapshot s, int width) {
        if (s.session) {
            return 0;
        }
        preparePerMod(width);
        return 4 + SECTION_H + 20 + noteHeight(perModNote) + 4 + perModValue.length * PER_MOD_ROW + 6;
    }

    private void renderPerMod(Snapshot s, int x0, int y, int x1) {
        if (s.session) {
            return;
        }
        preparePerMod(x1 - x0);
        Look.Theme t = t();
        y += 4;
        section(Tr.get("comfysmonitor.memory.permod"), Tr.get("comfysmonitor.memory.permod_note"), x0, y, x1);
        y += SECTION_H;
        boolean busy = ClassHistogram.busy;
        if (visible(y, 16)) {
            boolean over = over(x0 + 4, y, x0 + 4 + PER_MOD_BTN, y + 16);
            Look.button(g(), x0 + 4, y, PER_MOD_BTN, 16, ui.hover("mem-permod", over && !busy), ui.pressed("mem-permod"), true, !busy);
            String label = Tr.get(busy ? "comfysmonitor.memory.permod_busy" : "comfysmonitor.memory.permod_button");
            g().drawString(font(), Look.fit(font(), label, PER_MOD_BTN - 8), x0 + 4 + (PER_MOD_BTN - Math.min(PER_MOD_BTN - 8, font().width(label))) / 2, y + 6,
                    busy ? t.disabled : 0xFFFFFFFF, false);
            if (over) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.memory.permod_confirm"), 240));
            }
        }
        y += 20;
        note(perModNote, x0, y, x1, ClassHistogram.result == null);
        y += noteHeight(perModNote) + 4;
        ClassHistogram.Result r = perModFor;
        if (r == null || r.mods().isEmpty()) {
            return;
        }
        long max = Math.max(1, r.mods().get(0).bytes());
        for (int i = 0; i < perModValue.length; i++) {
            if (visible(y, PER_MOD_ROW)) {
                ClassHistogram.ModMemory m = r.mods().get(i);
                if (i % 2 == 0) {
                    g().fill(x0 + 2, y, x1 - 2, y + PER_MOD_ROW, t.bar);
                }
                int mx = x1 - 170;
                g().drawString(font(), Look.fit(font(), m.name(), mx - x0 - 12), x0 + 6, y + 2, t.text, false);
                Look.meter(g(), mx, y + 4, 60, 4, m.bytes() / (float) max, i == 0 ? t.danger : t.warn);
                Look.textRight(g(), font(), perModValue[i], x1 - 6, y + 2, t.text);
                g().drawString(font(), Look.fit(font(), m.topClasses(), x1 - x0 - 16), x0 + 10, y + 12, t.subtext, false);
            }
            y += PER_MOD_ROW;
        }
    }

    // (pruebas) lanza el análisis sin preguntar
    public void devRunPerMod() {
        ClassHistogram.runAsync();
    }
}
