package com.comfyghoster.comfysscarymonsters.crawl;

import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// Zombis que gatean (lado del servidor: aquí se decide QUIÉN gatea y CUÁNDO).
//
// Cómo funciona: Minecraft ya tiene una postura "tumbado" (Pose.SWIMMING, la que usa el jugador al nadar o al meterse por
// un hueco de 1 bloque). Ponérsela a un zombi tiene tres ventajas: (1) la postura viaja sola a los jugadores, así que el
// cliente sabe que tiene que dibujarlo tumbado sin mensajes propios; (2) con el evento EntityEvent.Size le damos una caja de
// colisión baja (0,6 bloques), así que cabe por huecos de 1 bloque; (3) el buscador de caminos de Minecraft mira la altura
// del mob, así que con esa caja baja YA encuentra caminos por esos huecos sin programar nada más.
//
// Hay dos tipos de gateo:
// - "sin piernas" (legless): un zombi muy herido cae y gatea para siempre (se guarda en sus datos). También algunos nacen así.
// - "por un hueco" (tunnel): un zombi que no puede llegar hasta ti andando prueba si llegaría tumbado; si sí, se tumba, pasa
//   por el hueco y se levanta en cuanto vuelve a caber de pie.
public final class CrawlLogic {
    // Modificador de velocidad (más lento al gatear). "Transitorio": no se guarda, se vuelve a poner al cargar el zombi
    private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "crawl_speed");
    // Datos guardados en el propio zombi (dentro de su NBT, en la parte que NeoForge reserva a los mods)
    private static final String TAG_LEGLESS = ComfysScaryMonsters.MODID + ":Legless";
    private static final String TAG_HURT_ROLLED = ComfysScaryMonsters.MODID + ":CrawlRolled";
    private static final String TAG_SPAWN_ROLLED = ComfysScaryMonsters.MODID + ":SpawnRolled";
    // Está pasando tumbado por un hueco: si el mundo se cierra justo entonces, al volver sigue tumbado (de pie se asfixiaría en el techo)
    private static final String TAG_TUNNEL = ComfysScaryMonsters.MODID + ":Tunnel";
    // Caja de un zombi tumbado: como la del jugador cuando gatea
    private static final EntityDimensions CRAWL_SIZE = EntityDimensions.scalable(0.6F, 0.6F).withEyeHeight(0.4F);

    // Cada cuántos ticks se comprueba (20 ticks = 1 segundo)
    private static final int TUNNEL_CHECK_TICKS = 20;
    private static final int STAND_CHECK_TICKS = 10;
    // Pausa tras probar un camino tumbado sin éxito / tras levantarse (para no estar subiendo y bajando sin parar)
    private static final int TUNNEL_RETRY_TICKS = 40;
    private static final int STAND_COOLDOWN_TICKS = 60;
    // Nodos del camino por delante que tienen que tener techo libre para levantarse
    private static final int HEADROOM_NODES_AHEAD = 3;

    // Estado de cada zombi mientras está cargado. WeakHashMap: si el zombi desaparece, su entrada se borra sola
    private static final Map<Mob, State> STATES = new WeakHashMap<>();

    private static final class State {
        boolean legless;
        boolean tunnel;
        long nextTunnelTry;
        // (OJO: nada aquí puede apuntar al zombi, o WeakHashMap no lo soltaría nunca y se iría llenando la memoria)
    }

    private CrawlLogic() {
    }

    // ¿Puede gatear este mob? (está en la lista de la config, es adulto y está vivo)
    public static boolean canCrawl(Entity entity) {
        return entity instanceof Mob mob && !mob.isBaby() && Config.isScaryZombie(mob.getType());
    }

    // ---- Eventos

    // Tamaño de la caja de colisión: tumbado = bajo. Se llama en los dos lados (servidor y cliente) cada vez que cambia la postura
    public static void onSize(EntityEvent.Size event) {
        if (event.getPose() == Pose.SWIMMING && canCrawl(event.getEntity())) {
            event.setNewSize(CRAWL_SIZE.scale(((Mob) event.getEntity()).getScale()));
        }
    }

    // Al aparecer o cargarse un zombi: tirada de "nace gateando" (una vez en su vida) y, si estaba sin piernas, sigue igual
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !Config.CRAWL_ENABLED.get() || !canCrawl(event.getEntity())) {
            return;
        }
        Mob mob = (Mob) event.getEntity();
        CompoundTag data = mob.getPersistentData();
        if (!data.getBoolean(TAG_SPAWN_ROLLED)) {
            data.putBoolean(TAG_SPAWN_ROLLED, true);
            if (!event.loadedFromDisk() && mob.getRandom().nextDouble() < Config.SPAWN_CRAWLER_CHANCE.get()) {
                data.putBoolean(TAG_LEGLESS, true);
            }
        }
        if (data.getBoolean(TAG_LEGLESS)) {
            startCrawl(mob, true);
        } else if (data.getBoolean(TAG_TUNNEL)) {
            // (se levanta solo en cuanto quepa de pie: ver tryStandUp)
            startCrawl(mob, false);
        }
    }

    // Al cerrar el mundo: olvida a sus zombis
    public static void clear() {
        STATES.clear();
    }

    // Tras recibir daño: si se queda muy herido, una tirada (solo una por zombi) para caer y gatear
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !Config.CRAWL_ENABLED.get() || !entity.isAlive() || !canCrawl(entity)) {
            return;
        }
        Mob mob = (Mob) entity;
        CompoundTag data = mob.getPersistentData();
        if (data.getBoolean(TAG_LEGLESS) || data.getBoolean(TAG_HURT_ROLLED)) {
            return;
        }
        if (mob.getHealth() > mob.getMaxHealth() * Config.LEGLESS_HEALTH_PERCENT.get() / 100.0F) {
            return;
        }
        data.putBoolean(TAG_HURT_ROLLED, true);
        if (mob.getRandom().nextDouble() < Config.LEGLESS_CHANCE.get()) {
            makeLegless(mob);
        }
    }

    // Cada tick de cada mob (en el servidor)
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        State state = STATES.get(mob);
        if (!Config.CRAWL_ENABLED.get()) {
            // Si se apaga la opción en mitad de la partida, todos se levantan
            if (state != null && (state.legless || state.tunnel)) {
                state.legless = false;
                state.tunnel = false;
                standUp(mob);
            }
            return;
        }
        if (!mob.isAlive() || !canCrawl(mob)) {
            return;
        }
        long now = mob.level().getGameTime();
        // Repartimos las comprobaciones entre ticks distintos para cada zombi (así no lo hacen todos a la vez)
        long tick = now + mob.getId();
        if (state != null && (state.legless || state.tunnel)) {
            keepCrawlPose(mob);
            if (state.tunnel && !state.legless && tick % STAND_CHECK_TICKS == 0) {
                tryStandUp(mob, state, now);
            }
        } else if (Config.TUNNEL_CRAWL.get() && tick % TUNNEL_CHECK_TICKS == 0
                && (state == null || now >= state.nextTunnelTry)) {
            tryTunnel(mob, now);
        }
    }

    // ---- Usado también por el comando /scarymonsters

    // Cae al suelo y gatea para siempre
    public static void makeLegless(Mob mob) {
        mob.getPersistentData().putBoolean(TAG_LEGLESS, true);
        startCrawl(mob, true);
        mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.HOSTILE_BIG_FALL, mob.getSoundSource(), 0.8F, 0.9F);
    }

    // Se levanta (quita también el "sin piernas")
    public static void forceStand(Mob mob) {
        mob.getPersistentData().remove(TAG_LEGLESS);
        State state = STATES.get(mob);
        if (state != null) {
            state.legless = false;
            state.tunnel = false;
            state.nextTunnelTry = mob.level().getGameTime() + STAND_COOLDOWN_TICKS;
        }
        standUp(mob);
    }

    // ---- Interno

    private static void startCrawl(Mob mob, boolean legless) {
        State state = STATES.computeIfAbsent(mob, m -> new State());
        if (legless) {
            state.legless = true;
        } else {
            state.tunnel = true;
            mob.getPersistentData().putBoolean(TAG_TUNNEL, true);
        }
        setSpeed(mob, state.legless ? Config.LEGLESS_SPEED.get() : Config.TUNNEL_SPEED.get());
        keepCrawlPose(mob);
    }

    // Mantiene la postura tumbada (otras cosas del juego, como montarse en algo, la cambian a "de pie")
    private static void keepCrawlPose(Mob mob) {
        if (mob.isPassenger()) {
            if (mob.getPose() == Pose.SWIMMING) {
                mob.setPose(Pose.STANDING);
            }
        } else if (mob.getPose() != Pose.SWIMMING) {
            mob.setPose(Pose.SWIMMING);
        }
    }

    private static void standUp(Mob mob) {
        mob.getPersistentData().remove(TAG_TUNNEL);
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ID);
        }
        if (mob.getPose() == Pose.SWIMMING) {
            mob.setPose(Pose.STANDING);
        }
    }

    // multiplier = 0,5 → la mitad de rápido
    private static void setSpeed(Mob mob, double multiplier) {
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(SPEED_ID, multiplier - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    // ¿Tiene un objetivo al que NO llega andando, pero sí llegaría tumbado? Entonces se tumba y va por ese camino
    private static void tryTunnel(Mob mob, long now) {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || !mob.onGround() || mob.isInWater() || mob.isPassenger()) {
            return;
        }
        double distSqr = mob.distanceToSqr(target);
        if (distSqr < 2.5 * 2.5 || distSqr > 32 * 32) {
            return;
        }
        Path current = mob.getNavigation().getPath();
        if (current != null && current.canReach()) {
            return; // llega andando: nada que hacer
        }
        State state = STATES.computeIfAbsent(mob, m -> new State());
        state.nextTunnelTry = now + TUNNEL_RETRY_TICKS;
        // Navegador aparte para "probar" el camino tumbado sin estropear el que el zombi está siguiendo
        GroundPathNavigation probe = new GroundPathNavigation(mob, mob.level());
        // Probamos con la caja baja (la postura cambia la caja al instante) y, si no sirve, la devolvemos en el mismo tick:
        // así los jugadores ni lo ven
        mob.setPose(Pose.SWIMMING);
        Path crawlPath = probe.createPath(target, 0);
        if (crawlPath != null && crawlPath.canReach()) {
            startCrawl(mob, false);
            mob.getNavigation().moveTo(crawlPath, 1.0);
        } else {
            mob.setPose(Pose.STANDING);
        }
    }

    // Se levanta si cabe de pie aquí y los próximos pasos del camino también tienen techo libre
    private static void tryStandUp(Mob mob, State state, long now) {
        if (!roomToStand(mob)) {
            return;
        }
        Path path = mob.getNavigation().getPath();
        if (mob.getTarget() != null && path != null && !path.isDone()) {
            int end = Math.min(path.getNodeCount(), path.getNextNodeIndex() + HEADROOM_NODES_AHEAD);
            for (int i = path.getNextNodeIndex(); i < end; i++) {
                if (!headroom(mob.level(), path.getNodePos(i))) {
                    return;
                }
            }
        }
        state.tunnel = false;
        state.nextTunnelTry = now + STAND_COOLDOWN_TICKS;
        standUp(mob);
    }

    // ¿Cabe de pie donde está ahora?
    private static boolean roomToStand(Mob mob) {
        AABB box = mob.getType().getDimensions().scale(mob.getScale()).makeBoundingBox(mob.position()).deflate(1.0E-4);
        return mob.level().noCollision(mob, box);
    }

    // ¿El bloque de encima de este paso del camino está libre? (para que quepa la cabeza de pie)
    private static boolean headroom(Level level, BlockPos node) {
        BlockPos above = node.above();
        return level.getBlockState(above).getCollisionShape(level, above).isEmpty();
    }
}
