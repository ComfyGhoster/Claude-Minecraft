package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// EN UN DUELO (1 vs 1, Espada vs Espada o Confrontamiento) no se puede esquivar, hacer dash ni moverse: ni con las teclas ni con el impulso que se
// trajera. Y no suena el "clink" del parry: no hay golpes que parar (ver también DuelGap y Parry.cue en el servidor)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class DuelHold {
    private DuelHold() {
    }

    // ¿Estás en alguno de los tres duelos?
    public static boolean active() {
        return TangleClient.active() || BladeLockClient.localLocked();
    }

    // (antes de que Movements mire sus teclas)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Pre event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !active()) {
            return;
        }
        MovementsCompat.holdStill();
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(0.0, Math.min(0.0, motion.y), 0.0);
        player.setSprinting(false);
    }
}
