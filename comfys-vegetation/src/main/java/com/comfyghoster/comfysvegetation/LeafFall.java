package com.comfyghoster.comfysvegetation;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// Dentro de las hojas no se cae a lo bruto: la caída se amortigua (el daño de caída lo calcula el servidor, así que se borra aquí)
public final class LeafFall {
    // Hojas que el cliente tiene vaciadas ahora mismo para que la cámara se vea bien (client/CameraCarve): siguen contando como hojas
    public static final java.util.Set<BlockPos> CARVED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    // Quién está \"hundiéndose\": cayó desde alto hacia unas hojas. No se queda de pie encima: las atraviesa bajando solo hasta el suelo
    public static final java.util.Set<java.util.UUID> SINKERS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private LeafFall() {
    }

    // ¿Tiene el cuerpo del jugador dentro de hojas? (a la altura de los pies o del pecho)
    public static boolean inLeaves(Player player) {
        for (double dy : new double[] { 0.1, 0.9, 1.5 }) {
            BlockPos pos = BlockPos.containing(player.getX(), player.getY() + dy, player.getZ());
            if (player.level().getBlockState(pos).is(BlockTags.LEAVES) || CARVED.contains(pos)) {
                return true;
            }
        }
        return false;
    }

    // Sin daño de caída sobre hojas (encima de ellas o dentro)
    @SubscribeEvent
    public static void onFall(net.neoforged.neoforge.event.entity.living.LivingFallEvent event) {
        net.minecraft.world.entity.LivingEntity entity = event.getEntity();
        if (!Config.PASSABLE_LEAVES.get()) {
            return;
        }
        for (double dy : new double[] { -0.2, 0.1, 0.9 }) {
            if (entity.level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() + dy, entity.getZ())).is(BlockTags.LEAVES)) {
                event.setDamageMultiplier(0.0f);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        // Una caída larga (sinkFallDistance) hacia unas hojas: se hunde en ellas en vez de quedarse encima (en los dos lados
        // igual: lo decide la distancia caída, que cuentan el cliente y el servidor)
        if (Config.PASSABLE_LEAVES.get() && !player.onGround() && player.fallDistance >= Config.SINK_FALL_DISTANCE.get()
                && !player.isInWater() && !player.getAbilities().flying) {
            SINKERS.add(player.getUUID());
        } else if (player.onGround() || player.isInWater() || player.getAbilities().flying || player.isSpectator()) {
            SINKERS.remove(player.getUUID());
        }
        if (!player.level().isClientSide && Config.PASSABLE_LEAVES.get() && inLeaves(player)) {
            player.resetFallDistance();
        }
    }

    // Cualquier otra criatura (no jugadores) también: dentro de las hojas va más despacio y cae poco a poco; si cae desde alto se
    // hunde sola hasta el suelo. (Su movimiento lo lleva el servidor)
    @SubscribeEvent
    public static void onEntityTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity entity) || entity instanceof Player
                || entity.level().isClientSide || !Config.PASSABLE_LEAVES.get()) {
            return;
        }
        if (!entity.onGround() && entity.fallDistance >= Config.SINK_FALL_DISTANCE.get() && !entity.isInWater()) {
            SINKERS.add(entity.getUUID());
        } else if (entity.onGround() || entity.isInWater()) {
            SINKERS.remove(entity.getUUID());
        }
        boolean inside = false;
        for (double dy : new double[] { 0.1, 0.6 }) {
            if (entity.level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() + dy, entity.getZ())).is(BlockTags.LEAVES)) {
                inside = true;
            }
        }
        if (inside && !entity.onGround()) {
            net.minecraft.world.phys.Vec3 motion = entity.getDeltaMovement();
            double limit = SINKERS.contains(entity.getUUID()) ? -0.2 : -0.06;
            entity.setDeltaMovement(motion.x * 0.8, Math.max(motion.y, limit), motion.z * 0.8);
            entity.resetFallDistance();
        }
    }
}