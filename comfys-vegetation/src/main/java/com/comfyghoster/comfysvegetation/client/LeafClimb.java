package com.comfyghoster.comfysvegetation.client;

import com.comfyghoster.comfysvegetation.ComfysVegetation;
import com.comfyghoster.comfysvegetation.Config;
import com.comfyghoster.comfysvegetation.LeafFall;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// Escalar por dentro de las hojas (en tu ordenador, que es quien lleva tu movimiento): dentro de ellas vas más despacio y caes muy
// poco a poco; con Espacio subes (como en una escalera) hasta salir por la copa; agachado (Shift) bajas más deprisa
@EventBusSubscriber(modid = ComfysVegetation.MODID, value = Dist.CLIENT)
public final class LeafClimb {
    private static final double SINK = -0.05;
    private static final double SINK_CROUCHING = -0.25;
    private static final double SINK_AUTO = -0.2;

    private LeafClimb() {
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || !Config.PASSABLE_LEAVES.get() || player.isSpectator()
                || player.getAbilities().flying || !LeafFall.inLeaves(player)) {
            return;
        }
        double slow = Config.SLOWDOWN.get();
        Vec3 motion = player.getDeltaMovement();
        double y;
        if (player.input.jumping) {
            y = Config.CLIMB_SPEED.get();
        } else if (player.isShiftKeyDown()) {
            y = SINK_CROUCHING;
        } else if (LeafFall.SINKERS.contains(player.getUUID())) {
            // Cayó de alto: baja solo, con calma
            y = SINK_AUTO;
        } else {
            y = Math.max(motion.y, SINK);
        }
        player.setDeltaMovement(motion.x * slow, y, motion.z * slow);
        player.resetFallDistance();
    }
}
