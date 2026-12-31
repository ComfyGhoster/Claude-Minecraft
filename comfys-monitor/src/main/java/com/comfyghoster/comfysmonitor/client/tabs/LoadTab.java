package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.List;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.Snapshot;
import com.comfyghoster.comfysmonitor.core.StartupProfiler;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña CARGA: cuánto tarda el juego en arrancar (por fases), cuánto tarda cada mod en prepararse y en qué mods se ha visto trabajar
// mientras cargaba, más lo que tarda la última recarga de recursos y la última entrada a un mundo. Lo mide StartupProfiler durante la
// carga; aquí solo se dibuja
public class LoadTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.HOPPER);
    private static final int ROW_H = 13;
    private static final int MAX_ROWS = 30;

    private StartupProfiler.Profile cachedFor;
    private int cachedWidth = -1;
    private List<FormattedCharSequence> intro = List.of();
    private String[] tiles = new String[8];
    // (sitio para el nombre de la fase y lo que tardó; detrás va la barra)
    private static final int PHASE_W = 216;
    private String[] phaseText = new String[0];
    private float[] phaseFraction = new float[0];
    private String[][] rows = new String[0][];
    private float maxRow = 1;
    private float[] rowValue = new float[0];
    private String[] headers = new String[4];

    public LoadTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "load";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    @Override
    public String badge(Snapshot s) {
        StartupProfiler.Profile p = StartupProfiler.profile;
        return p == null ? Tr.get("comfysmonitor.load.badge_none") : Tr.fmt("comfysmonitor.load.badge", Fmt.dec(p.totalMs() / 1000.0, 0));
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.load.subtitle");
    }

    private static String seconds(long ms) {
        return ms < 0 ? "-" : Fmt.dec(ms / 1000.0, ms < 10_000 ? 1 : 0) + " s";
    }

    private void prepare(int width) {
        StartupProfiler.Profile p = StartupProfiler.profile;
        if (p == cachedFor && width == cachedWidth) {
            return;
        }
        cachedFor = p;
        cachedWidth = width;
        intro = font().split(Component.translatable(p != null && !p.current() ? "comfysmonitor.load.intro_previous" : "comfysmonitor.load.intro"),
                width - 14);
        headers = new String[] { Tr.get("comfysmonitor.load.col_mod"), Tr.get("comfysmonitor.load.col_setup"), Tr.get("comfysmonitor.load.col_seen"),
                Tr.get("comfysmonitor.load.col_total") };
        if (p == null) {
            tiles = new String[] { "-", "", "-", "", "-", "", "-", "" };
            phaseText = new String[0];
            rows = new String[0][];
            return;
        }
        tiles = new String[] { seconds(p.totalMs()), Tr.get("comfysmonitor.load.tile_total_sub"), seconds(p.reloadMs()),
                Tr.get("comfysmonitor.load.tile_reload_sub"), seconds(p.joinMs()), Tr.get("comfysmonitor.load.tile_join_sub"), Fmt.dec(p.samples(), 0),
                Tr.get("comfysmonitor.load.tile_samples_sub") };
        long total = Math.max(1, p.totalMs());
        phaseText = new String[p.phases().size()];
        phaseFraction = new float[p.phases().size()];
        for (int i = 0; i < phaseText.length; i++) {
            StartupProfiler.Phase ph = p.phases().get(i);
            phaseText[i] = Tr.fmt("comfysmonitor.load.phase." + ph.key(), seconds(ph.ms()));
            phaseFraction[i] = ph.ms() / (float) total;
        }
        int n = Math.min(MAX_ROWS, p.mods().size());
        rows = new String[n][];
        rowValue = new float[n];
        maxRow = 1;
        for (int i = 0; i < n; i++) {
            StartupProfiler.ModLoad m = p.mods().get(i);
            float sum = m.setupMs() + m.sampledMs();
            rows[i] = new String[] { m.name(), m.setupMs() < 1 ? "-" : Fmt.dec(m.setupMs(), 0) + " ms", m.sampledMs() < 1 ? "-" : seconds((long) m.sampledMs()),
                    seconds((long) sum) };
            rowValue[i] = sum;
            maxRow = Math.max(maxRow, sum);
        }
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(width);
        return noteHeight(intro) + 6 + TILE_H + 8 + SECTION_H + phaseText.length * 14 + 8 + SECTION_H + ROW_H + Math.max(1, rows.length) * ROW_H + 8;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(x1 - x0);
        Look.Theme t = t();
        note(intro, x0, y0, x1, false);
        int y = y0 + noteHeight(intro) + 6;
        String[] labels = { Tr.get("comfysmonitor.load.tile_total"), Tr.get("comfysmonitor.load.tile_reload"), Tr.get("comfysmonitor.load.tile_join"),
                Tr.get("comfysmonitor.load.tile_samples") };
        for (int i = 0; i < 4; i++) {
            int tx = tileX(x0, x1, 4, i);
            tile(tx, y, tx + tileW(x0, x1, 4), labels[i], tiles[i * 2], t.text, tiles[i * 2 + 1], -1, 0);
        }
        y += TILE_H + 8;
        // Las fases: una barra cada una (su parte del total)
        section(Tr.get("comfysmonitor.load.phases"), null, x0, y, x1);
        y += SECTION_H;
        for (int i = 0; i < phaseText.length; i++) {
            if (visible(y, 14)) {
                g().drawString(font(), Look.fit(font(), phaseText[i], PHASE_W - 8), x0 + 6, y + 2, t.text, false);
                int bx = x0 + 6 + PHASE_W;
                Look.meter(g(), bx, y + 4, x1 - bx - 8, 5, phaseFraction[i], t.accent);
            }
            y += 14;
        }
        y += 8;
        // Los mods
        section(Tr.get("comfysmonitor.load.mods"), Tr.get("comfysmonitor.load.mods_note"), x0, y, x1);
        y += SECTION_H;
        int[] right = { 0, x1 - 150, x1 - 80, x1 - 6 };
        if (visible(y, ROW_H)) {
            g().drawString(font(), headers[0], x0 + 6, y + 2, t.subtext, false);
            for (int c = 1; c < 4; c++) {
                Look.textRight(g(), font(), headers[c], right[c], y + 2, t.subtext);
            }
            if (over(x0, y, x1, y + ROW_H)) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.load.cols_tooltip"), 240));
            }
        }
        y += ROW_H;
        if (rows.length == 0 && visible(y, ROW_H)) {
            g().drawString(font(), Tr.get("comfysmonitor.load.empty"), x0 + 6, y + 2, t.subtext, false);
        }
        for (int i = 0; i < rows.length; i++) {
            if (visible(y, ROW_H)) {
                if (i % 2 == 0) {
                    g().fill(x0 + 2, y, x1 - 2, y + ROW_H, t.bar);
                }
                int nameRoom = right[1] - 60 - x0 - 12;
                g().drawString(font(), Look.fit(font(), rows[i][0], nameRoom), x0 + 6, y + 2, t.text, false);
                Look.meter(g(), right[1] - 56, y + 5, 40, 3, rowValue[i] / maxRow, t.warn);
                for (int c = 1; c < 4; c++) {
                    Look.textRight(g(), font(), rows[i][c], right[c], y + 2, c == 3 ? t.text : t.header);
                }
            }
            y += ROW_H;
        }
    }
}
