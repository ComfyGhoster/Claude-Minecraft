package com.comfyghoster.comfysmonitor.client;

import com.comfyghoster.comfysmonitor.Config;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.L;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.SessionManager;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

// El MINI PANEL (F6): pequeño y discreto, en una esquina. FPS y 1 % bajo, una gráfica de fotogramas (los tirones en rojo), la RAM, la
// CPU y la gráfica, y una línea "Último tirón: <mod> (<ms> ms)" que se desvanece a los pocos segundos.
// Se dibuja como una "capa" de la interfaz (encima de todo). Los textos se preparan una vez por resumen (no en cada fotograma)
public final class Overlay {
    private static final int W = 128;
    private static final int H = 70;
    private static Snapshot cachedFor;
    private static String fpsText = "";
    private static String lowText = "";
    private static String ramText = "";
    private static String cpuText = "";
    private static String gpuText = "";
    private static String tpsText = "";
    private static String msptText = "";
    private static int tpsColor;
    private static int fpsColor;
    private static float ramFraction;
    private static Snapshot.Stutter lastStutter;
    private static String stutterText = "";

    // Lo que tarda el mini panel en dibujarse cada fotograma (ms, media suavizada)
    public static volatile float drawMs;
    // ¿Enseñar la marca "REC" mientras graba una sesión? (opción)
    public static volatile boolean showRec = true;

    // El punto rojo que late (más fuerte y más flojo) de "REC"
    static int recDotColor(float alpha) {
        float pulse = 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() / 300.0);
        return Look.withAlpha(0xFFE0533F, pulse * alpha);
    }

    private static void drawRecMark(GuiGraphics g, Minecraft mc) {
        Font font = mc.font;
        double gui = mc.getWindow().getGuiScale();
        int px = gui >= 3 ? (int) gui - 1 : (int) Math.max(1, gui);
        float scale = (float) (px / gui);
        int sw = Math.round(mc.getWindow().getGuiScaledWidth() / scale);
        int sh = Math.round(mc.getWindow().getGuiScaledHeight() / scale);
        Config.Corner corner = Config.OVERLAY_CORNER.get();
        boolean right = corner == Config.Corner.TOP_RIGHT || corner == Config.Corner.BOTTOM_RIGHT;
        boolean bottom = corner == Config.Corner.BOTTOM_LEFT || corner == Config.Corner.BOTTOM_RIGHT;
        int w = font.width("REC") + 14;
        int x = right ? sw - w - 4 : 4;
        int y = bottom ? sh - 16 : 4;
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0f);
        g.fill(x, y, x + w, y + 12, 0x80101112);
        g.fill(x + 3, y + 4, x + 7, y + 8, recDotColor(1.0f));
        g.drawString(font, "REC", x + 10, y + 2, 0xC0F2F2F2, false);
        g.pose().popPose();
    }

    private Overlay() {
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        // (con F3 abierto tampoco: sus textos ocupan las mismas esquinas)
        if (mc.options.hideGui || mc.screen instanceof MonitorScreen || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        if (!Monitor.overlayVisible()) {
            // Sin mini panel: solo una marquita "REC" muy discreta mientras una sesión graba (se puede quitar en las opciones)
            if (showRec && SessionManager.recording()) {
                try {
                    g.drawManaged(() -> drawRecMark(g, mc));
                } catch (Throwable t) {
                    // (nunca debe romper la interfaz)
                }
            }
            return;
        }
        try {
            // (todo junto, en un solo envío a la gráfica)
            long start = System.nanoTime();
            g.drawManaged(() -> draw(g, mc));
            float ms = (System.nanoTime() - start) / 1_000_000.0f;
            drawMs = drawMs <= 0 ? ms : drawMs + (ms - drawMs) * 0.05f;
        } catch (Throwable t) {
            // (el mini panel nunca debe romper la interfaz)
        }
    }

    private static void draw(GuiGraphics g, Minecraft mc) {
        Font font = mc.font;
        Snapshot s = Monitor.snapshot;
        Look.Theme t = Look.DARK;
        Look.T = t;
        if (s != cachedFor) {
            cachedFor = s;
            prepare(s);
        }
        // Escala "nítida": cada píxel del mini panel cae en píxeles enteros de la pantalla, y no ocupa demasiado
        double gui = mc.getWindow().getGuiScale();
        int px = gui >= 3 ? (int) gui - 1 : (int) Math.max(1, gui);
        float scale = (float) (px / gui);
        int sw = Math.round(mc.getWindow().getGuiScaledWidth() / scale);
        int sh = Math.round(mc.getWindow().getGuiScaledHeight() / scale);
        Config.Corner corner = Config.OVERLAY_CORNER.get();
        int margin = 4;
        boolean right = corner == Config.Corner.TOP_RIGHT || corner == Config.Corner.BOTTOM_RIGHT;
        boolean bottom = corner == Config.Corner.BOTTOM_LEFT || corner == Config.Corner.BOTTOM_RIGHT;
        int x = right ? sw - W - margin : margin;
        int y = bottom ? sh - H - margin - 14 : margin;

        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0f);
        // Fondo oscuro translúcido con borde y la rayita verde de Bedrock
        g.fill(x - 1, y - 1, x + W + 1, y + H + 1, 0xC00C0C0D);
        g.fill(x, y, x + W, y + H, 0xB0262728);
        g.fill(x, y, x + 2, y + H, t.accent);
        int lx = x + 6;
        // FPS (grande) y 1 % bajo
        g.drawString(font, Component.literal(fpsText).withStyle(ChatFormatting.BOLD), lx, y + 4, fpsColor, false);
        int fw = font.width(Component.literal(fpsText).withStyle(ChatFormatting.BOLD));
        g.drawString(font, "FPS", lx + fw + 3, y + 4, t.subtext, false);
        // (si una sesión está grabando: un puntito rojo "REC" en la esquina)
        boolean rec = SessionManager.recording();
        if (rec) {
            g.fill(x + W - 8, y + 5, x + W - 4, y + 9, recDotColor(1.0f));
        }
        Look.textRight(g, font, lowText, x + W - (rec ? 11 : 4), y + 4, t.subtext);
        // Gráfica de los últimos 5 s
        FrameGraph.draw(g, lx, y + 15, W - 10, 14, 5.0f, true, false);
        // RAM
        g.drawString(font, "RAM", lx, y + 33, t.subtext, false);
        Look.meter(g, lx + 22, y + 35, 46, 4, ramFraction, ramFraction > 0.85f ? t.danger : ramFraction > 0.7f ? t.warn : t.accent);
        Look.textRight(g, font, ramText, x + W - 4, y + 33, t.text);
        // CPU y gráfica
        g.drawString(font, cpuText, lx, y + 45, t.text, false);
        Look.textRight(g, font, gpuText, x + W - 4, y + 45, t.text);
        // TPS del servidor (verde 20, ámbar 15-19, rojo por debajo de 15) y lo que tarda cada tick
        g.drawString(font, tpsText, lx, y + 57, tpsColor, false);
        Look.textRight(g, font, msptText, x + W - 4, y + 57, t.subtext);
        // El último tirón (se desvanece)
        Snapshot.Stutter st = lastStutter;
        if (st != null) {
            long age = System.currentTimeMillis() - st.wallMs();
            float alpha = age < 5000 ? 1.0f : 1.0f - (age - 5000) / 2000.0f;
            if (alpha > 0.03f) {
                int ty = y + H + 3;
                int tw = Math.min(font.width(stutterText) + 10, 260);
                int bx = right ? x + W - tw : x;
                g.fill(bx, ty, bx + tw, ty + 12, Look.withAlpha(0xC0262728, alpha));
                g.fill(bx, ty, bx + 2, ty + 12, Look.withAlpha(t.danger, alpha));
                int a = Math.max(5, Math.round(alpha * 255));
                g.drawString(font, Look.fit(font, stutterText, tw - 8), bx + 6, ty + 2, a << 24 | (t.text & 0xFFFFFF), false);
            }
        }
        g.pose().popPose();
    }

    private static void prepare(Snapshot s) {
        Look.Theme t = Look.DARK;
        // (coma o punto decimal según el idioma, aunque todavía no se haya abierto el panel)
        Fmt.comma = L.spanish();
        if (!s.ready) {
            fpsText = "...";
            lowText = "";
            ramText = "";
            cpuText = "";
            gpuText = "";
            fpsColor = t.text;
            tpsText = "";
            msptText = "";
            return;
        }
        fpsText = Fmt.dec(s.fps, 0);
        fpsColor = s.fps >= 55 ? t.accentText : s.fps >= 30 ? t.warn : t.danger;
        lowText = I18n.get("comfysmonitor.overlay.low", Fmt.dec(s.low1, 0));
        ramFraction = s.heapMax > 0 ? (float) s.heapUsed / s.heapMax : 0;
        ramText = Fmt.gb(s.heapUsed) + "/" + Fmt.dec(s.heapMax / 1073741824.0, 0) + " GB";
        cpuText = "CPU " + (s.processCpu < 0 ? "?" : Fmt.dec(s.processCpu, 0) + " %");
        gpuText = s.gpuOk ? "GPU " + Fmt.ms(s.gpuFrameMs) : "";
        if (s.tpsPaused) {
            tpsText = I18n.get("comfysmonitor.overlay.tps_paused");
            tpsColor = t.subtext;
            msptText = "";
        } else if (s.tpsKnown) {
            tpsText = I18n.get(s.tpsEstimated ? "comfysmonitor.overlay.tps_est" : "comfysmonitor.overlay.tps", Fmt.dec(s.tps, 1));
            tpsColor = s.tps >= 19.5f ? t.accentText : s.tps >= 15.0f ? t.warn : t.danger;
            msptText = s.server ? Fmt.dec(s.msptAvg, 1) + " ms/tick" : "";
        } else {
            tpsText = I18n.get("comfysmonitor.overlay.tps_none");
            tpsColor = t.subtext;
            msptText = "";
        }
        Snapshot.Stutter newest = s.stutters.length > 0 ? s.stutters[0] : null;
        if (newest != lastStutter) {
            lastStutter = newest;
            if (newest != null) {
                int culprit = newest.culprit();
                String who = culprit < 0 ? I18n.get("comfysmonitor.unknown") : MonitorScreen.modName(culprit);
                stutterText = I18n.get("comfysmonitor.overlay.last_stutter", who, Fmt.dec(newest.ms(), 0));
            }
        }
    }

    // (para las pruebas: el último tirón que enseña)
    public static String devLastStutter() {
        return lastStutter == null ? "-" : stutterText;
    }
}
