package com.comfyghoster.comfysworkshop;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

// La mesa que el jugador acaba de tocar (solo se usa en el cliente: sirve para saber hacia dónde mover la cámara).
// Son solo datos, así que es seguro que esta clase exista también en un servidor
public final class TableTarget {
    public static volatile BlockPos pos;
    public static volatile Direction facing = Direction.NORTH;

    private TableTarget() {
    }

    public static void set(BlockPos newPos, Direction newFacing) {
        pos = newPos.immutable();
        facing = newFacing;
    }
}
