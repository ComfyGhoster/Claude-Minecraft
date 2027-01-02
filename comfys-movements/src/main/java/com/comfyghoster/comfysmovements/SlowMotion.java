package com.comfyghoster.comfysmovements;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La zona lenta del esquive perfecto. No congela el mundo entero (eso pararía a todos los jugadores del servidor), sino
// lo que haya alrededor de quien esquivó:
// - mobs, animales y proyectiles: cámara lenta de verdad. Solo "viven" 1 de cada N ticks (se cancela su tick los demás)
// - otros jugadores: su movimiento lo calcula su propio ordenador, así que no se les puede saltar ticks; en su lugar se
//   les baja mucho la velocidad, la velocidad de ataque y el salto mientras dura
// Quien esquivó sigue a velocidad normal, igual que sus flechas y sus mascotas.
@EventBusSubscriber(modid = ComfysMovements.MODID)
public final class SlowMotion {
    private static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "slow_motion");
    // Jugadores a esta distancia (bloques) reciben el mensaje para ver el texto y el anillo
    private static final double MESSAGE_DISTANCE = 64.0;

    // Una entidad frenada: desde qué tick, hasta cuál y cada cuántos ticks se mueve
    private record Slow(int startTick, int endTick, int tickRate) {
    }

    private static final Map<Entity, Slow> SLOWED = new WeakHashMap<>();
    // Jugadores frenados y el tick en que se les quita
    private static final Map<ServerPlayer, Integer> SLOWED_PLAYERS = new WeakHashMap<>();
    // Hasta cuándo no se puede volver a frenar a cada entidad (para que dos jugadores no tengan a alguien frenado siempre)
    private static final Map<Entity, Integer> IMMUNE_UNTIL = new WeakHashMap<>();
    // Cuándo puede cada jugador volver a crear una zona
    private static final Map<ServerPlayer, Integer> ZONE_READY_AT = new WeakHashMap<>();

    private SlowMotion() {
    }

    // Esquive perfecto: el "¡Esquivado!" sale siempre; la zona, solo si ya pasó su cooldown
    public static void perfectDodge(ServerPlayer dodger) {
        perfectDodge(dodger, true);
    }

    public static void perfectDodge(ServerPlayer dodger, boolean text) {
        ServerLevel level = dodger.serverLevel();
        int now = dodger.server.getTickCount();
        float radius = Config.SLOW_ZONE_RADIUS.get().floatValue();
        int ticks = Config.toTicks(Config.SLOW_ZONE_SECONDS.get());
        int tickRate = Config.SLOW_ZONE_TICK_RATE.get();
        List<Integer> slowedIds = new ArrayList<>();
        List<Integer> bossIds = new ArrayList<>();

        Integer readyAt = ZONE_READY_AT.get(dodger);
        boolean zone = readyAt == null || now >= readyAt;
        if (zone) {
            // Con otro jugador cerca, la zona tarda más en volver a estar lista
            double playerDistance = Config.SLOW_ZONE_PLAYER_DISTANCE.get();
            boolean playersNear = level.players().stream().anyMatch(other -> other != dodger && !other.isSpectator()
                    && other.distanceToSqr(dodger) < playerDistance * playerDistance);
            double cooldown = playersNear ? Config.SLOW_ZONE_COOLDOWN_WITH_PLAYERS_SECONDS.get() : Config.SLOW_ZONE_COOLDOWN_SECONDS.get();
            ZONE_READY_AT.put(dodger, now + Config.toTicks(cooldown));
            int immunity = Config.toTicks(Config.SLOW_IMMUNITY_SECONDS.get());

            for (Entity entity : level.getEntities(dodger, dodger.getBoundingBox().inflate(radius),
                    candidate -> candidate.distanceToSqr(dodger) <= radius * radius)) {
                if (!canBeSlowed(entity, dodger, now)) {
                    continue;
                }
                // Los jefes (Wither, Dragón, Warden...) solo la mitad, para que no sea un truco que los rompa
                boolean boss = entity.getType().is(Tags.EntityTypes.BOSSES);
                int duration = boss ? Math.max(1, ticks / 2) : ticks;
                if (entity instanceof ServerPlayer player) {
                    slowPlayer(player, now + duration);
                } else {
                    SLOWED.put(entity, new Slow(now, now + duration, tickRate));
                }
                IMMUNE_UNTIL.put(entity, now + duration + immunity);
                (boss ? bossIds : slowedIds).add(entity.getId());
            }
            // Un sonido grave, como si el tiempo se frenara
            level.playSound(null, dodger.getX(), dodger.getY(), dodger.getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS,
                    1.0f, 0.6f);
        }
        PacketDistributor.sendToPlayersNear(level, null, dodger.getX(), dodger.getY(), dodger.getZ(), MESSAGE_DISTANCE,
                new PerfectDodgePayload(dodger.getId(), dodger.getX(), dodger.getY(), dodger.getZ(), radius, ticks, tickRate, zone,
                        slowedIds, bossIds, text));
    }

    private static boolean canBeSlowed(Entity entity, ServerPlayer dodger, int now) {
        if (!entity.isAlive()) {
            return false;
        }
        Integer immuneUntil = IMMUNE_UNTIL.get(entity);
        if (immuneUntil != null && now < immuneUntil) {
            return false;
        }
        if (entity instanceof Player player) {
            return Config.SLOW_OTHER_PLAYERS.get() && player instanceof ServerPlayer && !player.isSpectator() && !player.isCreative();
        }
        if (entity instanceof OwnableEntity pet && dodger.getUUID().equals(pet.getOwnerUUID())) {
            return false;
        }
        if (entity instanceof Projectile projectile) {
            return projectile.getOwner() != dodger;
        }
        return entity instanceof LivingEntity;
    }

    private static void slowPlayer(ServerPlayer player, int endTick) {
        double reduction = Config.SLOWED_PLAYER_SPEED_REDUCTION.get();
        // ADD_MULTIPLIED_TOTAL: -0,7 deja el 30 % de la velocidad final (también corriendo)
        addModifier(player, Attributes.MOVEMENT_SPEED, -reduction);
        addModifier(player, Attributes.ATTACK_SPEED, -reduction / 2.0);
        addModifier(player, Attributes.JUMP_STRENGTH, -reduction / 2.0);
        SLOWED_PLAYERS.put(player, endTick);
    }

    private static void addModifier(Player player, Holder<Attribute> attribute, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void removeModifiers(Player player) {
        for (Holder<Attribute> attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.ATTACK_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null) {
                instance.removeModifier(MODIFIER_ID);
            }
        }
    }

    // La cámara lenta de verdad: se cancela el tick de la entidad salvo 1 de cada "tickRate"
    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (SLOWED.isEmpty() || entity.level().isClientSide()) {
            return;
        }
        Slow slow = SLOWED.get(entity);
        if (slow == null) {
            return;
        }
        int now = entity.getServer().getTickCount();
        if (now >= slow.endTick() || !entity.isAlive()) {
            SLOWED.remove(entity);
            return;
        }
        if ((now - slow.startTick()) % slow.tickRate() != 0) {
            event.setCanceled(true);
            // El tiempo de invulnerabilidad tras recibir un golpe sigue corriendo a velocidad normal: si no, a un mob frenado
            // solo se le podría hacer daño una vez cada mucho y la cámara lenta no serviría para atacar
            if (entity.invulnerableTime > 0) {
                entity.invulnerableTime--;
            }
            if (entity instanceof LivingEntity living && living.hurtTime > 0) {
                living.hurtTime--;
            }
        }
    }

    // Quita la lentitud a los jugadores cuando se acaba
    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (SLOWED_PLAYERS.isEmpty()) {
            return;
        }
        int now = event.getServer().getTickCount();
        Iterator<Map.Entry<ServerPlayer, Integer>> iterator = SLOWED_PLAYERS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<ServerPlayer, Integer> entry = iterator.next();
            if (now >= entry.getValue() || entry.getKey().isRemoved()) {
                removeModifiers(entry.getKey());
                iterator.remove();
            }
        }
    }

    // Al reaparecer o volver del End el jugador es un objeto nuevo que puede copiar los atributos del anterior:
    // que nunca se quede frenado para siempre
    @SubscribeEvent
    static void onClone(PlayerEvent.Clone event) {
        removeModifiers(event.getEntity());
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        removeModifiers(event.getEntity());
    }
}
