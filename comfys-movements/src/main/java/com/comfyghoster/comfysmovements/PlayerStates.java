package com.comfyghoster.comfysmovements;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// Estados de los jugadores que importan tanto en su ordenador como en el servidor:
// - deslizándose: el jugador mide 0,6 bloques (como al gatear) para pasar por huecos de 1 bloque, pero se le ve agachado
//   (si se le dejara la postura de gatear, Minecraft lo dibujaría tumbado boca abajo). Tiene que hacerse en los dos lados:
//   si el servidor creyera que mide 1,5, no le dejaría meterse en el hueco
// - gateando (V): postura de gatear forzada, también en los dos lados (y así los demás jugadores lo ven tumbado)
// - escalando (solo servidor): mientras está agarrado a la pared no acumula caída
@EventBusSubscriber(modid = ComfysMovements.MODID)
public final class PlayerStates {
    private static final EntityDimensions SLIDE_SIZE = EntityDimensions.scalable(0.6f, 0.6f).withEyeHeight(0.5f);
    // Seguridad por si se pierde el aviso de "fin": nadie se queda encogido ni escalando para siempre (ticks)
    private static final int SLIDE_SAFETY_TICKS = 200;
    private static final int CLIMB_SAFETY_TICKS = 20 * 120;

    // En un mundo de un jugador el cliente y el servidor van en hilos distintos y usan los dos este mapa: por eso es
    // "synchronized" (seguro entre hilos). La clave es el jugador y el valor, su tickCount al empezar
    private static final Map<Player, Integer> SLIDING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Integer> CRAWLING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ServerPlayer, Integer> CLIMBING = new WeakHashMap<>();

    private PlayerStates() {
    }

    public static boolean isSliding(Player player) {
        return SLIDING.containsKey(player);
    }

    public static boolean isCrawling(Player player) {
        return CRAWLING.containsKey(player);
    }

    // Gatear (V): la postura de gatear de Minecraft (0,6 bloques de alto, cabe por huecos de 1 bloque). Al dejar de gatear
    // bajo un techo bajo, Minecraft lo mantiene gateando solo hasta que haya sitio para levantarse
    public static void setCrawling(Player player, boolean crawling) {
        if (crawling) {
            CRAWLING.put(player, player.tickCount);
            player.setForcedPose(Pose.SWIMMING);
        } else if (CRAWLING.remove(player) != null) {
            player.setForcedPose(isSliding(player) ? Pose.CROUCHING : null);
        }
    }

    public static void setSliding(Player player, boolean sliding) {
        if (sliding) {
            SLIDING.put(player, player.tickCount);
            player.setForcedPose(Pose.CROUCHING);
            player.refreshDimensions();
            return;
        }
        if (SLIDING.remove(player) == null) {
            return;
        }
        if (isCrawling(player)) {
            player.setForcedPose(Pose.SWIMMING);
            player.refreshDimensions();
            return;
        }
        player.setForcedPose(null);
        // Al terminar debajo de un hueco no cabe ni agachado: se queda gateando, como en Minecraft normal
        Pose pose = fits(player, Pose.STANDING) ? Pose.STANDING : fits(player, Pose.CROUCHING) ? Pose.CROUCHING : Pose.SWIMMING;
        player.setPose(pose);
        player.refreshDimensions();
    }

    private static boolean fits(Player player, Pose pose) {
        return player.level().noCollision(player, player.getDimensions(pose).makeBoundingBox(player.position()).deflate(1.0E-7));
    }

    public static void setClimbing(ServerPlayer player, boolean climbing) {
        if (climbing) {
            CLIMBING.putIfAbsent(player, player.tickCount);
        } else {
            CLIMBING.remove(player);
        }
    }

    // Mientras se desliza, Minecraft le calcula este tamaño en vez del de la postura
    @SubscribeEvent
    static void onSize(EntityEvent.Size event) {
        if (event.getEntity() instanceof Player player && SLIDING.containsKey(player)) {
            event.setNewSize(SLIDE_SIZE);
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Integer slideStart = SLIDING.get(player);
        if (slideStart != null && player.tickCount - slideStart > SLIDE_SAFETY_TICKS) {
            setSliding(player, false);
        }
        Integer climbStart = CLIMBING.get(player);
        if (climbStart != null) {
            if (player.onGround() || player.tickCount - climbStart > CLIMB_SAFETY_TICKS) {
                CLIMBING.remove(player);
            } else {
                player.resetFallDistance();
            }
        }
    }
}
