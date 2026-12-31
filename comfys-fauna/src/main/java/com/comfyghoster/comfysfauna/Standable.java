package com.comfyghoster.comfysfauna;

import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

// QUÉ ANIMALES SE PUEDEN PISAR y cómo se encuentra el que tienes debajo. Los pisables son los de la etiqueta comfysfauna:standable (de
// serie el cerdo; un paquete de datos puede añadir la vaca, la oveja...). Son sólidos como un bloque para los jugadores: el cuerpo del
// animal (su caja) se trata igual que la de un barco
public final class Standable {
    public static final TagKey<EntityType<?>> TAG = TagKey.create(Registries.ENTITY_TYPE, ComfysFauna.id("standable"));

    private Standable() {
    }

    public static boolean is(Entity entity) {
        return Config.standable && entity instanceof LivingEntity living && living.isAlive() && !living.isVehicle()
                && entity.getType().is(TAG);
    }

    // ¿Puede "mover" chocar con "animal" como con un suelo? Los jugadores sí; las demás criaturas solo si la opción lo permite; dos
    // animales pisables nunca chocan entre sí (si no, una piara se quedaría atascada)
    public static boolean blocks(Entity mover, Entity animal) {
        if (!is(animal) || mover.isSpectator() || mover.noPhysics) {
            return false;
        }
        if (mover instanceof Player) {
            return true;
        }
        return Config.mobsStand && mover instanceof LivingEntity && !is(mover);
    }

    // El animal pisable sobre el que está de pie (sus pies tocan la parte de arriba de su caja), o null
    public static Entity below(Entity entity) {
        AABB feet = entity.getBoundingBox();
        AABB probe = new AABB(feet.minX + 0.01, feet.minY - 0.08, feet.minZ + 0.01, feet.maxX - 0.01, feet.minY + 0.02, feet.maxZ - 0.01);
        List<Entity> found = entity.level().getEntities(entity, probe, Standable::is);
        Entity best = null;
        double top = Double.NEGATIVE_INFINITY;
        for (Entity e : found) {
            double y = e.getBoundingBox().maxY;
            if (y <= feet.minY + 0.05 && y > top) {
                top = y;
                best = e;
            }
        }
        return best;
    }
}
