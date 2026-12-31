package com.comfyghoster.comfysmovements;

import java.util.Map;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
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
    private static final int SLIDE_SAFETY_TICKS = 20 * 120;
    private static final int CLIMB_SAFETY_TICKS = 20 * 120;

    // La clave es el jugador y el valor, su tickCount al empezar. En un mundo de un jugador el cliente y el servidor van
    // en hilos distintos: por eso son mapas seguros entre hilos (PlayerMaps). Y cada lado tiene SU mapa: el jugador del
    // cliente y el del servidor son objetos distintos pero con el mismo número de entidad, y Minecraft los da por iguales.
    // Con un solo mapa, al levantarse el cliente borraba también la entrada del servidor, y el servidor lo dejaba gateando
    private static final SideMap SLIDING = new SideMap();
    private static final SideMap CRAWLING = new SideMap();
    private static final Map<ServerPlayer, Integer> CLIMBING = PlayerMaps.create();
    // Nado rápido que el jugador ha empezado en la superficie (solo servidor): valor = tick en que empezó y, en el segundo
    // elemento, 1 si ya se le ha visto correr (el aviso de correr y el de nadar llegan por mensajes distintos)
    private static final Map<ServerPlayer, int[]> FAST_SWIM = PlayerMaps.create();
    // Si el aviso de correr no llega en este tiempo (ticks), se da por falso
    private static final int FAST_SWIM_SPRINT_WAIT_TICKS = 10;

    private static final class SideMap {
        private final Map<Player, Integer> client = PlayerMaps.create();
        private final Map<Player, Integer> server = PlayerMaps.create();

        private Map<Player, Integer> of(Player player) {
            return player.level().isClientSide() ? client : server;
        }

        boolean containsKey(Player player) {
            return of(player).containsKey(player);
        }

        Integer get(Player player) {
            return of(player).get(player);
        }

        void put(Player player, int tick) {
            of(player).put(player, tick);
        }

        Integer remove(Player player) {
            return of(player).remove(player);
        }
    }

    private PlayerStates() {
    }

    public static boolean isSliding(Player player) {
        return SLIDING.containsKey(player);
    }

    public static boolean isCrawling(Player player) {
        return CRAWLING.containsKey(player);
    }

    // La postura que manda este mod ahora mismo (null = la que decida Minecraft). La aplica PlayerPoseMixin en cada tick:
    // deslizándose, agachado (con el tamaño de gatear, ver onSize); gateando, la de gatear (Minecraft la llama SWIMMING)
    public static Pose ownPose(Player player) {
        if (isSliding(player)) {
            return Pose.CROUCHING;
        }
        if (isCrawling(player)) {
            return Pose.SWIMMING;
        }
        return null;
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

    // Se olvida todo lo que estuviera haciendo (solo servidor): al morir y al cambiar de dimensión, su cliente crea un jugador nuevo que ya
    // no se desliza ni gatea y no manda los avisos de "fin". Sin esto, el servidor lo seguía creyendo encogido
    private static void clear(ServerPlayer player) {
        setSliding(player, false);
        setCrawling(player, false);
        CLIMBING.remove(player);
        FAST_SWIM.remove(player);
        ExtraExhaustion.clear(player);
    }

    // (la última en mirar: si otro mod evita la muerte, el aviso se cancela y no llega aquí)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clear(player);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clear(player);
        }
    }

    // Nado rápido en la superficie. Minecraft solo deja EMPEZAR a nadar rápido con la cabeza bajo el agua (en el servidor, Entity.
    // updateSwimming); una vez nadando sigue en la superficie. Este mod deja empezar con una sola pulsación de correr también
    // arriba (el cliente ya lo hace en su pantalla): aquí el servidor le pone la marca de "nadando" a quien lo ha pedido, para que
    // tenga la misma postura (0,6 de alto: si no, el servidor lo creería más alto que el cliente) y los demás lo vean nadar rápido
    public static void setFastSwim(ServerPlayer player, boolean fast) {
        if (fast) {
            FAST_SWIM.put(player, new int[] { player.tickCount, player.isSprinting() ? 1 : 0 });
        } else {
            FAST_SWIM.remove(player);
        }
    }

    // Se mira ANTES del tick del jugador: durante él, Minecraft vuelve a decidir si nada (y lo mantiene si ya nadaba)
    @SubscribeEvent
    static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        int[] state = FAST_SWIM.get(player);
        if (state == null) {
            return;
        }
        if (!player.isInWater() || player.isPassenger() || !player.isAlive()) {
            FAST_SWIM.remove(player);
        } else if (player.isSprinting()) {
            state[1] = 1;
            if (!player.isSwimming()) {
                player.setSwimming(true);
            }
        } else if (state[1] == 1 || player.tickCount - state[0] > FAST_SWIM_SPRINT_WAIT_TICKS) {
            // Dejó de correr (o nunca llegó a hacerlo): deja de nadar rápido
            FAST_SWIM.remove(player);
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
        } else if (slideStart != null && player.onGround() && !player.isInWater() && player.tickCount % 2 == 0) {
            // Deslizándose por el suelo: humo de hoguera que sale de los pies y se queda atrás (lo ven todos)
            var motion = player.getDeltaMovement();
            for (int i = 0; i < 2; i++) {
                double side = (player.getRandom().nextDouble() - 0.5) * 0.5;
                player.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        player.getX() + side - motion.x, player.getY() + 0.1, player.getZ() + side - motion.z, 0,
                        -motion.x * 0.3, 0.025, -motion.z * 0.3, 1.0);
            }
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
