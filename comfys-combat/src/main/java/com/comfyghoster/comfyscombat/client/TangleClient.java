package com.comfyghoster.comfyscombat.client;

import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.MashPayload;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.TanglePayload;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La secuencia de golpes seguidos (estilo Dragon Ball) con un enemigo, en tu pantalla: una barra de tira y afloja bajo la mira, y cada clic
// (que no golpea de verdad) llena un poco la barra y da un golpe rápido. Mientras dura no te puedes mover. El servidor lleva la cuenta
// (duel.Duel): si la barra llega al final ganas la ventaja y el enemigo sale repelido y aturdido unos segundos
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class TangleClient {
    private static boolean active;
    // El servidor avisa cada 2 ticks mientras dura. Si deja de hacerlo (o mueres), se suelta solo: si no, te quedabas sin poder moverte
    private static int silentTicks;
    private static final int MAX_SILENT_TICKS = 40;
    private static float bar = 0.5f;
    private static float shown = 0.5f;
    // Cuando acabó y cómo: 1 = ganaste, 0 = perdiste, 0,5 = empate (el aviso se queda un par de segundos)
    private static long endedAt = Long.MIN_VALUE / 2;
    private static float result = 0.5f;
    private static long age;
    private static boolean grab;
    private static final Strike[] BLOWS = { Strike.JAB, Strike.CROSS, Strike.HOOK, Strike.RIGHT_HOOK, Strike.PALM };

    private TangleClient() {
    }

    public static boolean active() {
        return active;
    }

    public static void onTangle(TanglePayload payload) {
        if (payload.state() >= 1) {
            if (!active) {
                age = 0;
                shown = payload.bar();
            }
            active = true;
            silentTicks = 0;
            // state 2 = te ha agarrado el zombi: se lucha igual, pero sin ningún texto en pantalla (los avisos son solo del 1 contra 1)
            grab = payload.state() == 2;
            bar = payload.bar();
        } else {
            active = false;
            result = payload.bar();
            endedAt = System.currentTimeMillis();
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.isPaused()) {
            return;
        }
        if (mc.player == null || !mc.player.isAlive() || ++silentTicks > MAX_SILENT_TICKS) {
            active = false;
        }
    }

    // Cada clic: no golpea de verdad; llena la barra (lo cuenta el servidor) y hace un golpe rápido
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!active || !event.isAttack()) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        PacketDistributor.sendToServer(new MashPayload());
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            FistAnimator.playStrike(player, BLOWS[ThreadLocalRandom.current().nextInt(BLOWS.length)]);
        }
        CameraShake.kick(0);
    }

    // Enganchado: sin moverse
    @SubscribeEvent
    static void onMovement(MovementInputUpdateEvent event) {
        if (active) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().jumping = false;
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        active = false;
    }

    // La barra y el aviso, bajo la mira
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) {
            return;
        }
        boolean showResult = !grab && !active && System.currentTimeMillis() - endedAt < 2200L;
        if (!active && !showResult) {
            return;
        }
        age++;
        shown += (bar - shown) * 0.35f;
        int w = g.guiWidth();
        int h = g.guiHeight();
        int barW = 160;
        int x = (w - barW) / 2;
        int y = h / 2 + 46;
        if (active) {
            // Marco y relleno: de rojo (pierdes) a verde (ganas)
            g.fill(x - 2, y - 2, x + barW + 2, y + 10, 0xFF1B1208);
            g.fill(x, y, x + barW, y + 8, 0xFF4A2A18);
            int filled = Math.round(barW * Mth.clamp(shown, 0.0f, 1.0f));
            int red = Math.round(255 * (1.0f - shown));
            int green = Math.round(200 * shown + 40);
            g.fill(x, y, x + filled, y + 8, 0xFF000000 | (red << 16) | (green << 8) | 0x30);
            // la marca del centro
            g.fill(x + barW / 2, y - 3, x + barW / 2 + 1, y + 11, 0xFFE9C873);
            float pulse = 0.8f + 0.2f * Mth.sin(age * 0.9f);
            if (!grab) {
                DuelName.draw(g, DuelName.TANGLE, w / 2, y - 30, 1.0f);
                Component text = Component.translatable("comfyscombat.tangle.mash");
                int alpha = Math.round(255 * pulse);
                g.drawCenteredString(mc.font, text, w / 2, y - 14, (alpha << 24) | 0xFFE9C873);
            }
        } else {
            Component text = Component.translatable(result >= 1.0f ? "comfyscombat.tangle.won" : result <= 0.0f ? "comfyscombat.tangle.lost"
                    : "comfyscombat.tangle.draw");
            int color = result >= 1.0f ? 0xFF8CE06A : result <= 0.0f ? 0xFFE06A5A : 0xFFE9C873;
            g.drawCenteredString(mc.font, text, w / 2, y - 4, color);
        }
    }
}
