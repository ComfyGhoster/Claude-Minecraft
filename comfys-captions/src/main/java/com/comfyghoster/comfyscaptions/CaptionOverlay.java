package com.comfyghoster.comfyscaptions;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.audio.ListenerTransform;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Subtítulos de sonidos con otro estilo. Funciona igual que el SubtitleOverlay vanilla:
 * 1) Se registra como "oyente" del gestor de sonido; cada vez que suena algo con subtítulo (definido en sounds.json)
 *    Minecraft llama a onPlaySound con el texto, la posición y el alcance del sonido.
 * 2) Cada frame, render() dibuja las tarjetas en el lado elegido (izquierda por defecto) y borra las caducadas.
 * La duración es la misma que vanilla: 3 s multiplicados por la opción "Tiempo de notificación" de Accesibilidad.
 */
public final class CaptionOverlay implements SoundEventListener {
    public static final CaptionOverlay INSTANCE = new CaptionOverlay();

    // Medidas de cada tarjeta (en píxeles de interfaz)
    private static final int CARD_H = 13;
    private static final int GAP = 2;
    private static final int ACCENT_W = 2;
    private static final int ARROW_SPACE = 7;  // hueco a cada lado del texto para la flecha
    private static final int TEXT_Y = 3;

    // Animaciones (milisegundos)
    private static final float SLIDE_MS = 180f;   // entrada deslizando desde la derecha
    private static final float SLIDE_PX = 24f;
    private static final float FLASH_MS = 250f;   // destello cuando el sonido se repite
    private static final float FADE_PART = 0.25f; // último 25 % de la vida: se desvanece
    private static final double FOLLOW_MS = 70.0; // suavidad al recolocarse cuando otra tarjeta desaparece

    private static final int BG_RGB = 0x12141A;
    private static final int BG_FLASH_RGB = 0x3A3F4A;
    private static final int COUNT_RGB = 0x9AA0A6;

    private final List<Caption> captions = new ArrayList<>();
    private boolean listening;
    private long lastFrameMs = -1;

    private CaptionOverlay() {
    }

    // ---------------------------------------------------------------- recibir sonidos

    @Override
    public void onPlaySound(SoundInstance sound, WeighedSoundEvents accessor, float range) {
        Component text = accessor.getSubtitle();
        if (text == null || !Config.ENABLED.get() || !passesFilter(sound.getLocation())) {
            return;
        }
        Vec3 pos = new Vec3(sound.getX(), sound.getY(), sound.getZ());
        long now = Util.getMillis();
        synchronized (captions) {
            // Mismo texto ya en pantalla: se refresca esa tarjeta en vez de crear otra (como vanilla)
            for (Caption c : captions) {
                if (c.text.equals(text)) {
                    c.refresh(pos, sound.isRelative(), now);
                    return;
                }
            }
            captions.add(new Caption(text, range, sound.getSource(), pos, sound.isRelative(), now));
        }
    }

    private static boolean passesFilter(ResourceLocation soundId) {
        String ns = soundId.getNamespace();
        return switch (Config.FILTER.get()) {
            case ALL -> true;
            case MODS_ONLY -> !ns.equals("minecraft");
            case COMFY_ONLY -> ns.startsWith("comfys");
        };
    }

    // ---------------------------------------------------------------- dibujar

    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        // Nos apuntamos como oyente la primera vez que se dibuja el HUD (el gestor de sonido ya existe seguro)
        if (!listening) {
            mc.getSoundManager().addListener(this);
            listening = true;
        }

        long now = Util.getMillis();
        float frameMs = lastFrameMs < 0 ? 0f : Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;

        if (!Config.ENABLED.get()) {
            synchronized (captions) {
                captions.clear();
            }
            return;
        }
        if (mc.options.hideGui) {
            return;
        }

        ListenerTransform ear = mc.getSoundManager().getListenerTransform();
        double displayMs = 3000.0 * mc.options.notificationDisplayTime().get();
        float follow = 1f - (float) Math.exp(-frameMs / FOLLOW_MS);

        // Borde de anclaje: a la izquierda las tarjetas se alinean por su borde izquierdo, a la derecha por el derecho
        boolean left = Config.SIDE.get() == Config.Side.LEFT;
        int anchorX = left ? Config.OFFSET_X.get() : g.guiWidth() - Config.OFFSET_X.get();
        // Altura en porcentaje de la pantalla: el mismo sitio relativo con cualquier resolución o escala de interfaz
        int bottom = Math.round(g.guiHeight() * Config.VERTICAL_PERCENT.get() / 100f);

        // Tamaño de las tarjetas (config): escala el dibujo y también lo que ocupan al apilarse
        float scale = Config.SCALE_PERCENT.get() / 100f;

        synchronized (captions) {
            Iterator<Caption> it = captions.iterator();
            while (it.hasNext()) {
                Caption c = it.next();
                c.purge(now, displayMs);
                if (!c.isActive()) {
                    it.remove();
                }
            }

            int row = 0;
            for (Caption c : captions) {
                PlayedAt closest = c.closest(ear.position());
                if (closest == null || !c.isAudible(ear.position(), closest)) {
                    c.animY = Float.NaN; // cuando vuelva a oírse aparece directamente en su sitio
                    continue;
                }
                float targetY = bottom - (row + 1) * CARD_H * scale - row * GAP * scale;
                c.animY = Float.isNaN(c.animY) ? targetY : c.animY + (targetY - c.animY) * follow;
                drawCard(g, mc.font, c, closest, ear, anchorX, left, now, displayMs, scale);
                row++;
            }
        }
    }

    private void drawCard(GuiGraphics g, Font font, Caption c, PlayedAt closest, ListenerTransform ear,
                          int anchorX, boolean left, long now, double displayMs, float scale) {
        // Vida: 0 = acaba de sonar, 1 = caduca. Con eso calculamos el desvanecido final
        float life = Mth.clamp((float) ((now - c.latestTime()) / displayMs), 0f, 1f);
        float fadeOut = Mth.clamp((1f - life) / FADE_PART, 0f, 1f);
        // Entrada: curva "ease-out" (rápido al principio, frena al final)
        float slide = Mth.clamp((now - c.created) / SLIDE_MS, 0f, 1f);
        float ease = 1f - (1f - slide) * (1f - slide) * (1f - slide);
        float alpha = fadeOut * ease;
        if (alpha <= 0.02f) {
            return;
        }
        float flash = Mth.clamp(1f - (now - c.lastRefresh) / FLASH_MS, 0f, 1f);

        String count = Config.SHOW_REPEAT_COUNT.get() && c.hits() > 1 ? " ×" + c.hits() : "";
        int textW = font.width(c.text);
        int countW = count.isEmpty() ? 0 : font.width(count);
        int w = ACCENT_W + ARROW_SPACE + textW + countW + ARROW_SPACE;

        // Entra deslizándose desde el borde de su lado
        float slideOffset = (1f - ease) * SLIDE_PX;
        int x = Math.round(left ? anchorX - slideOffset : anchorX - w * scale + slideOffset);
        int y = Math.round(c.animY);
        int a = (int) (255 * alpha);
        int accentRgb = Config.CATEGORY_COLORS.get() ? colorFor(c.source) : 0xD8D8D8;

        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1.0f);

        // Fondo con esquinas redondeadas (se ilumina un instante si el sonido se repite)
        int bgA = (int) (255 * alpha * Config.BACKGROUND_OPACITY.get() / 100f);
        if (bgA > 0) {
            roundedRect(g, w, CARD_H, bgA << 24 | lerpRgb(BG_RGB, BG_FLASH_RGB, flash * 0.6f));
        }
        // Barra de color del tipo de sonido
        g.fill(0, 2, ACCENT_W, CARD_H - 2, a << 24 | accentRgb);

        // Flecha de dirección: solo si el sonido no está delante (igual que vanilla) y no es "relativo"
        // (los relativos, como los de interfaz, suenan "dentro de tu cabeza" y no tienen lado)
        if (!closest.relative) {
            Vec3 dir = closest.location.subtract(ear.position()).normalize();
            double side = ear.right().dot(dir);
            double front = ear.forward().dot(dir);
            if (front <= 0.5) {
                int arrowColor = a << 24 | accentRgb;
                int cy = CARD_H / 2;
                if (side > 0) {
                    arrow(g, w - 5, cy, false, arrowColor);
                } else if (side < 0) {
                    arrow(g, ACCENT_W + 2, cy, true, arrowColor);
                }
            }
        }

        // Texto: se apaga un poco con el tiempo para que los sonidos nuevos destaquen más.
        // (Por debajo de cierta transparencia Minecraft dibuja el texto opaco, por eso el límite de 8)
        if (a > 8) {
            int v = (int) (255 * Mth.lerp(life, 1f, 0.72f));
            int tx = ACCENT_W + ARROW_SPACE;
            g.drawString(font, c.text, tx, TEXT_Y, a << 24 | v << 16 | v << 8 | v, false);
            if (countW > 0) {
                g.drawString(font, count, tx + textW, TEXT_Y, a << 24 | COUNT_RGB, false);
            }
        }

        g.pose().popPose();
    }

    // Rectángulo con esquinas redondeadas hecho con 5 franjas que no se solapan
    // (si se solaparan, las zonas dobles se verían más oscuras al ser translúcidas)
    private static void roundedRect(GuiGraphics g, int w, int h, int color) {
        g.fill(2, 0, w - 2, 1, color);
        g.fill(1, 1, w - 1, 2, color);
        g.fill(0, 2, w, h - 2, color);
        g.fill(1, h - 2, w - 1, h - 1, color);
        g.fill(2, h - 1, w - 2, h, color);
    }

    // Triángulo de 3 px de ancho y 5 de alto, dibujado columna a columna
    private static void arrow(GuiGraphics g, int x, int cy, boolean pointsLeft, int color) {
        for (int i = 0; i < 3; i++) {
            int half = pointsLeft ? i : 2 - i;
            g.fill(x + i, cy - half, x + i + 1, cy + half + 1, color);
        }
    }

    private static int colorFor(SoundSource source) {
        return switch (source) {
            case HOSTILE -> 0xFF5A5A;          // monstruos
            case NEUTRAL -> 0x7CD67C;          // animales y criaturas pacíficas
            case PLAYERS -> 0x6EA8FF;          // jugadores
            case BLOCKS -> 0xFFC86E;           // bloques (puertas, cofres, pasos...)
            case WEATHER -> 0x6EC8FF;          // lluvia, truenos
            case VOICE -> 0xFF8CC8;            // voz
            case MUSIC, RECORDS -> 0xB48CFF;   // música y discos
            case AMBIENT -> 0x9AA0A6;          // ambiente (cuevas...)
            default -> 0xD8D8D8;
        };
    }

    private static int lerpRgb(int from, int to, float t) {
        int r = (int) Mth.lerp(t, from >> 16 & 0xFF, to >> 16 & 0xFF);
        int gr = (int) Mth.lerp(t, from >> 8 & 0xFF, to >> 8 & 0xFF);
        int b = (int) Mth.lerp(t, from & 0xFF, to & 0xFF);
        return r << 16 | gr << 8 | b;
    }

    // ---------------------------------------------------------------- datos

    private record PlayedAt(Vec3 location, long time, boolean relative) {
    }

    private static final class Caption {
        final Component text;
        final float range;
        final SoundSource source;
        final long created;
        final List<PlayedAt> playedAt = new ArrayList<>();
        final ArrayDeque<Long> hitTimes = new ArrayDeque<>(); // para el contador "×N"
        long lastRefresh = Long.MIN_VALUE / 2;
        float animY = Float.NaN;

        Caption(Component text, float range, SoundSource source, Vec3 pos, boolean relative, long now) {
            this.text = text;
            this.range = range;
            this.source = source;
            this.created = now;
            playedAt.add(new PlayedAt(pos, now, relative));
            hitTimes.addLast(now);
        }

        void refresh(Vec3 pos, boolean relative, long now) {
            playedAt.removeIf(p -> p.location.equals(pos));
            playedAt.add(new PlayedAt(pos, now, relative));
            hitTimes.addLast(now);
            lastRefresh = now;
        }

        void purge(long now, double displayMs) {
            playedAt.removeIf(p -> now - p.time > displayMs);
            while (!hitTimes.isEmpty() && now - hitTimes.peekFirst() > displayMs) {
                hitTimes.pollFirst();
            }
        }

        boolean isActive() {
            return !playedAt.isEmpty();
        }

        int hits() {
            return hitTimes.size();
        }

        long latestTime() {
            long t = Long.MIN_VALUE;
            for (PlayedAt p : playedAt) {
                t = Math.max(t, p.time);
            }
            return t;
        }

        PlayedAt closest(Vec3 ear) {
            PlayedAt best = null;
            double bestDist = Double.MAX_VALUE;
            for (PlayedAt p : playedAt) {
                double d = p.relative ? 0 : p.location.distanceToSqr(ear);
                if (d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
            return best;
        }

        // Como vanilla: solo se muestra si estás dentro del alcance del sonido
        boolean isAudible(Vec3 ear, PlayedAt closest) {
            return closest.relative || Float.isInfinite(range) || ear.closerThan(closest.location, range);
        }
    }
}
