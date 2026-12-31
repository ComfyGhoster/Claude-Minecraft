package com.comfyghoster.comfyscombat;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;

// Arco a caballo (lo usa mixin/HorseBowSteerMixin): ¿está el jinete tensando el arco o cargando la ballesta? Y el avance que llevaba
// cada caballo cuando se soltaron las riendas
public final class HorseBow {
    // Uno por lado (0 = servidor, 1 = cliente): en un mundo de un jugador los dos corren a la vez en hilos distintos, y el caballo del cliente
    // y el del servidor cuentan como el mismo (tienen el mismo número), así que con un solo mapa se pisaban
    private static final List<Map<AbstractHorse, Float>> LOCKED = List.of(new WeakHashMap<>(), new WeakHashMap<>());
    private static final List<Map<AbstractHorse, Float>> YAW = List.of(new WeakHashMap<>(), new WeakHashMap<>());

    private static Map<AbstractHorse, Float> of(List<Map<AbstractHorse, Float>> sides, AbstractHorse horse) {
        return sides.get(horse.level().isClientSide ? 1 : 0);
    }

    private HorseBow() {
    }

    public static boolean drawing(LivingEntity rider) {
        return rider.isUsingItem() && (rider.getUseItem().getItem() instanceof BowItem || rider.getUseItem().getItem() instanceof CrossbowItem)
                && Config.BOW_LOCKS_HORSE.get();
    }

    // El avance guardado (o, la primera vez, el que lleva ahora)
    public static float lockedForward(AbstractHorse horse, float now) {
        return of(LOCKED, horse).computeIfAbsent(horse, h -> Math.max(0.0f, now));
    }

    // El rumbo guardado (o, la primera vez, el que lleva ahora)
    public static float lockedYaw(AbstractHorse horse, float now) {
        return of(YAW, horse).computeIfAbsent(horse, h -> now);
    }

    public static void release(AbstractHorse horse) {
        of(LOCKED, horse).remove(horse);
        of(YAW, horse).remove(horse);
    }
}
