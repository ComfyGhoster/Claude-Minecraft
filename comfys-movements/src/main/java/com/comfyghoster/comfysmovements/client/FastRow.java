package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.BoatRowing;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.MovePayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.neoforge.network.PacketDistributor;

// REMO RÁPIDO: conduciendo una barca, MANTENER la tecla de correr mientras se rema hacia delante = remar más rápido (la barca va más
// rápido y los remos giran más deprisa). Como correr, necesita algo de comida (más de 3 muslos) y gasta un poco más.
// - La velocidad: la barca la mueve el cliente de quien la conduce (BoatRowMixin le da un empujón de más)
// - La comida: la cobra el servidor (ExtraExhaustion), por eso se le avisa al empezar y al terminar (FAST_ROW_START/END); él se lo cuenta
//   a los demás, que también ven los remos ir más rápido
public final class FastRow {
    // Como Minecraft al correr: con 6 puntos de comida (3 muslos) o menos no se puede
    private static final int MIN_FOOD = 6;

    private static boolean notified;

    private FastRow() {
    }

    // Cada tick, para el jugador de este ordenador (lo llama MovementController)
    static void tick(Minecraft mc, LocalPlayer player) {
        boolean held = FastSprint.devHeld != null ? FastSprint.devHeld : mc.screen == null && FastSprint.physicallyDown(mc);
        boolean fast = Config.FAST_ROW.get() && held && player.getVehicle() instanceof Boat boat && boat.getControllingPassenger() == player
                && player.input.up && (player.getFoodData().getFoodLevel() > MIN_FOOD || player.getAbilities().mayfly);
        BoatRowing.setLocal(fast ? player : null);
        if (fast != notified) {
            notified = fast;
            PacketDistributor.sendToServer(new MovePayload((fast ? Move.FAST_ROW_START : Move.FAST_ROW_END).ordinal()));
        }
    }

    static void reset() {
        notified = false;
        BoatRowing.reset();
    }
}
