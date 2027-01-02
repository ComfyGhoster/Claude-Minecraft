package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.LookSweepPayload;
import com.comfyghoster.comfyscombat.StabAim;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// ¿Está moviendo la cámara DE LADO A LADO? Cuenta como barrido ir a un lado y volver (al menos SWING grados cada vez); dura mientras siga moviéndola. Girarse
// una vez para mirar a otro sitio no cuenta
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class LookSweep {
    private static final float SWING = 9.0f;
    // Lo que puede pasar entre un vaivén y el siguiente, y quieto, antes de dejar de contar (ticks)
    private static final int SWING_TICKS = 16;
    private static final int REST_TICKS = 7;

    private static float lastYaw = Float.NaN;
    private static int way;
    private static float travelled;
    private static int sinceSwing = 1000;
    private static int resting;
    private static boolean on;

    private LookSweep() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            reset();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        float turned = Float.isNaN(lastYaw) ? 0.0f : Mth.wrapDegrees(player.getYRot() - lastYaw);
        lastYaw = player.getYRot();
        sinceSwing++;
        resting = Math.abs(turned) < 0.8f ? resting + 1 : 0;
        boolean now = on;
        if (resting == 0) {
            int side = turned > 0.0f ? 1 : -1;
            if (side != way) {
                // Cambia de lado: si el recorrido anterior fue un vaivén de verdad, el de ahora lo completa
                if (travelled >= SWING) {
                    sinceSwing = 0;
                }
                way = side;
                travelled = 0.0f;
            }
            travelled += Math.abs(turned);
            if (sinceSwing <= SWING_TICKS && travelled >= SWING * 0.6f) {
                now = true;
            }
        }
        if (resting > REST_TICKS || sinceSwing > SWING_TICKS) {
            now = false;
        }
        if (resting > REST_TICKS) {
            travelled = 0.0f;
        }
        if (now != on) {
            on = now;
            StabAim.setSweeping(player, on);
            PacketDistributor.sendToServer(new LookSweepPayload(player.getId(), on));
        }
    }

    // Otro jugador (servidor -> este cliente)
    public static void onPayload(LookSweepPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(payload.playerId()) instanceof net.minecraft.world.entity.player.Player other && other != mc.player) {
            StabAim.setSweeping(other, payload.on());
        }
    }

    private static void reset() {
        lastYaw = Float.NaN;
        way = 0;
        travelled = 0.0f;
        sinceSwing = 1000;
        on = false;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
        StabAim.clearClient();
    }
}
