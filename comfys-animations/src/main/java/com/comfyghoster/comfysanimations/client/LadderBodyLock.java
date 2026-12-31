package com.comfyghoster.comfysanimations.client;

import com.comfyghoster.comfysanimations.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

// DE CARA A LA ESCALERA: mientras un jugador trepa una escalera de mano o una enredadera, su cuerpo se gira hacia ella (aunque la cámara
// o la cabeza miren a otro lado), para que la animación de trepar no quede de lado o de espaldas. Se hace en el cliente, para todos los
// jugadores que se ven, al final de cada tick (después de que Minecraft calcule el giro del cuerpo)
public final class LadderBodyLock {
    private LadderBodyLock() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !Config.LADDER_BODY_LOCK.get()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (!player.onClimbable() || player.onGround() || player.isPassenger() || player.isSpectator()) {
                continue;
            }
            Direction wall = wallOf(player.level().getBlockState(player.blockPosition()));
            if (wall == null) {
                continue;
            }
            // Mirando hacia la pared (rápido pero suave)
            float yaw = wall.toYRot();
            float body = player.yBodyRot + Mth.wrapDegrees(yaw - player.yBodyRot) * 0.6f;
            player.yBodyRot = body;
            player.yBodyRotO = body;
        }
    }

    // Hacia dónde está la pared a la que se agarra (null = no se sabe: andamios, raíces...)
    private static Direction wallOf(BlockState state) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            // La escalera mira hacia fuera de la pared: la pared está al otro lado
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        }
        if (state.getBlock() instanceof VineBlock) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (state.getValue(VineBlock.getPropertyForFace(dir))) {
                    return dir;
                }
            }
        }
        return null;
    }
}
