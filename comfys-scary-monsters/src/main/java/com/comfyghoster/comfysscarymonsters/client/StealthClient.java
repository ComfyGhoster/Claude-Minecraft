package com.comfyghoster.comfysscarymonsters.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.stealth.StealthPayload;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// El INDICADOR DE DETECCIÓN del sigilo (ver stealth.Stealth), DISCRETO para que no llene la pantalla con muchos monstruos:
// - Sospecha: un ojo pequeño y semitransparente sobre el monstruo, que se llena de abajo arriba (blanco, amarillo, naranja)
// - Te descubre: el ojo se pone rojo con un "!" pequeño que salta, y en un par de segundos desaparece (que te persigue ya se ve)
// - Te busca: un "?" tenue
// Como mucho se ven los MAX_EYES más importantes (los que más sospechan) y MAX_ARROWS flechas en el borde de la pantalla para los que
// te están notando y no ves (detrás de ti, a un lado).
// Se dibuja en 2D (nítido): la posición de cada monstruo se pasa a la pantalla con las matrices de la cámara guardadas al dibujar el mundo
public final class StealthClient {
    // Los mismos que Stealth.State (por orden)
    private static final int SUSPICIOUS = 1;
    private static final int ALERTED = 2;
    private static final int SEARCHING = 3;

    private static final int MAX_EYES = 4;
    private static final int MAX_ARROWS = 2;
    // Al descubrirte: segundos que se ve del todo el ojo rojo, y lo que tarda luego en irse
    private static final float ALERT_SHOW = 1.4f;
    private static final float ALERT_FADE = 0.8f;

    // El ojo, en "píxeles" (1 píxel = 1 unidad de la interfaz): ' ' fuera, '#' borde, '.' dentro, 'o' pupila
    private static final String[] EYE = {
            "   ###   ",
            " ##...## ",
            "#..ooo..#",
            " ##...## ",
            "   ###   ",
    };
    private static final int EYE_W = 9;
    private static final int EYE_H = 5;

    private static final class Mark {
        int state;
        float target;
        float shown;
        float alpha;
        boolean present = true;
        // Cuándo cambió de estado (para el salto del "!" y para que el ojo rojo se vaya)
        long changedAt;
    }

    // Lo que toca dibujar este fotograma (para quedarse con los más importantes)
    private record Item(Mark mark, Vec3 rel, double dist, float alpha, float priority) {
    }

    private static final Map<Integer, Mark> MARKS = new HashMap<>();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static boolean haveMatrices;
    private static long lastFrame;

    private StealthClient() {
    }

    public static void onPayload(StealthPayload payload) {
        if (!ClientConfig.DETECTION_INDICATOR.get()) {
            MARKS.clear();
            return;
        }
        Set<Integer> present = new HashSet<>();
        long now = Util.getMillis();
        for (StealthPayload.Entry e : payload.entries()) {
            Mark m = MARKS.get(e.entityId());
            if (m == null) {
                m = new Mark();
                m.state = -1;
                m.shown = e.awareness() / 100.0f;
                MARKS.put(e.entityId(), m);
            }
            if (m.state != e.state()) {
                m.state = e.state();
                m.changedAt = now;
            }
            m.target = e.awareness() / 100.0f;
            m.present = true;
            present.add(e.entityId());
        }
        for (Map.Entry<Integer, Mark> entry : MARKS.entrySet()) {
            if (!present.contains(entry.getKey())) {
                entry.getValue().present = false;
            }
        }
    }

    public static void clear() {
        MARKS.clear();
        haveMatrices = false;
    }

    // Al dibujar el mundo se guardan las matrices de la cámara (para pasar posiciones del mundo a la pantalla)
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        VIEW.set(event.getModelViewMatrix());
        VIEW_PROJ.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        haveMatrices = true;
    }

    public static void renderHud(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = Mth.clamp((now - lastFrame) / 1000.0f, 0.0f, 0.1f);
        lastFrame = now;
        if (MARKS.isEmpty() || mc.level == null || mc.options.hideGui || !haveMatrices || !ClientConfig.DETECTION_INDICATOR.get()) {
            return;
        }
        float partial = delta.getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        List<Item> onScreen = new ArrayList<>();
        List<Item> offScreen = new ArrayList<>();
        int w = g.guiWidth();
        int h = g.guiHeight();
        Iterator<Map.Entry<Integer, Mark>> it = MARKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Mark> entry = it.next();
            Mark m = entry.getValue();
            Entity e = mc.level.getEntity(entry.getKey());
            boolean show = m.present && e != null && e.isAlive();
            m.alpha = approach(m.alpha, show ? 1.0f : 0.0f, dt * 5.0f);
            m.shown += (m.target - m.shown) * Math.min(1.0f, dt * 8.0f);
            if (!show && m.alpha <= 0.0f) {
                it.remove();
                continue;
            }
            if (e == null) {
                continue;
            }
            float age = (now - m.changedAt) / 1000.0f;
            float stateAlpha = stateAlpha(m, age);
            if (stateAlpha <= 0.01f) {
                continue;
            }
            Vec3 rel = e.getPosition(partial).add(0.0, e.getBbHeight() + 0.45, 0.0).subtract(cam);
            double dist = rel.length();
            float alpha = m.alpha * stateAlpha * (float) Mth.clampedMap(dist, 24.0, 48.0, 1.0, 0.4);
            Item item = new Item(m, rel, dist, alpha, priority(m, age, dist));
            Vector4f clip = new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1.0f).mul(VIEW_PROJ);
            boolean inside = clip.w > 0.05f && Math.abs(clip.x / clip.w) <= 1.0f && Math.abs(clip.y / clip.w) <= 1.0f;
            if (inside) {
                onScreen.add(item);
            } else if (wantsArrow(m, age)) {
                offScreen.add(item);
            }
        }
        onScreen.sort((a, b) -> Float.compare(b.priority, a.priority));
        offScreen.sort((a, b) -> Float.compare(b.priority, a.priority));
        for (int i = 0; i < Math.min(MAX_EYES, onScreen.size()); i++) {
            Item item = onScreen.get(i);
            Vector4f clip = new Vector4f((float) item.rel.x, (float) item.rel.y, (float) item.rel.z, 1.0f).mul(VIEW_PROJ);
            float sx = (clip.x / clip.w * 0.5f + 0.5f) * w;
            float sy = (0.5f - clip.y / clip.w * 0.5f) * h;
            float scale = (float) Mth.clampedMap(item.dist, 8.0, 32.0, 1.0, 0.75);
            drawEye(g, sx, sy, scale, item.mark, item.alpha, (now - item.mark.changedAt) / 1000.0f);
        }
        for (int i = 0; i < Math.min(MAX_ARROWS, offScreen.size()); i++) {
            Item item = offScreen.get(i);
            drawEdgeArrow(g, item, w, h);
        }
    }

    // Lo visible según el estado: el ojo rojo se va al poco de descubrirte; el "?" de la búsqueda queda tenue
    private static float stateAlpha(Mark m, float age) {
        return switch (m.state) {
            case ALERTED -> age < ALERT_SHOW ? 1.0f : Math.max(0.0f, 1.0f - (age - ALERT_SHOW) / ALERT_FADE);
            case SEARCHING -> age < 1.5f ? 0.8f : 0.5f;
            case SUSPICIOUS -> 0.55f + 0.35f * Mth.clamp(m.shown, 0.0f, 1.0f);
            default -> 0.0f;
        };
    }

    // Qué ojos se quedan si hay muchos: los recién descubiertos, luego los que más sospechan, y los cercanos antes
    private static float priority(Mark m, float age, double dist) {
        float base = switch (m.state) {
            case ALERTED -> 3.0f;
            case SUSPICIOUS -> 1.0f + m.shown;
            case SEARCHING -> 1.2f;
            default -> 0.0f;
        };
        return base - (float) dist * 0.01f;
    }

    // Flecha en el borde solo para los que de verdad te están notando
    private static boolean wantsArrow(Mark m, float age) {
        return (m.state == SUSPICIOUS && m.shown >= 0.3f) || (m.state == ALERTED && age < ALERT_SHOW);
    }

    // ---- Dibujo

    private static void drawEye(GuiGraphics g, float x, float y, float scale, Mark m, float alpha, float age) {
        int fill = color(m);
        float level = m.state == SUSPICIOUS ? Mth.clamp(m.shown, 0.0f, 1.0f) : 1.0f;
        // Recién descubierto o buscándote: el ojo da un saltito
        float pop = 1.0f;
        if (m.state == ALERTED || m.state == SEARCHING) {
            pop = age < 0.1f ? Mth.lerp(age / 0.1f, 0.7f, 1.25f) : 1.0f + 0.25f * (float) Math.exp(-(age - 0.1f) * 10.0f);
        }
        float s = scale * pop;
        var pose = g.pose();
        // "?" (te busca): solo el signo, sin ojo
        if (m.state == SEARCHING) {
            drawSign(g, "?", x, y, 0.85f * s, argb(alpha, fill));
            return;
        }
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        pose.scale(s, s, 1.0f);
        pose.translate(-EYE_W / 2.0f, -EYE_H / 2.0f, 0.0f);
        int outline = argb(alpha * 0.8f, m.state == ALERTED ? 0x3A0606 : 0x141414);
        int empty = argb(alpha * 0.35f, 0x303030);
        int emptyPupil = argb(alpha * 0.5f, 0x101010);
        int full = argb(alpha, fill);
        int fullPupil = argb(alpha, darken(fill, 0.45f));
        for (int r = 0; r < EYE_H; r++) {
            // Cuánto de esta fila está llena (de abajo arriba)
            float rowFill = Mth.clamp(level * EYE_H - (EYE_H - 1 - r), 0.0f, 1.0f);
            String row = EYE[r];
            for (int c = 0; c < EYE_W; c++) {
                char ch = row.charAt(c);
                int color;
                if (ch == '#') {
                    color = outline;
                } else if (ch == '.') {
                    color = blend(empty, full, rowFill);
                } else if (ch == 'o') {
                    color = blend(emptyPupil, fullPupil, rowFill);
                } else {
                    continue;
                }
                g.fill(c, r, c + 1, r + 1, color);
            }
        }
        pose.popPose();
        if (m.state == ALERTED) {
            drawSign(g, "!", x, y - EYE_H * s * 0.5f - 1.0f, 0.75f * s, argb(alpha, fill));
        }
    }

    // Un signo pequeño ("!" o "?") centrado encima del punto
    private static void drawSign(GuiGraphics g, String text, float x, float bottom, float scale, int color) {
        var font = Minecraft.getInstance().font;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, bottom, 0.0f);
        pose.scale(scale, scale, 1.0f);
        g.drawString(font, text, -font.width(text) / 2, -8, color, true);
        pose.popPose();
    }

    // Fuera de la pantalla: una flecha pequeña en el borde (en un óvalo dentro de la pantalla), apuntando hacia él
    private static void drawEdgeArrow(GuiGraphics g, Item item, int w, int h) {
        Vector3f view = new Vector3f((float) item.rel.x, (float) item.rel.y, (float) item.rel.z).mulPosition(VIEW);
        float dx = view.x;
        float dy = -view.y;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1.0e-3f) {
            dx = 0.0f;
            dy = 1.0f;
            len = 1.0f;
        }
        dx /= len;
        dy /= len;
        float rx = w * 0.5f - 18.0f;
        float ry = h * 0.5f - 18.0f;
        float k = 1.0f / Mth.sqrt((dx * dx) / (rx * rx) + (dy * dy) / (ry * ry));
        float x = w * 0.5f + dx * k;
        float y = h * 0.5f + dy * k;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        int dark = argb(item.alpha * 0.6f, 0x141414);
        int color = argb(item.alpha * 0.85f, color(item.mark));
        // Un triángulo de píxeles (con un borde oscuro) que apunta a la derecha (la rotación lo orienta)
        for (int c = 0; c < 5; c++) {
            int half = 4 - c;
            g.fill(c - 2, -half - 1, c - 1, half + 1, dark);
        }
        for (int c = 0; c < 4; c++) {
            int half = 3 - c;
            g.fill(c - 2, -half, c - 1, half, color);
        }
        pose.popPose();
    }

    private static int color(Mark m) {
        return switch (m.state) {
            case ALERTED -> 0xFF3B30;
            case SEARCHING -> 0xFFC640;
            default -> {
                float t = Mth.clamp(m.shown, 0.0f, 1.0f);
                yield t < 0.6f ? lerpColor(0xF2F2E8, 0xFFD040, t / 0.6f) : lerpColor(0xFFD040, 0xFF8A1E, (t - 0.6f) / 0.4f);
            }
        };
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    private static int argb(float alpha, int rgb) {
        return (Mth.clamp((int) (alpha * 255.0f), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int darken(int rgb, float f) {
        int r = (int) (((rgb >> 16) & 0xFF) * f);
        int gr = (int) (((rgb >> 8) & 0xFF) * f);
        int b = (int) ((rgb & 0xFF) * f);
        return (r << 16) | (gr << 8) | b;
    }

    private static int lerpColor(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF);
        int gr = (int) Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF);
        int bl = (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
        return (r << 16) | (gr << 8) | bl;
    }

    // Mezcla dos colores ARGB (también la transparencia)
    private static int blend(int a, int b, float t) {
        int al = (int) Mth.lerp(t, (a >>> 24) & 0xFF, (b >>> 24) & 0xFF);
        return (al << 24) | lerpColor(a, b, t);
    }
}
