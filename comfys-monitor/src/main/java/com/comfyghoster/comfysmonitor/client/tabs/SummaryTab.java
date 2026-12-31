package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.List;

import com.comfyghoster.comfysmonitor.client.FrameGraph;
import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.Snapshot;
import com.comfyghoster.comfysmonitor.core.Snapshot.ModRow;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña RESUMEN: lo importante de un vistazo. FPS y 1 % bajo en grande, la gráfica de los fotogramas de los últimos 10 s (tirones en
// rojo), CPU, RAM y gráfica, el VEREDICTO ("Lo que más frena tu juego ahora: ...") y los 5 más sospechosos (uso de CPU + tirones)
public class SummaryTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.CLOCK);
    private static final int GRAPH_H = 56;
    private static final int CULPRIT_H = 24;
    private static final int THREAD_H = 12;
    // La sección del servidor: título (14) + tarjeta TPS y gráfica de ticks (TILE_H) + hueco (10)
    private static final int SERVER_H = 14 + Tab.TILE_H + 10;
    private static final String[] TILE_LABELS = { "comfysmonitor.summary.fps", "comfysmonitor.summary.low", "comfysmonitor.summary.cpu",
            "comfysmonitor.summary.ram", "comfysmonitor.summary.gpu" };
    private static final String[] CULPRIT_KEYS = { "culprit:0", "culprit:1", "culprit:2", "culprit:3", "culprit:4" };

    // Textos preparados para el resumen actual
    private Snapshot cachedFor;
    private int cachedWidth = -1;
    private String badge = "";
    private String subtitle = "";
    private String[] tileValue = new String[5];
    private String[] tileSub = new String[5];
    private String verdictTitle = "";
    private List<FormattedCharSequence> verdictHint = List.of();
    private String[] culpritDetail = new String[0];
    private String[] threadValue = new String[0];
    private String tpsValue = "";
    private String tpsSub = "";
    private String tpsLabel = "";
    private String serverNote = "";
    // (sesión que se cortó de golpe: un aviso arriba del todo con el informe de error)
    private List<FormattedCharSequence> crashNote = List.of();

    public SummaryTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "summary";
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
        badge = s.ready ? Tr.fmt("comfysmonitor.summary.badge", Fmt.dec(s.fps, 0)) : "...";
        subtitle = Tr.get("comfysmonitor.summary.subtitle");
        tileValue[0] = Fmt.dec(s.fps, 0);
        tileSub[0] = Tr.fmt("comfysmonitor.summary.median", Fmt.dec(s.medianMs, 0) + " ms");
        tileValue[1] = Fmt.dec(s.low1, 0);
        tileSub[1] = Tr.fmt("comfysmonitor.summary.worst", Fmt.dec(s.worstMs, 0) + " ms");
        tileValue[2] = s.processCpu < 0 ? "?" : Fmt.dec(s.processCpu, 0) + " %";
        tileSub[2] = Tr.fmt("comfysmonitor.summary.cores", s.cores);
        tileValue[3] = Fmt.gb(s.heapUsed) + " GB";
        tileSub[3] = Tr.fmt("comfysmonitor.summary.of_gb", Fmt.dec(s.heapMax / 1073741824.0, 0));
        tileValue[4] = s.gpuOk ? Fmt.ms(s.gpuFrameMs) : "-";
        tileSub[4] = Tr.get(s.gpuOk ? "comfysmonitor.summary.per_frame" : "comfysmonitor.summary.no_gpu");
        verdictTitle = verdictTitle(s);
        verdictHint = font().split(Component.literal(verdictHint(s)), width - 18);
        culpritDetail = new String[s.culprits.length];
        for (int i = 0; i < s.culprits.length; i++) {
            ModRow m = s.culprits[i];
            culpritDetail[i] = Tr.fmt("comfysmonitor.summary.culprit_detail", Fmt.pct(m.render10), Fmt.pct(m.server10), m.stutterTop,
                    Fmt.dec(m.stutterMs, 0));
        }
        // TPS: 20 = el mundo va a su velocidad normal
        if (s.session && s.interrupted) {
            String text = Tr.fmt("comfysmonitor.summary.crash_note", s.endReason)
                    + (s.crashFile != null ? " " + Tr.fmt("comfysmonitor.summary.crash_file", s.crashFile, s.crashDesc == null ? "?" : s.crashDesc)
                            : " " + Tr.get("comfysmonitor.summary.crash_none"));
            crashNote = wrap(text, width - 18);
        } else {
            crashNote = List.of();
        }
        tpsLabel = Tr.get(s.tpsEstimated ? "comfysmonitor.summary.tps_est" : "comfysmonitor.summary.tps");
        tpsValue = s.tpsKnown ? Fmt.dec(s.tps, 1) : "-";
        tpsSub = s.tpsPaused ? Tr.get("comfysmonitor.summary.tps_paused") : s.server && s.tpsKnown ? Tr.fmt("comfysmonitor.summary.mspt", Fmt.dec(s.msptAvg, 1))
                : Tr.get(s.tpsEstimated ? "comfysmonitor.summary.tps_est_sub" : "comfysmonitor.summary.tps_none");
        serverNote = s.session
                ? Tr.fmt("comfysmonitor.summary.tps_session_note", Fmt.dec(s.tpsMin, 1), s.tpsBelow15S)
                : s.server ? Tr.fmt("comfysmonitor.summary.tps_live_note", Fmt.dec(s.tpsMin, 1), Fmt.dec(s.msptMax, 0))
                        : Tr.get("comfysmonitor.summary.tps_remote_note");
        threadValue = new String[Math.min(6, s.threads.length)];
        for (int i = 0; i < threadValue.length; i++) {
            threadValue[i] = Fmt.pct(s.threads[i].cpuPct());
        }
    }

    static String verdictTitle(Snapshot s) {
        String key = "comfysmonitor.verdict." + s.verdict.name().toLowerCase(java.util.Locale.ROOT);
        String mod = s.verdictMod.isEmpty() ? Tr.get("comfysmonitor.verdict.some_mod") : s.verdictMod;
        return Tr.fmt(key, mod, Fmt.smart(s.verdictValue));
    }

    static String verdictHint(Snapshot s) {
        String base = "comfysmonitor.verdict." + s.verdict.name().toLowerCase(java.util.Locale.ROOT) + ".hint";
        // (en una sesión guardada, algunos textos hablan de "la sesión" en vez de "los últimos 10 s")
        String key = s.session && net.minecraft.client.resources.language.I18n.exists(base + "_session") ? base + "_session" : base;
        String mod = s.verdictMod.isEmpty() ? Tr.get("comfysmonitor.verdict.some_mod") : s.verdictMod;
        return switch (s.verdict) {
            case GPU -> Tr.fmt(key, Fmt.smart(s.gpuFrameMs), Fmt.smart(s.waitPct10));
            // (servidor propio: TPS, lo que tarda cada tick y quién pesa; servidor ajeno: solo el TPS estimado)
            case SERVER -> s.server ? Tr.fmt(key, Fmt.dec(s.tps, 1), Fmt.smart(s.msptAvg), mod)
                    : Tr.fmt("comfysmonitor.verdict.server.hint_remote", Fmt.dec(s.tps, 1));
            case MEMORY -> Tr.fmt(key, Fmt.smart(s.verdictValue), mod);
            case CPU -> Tr.fmt(key, mod, Fmt.smart(s.avgMs));
            case LIMIT -> Tr.fmt(key, Fmt.dec(s.verdictValue, 0));
            case STUTTERS -> Tr.fmt(key, mod, (int) s.verdictValue);
            default -> Tr.get(key);
        };
    }

    @Override
    public String badge(Snapshot s) {
        if (cachedFor != s) {
            badge = s.ready ? Tr.fmt("comfysmonitor.summary.badge", Fmt.dec(s.fps, 0)) : "...";
        }
        return badge;
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get(s.session ? "comfysmonitor.summary.subtitle_session" : "comfysmonitor.summary.subtitle");
    }

    private int crashHeight() {
        return crashNote.isEmpty() ? 0 : noteHeight(crashNote) + 4;
    }

    // (solo si hay servidor: en el menú no hay nada que enseñar)
    private static int serverHeight(Snapshot s) {
        return s.tpsKnown || s.server ? SERVER_H : 0;
    }

    private int verdictHeight() {
        return 8 + 10 + 12 + verdictHint.size() * 10 + 6;
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(s, width);
        int h = crashHeight() + Tab.TILE_H + 8 + 14 + GRAPH_H + 10 + serverHeight(s) + verdictHeight() + 10 + SECTION_H + 4;
        h += Math.max(1, s.culprits.length) * CULPRIT_H + 10;
        h += SECTION_H + 4 + (Math.min(6, s.threads.length) + 1) * THREAD_H + 6;
        return h;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(s, x1 - x0);
        Look.Theme t = t();
        int y = y0;
        if (!crashNote.isEmpty()) {
            note(crashNote, x0, y, x1, true);
            y += crashHeight();
        }
        // ---- Las 5 tarjetas
        float ram = s.heapMax > 0 ? (float) s.heapUsed / s.heapMax : 0;
        for (int i = 0; i < 5; i++) {
            int tx = tileX(x0, x1, 5, i);
            float meter = i == 3 ? ram : -1;
            int color = switch (i) {
                case 0 -> Look.quality(s.fps, 55, 30, true);
                case 1 -> Look.quality(s.low1, 40, 20, true);
                case 2 -> Look.quality(s.processCpu, 60, 85, false);
                case 3 -> t.text;
                default -> s.gpuOk ? Look.quality(s.gpuFrameMs, 14, 30, false) : t.subtext;
            };
            tile(tx, y, tx + tileW(x0, x1, 5), Tr.get(TILE_LABELS[i]), tileValue[i], color, tileSub[i], meter,
                    ram > 0.85f ? t.danger : ram > 0.7f ? t.warn : t.accent);
        }
        y += Tab.TILE_H + 8;
        // ---- La gráfica de fotogramas
        if (visible(y, 14 + GRAPH_H)) {
            Look.heading(g(), font(), Tr.get(s.session ? "comfysmonitor.summary.graph_session" : "comfysmonitor.summary.graph"), x0 + 2, y + 2, 1.0f, t.header);
            int lx = x1 - 2;
            String stutter = Tr.get("comfysmonitor.summary.legend_stutter");
            lx -= font().width(stutter);
            g().drawString(font(), stutter, lx, y + 2, t.subtext, false);
            g().fill(lx - 9, y + 3, lx - 3, y + 9, t.danger);
            lx -= 14;
            String slow = Tr.get("comfysmonitor.summary.legend_slow");
            lx -= font().width(slow);
            g().drawString(font(), slow, lx, y + 2, t.subtext, false);
            g().fill(lx - 9, y + 3, lx - 3, y + 9, t.warn);
            lx -= 14;
            String lines = Tr.get("comfysmonitor.summary.legend_lines");
            lx -= font().width(lines);
            g().drawString(font(), lines, lx, y + 2, t.subtext, false);
            g().fill(lx - 9, y + 6, lx - 3, y + 7, t.graphLine);
            int gy = y + 14;
            g().fill(x0, gy, x1, gy + GRAPH_H, t.barLine);
            if (s.session) {
                FrameGraph.drawTimeline(g(), x0 + 1, gy + 1, x1 - x0 - 2, GRAPH_H - 2, s.timeline, s.timelineStutter);
            } else {
                FrameGraph.draw(g(), x0 + 1, gy + 1, x1 - x0 - 2, GRAPH_H - 2, 10.0f, true, true);
            }
        }
        y += 14 + GRAPH_H + 10;
        // ---- El servidor: tarjeta TPS (y lo que tarda cada tick) y la gráfica de ticks de los últimos 10 s (o el TPS de la sesión)
        if (serverHeight(s) > 0) {
            if (visible(y, SERVER_H)) {
                String title = Tr.get(s.session ? "comfysmonitor.summary.server_session" : "comfysmonitor.summary.server");
                Look.heading(g(), font(), title, x0 + 2, y + 2, 1.0f, t.header);
                // (la nota, a la derecha, sin pisar el título)
                int noteRoom = x1 - x0 - Look.headingWidth(font(), title) - 14;
                if (noteRoom > 30) {
                    Look.textRight(g(), font(), Look.fit(font(), serverNote, noteRoom), x1 - 2, y + 2, t.subtext);
                }
                int cy = y + 14;
                // (la tarjeta, tan ancha como su texto más largo, sin pasar de un tercio)
                int cardW = Math.min((x1 - x0) / 3, Math.max(80, Math.max(font().width(tpsLabel), font().width(tpsSub)) + 12));
                tile(x0, cy, x0 + cardW, tpsLabel, tpsValue, s.tpsKnown ? Look.quality(s.tps, 19.5f, 15.0f, true) : t.subtext, tpsSub, -1, 0);
                int gx = x0 + cardW + 6;
                g().fill(gx, cy, x1, cy + Tab.TILE_H, t.barLine);
                if (s.session && s.tpsTimeline.length > 0) {
                    FrameGraph.drawTps(g(), gx + 1, cy + 1, x1 - gx - 2, Tab.TILE_H - 2, s.tpsTimeline);
                } else if (!s.session && s.server) {
                    FrameGraph.drawTicks(g(), gx + 1, cy + 1, x1 - gx - 2, Tab.TILE_H - 2, 10.0f);
                } else {
                    g().fill(gx + 1, cy + 1, x1 - 1, cy + Tab.TILE_H - 1, t.graphBg);
                    for (FormattedCharSequence line : font().split(Component.literal(Tr.get("comfysmonitor.summary.no_tick_graph")), x1 - gx - 12)) {
                        g().drawString(font(), line, gx + 6, cy + 8, t.subtext, false);
                        cy += 10;
                    }
                }
            }
            y += SERVER_H;
        }
        // ---- El veredicto
        int vh = verdictHeight();
        if (visible(y, vh)) {
            boolean bad = s.verdict != Snapshot.Verdict.SMOOTH && s.verdict != Snapshot.Verdict.LIMIT && s.verdict != Snapshot.Verdict.WAITING;
            g().fill(x0, y, x1, y + vh, bad ? t.warnSoft : t.note);
            g().fill(x0, y, x0 + 3, y + vh, bad ? t.warn : t.accent);
            g().drawString(font(), Tr.get(s.session ? "comfysmonitor.summary.verdict_label_session" : "comfysmonitor.summary.verdict_label"), x0 + 9, y + 7, t.subtext, false);
            g().drawString(font(), Component.literal(Look.fit(font(), verdictTitle, x1 - x0 - 30)).withStyle(ChatFormatting.BOLD), x0 + 9, y + 18,
                    t.text, false);
            int ly = y + 31;
            for (FormattedCharSequence line : verdictHint) {
                g().drawString(font(), line, x0 + 9, ly, t.header, false);
                ly += 10;
            }
        }
        y += vh + 10;
        // ---- Los 5 más sospechosos
        section(Tr.get("comfysmonitor.summary.culprits"), Tr.get("comfysmonitor.summary.culprits_note"), x0, y, x1);
        y += SECTION_H + 4;
        if (s.culprits.length == 0) {
            if (visible(y, CULPRIT_H)) {
                g().drawString(font(), Look.fit(font(), Tr.get("comfysmonitor.summary.no_culprits"), x1 - x0 - 12), x0 + 6, y + 8, t.subtext, false);
            }
            y += CULPRIT_H;
        } else {
            float maxScore = Math.max(0.01f, s.culprits[0].score);
            for (int i = 0; i < s.culprits.length; i++) {
                ModRow m = s.culprits[i];
                if (visible(y, CULPRIT_H)) {
                    boolean inside = over(x0, y, x1, y + CULPRIT_H - 2);
                    rowHover(CULPRIT_KEYS[i], inside, x0, y, x1, CULPRIT_H - 2);
                    // El puesto, en un cuadradito (verde el primero)
                    int bx = x0 + 4;
                    g().fill(bx, y + 4, bx + 14, y + 18, i == 0 ? t.accent : t.outline);
                    g().fill(bx + 1, y + 5, bx + 13, y + 17, i == 0 ? t.accent : t.button);
                    String rank = String.valueOf(i + 1);
                    g().drawString(font(), rank, bx + 7 - font().width(rank) / 2, y + 7, i == 0 ? 0xFFFFFFFF : t.text, false);
                    int nx = bx + 20;
                    int meterW = 70;
                    int room = x1 - nx - meterW - 12;
                    g().drawString(font(), Look.fit(font(), MonitorScreen.modName(m), room), nx, y + 3, t.text, false);
                    g().drawString(font(), Look.fit(font(), culpritDetail[i], room), nx, y + 13, t.subtext, false);
                    Look.meter(g(), x1 - meterW - 6, y + 9, meterW, 5, m.score / maxScore, i == 0 ? t.danger : t.warn);
                    if (inside) {
                        ui.tooltip(font().split(Component.translatable("comfysmonitor.summary.culprit_tooltip"), 220));
                    }
                }
                y += CULPRIT_H;
            }
        }
        y += 10;
        // ---- Hilos que más trabajan
        section(Tr.get("comfysmonitor.summary.threads"), Tr.get("comfysmonitor.summary.threads_note"), x0, y, x1);
        y += SECTION_H + 4;
        int n = Math.min(6, s.threads.length);
        for (int i = 0; i <= n; i++) {
            if (visible(y, THREAD_H)) {
                String label;
                String mod;
                float pct;
                String value;
                if (i < n) {
                    Snapshot.ThreadRow th = s.threads[i];
                    label = th.label() + (th.threads() > 1 ? " ×" + th.threads() : "");
                    mod = th.modName();
                    pct = th.cpuPct();
                    value = threadValue[i];
                } else {
                    label = Tr.get("comfysmonitor.summary.java_internal");
                    mod = "Java";
                    pct = s.javaInternalPct;
                    value = Fmt.pct(pct);
                }
                int mx = x1 - 110;
                g().drawString(font(), Look.fit(font(), label, mx - x0 - 100), x0 + 6, y + 2, t.text, false);
                g().drawString(font(), Look.fit(font(), mod, 90), mx - 94, y + 2, t.subtext, false);
                Look.meter(g(), mx, y + 4, 60, 4, pct / 100.0f, t.accent);
                Look.textRight(g(), font(), value, x1 - 4, y + 2, t.text);
            }
            y += THREAD_H;
        }
    }

    @Override
    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        int y = y0 + crashHeight() + Tab.TILE_H + 8 + 14 + GRAPH_H + 10 + serverHeight(s) + verdictHeight() + 10 + SECTION_H + 4;
        for (int i = 0; i < s.culprits.length; i++) {
            if (mouseY >= y && mouseY < y + CULPRIT_H - 2) {
                // Abre ese mod en la pestaña Mods, ya desplegado
                ui.press(CULPRIT_KEYS[i]);
                ModsTab mods = (ModsTab) ui.tab("mods");
                if (mods != null && s.culprits[i].index >= 0) {
                    mods.focus(s.culprits[i].index);
                    ui.select("mods");
                }
                return true;
            }
            y += CULPRIT_H;
        }
        return false;
    }
}
