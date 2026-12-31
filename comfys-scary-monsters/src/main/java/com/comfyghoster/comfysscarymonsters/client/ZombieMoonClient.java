package com.comfyghoster.comfysscarymonsters.client;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.ModSounds;
import com.comfyghoster.comfysscarymonsters.moon.MoonRules;
import com.comfyghoster.comfysscarymonsters.moon.ZombieMoon;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

// EL AVISO DE LA LUNA ZOMBIE (cliente): al anochecer de una noche de luna zombie, un texto discreto arriba ("Se alza la Luna
// Zombie...") que aparece y se va despacio, con un gemido grave y lejano. Una vez por noche (también si entras al mundo con la luna ya
// en el cielo). La luna verde y el cielo los dibuja Comfy's Atmosphere; la música, Comfy's Melodies
public final class ZombieMoonClient {
    private static final long FADE_IN_MS = 1500L;
    private static final long HOLD_MS = 4500L;
    private static final long FADE_OUT_MS = 2000L;

    private static long warnedNight = Long.MIN_VALUE;
    private static long shownAt = -1L;

    private ZombieMoonClient() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!ZombieMoon.active(mc.level)) {
            return;
        }
        long night = MoonRules.nightIndex(mc.level.getDayTime());
        if (night == warnedNight) {
            return;
        }
        warnedNight = night;
        if (!ClientConfig.ZOMBIE_MOON_WARNING.get()) {
            return;
        }
        shownAt = Util.getMillis();
        // Un rugido muy grave y suave, como si viniera de lejos
        mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.ZOMBIE_ROAR.get(), 0.5F, 0.55F));
    }

    public static void renderHud(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (shownAt < 0L || mc.options.hideGui || mc.level == null) {
            return;
        }
        long t = Util.getMillis() - shownAt;
        if (t > FADE_IN_MS + HOLD_MS + FADE_OUT_MS) {
            shownAt = -1L;
            return;
        }
        float alpha = t < FADE_IN_MS ? t / (float) FADE_IN_MS
                : t < FADE_IN_MS + HOLD_MS ? 1.0f : 1.0f - (t - FADE_IN_MS - HOLD_MS) / (float) FADE_OUT_MS;
        alpha = Mth.clamp(alpha, 0.0f, 1.0f);
        int a = (int) (alpha * 255.0f);
        if (a < 8) {
            return;
        }
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() / 5;
        // Verde enfermizo y apagado, un poco más grande que el texto normal; debajo, una línea pequeña gris
        g.pose().pushPose();
        g.pose().translate(cx, y, 0.0f);
        g.pose().scale(1.6f, 1.6f, 1.0f);
        Component title = Component.translatable("message.comfysscarymonsters.zombie_moon");
        g.drawCenteredString(mc.font, title, 0, 0, (a << 24) | 0x9CC48A);
        g.pose().popPose();
        Component sub = Component.translatable("message.comfysscarymonsters.zombie_moon.sub");
        g.drawCenteredString(mc.font, sub, cx, y + 18, ((int) (a * 0.8f) << 24) | 0xA8B0A4);
    }

    public static void clear() {
        warnedNight = Long.MIN_VALUE;
        shownAt = -1L;
    }
}
