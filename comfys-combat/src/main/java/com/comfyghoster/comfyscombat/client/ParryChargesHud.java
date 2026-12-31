package com.comfyghoster.comfyscombat.client;

import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.ParryChargesPayload;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

// TUS CARGAS DE PARRY en pantalla (las cuenta el servidor: ParryCharges): UN escudito MONOCROMO justo debajo de la mira, de la misma
// familia que los círculos de cooldown del dash (izquierda) y la esquiva (derecha) de Comfy's Movements: los mismos grises translúcidos,
// la misma opacidad, pixelado, y se comporta igual:
//  - se RELLENA DE ABAJO ARRIBA con lo que te queda (todas las cargas = escudo lleno). Las muescas de los lados marcan dónde acaba cada
//    carga; bloquear con la espada lo va vaciando poco a poco (la "durabilidad")
//  - al recuperar cada carga, un pulso blanco corto y un "tic" suave; al llenarse del todo brilla y se desvanece, como el dash al
//    quedar listo
//  - vacío (sin cargas) se queda solo el fondo. Puedes seguir levantando la guardia (el parry no gasta cargas); si un golpe fuera de la
//    ventana del parry te alcanza así, entra entero y el escudito TIEMBLA con el fondo aclarándose un instante
//  - el parry (perfecto o bueno) no lo toca: solo lo vacían los bloqueos normales
// Solo se ve mientras no está lleno (o tiembla). Encima de la mira va el escudito de la guardia del rival (FencingClient)
public final class ParryChargesHud {
    // Lo que dijo el servidor: cuánto queda, cuántas caben, a qué ritmo se recarga y cuándo llegó (para seguir sumando la recarga)
    private static float value = 3.0f;
    private static int max = 3;
    private static float perTick = 0.0f;
    private static long valueAt;
    private static boolean off;
    private static boolean synced;
    // Lo que se enseña (suavizado: baja rápido al gastar, sube suave al recargar)
    private static float shown = 3.0f;
    // Cuándo se recuperó la última carga, cuándo se llenó del todo, cuándo tembló (System.currentTimeMillis)
    private static long pulseAt = Long.MIN_VALUE / 2;
    private static long fullAt = Long.MIN_VALUE / 2;
    private static long shakeAt = Long.MIN_VALUE / 2;
    private static long lastFrame;

    // Como el dash (Cooldown de Movements): al quedar lleno brilla 4 ticks y se desvanece en 10
    private static final long READY_FLASH_MS = 4 * 50L;
    private static final long READY_FADE_MS = 10 * 50L;
    private static final long PULSE_MS = 260L;
    private static final long SHAKE_MS = 380L;
    // Bajo la mira, entre los extremos de abajo de los dos arcos del dash y la esquiva (radio 11 de serie) y por debajo del indicador de
    // ataque de Minecraft (la espadita que se carga bajo la mira)
    private static final int Y_OFFSET = 15;
    // La mira de Minecraft mide 15x15 píxeles
    private static final int CROSSHAIR_SIZE = 15;

    private ParryChargesHud() {
    }

    // ---- Lo que manda el servidor
    public static void onPayload(ParryChargesPayload payload) {
        long now = System.currentTimeMillis();
        off = payload.event() == ParryChargesPayload.OFF;
        max = Math.max(1, payload.max());
        float before = current(now);
        value = payload.value();
        perTick = payload.perTick();
        valueAt = now;
        if (!synced) {
            synced = true;
            shown = value;
            if (value >= max) {
                fullAt = now - READY_FLASH_MS - READY_FADE_MS;
            }
        }
        Minecraft mc = Minecraft.getInstance();
        switch (payload.event()) {
            case ParryChargesPayload.BREAK -> {
                // La última carga se vació bloqueando: un temblor corto
                shakeAt = now;
                play(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.6f, 0.3f);
            }
            case ParryChargesPayload.EMPTY -> deny(now);
            default -> {
            }
        }
        if (value < shown) {
            shown = Math.min(shown, Math.max(value, before));
        }
    }

    // Un bloqueo falló por falta de carga (lo avisa el servidor: el golpe entró entero). Levantar la guardia con 0 cargas NO tiembla
    private static void deny(long now) {
        if (now - shakeAt < 250L) {
            return;
        }
        shakeAt = now;
        play(Minecraft.getInstance(), SoundEvents.CHAIN_HIT, 0.6f, 0.4f);
    }

    // Lo que queda ahora (lo último del servidor más lo que se ha ido recargando desde entonces)
    private static float current(long now) {
        float ticks = (now - valueAt) / 50.0f;
        return Math.min(max, value + perTick * Math.max(0.0f, Math.min(ticks, 20.0f)));
    }

    private static void play(Minecraft mc, SoundEvent sound, float pitch, float volume) {
        if (mc.player != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch * (0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f), volume));
        }
    }

    // ---- El dibujo
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0L ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        if (mc.player == null || mc.player.isSpectator() || mc.options.hideGui || off || !synced || !Config.PARRY_CHARGES.get()
                || !Config.PARRY_CHARGES_HUD.get() || BladeLockClient.eventActive()) {
            return;
        }
        float v = current(now);
        float before = shown;
        shown += (v - shown) * (v > shown ? Math.min(1.0f, dt * 14.0f) : Math.min(1.0f, dt * 24.0f));
        if (Math.abs(v - shown) < 0.004f) {
            shown = v;
        }
        // ¿Se recuperó una carga entera? (pulso y "tic"); ¿se llenó del todo? (brilla y se desvanece, como el dash)
        if (shown > before && Math.floor(shown + 0.001f) > Math.floor(before + 0.001f)) {
            pulseAt = now;
            play(mc, SoundEvents.AMETHYST_BLOCK_CHIME, 1.75f, 0.2f);
            play(mc, SoundEvents.NOTE_BLOCK_HAT.value(), 1.9f, 0.1f);
        }
        boolean full = shown >= max - 0.001f;
        if (full && before < max - 0.001f) {
            fullAt = now;
        }
        long sinceShake = now - shakeAt;
        float visibility;
        if (!full) {
            visibility = 1.0f;
        } else {
            long sinceFull = now - fullAt;
            visibility = sinceFull < READY_FLASH_MS ? 1.0f : Mth.clamp(1.0f - (sinceFull - READY_FLASH_MS) / (float) READY_FADE_MS, 0.0f, 1.0f);
        }
        if (sinceShake < SHAKE_MS) {
            visibility = 1.0f;
        }
        if (visibility <= 0.0f) {
            return;
        }
        // El brillo: el pulso de cada carga recuperada y el de quedar lleno (como readyFlash del dash)
        float flash = 0.0f;
        if (now - pulseAt < PULSE_MS) {
            flash = 1.0f - (now - pulseAt) / (float) PULSE_MS;
        }
        if (full) {
            flash = Math.max(flash, Mth.clamp(1.0f - (now - fullAt) / (float) (READY_FLASH_MS + READY_FADE_MS), 0.0f, 1.0f));
        }
        int centerX = (g.guiWidth() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2;
        int top = (g.guiHeight() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2 + Y_OFFSET;
        int x = centerX - ShieldIcon.W / 2;
        float bright = 0.0f;
        if (sinceShake < SHAKE_MS) {
            float t = sinceShake / (float) SHAKE_MS;
            x += Math.round(Mth.sin(sinceShake / 18.0f) * 2.2f * (1.0f - t));
            bright = (1.0f - t) * 0.8f;
        }
        ShieldIcon.draw(g, x, top, shown / max, max, 0, flash, bright, 0.0f, visibility);
    }
}
