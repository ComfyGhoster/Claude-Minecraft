package com.comfyghoster.comfyscompat.client;

import com.comfyghoster.comfyscompat.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;

// HOJAS DE DENTRO EN "MODO RÁPIDO" (en lugar de More Culling, que con ModernFix deja el juego atascado en la pantalla de carga).
// Una copa de árbol tiene muchas hojas que no se ven: solo asoman por los huecos de las de fuera. Las de fuera se siguen dibujando con
// sus huecos (bonitas); las que están rodeadas por los 6 lados (hojas o bloques opacos) se dibujan OPACAS, como en el modo rápido de
// Minecraft. Así, por los huecos de fuera se ve relleno (el árbol no parece hueco) y además las caras pegadas a una hoja opaca ya no
// hace falta dibujarlas (nunca se ven). Lo aplican dos mixins sobre Sodium: SodiumLeafLayerMixin (la capa) y SodiumLeafCullMixin (caras)
public final class InnerLeaves {
    // La opción, copiada aquí: se consulta millones de veces al construir el terreno (en varios hilos) y leerla de la config cuesta más
    public static volatile boolean enabled = true;

    private static final Direction[] DIRECTIONS = Direction.values();

    private InnerLeaves() {
    }

    public static void onConfig(ModConfigEvent event) {
        if (event.getConfig().getSpec() == Config.SPEC && event.getConfig().getType() == ModConfig.Type.COMMON) {
            enabled = Config.FAST_INNER_LEAVES.get();
        }
    }

    // ¿Es una hoja rodeada por los 6 lados? (Solo mira los vecinos inmediatos: cuando cambia un bloque, Minecraft ya vuelve a construir
    // los trozos de alrededor, así que nunca se queda una hoja opaca "destapada")
    public static boolean isInner(BlockGetter level, BlockState state, BlockPos pos) {
        if (!enabled || !(state.getBlock() instanceof LeavesBlock)) {
            return false;
        }
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (Direction dir : DIRECTIONS) {
            next.setWithOffset(pos, dir);
            BlockState other = level.getBlockState(next);
            if (!(other.getBlock() instanceof LeavesBlock) && !other.isSolidRender(level, next)) {
                return false;
            }
        }
        return true;
    }
}
