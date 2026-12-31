package com.comfyghoster.comfysmovements;

import java.util.Map;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL SERVIDOR: el hambre de más que gastan el CORRER RÁPIDO y el REMO RÁPIDO. La comida la lleva el servidor (si la quitara el
// cliente, se la volvería a poner), así que aquí se mide lo recorrido en cada tick y se cobra "agotamiento" (exhaustion: cada 4 puntos
// gastan medio muslo o la saturación) por cada bloque, igual que hace Minecraft al correr (0,1 por bloque) o nadar (0,01).
// Los clientes avisan al empezar y al terminar (FAST_SPRINT_START/END, FAST_ROW_START/END, ver ServerMoves)
@EventBusSubscriber(modid = ComfysMovements.MODID)
public final class ExtraExhaustion {
    // Más de esto en un tick no es correr ni remar: es un teletransporte (o una barca lanzada por el hielo) y no se cobra
    private static final double MAX_STEP = 1.5;

    private static final Map<ServerPlayer, Boolean> FAST_SPRINT = PlayerMaps.create();
    private static final Map<ServerPlayer, Boolean> FAST_ROW = PlayerMaps.create();
    // Dónde estaba (él o su barca) el tick anterior
    private static final Map<ServerPlayer, Vec3> LAST_POS = PlayerMaps.create();

    private ExtraExhaustion() {
    }

    public static void setFastSprint(ServerPlayer player, boolean on) {
        if (on) {
            FAST_SPRINT.put(player, true);
        } else {
            FAST_SPRINT.remove(player);
        }
    }

    // Empieza o deja de remar rápido; se cuenta a los demás (ven los remos más rápidos). El final se manda siempre
    public static void setFastRow(ServerPlayer player, boolean on) {
        on = on && Config.FAST_ROW.get() && player.getVehicle() instanceof Boat;
        boolean was = FAST_ROW.containsKey(player);
        if (on) {
            FAST_ROW.put(player, true);
        } else {
            FAST_ROW.remove(player);
        }
        if (on != was || !on) {
            Move move = on ? Move.FAST_ROW_START : Move.FAST_ROW_END;
            PacketDistributor.sendToPlayersTrackingEntity(player, new MoveAnimPayload(player.getId(), move.ordinal()));
        }
    }

    // Al morir o cambiar de dimensión (PlayerStates): se olvida, y se avisa a los que ya lo estén viendo
    static void clear(ServerPlayer player) {
        LAST_POS.remove(player);
        if (FAST_SPRINT.remove(player) != null) {
            PacketDistributor.sendToPlayersTrackingEntity(player, new MoveAnimPayload(player.getId(), Move.FAST_SPRINT_END.ordinal()));
        }
        if (FAST_ROW.containsKey(player)) {
            setFastRow(player, false);
        }
    }

    // Alguien empieza a ver a un jugador que ya corría o remaba rápido: se le cuenta (el aviso de empezar no le llegó)
    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer target) || !(event.getEntity() instanceof ServerPlayer watcher)) {
            return;
        }
        if (FAST_SPRINT.containsKey(target)) {
            PacketDistributor.sendToPlayer(watcher, new MoveAnimPayload(target.getId(), Move.FAST_SPRINT_START.ordinal()));
        }
        if (FAST_ROW.containsKey(target)) {
            PacketDistributor.sendToPlayer(watcher, new MoveAnimPayload(target.getId(), Move.FAST_ROW_START.ordinal()));
        }
    }

    // ¿Corre rápido (según el último aviso de su cliente)? El dash potenciado suena más fuerte (ServerMoves)
    public static boolean isFastSprinting(ServerPlayer player) {
        return FAST_SPRINT.containsKey(player) && player.isSprinting();
    }

    public static boolean isRowingFast(ServerPlayer player) {
        return FAST_ROW.containsKey(player);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean row = FAST_ROW.containsKey(player);
        // Se bajó de la barca (o ya no la conduce): deja de remar rápido aunque no haya llegado el aviso
        if (row && !(player.getVehicle() instanceof Boat boat && boat.getControllingPassenger() == player)) {
            setFastRow(player, false);
            row = false;
        }
        boolean sprint = !row && FAST_SPRINT.containsKey(player) && player.isSprinting() && !player.isPassenger()
                && !player.isInWater() && !player.getAbilities().flying;
        if (!row && !sprint) {
            LAST_POS.remove(player);
            return;
        }
        Entity mover = row ? player.getVehicle() : player;
        Vec3 pos = mover.position();
        Vec3 last = LAST_POS.put(player, pos);
        if (last == null || !player.isAlive()) {
            return;
        }
        // Solo lo horizontal, como Minecraft al correr
        double dx = pos.x - last.x;
        double dz = pos.z - last.z;
        double step = Math.sqrt(dx * dx + dz * dz);
        if (step <= 0.0 || step > MAX_STEP) {
            return;
        }
        double perBlock;
        if (row) {
            // En tierra o en el hielo no se rema (la barca no va más rápido), así que tampoco cansa de más
            perBlock = mover instanceof RowingBoat boat && boat.comfysmovements$rowingInWater() ? Config.FAST_ROW_EXHAUSTION.get() : 0.0;
        } else {
            perBlock = Config.FAST_SPRINT.get() ? Config.FAST_SPRINT_EXHAUSTION.get() : 0.0;
        }
        if (perBlock > 0.0) {
            // (en creativo no hace nada: Minecraft ya lo ignora)
            player.causeFoodExhaustion((float) (step * perBlock));
        }
    }
}
