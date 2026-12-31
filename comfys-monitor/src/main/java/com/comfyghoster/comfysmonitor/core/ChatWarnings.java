package com.comfyghoster.comfysmonitor.core;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// AVISOS EN EL CHAT (opción, apagada por defecto): si el servidor va muy lento (menos de 10 TPS durante 10 segundos seguidos), se
// escribe un aviso en el chat con lo que más pesa. Como mucho un aviso cada 2 minutos. Solo funciona mientras el monitor mide (sesión,
// mini panel o panel): así no cuesta nada cuando está apagado
public final class ChatWarnings {
    private ChatWarnings() {
    }

    public static volatile boolean enabled;
    private static long nextCheck;
    public static volatile long lastWarnMs;
    private static int lowSeconds;

    public static void clientTick(Minecraft mc) {
        if (!enabled || !Monitor.on || mc.level == null || mc.player == null) {
            lowSeconds = 0;
            return;
        }
        long now = System.nanoTime();
        if (now < nextCheck) {
            return;
        }
        nextCheck = now + 1_000_000_000L;
        if (Monitor.gamePaused || now - Monitor.lastPausedNs < 6_000_000_000L) {
            lowSeconds = 0;
            return;
        }
        float tps = tps(now);
        if (tps < 0) {
            return;
        }
        lowSeconds = tps < 10.0f ? lowSeconds + 1 : 0;
        if (lowSeconds >= 10 && System.currentTimeMillis() - lastWarnMs > 120_000L) {
            lastWarnMs = System.currentTimeMillis();
            lowSeconds = 0;
            Snapshot s = Monitor.snapshot;
            String who = s == null ? "" : SnapshotBuilder.topServerMods(s);
            mc.gui.getChat().addMessage(Component.literal("[Comfy's Monitor] ").withStyle(ChatFormatting.GREEN)
                    .append(Component.translatable(who.isEmpty() ? "comfysmonitor.chat.lag" : "comfysmonitor.chat.lag_mods", Fmt.dec(tps, 1), who)
                            .withStyle(ChatFormatting.GOLD)));
        }
    }

    // El TPS de los últimos 5 s: contando los ticks (un jugador) o estimado por la hora del mundo (servidor ajeno)
    private static float tps(long now) {
        if (Monitor.serverThread != null) {
            long t = FrameTimer.ticks;
            int n = 0;
            for (long k = t - 1; k >= 0 && k > t - FrameTimer.TICK_CAP + 8; k--) {
                if (now - FrameTimer.TICK_END[(int) (k & (FrameTimer.TICK_CAP - 1))] > 5_000_000_000L) {
                    break;
                }
                n++;
            }
            return Math.min(20.0f, n / 5.0f);
        }
        Snapshot est = Sampler.estimateTpsNow();
        return est.tpsKnown ? est.tps : -1;
    }
}
