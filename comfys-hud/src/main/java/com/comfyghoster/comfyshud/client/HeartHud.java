package com.comfyghoster.comfyshud.client;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;

// EL CORAZÓN DE CRISTAL de la vida, abajo a la izquierda junto a la manzana (las texturas las genera herramientas/GenerarCorazon.java):
//  - el líquido (rojo; verde con veneno, negro con wither, escarcha congelado; la absorción dorada encima) sube y baja con la vida,
//    con el rastro claro del daño, burbujas con regeneración y el mismo brillo de superficie que los orbes
//  - cada pocos segundos un DESTELLO recorre el cristal en diagonal
//  - con poca vida LATE (se agranda un poco a cada latido) y le salen GRIETAS
//  - al recibir daño se SACUDE; con un golpe fuerte o crítico (un cuarto de la vida de golpe, o quedar por debajo del 20 %) suena a
//    CRISTAL ROTO y saltan esquirlas de cristal
public final class HeartHud {
    private static final ResourceLocation BACK = Orbs.tex("heart_back");
    private static final ResourceLocation FRAME = Orbs.tex("heart_frame");
    private static final ResourceLocation CRACKS = Orbs.tex("heart_cracks");
    private static final ResourceLocation GOLD = Orbs.tex("liquid_gold");
    public static final int W = 40;
    public static final int H = 38;
    private static final int NUMBER_COLOR = (235 << 24) | 0xF4EEDC;

    private static float lastHealth = -1.0f;
    private static long shakeUntil;
    private static long crackFlashAt = -1L;
    private static long lastBreakSound;
    // Esquirlas: x, y, vx, vy, edad (s), color
    private static final List<float[]> SHARDS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static long lastShardFrame;

    private HeartHud() {
    }

    // Cada fotograma (StatusHud): ¿ha bajado la vida? Sacudida y, si el golpe es fuerte, el cristal se rompe
    static void track(float health, float max, long now) {
        if (lastHealth < 0.0f || health > lastHealth) {
            lastHealth = health;
            return;
        }
        float hit = lastHealth - health;
        if (hit > 0.01f) {
            shakeUntil = now + 280L;
            boolean strong = hit >= max * 0.25f || (health > 0.0f && health / max < 0.2f && lastHealth / max >= 0.2f);
            if (strong) {
                crack(now);
            }
        }
        lastHealth = health;
    }

    private static void crack(long now) {
        crackFlashAt = now;
        // Esquirlas desde el punto de las grietas (arriba a la derecha del corazón)
        for (int i = 0; i < 12; i++) {
            float a = (float) (RANDOM.nextFloat() * Math.PI * 2.0);
            float s = 25.0f + RANDOM.nextFloat() * 45.0f;
            int c = RANDOM.nextFloat() < 0.5f ? 0xFFF6EEFA : RANDOM.nextFloat() < 0.5f ? 0xFFB89CC2 : 0xFFD23434;
            SHARDS.add(new float[] { W * 0.74f, H * 0.2f, Mth.cos(a) * s, Mth.sin(a) * s - 30.0f, 0.0f, Float.intBitsToFloat(c) });
        }
        if (Config.HEART_BREAK_SOUND.get() && now - lastBreakSound > 600L) {
            lastBreakSound = now;
            var sounds = Minecraft.getInstance().getSoundManager();
            // Cristal que se rompe, algo más grave que el de Minecraft, con el tintineo de la amatista encima
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, 0.72f, 0.9f));
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.55f, 0.7f));
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 0.5f, 0.6f));
        }
    }

    // x: borde izquierdo; bottom: la línea de abajo (como la manzana)
    static void render(GuiGraphics g, Font font, LocalPlayer player, int x, int bottom, float health, float max, float level, float trail,
            float absorption, ResourceLocation liquid, int beat, long now, float time) {
        int y = bottom - H;
        float low = health / max;
        PoseStack pose = g.pose();
        pose.pushPose();
        // Sacudida al recibir daño
        if (now < shakeUntil) {
            float k = (shakeUntil - now) / 280.0f;
            pose.translate((RANDOM.nextFloat() - 0.5f) * 3.0f * k, (RANDOM.nextFloat() - 0.5f) * 2.0f * k, 0.0f);
        }
        // Latido con poca vida: se agranda un poco (desde el centro)
        if (low < 0.3f) {
            float speed = 6.0f + (0.3f - low) * 20.0f;
            float pulse = Math.max(0.0f, Mth.sin(time * speed));
            float s = 1.0f + 0.07f * pulse * pulse * pulse;
            pose.translate(x + W / 2.0f, y + H / 2.0f, 0.0f);
            pose.scale(s, s, 1.0f);
            pose.translate(-(x + W / 2.0f), -(y + H / 2.0f), 0.0f);
        }
        Orbs.Mask mask = Orbs.mask(BACK);
        Orbs.blit(g, BACK, x, y, W, H);
        Orbs.liquid(g, mask, x, y, level, trail, liquid, time, 5, 0x90FFD8D8);
        Orbs.liquid(g, mask, x, y, 0.0f, level, liquid, time, 5, 0xFF000000 | (beat << 16) | (beat << 8) | beat);
        float top = level;
        if (absorption > 0.0f) {
            top = Math.min(1.0f, level + absorption);
            Orbs.liquid(g, mask, x, y, level, top, GOLD, time, 5, 0xFFFFFFFF);
        }
        Orbs.glint(g, mask, x, y, top, time, 5, 0x70FFFFFF);
        if (player.hasEffect(MobEffects.REGENERATION)) {
            Orbs.bubbles(g, mask, x, y, level, time, 7, 5, 0xC0FFFFFF);
        } else {
            Orbs.bubbles(g, mask, x, y, level, time, 2, 5, 0x60FFC8C0);
        }
        sweep(g, mask, x, y, time);
        g.flush();
        Orbs.blit(g, FRAME, x, y, W, H);
        // Las grietas: con poca vida (más marcadas cuanto menos) y, tras un golpe fuerte, un momento a tope
        float crackAlpha = low < 0.35f ? Math.min(1.0f, (0.35f - low) / 0.2f) : 0.0f;
        if (crackFlashAt > 0L) {
            float since = (now - crackFlashAt) / 1000.0f;
            if (since < 1.2f) {
                crackAlpha = Math.max(crackAlpha, 1.0f - since / 1.2f);
            }
        }
        if (crackAlpha > 0.01f) {
            g.setColor(1.0f, 1.0f, 1.0f, crackAlpha);
            Orbs.blit(g, CRACKS, x, y, W, H);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        if (Config.SHOW_BAR_NUMBERS.get()) {
            String text = Math.abs(health - Math.round(health)) < 0.05f ? String.valueOf(Math.round(health))
                    : String.format(java.util.Locale.ROOT, "%.1f", health);
            Orbs.number(g, font, text, x + W / 2.0f + 0.5f, y + H * 0.46f, text.length() > 3 ? 0.7f : 0.85f, NUMBER_COLOR);
        }
        shards(g, x, y, now);
        pose.popPose();
    }

    // El destello: cada 5 s, una franja diagonal clara cruza el cristal en medio segundo (recortada a la forma del corazón)
    private static void sweep(GuiGraphics g, Orbs.Mask m, int x, int y, float time) {
        float phase = (time % 5.0f) / 0.5f;
        if (phase > 1.0f) {
            return;
        }
        float line = -10.0f + phase * (W + H + 20.0f);
        for (int column = m.minX(); column <= m.maxX(); column++) {
            if (m.top()[column] < 0) {
                continue;
            }
            for (int row = m.top()[column]; row <= m.bottom()[column]; row++) {
                float d = Math.abs(column + row - line);
                if (d < 1.5f) {
                    g.fill(x + column, y + row, x + column + 1, y + row + 1, d < 0.7f ? 0x90FFFFFF : 0x40FFFFFF);
                }
            }
        }
    }

    private static void shards(GuiGraphics g, int x, int y, long now) {
        float dt = lastShardFrame == 0L ? 0.0f : Math.min(0.1f, (now - lastShardFrame) / 1000.0f);
        lastShardFrame = now;
        SHARDS.removeIf(s -> s[4] > 0.7f);
        for (float[] s : SHARDS) {
            s[4] += dt;
            s[2] *= 0.96f;
            s[3] += 140.0f * dt;
            s[0] += s[2] * dt;
            s[1] += s[3] * dt;
            int alpha = Math.round(255 * Mth.clamp(1.0f - s[4] / 0.7f, 0.0f, 1.0f));
            int c = Float.floatToRawIntBits(s[5]);
            int argb = (alpha << 24) | (c & 0xFFFFFF);
            int px = x + Math.round(s[0]);
            int py = y + Math.round(s[1]);
            g.fill(px, py, px + 2, py + 1, argb);
            g.fill(px, py + 1, px + 1, py + 2, argb);
        }
    }
}
