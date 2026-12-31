package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.List;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.GpuTimer;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña GRÁFICA: cuánto tarda cada FASE del dibujo en la tarjeta gráfica (verde) y en el procesador (gris), con una frase sencilla
// que explica qué es cada fase. La gráfica NO se puede medir por mod (no sabe de mods): los mods que dibujan en una fase salen en esa
// fase (por ejemplo, un mod de shaders o de sombras sale en "post-proceso" o en "terreno")
public class GpuTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.PAINTING);
    private static final int PHASE_H = 28;
    // (las claves de texto de cada fase, preparadas una vez)
    private static final String[] PHASE_KEYS = new String[GpuTimer.PHASES + 1];
    private static final String[] INFO_KEYS = new String[GpuTimer.PHASES + 1];
    private static final String[] TIP_KEYS = new String[GpuTimer.PHASES + 1];
    private static final String[] HOVER_KEYS = new String[GpuTimer.PHASES + 1];

    static {
        for (int i = 0; i <= GpuTimer.PHASES; i++) {
            String id = "comfysmonitor.gpu.phase." + (i < GpuTimer.PHASES ? GpuTimer.PHASE_IDS[i] : "client_ticks");
            PHASE_KEYS[i] = id;
            INFO_KEYS[i] = id + ".info";
            TIP_KEYS[i] = id + ".tooltip";
            HOVER_KEYS[i] = "row-static:phase:" + i;
        }
    }

    private Snapshot cachedFor;
    private int cachedWidth = -1;
    private String[] tileValue = new String[4];
    private String[] tileSub = new String[4];
    private String[] gpuText = new String[GpuTimer.PHASES + 1];
    private String[] cpuText = new String[GpuTimer.PHASES + 1];
    private List<FormattedCharSequence> verdict = List.of();
    private List<FormattedCharSequence> honest = List.of();
    private float maxPhase = 1;

    public GpuTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "gpu";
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
        tileValue[0] = Fmt.ms(s.avgMs);
        tileSub[0] = Tr.fmt("comfysmonitor.gpu.frame_sub", Fmt.dec(s.fps, 0));
        tileValue[1] = s.gpuOk ? Fmt.ms(s.gpuFrameMs) : "-";
        tileSub[1] = Tr.get(s.gpuOk ? "comfysmonitor.gpu.gpu_sub" : "comfysmonitor.gpu.status." + s.gpuStatus);
        tileValue[2] = Fmt.ms(s.cpuFrameMs);
        tileSub[2] = Tr.get("comfysmonitor.gpu.cpu_sub");
        tileValue[3] = Fmt.pct(s.waitPct10);
        tileSub[3] = Tr.get("comfysmonitor.gpu.wait_sub");
        maxPhase = 1;
        for (int i = 0; i < GpuTimer.PHASES; i++) {
            maxPhase = Math.max(maxPhase, Math.max(s.gpuOk ? s.gpuPhase[i] : 0, s.cpuPhase[i]));
            gpuText[i] = s.gpuOk ? Fmt.dec(s.gpuPhase[i], 2) + " ms" : "-";
            cpuText[i] = Fmt.dec(s.cpuPhase[i], 2) + " ms";
        }
        maxPhase = Math.max(maxPhase, s.cpuTickMs);
        gpuText[GpuTimer.PHASES] = "-";
        cpuText[GpuTimer.PHASES] = Fmt.dec(s.cpuTickMs, 2) + " ms";
        // Quién manda: la gráfica o el procesador
        String key;
        if (!s.gpuOk) {
            key = "comfysmonitor.gpu.verdict_unknown";
        } else if (s.gpuFrameMs >= s.avgMs * 0.85f || s.waitPct10 >= 35) {
            key = "comfysmonitor.gpu.verdict_gpu";
        } else {
            key = "comfysmonitor.gpu.verdict_cpu";
        }
        verdict = font().split(Component.translatable(key, Fmt.smart(s.gpuFrameMs), Fmt.smart(s.avgMs), Fmt.smart(s.cpuFrameMs)), width - 14);
        honest = font().split(Component.translatable("comfysmonitor.gpu.honest"), width - 14);
    }

    @Override
    public String badge(Snapshot s) {
        return s.gpuOk ? "GPU " + Fmt.ms(s.gpuFrameMs) : Tr.get("comfysmonitor.gpu.badge_none");
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.gpu.subtitle");
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(s, width);
        return Tab.TILE_H + 8 + noteHeight(verdict) + 6 + 14 + (GpuTimer.PHASES + 1) * PHASE_H + 8 + noteHeight(honest) + 4;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(s, x1 - x0);
        Look.Theme t = t();
        int y = y0;
        String[] labels = { Tr.get("comfysmonitor.gpu.frame"), Tr.get("comfysmonitor.gpu.gpu"), Tr.get("comfysmonitor.gpu.cpu"),
                Tr.get("comfysmonitor.gpu.wait") };
        int[] colors = { Look.quality(s.avgMs, 17, 34, false), s.gpuOk ? Look.quality(s.gpuFrameMs, 14, 30, false) : t.subtext,
                Look.quality(s.cpuFrameMs, 12, 25, false), t.text };
        for (int i = 0; i < 4; i++) {
            int tx = tileX(x0, x1, 4, i);
            tile(tx, y, tx + tileW(x0, x1, 4), labels[i], tileValue[i], colors[i], tileSub[i], -1, 0);
        }
        y += Tab.TILE_H + 8;
        note(verdict, x0, y, x1, false);
        y += noteHeight(verdict) + 6;
        // Leyenda
        if (visible(y, 14)) {
            Look.heading(g(), font(), Tr.get("comfysmonitor.gpu.phases"), x0 + 2, y + 2, 1.0f, t.header);
            String cpu = Tr.get("comfysmonitor.gpu.legend_cpu");
            String gpu = Tr.get("comfysmonitor.gpu.legend_gpu");
            int lx = x1 - 2 - font().width(cpu);
            g().drawString(font(), cpu, lx, y + 2, t.subtext, false);
            g().fill(lx - 9, y + 3, lx - 3, y + 9, t.cpuBar);
            lx -= 14 + font().width(gpu);
            g().drawString(font(), gpu, lx, y + 2, t.subtext, false);
            g().fill(lx - 9, y + 3, lx - 3, y + 9, t.accent);
        }
        y += 14;
        int barW = 90;
        int valueW = 48;
        for (int i = 0; i <= GpuTimer.PHASES; i++) {
            if (visible(y, PHASE_H)) {
                String id = PHASE_KEYS[i];
                boolean inside = over(x0, y, x1, y + PHASE_H - 2);
                rowHover(HOVER_KEYS[i], inside, x0, y, x1, PHASE_H - 2);
                if (!inside) {
                    g().fill(x0 + 4, y + PHASE_H - 2, x1 - 4, y + PHASE_H - 1, t.separator);
                }
                int room = x1 - x0 - barW - valueW - 24;
                g().drawString(font(), Look.fit(font(), Tr.get(id), room), x0 + 6, y + 4, t.text, false);
                g().drawString(font(), Look.fit(font(), Tr.get(INFO_KEYS[i]), room), x0 + 6, y + 15, t.subtext, false);
                int bx = x1 - barW - valueW - 8;
                float gpuMs = i < GpuTimer.PHASES && s.gpuOk ? s.gpuPhase[i] : 0;
                float cpuMs = i < GpuTimer.PHASES ? s.cpuPhase[i] : s.cpuTickMs;
                Look.meter(g(), bx, y + 6, barW, 4, gpuMs / maxPhase, t.accent);
                Look.meter(g(), bx, y + 16, barW, 4, cpuMs / maxPhase, t.cpuBar);
                Look.textRight(g(), font(), gpuText[i], x1 - 6, y + 4, t.accentText);
                Look.textRight(g(), font(), cpuText[i], x1 - 6, y + 15, t.subtext);
                if (inside) {
                    ui.tooltip(font().split(Component.translatable(TIP_KEYS[i]), 230));
                }
            }
            y += PHASE_H;
        }
        y += 8;
        note(honest, x0, y, x1, false);
    }
}
