package com.comfyghoster.comfysbehaviours.mechanics;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfysbehaviours.Config;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// VALLAS SALTABLES. En Minecraft, las vallas, las puertas de valla y los muros chocan hasta 1,5 bloques de alto (para que nada las salte),
// aunque se vean de 1 bloque: un jugador encima queda flotando medio bloque. Aquí, SOLO PARA JUGADORES, su colisión se recorta a 1
// bloque (justo lo que se ve): se saltan con un salto normal (sube 1,25) y encima se queda de pie sobre la valla de verdad.
// Las criaturas y los animales siguen con los 1,5 (los corrales funcionan igual). De lado no cambia nada (solo se quita lo de arriba).
// Lo usan los mixins de CrossCollisionBlock (vallas), FenceGateBlock y WallBlock, en el cliente y en el servidor por igual
public final class FenceHitbox {
    // La caja de 1 bloque con la que se recorta
    private static final VoxelShape ONE_BLOCK = Shapes.box(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
    // Formas ya recortadas (Minecraft reutiliza la misma forma para cada estado del bloque: se recorta una vez cada una)
    private static final Map<VoxelShape, VoxelShape> CLIPPED = new ConcurrentHashMap<>();

    private FenceHitbox() {
    }

    // ¿Es un jugador quien choca? (con la opción encendida)
    public static boolean appliesTo(CollisionContext context) {
        if (!(context instanceof EntityCollisionContext entityContext)) {
            return false;
        }
        Entity entity = entityContext.getEntity();
        return entity instanceof Player && Config.FENCE_HITBOX.get();
    }

    // La forma recortada a 1 bloque de alto
    public static VoxelShape clip(VoxelShape shape) {
        if (shape.isEmpty() || shape.max(Direction.Axis.Y) <= 1.0) {
            return shape;
        }
        return CLIPPED.computeIfAbsent(shape, s -> Shapes.join(s, ONE_BLOCK, BooleanOp.AND).optimize());
    }
}
