package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// Dormir, en el CLIENTE: se entera de que la noche se ha saltado y pone en marcha la cinemática (si dormías) o solo el cielo acelerado (si
// estabas despierto). Se entera por el mensaje del servidor (NightSkipServer) o, en un servidor sin el mod, porque la hora da un salto justo
// después de despertarte
final class SleepClient {
    // Lo que tarda como mucho en llegar la hora nueva de un servidor sin el mod (la manda cada segundo)
    private static final int WOKE_TICKS = 45;
    // La última cama en la que se te vio dormir, si llevabas lo suficiente para saltar la noche, y hace cuánto te levantaste
    private static BlockPos lastBed;
    private static boolean deepSleep;
    private static int sinceWoke = Integer.MAX_VALUE;
    // La hora del fotograma anterior
    private static long lastTime = -1L;
    private static ClientLevel lastLevel;

    private SleepClient() {
    }

    static void onPayload(NightSkipPayload payload) {
        begin(payload.from(), payload.to(), payload.slept());
    }

    private static void begin(long from, long to, boolean slept) {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.SLEEP_CINEMATIC.get()) {
            return;
        }
        sinceWoke = Integer.MAX_VALUE;
        if (mc.level == null || mc.player == null || to - from < NightClock.MIN_SKIP
                || NightClock.active() || !hasSky(mc.level)) {
            return;
        }
        if (!slept || !CinematicDirector.playSleep(lastBed, from, to)) {
            NightClock.start(mc.level, from, to, NightClock.lengthFor(to - from), false);
        }
    }

    // ¿Tiene este mundo un cielo en el que pase el tiempo?
    private static boolean hasSky(ClientLevel level) {
        return level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL && level.dimensionType().hasSkyLight()
                && !level.dimensionType().hasFixedTime();
    }

    // (antes que el director: así la hora de este tick ya cuenta)
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        if (!mc.isPaused()) {
            NightClock.tick();
        }
        if (CinematicDirector.blocking()) {
            return;
        }
        if (player.isSleeping()) {
            lastBed = player.getSleepingPos().orElse(null);
            deepSleep = player.isSleepingLongEnough();
            sinceWoke = deepSleep ? 0 : Integer.MAX_VALUE;
        } else if (sinceWoke < WOKE_TICKS) {
            sinceWoke++;
        } else {
            sinceWoke = Integer.MAX_VALUE;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        long now = level.getDayTime();
        if (!NightClock.active() && level == lastLevel && sinceWoke <= WOKE_TICKS && !mc.player.isSleeping()
                && now - lastTime >= NightClock.MIN_SKIP) {
            begin(lastTime, now, true);
        }
        NightClock.frame(mc, event.getPartialTick().getGameTimeDeltaPartialTick(true));
        lastLevel = level;
        lastTime = level.getDayTime();
    }

    // El velo oscuro que Minecraft pone encima a quien duerme (también con la interfaz escondida): en la toma no, taparía el cielo
    @SubscribeEvent
    static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.SLEEP_OVERLAY) && CinematicDirector.sleepBlack() >= 0.0) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        NightClock.finish();
        lastBed = null;
        lastLevel = null;
        sinceWoke = Integer.MAX_VALUE;
    }
}
