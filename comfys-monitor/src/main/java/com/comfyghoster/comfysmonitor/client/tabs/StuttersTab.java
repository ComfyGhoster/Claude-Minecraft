package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.FrameTimer;
import com.comfyghoster.comfysmonitor.core.ModResolver;
import com.comfyghoster.comfysmonitor.core.Snapshot;
import com.comfyghoster.comfysmonitor.core.Snapshot.Stutter;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña TIRONES: los últimos 50, del más nuevo al más viejo. Cada uno: hace cuánto, cuánto duró, en qué hilo (dibujo o servidor), la
// causa ("Recolector de basura 140 ms" o "Mod X 62 % · Mod Y 21 %") y una barra con su duración
public class StuttersTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.TNT);
    private static final int ROW_H = 30;
    private static final String[] HOVER_KEYS = new String[50];

    static {
        for (int i = 0; i < HOVER_KEYS.length; i++) {
            HOVER_KEYS[i] = "row-static:stutter:" + i;
        }
    }

    private Snapshot cachedFor;
    private int cachedWidth = -1;
    private String[] causes = new String[0];
    private String[] causesFit = new String[0];
    private int causesRoom = -1;
    private String[] durations = new String[0];
    private String[] ago = new String[0];
    private long agoSecond = -1;
    private List<FormattedCharSequence> summary = List.of();
    private float maxMs;

    public StuttersTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "stutters";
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
        long second = System.currentTimeMillis() / 1000;
        if (cachedFor != s || cachedWidth != width) {
            cachedFor = s;
            cachedWidth = width;
            int n = s.stutters.length;
            causes = new String[n];
            causesRoom = -1;
            durations = new String[n];
            maxMs = 50;
            int[] counts = new int[ModResolver.MAX];
            float worst = 0;
            for (int i = 0; i < n; i++) {
                Stutter st = s.stutters[i];
                causes[i] = cause(st);
                durations[i] = Fmt.dec(st.ms(), 0) + " ms";
                maxMs = Math.max(maxMs, st.ms());
                worst = Math.max(worst, st.ms());
                int c = st.culprit();
                if (c >= 0) {
                    counts[c]++;
                }
            }
            // Resumen: cuántos, el peor y los culpables que más se repiten
            String text;
            if (n == 0) {
                text = Tr.get("comfysmonitor.stutters.none");
            } else {
                List<Integer> top = new ArrayList<>();
                for (int k = 0; k < 3; k++) {
                    int best = -1;
                    for (int m = 0; m < counts.length; m++) {
                        if (counts[m] > 0 && !top.contains(m) && (best < 0 || counts[m] > counts[best])) {
                            best = m;
                        }
                    }
                    if (best >= 0) {
                        top.add(best);
                    }
                }
                StringBuilder who = new StringBuilder();
                for (int m : top) {
                    if (who.length() > 0) {
                        who.append(", ");
                    }
                    who.append(MonitorScreen.modName(m)).append(" (").append(counts[m]).append(')');
                }
                text = Tr.fmt("comfysmonitor.stutters.summary", n, Fmt.dec(worst, 0), who.toString());
            }
            summary = font().split(Component.literal(text), width - 14);
            agoSecond = -1;
        }
        if (second != agoSecond) {
            agoSecond = second;
            long now = System.currentTimeMillis();
            ago = new String[s.stutters.length];
            for (int i = 0; i < ago.length; i++) {
                ago[i] = " · " + agoText((now - s.stutters[i].wallMs()) / 1000);
            }
        }
    }

    static String agoText(long seconds) {
        if (seconds < 60) {
            return Tr.fmt("comfysmonitor.ago.seconds", Math.max(0, seconds));
        }
        if (seconds < 3600) {
            return Tr.fmt("comfysmonitor.ago.minutes", seconds / 60);
        }
        return Tr.fmt("comfysmonitor.ago.hours", seconds / 3600);
    }

    static String cause(Stutter st) {
        if (st.cause() == Stutter.CAUSE_GC) {
            return Tr.fmt("comfysmonitor.stutters.cause_gc", Fmt.dec(st.gcMs(), 0));
        }
        if (st.cause() == Stutter.CAUSE_NO_SAMPLES) {
            return Tr.get("comfysmonitor.stutters.cause_none");
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < st.mods().length && i < 3; i++) {
            if (st.pct()[i] < 5 && i > 0) {
                break;
            }
            if (i > 0) {
                b.append(" · ");
            }
            b.append(MonitorScreen.stutterModName(st, i)).append(' ').append(Fmt.dec(st.pct()[i], 0)).append(" %");
        }
        return b.toString();
    }

    @Override
    public String badge(Snapshot s) {
        return Tr.fmt("comfysmonitor.stutters.badge", s.stutters.length);
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.stutters.subtitle");
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(s, width);
        return noteHeight(summary) + 6 + s.stutters.length * ROW_H + 4;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(s, x1 - x0);
        Look.Theme t = t();
        note(summary, x0, y0, x1, false);
        int y = y0 + noteHeight(summary) + 6;
        for (int i = 0; i < s.stutters.length; i++) {
            if (visible(y, ROW_H)) {
                Stutter st = s.stutters[i];
                boolean inside = over(x0, y, x1, y + ROW_H - 2);
                rowHover(i < HOVER_KEYS.length ? HOVER_KEYS[i] : "row-static", inside, x0, y, x1, ROW_H - 2);
                if (!inside) {
                    g().fill(x0 + 4, y + ROW_H - 2, x1 - 4, y + ROW_H - 1, t.separator);
                }
                // La duración, en una pastilla de color (rojo si pasa de 100 ms)
                int px = x0 + 4;
                int pw = 50;
                int pillColor = st.ms() >= 100 ? t.danger : t.warn;
                g().fill(px, y + 4, px + pw, y + 24, t.outline);
                g().fill(px + 1, y + 5, px + pw - 1, y + 23, pillColor);
                Component dur = Component.literal(durations[i]).withStyle(ChatFormatting.BOLD);
                g().drawString(font(), dur, px + (pw - font().width(dur)) / 2, y + 10, 0xFFFFFFFF, false);
                // Hilo y hace cuánto; debajo la causa
                int tx = px + pw + 8;
                int barW = 56;
                int room = x1 - tx - barW - 12;
                String thread = Tr.get(st.thread() == FrameTimer.SERVER ? "comfysmonitor.stutters.server" : "comfysmonitor.stutters.render");
                g().drawString(font(), thread, tx, y + 4, t.accentText, false);
                g().drawString(font(), ago[i], tx + font().width(thread), y + 4, t.subtext, false);
                if (causesRoom != room || causesFit.length != causes.length) {
                    // (las causas ya recortadas, preparadas una vez para este ancho)
                    causesRoom = room;
                    causesFit = new String[causes.length];
                    for (int k = 0; k < causes.length; k++) {
                        causesFit[k] = Look.fit(font(), causes[k], room);
                    }
                }
                g().drawString(font(), causesFit[i], tx, y + 15, t.text, false);
                Look.meter(g(), x1 - barW - 6, y + 12, barW, 5, st.ms() / maxMs, pillColor);
                if (inside) {
                    ui.tooltip(tooltip(st, causes[i]));
                }
            }
            y += ROW_H;
        }
    }

    private List<FormattedCharSequence> tooltip(Stutter st, String cause) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.addAll(font().split(Component.literal(cause).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), 240));
        if (st.topMethod() != null) {
            lines.addAll(font().split(Component.translatable("comfysmonitor.stutters.method", st.topMethod()).withStyle(ChatFormatting.GRAY), 240));
        }
        if (st.gcMs() > 0.5f) {
            lines.addAll(font().split(Component.translatable("comfysmonitor.stutters.with_gc", Fmt.dec(st.gcMs(), 0),
                    st.gcName() == null ? "GC" : st.gcName()).withStyle(ChatFormatting.GOLD), 240));
        }
        lines.add(Component.translatable("comfysmonitor.stutters.samples", st.samples()).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        return lines;
    }
}
