package com.comfyghoster.comfysanimations.client;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// El TICK del cuerpo vivo: una vez por tick (20 por segundo) se actualizan, en este orden, los pasos, las manos que tocan, el equilibrio,
// la cojera, el sigilo, el giro hacia la escalera, las acciones (comer, beber, trepar), la antorcha alzada (TorchLight), sacar del bolsillo,
// las posturas en el aire (FlightPose) y el nado de tortuga (TurtleSwim). Antes lo hacía
// MovementController de Movements, con el mismo orden. En pausa no se mueve nada
public final class BodyTicker {
    private BodyTicker() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) {
            return;
        }
        StepAnimator.tick();
        HandReach.tick();
        EdgeBalance.tick();
        HungerLimp.tick();
        StealthCrouch.tick();
        LadderBodyLock.tick();
        ActionAnimator.tick();
        TorchLight.tick();
        EquipDraw.tick();
        // (en el aire y nadando como una tortuga)
        FlightPose.tick();
        TurtleSwim.tick();
        // (al final: mira si los pasos o el sigilo están puestos)
        FeetGuard.tickAll();
    }
}
