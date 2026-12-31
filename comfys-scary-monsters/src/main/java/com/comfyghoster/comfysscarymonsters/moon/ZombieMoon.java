package com.comfyghoster.comfysscarymonsters.moon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.ModSounds;
import com.comfyghoster.comfysscarymonsters.horde.HordeHunt;
import com.comfyghoster.comfysscarymonsters.horde.HordeSpawner;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LA LUNA ZOMBIE (lado del SERVIDOR: aquí se decide y aquí pasa todo lo de jugar). Algunas noches, al azar (ver MoonRules: con la
// semilla del mundo; puede ser desde la primera noche, nunca dos seguidas ni con luna de sangre), en el Overworld:
// 1) MÁS ZOMBIS: cada zombi que aparece de forma natural trae a otros a su lado (zombieMoonSpawnMultiplier), y cada cierto tiempo
//    una HORDA PEQUEÑA aparece fuera de tu vista, a 22-40 bloques, y va hacia ti (HordeHunt). Al acercarse usan el sigilo: tienen que
//    verte para atacarte, así que esconderse sigue sirviendo
// 2) SUSTITUCIÓN: parte de los otros monstruos nocturnos (esqueletos, arañas, creepers, brujas...) salen como zombis: momificados en
//    biomas cálidos, ahogados en el agua y algún aldeano zombi
// 3) ZOMBIS MÁS FUERTES: los que aparecen esa noche son algo más rápidos, con más vida y algo de armadura, y rompen las puertas antes
//    (el aporreo de puertas de este mod ya funciona en cualquier dificultad)
// Todo con las reglas de siempre: solo a oscuras, nada en Pacífico ni con doMobSpawning apagado, con el tope de monstruos del mundo
// (más un margen) y el de zombis cerca, y sin aparecer dentro de las aldeas (zombieMoonSpareVillages).
// Eficiente: nada recorre el mundo cada tick; una comprobación por segundo y una horda cada ~30 s por jugador.
// El cliente se entera con MoonSyncPayload (la semilla no se manda); otros mods preguntan con api.LunarEventsApi
public final class ZombieMoon {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final ResourceLocation BOOST = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "zombie_moon");
    private static final double HORDE_MIN_DIST = 22.0;
    private static final double HORDE_MAX_DIST = 40.0;
    private static final double HORDE_FAR_DIST = 32.0;
    private static final double HORDE_SPREAD = 4.0;
    private static final int HORDE_HUNT_TICKS = 20 * 120;
    private static final double VILLAGER_CHANCE = 0.12;
    private static final double CAP_RADIUS = 64.0;

    // Para las pruebas (/scarymonsters zombiemoon on|off|auto): null = lo que toque
    public static Boolean forced;

    // Lo último que se mandó a los clientes, y si la luna estaba "en marcha" (de noche) en la última comprobación
    private static long syncedNight = Long.MIN_VALUE;
    private static boolean syncedZombie;
    private static boolean wasActive;
    // Por jugador: cuándo llega su próxima horda
    private static final Map<UUID, Long> NEXT_HORDE = new HashMap<>();

    // Zombis por aparecer en el siguiente tick (sustitutos y acompañantes): no se hace dentro del evento de aparición
    private record Pending(ServerLevel level, BlockPos pos, int count) {
    }

    private static final List<Pending> PENDING = new ArrayList<>();

    private ZombieMoon() {
    }

    // ---- ¿Hay luna zombie?

    // ¿Esta noche (la del reloj del mundo, aunque aún sea de día) es de luna zombie? En el servidor se calcula; en el cliente, lo que
    // mandó el servidor. Solo en el Overworld
    public static boolean isZombieMoon(Level level) {
        if (level == null || level.dimension() != Level.OVERWORLD || level.dimensionType().hasFixedTime()) {
            return false;
        }
        long night = MoonRules.nightIndex(level.getDayTime());
        if (level.isClientSide()) {
            return MoonClientState.zombieMoon(night);
        }
        return level instanceof ServerLevel server && decide(server, night);
    }

    private static boolean decide(ServerLevel overworld, long night) {
        if (!Config.ZOMBIE_MOON.get()) {
            return false;
        }
        if (forced != null) {
            return forced;
        }
        return MoonRules.zombieMoon(MoonRules.worldSalt(overworld.getSeed()), night, Config.ZOMBIE_MOON_CHANCE.get());
    }

    // ¿Es de noche ya (cuando salen los monstruos)? Por la hora, no por la luz: con lluvia también es de día
    public static boolean isNightTime(Level level) {
        long t = Math.floorMod(level.getDayTime(), 24000L);
        return t >= 12800L && t < 23200L;
    }

    // ¿Está la luna zombie EN MARCHA ahora mismo (es de noche y toca)?
    public static boolean active(Level level) {
        return isZombieMoon(level) && isNightTime(level);
    }

    // ¿Cuenta como zombi de la luna? Los del mod y cualquier zombi de Minecraft (también los ahogados), salvo los piglins zombificados
    public static boolean isMoonZombie(Mob mob) {
        return (mob instanceof Zombie && !(mob instanceof ZombifiedPiglin)) || Config.isScaryZombie(mob.getType());
    }

    // ---- Sincronizar con los clientes

    private static MoonSyncPayload payload(ServerLevel overworld) {
        long night = MoonRules.nightIndex(overworld.getDayTime());
        return new MoonSyncPayload(night, decide(overworld, night) ? MoonSyncPayload.ZOMBIE_MOON : MoonSyncPayload.NONE);
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, payload(player.server.overworld()));
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        NEXT_HORDE.remove(event.getEntity().getUUID());
    }

    // Al cerrar el mundo, olvidar todo (en un jugador, el mismo programa puede abrir otro mundo)
    public static void onServerStopped(ServerStoppedEvent event) {
        forced = null;
        syncedNight = Long.MIN_VALUE;
        syncedZombie = false;
        wasActive = false;
        NEXT_HORDE.clear();
        PENDING.clear();
    }

    // Tras un /scarymonsters zombiemoon: mandar ya el estado nuevo
    public static void resync(MinecraftServer server) {
        syncedNight = Long.MIN_VALUE;
        tickSecond(server);
    }

    // ---- Cada tick del servidor

    public static void onServerTick(ServerTickEvent.Post event) {
        spawnPending();
        if (event.getServer().getTickCount() % 20 == 0) {
            tickSecond(event.getServer());
        }
    }

    private static void tickSecond(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        MoonSyncPayload now = payload(overworld);
        boolean zombie = now.event() == MoonSyncPayload.ZOMBIE_MOON;
        if (now.night() != syncedNight || zombie != syncedZombie) {
            syncedNight = now.night();
            syncedZombie = zombie;
            PacketDistributor.sendToAllPlayers(now);
            if (zombie) {
                ComfysScaryMonsters.LOGGER.debug("[Comfy's Scary Monsters] Night {} is a ZOMBIE MOON", now.night());
            }
        }
        boolean active = zombie && isNightTime(overworld);
        if (active != wasActive) {
            wasActive = active;
            ComfysScaryMonsters.LOGGER.debug("[Comfy's Scary Monsters] Zombie moon {}", active ? "rises" : "sets");
            if (!active) {
                dawn(overworld);
            }
        }
        if (active) {
            tickHordes(overworld);
        }
    }

    // Al amanecer: los zombis que quedan vuelven a ser normales y se olvidan las hordas pendientes
    private static void dawn(ServerLevel level) {
        NEXT_HORDE.clear();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Mob mob && isMoonZombie(mob)) {
                for (Holder<Attribute> attribute : BOOSTED) {
                    AttributeInstance instance = mob.getAttribute(attribute);
                    if (instance != null) {
                        instance.removeModifier(BOOST);
                    }
                }
            }
        }
    }

    // ---- 1) Hordas pequeñas

    private static void tickHordes(ServerLevel level) {
        if (!Config.ZOMBIE_MOON_HORDES.get() || !HordeSpawner.allowed(level)) {
            return;
        }
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
                continue;
            }
            UUID id = player.getUUID();
            Long next = NEXT_HORDE.get(id);
            if (next == null) {
                // La primera, poco después de que salga la luna (o de entrar al mundo)
                NEXT_HORDE.put(id, now + 200 + RANDOM.nextInt(300));
                continue;
            }
            if (now < next) {
                continue;
            }
            int seconds = Config.ZOMBIE_MOON_HORDE_SECONDS.get();
            NEXT_HORDE.put(id, now + (long) (seconds * 20L * (0.7 + 0.6 * RANDOM.nextDouble())));
            spawnHorde(level, player);
        }
    }

    // Una horda pequeña YA alrededor de este jugador (también la usa /scarymonsters zombiemoon horde). Devuelve cuántos aparecieron
    public static int spawnHorde(ServerLevel level, ServerPlayer player) {
        if (!HordeSpawner.allowed(level)) {
            return 0;
        }
        int min = Config.ZOMBIE_MOON_HORDE_MIN.get();
        int max = Math.max(min, Config.ZOMBIE_MOON_HORDE_MAX.get());
        int count = Math.min(min + RANDOM.nextInt(max - min + 1), room(level, player.position(), 0));
        if (count <= 0) {
            return 0;
        }
        EntityType<?> leaderType = landType(level, player.blockPosition());
        BlockPos camp = HordeSpawner.findSpot(level, leaderType, player.position(), HORDE_MIN_DIST, HORDE_MAX_DIST, player, RANDOM);
        if (camp == null) {
            // En campo abierto no suele haber un sitio a escondidas: entonces lejos (de noche no se les ve hasta que se acercan)
            camp = HordeSpawner.findSpot(level, leaderType, player.position(), HORDE_FAR_DIST, HORDE_MAX_DIST, null, RANDOM);
        }
        if (camp == null || spared(level, camp)) {
            return 0;
        }
        Vec3 center = Vec3.atBottomCenterOf(camp);
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            EntityType<?> type = i == 0 ? leaderType : landType(level, camp);
            BlockPos spot = i == 0 ? camp : HordeSpawner.findSpot(level, type, center, 0.0, HORDE_SPREAD, null, RANDOM);
            Mob mob = spot == null || spared(level, spot) ? null : HordeSpawner.spawn(level, type, spot, RANDOM);
            if (mob != null) {
                // Van hacia ti (al llegar, el sigilo decide si te ven); algunos gruñen por el camino
                HordeHunt.hunt(mob, player, HORDE_HUNT_TICKS, RANDOM.nextFloat() < 0.35F ? 20 + RANDOM.nextInt(80) : -1);
                spawned++;
            }
        }
        if (spawned > 0) {
            // Un gemido lejano: se oye llegar a la horda
            level.playSound(null, center.x, center.y + 1.0, center.z, ModSounds.ZOMBIE_ANSWER.get(), SoundSource.HOSTILE, 4.0F,
                    0.7F + RANDOM.nextFloat() * 0.15F);
            ComfysScaryMonsters.LOGGER.debug("Zombie moon horde of {} near {}", spawned, player.getName().getString());
        }
        return spawned;
    }

    // ¿No se puede aparecer aquí? (dentro de una aldea, si está la opción)
    private static boolean spared(ServerLevel level, BlockPos pos) {
        return Config.ZOMBIE_MOON_SPARE_VILLAGES.get() && level.isVillage(pos);
    }

    // Cuántos zombis más caben aquí: el tope de zombis cerca (más el margen de la luna) y el de monstruos de todo el mundo (el de
    // Minecraft, más el mismo margen). El de todo el mundo sale del último recuento de Minecraft: no cuesta nada
    // reserve: los acompañantes y sustitutos dejan ese hueco libre, para que las hordas que van a por ti siempre quepan
    private static int room(ServerLevel level, Vec3 around, int reserve) {
        int extra = Config.ZOMBIE_MOON_EXTRA_CAP.get();
        int nearby = level.getEntitiesOfClass(Mob.class, new AABB(around, around).inflate(CAP_RADIUS),
                mob -> mob.isAlive() && isMoonZombie(mob)).size();
        int room = Config.MAX_NEARBY_ZOMBIES.get() + extra - nearby;
        NaturalSpawner.SpawnState state = level.getChunkSource().getLastSpawnState();
        if (state != null) {
            int cap = MobCategory.MONSTER.getMaxInstancesPerChunk() * state.getSpawnableChunkCount() / 289;
            int monsters = state.getMobCategoryCounts().getInt(MobCategory.MONSTER);
            room = Math.min(room, cap + extra - monsters);
        }
        return Math.max(0, room - reserve);
    }

    private static int hordeReserve() {
        return Config.ZOMBIE_MOON_HORDES.get() ? Config.ZOMBIE_MOON_HORDE_MAX.get() : 0;
    }

    // ---- 2) y 3) Al aparecer un mob esa noche

    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (event.isSpawnCancelled() || !(event.getLevel().getLevel() instanceof ServerLevel level) || !active(level)) {
            return;
        }
        Mob mob = event.getEntity();
        BlockPos pos = BlockPos.containing(event.getX(), event.getY(), event.getZ());
        if (isMoonZombie(mob)) {
            if (Config.ZOMBIE_MOON_STRONGER.get()) {
                empower(mob);
            }
            // Acompañantes: con el multiplicador 2, de media uno más por cada zombi natural
            if (event.getSpawnType() == MobSpawnType.NATURAL) {
                double extra = Config.ZOMBIE_MOON_SPAWN_MULTIPLIER.get() - 1.0;
                int count = (int) extra + (RANDOM.nextDouble() < extra - Math.floor(extra) ? 1 : 0);
                if (count > 0) {
                    PENDING.add(new Pending(level, pos, count));
                }
            }
            return;
        }
        // Otro monstruo nocturno: a veces sale un zombi en su lugar
        if (event.getSpawnType() == MobSpawnType.NATURAL && mob instanceof Monster && !(mob instanceof NeutralMob)
                && !mob.getType().is(Tags.EntityTypes.BOSSES) && RANDOM.nextDouble() < Config.ZOMBIE_MOON_REPLACE_CHANCE.get()) {
            event.setSpawnCancelled(true);
            PENDING.add(new Pending(level, pos, 1));
        }
    }

    private static void spawnPending() {
        if (PENDING.isEmpty()) {
            return;
        }
        List<Pending> list = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Pending p : list) {
            ServerLevel level = p.level();
            if (!HordeSpawner.allowed(level) || spared(level, p.pos())) {
                continue;
            }
            Vec3 center = Vec3.atBottomCenterOf(p.pos());
            int count = Math.min(p.count(), room(level, center, hordeReserve()));
            for (int i = 0; i < count; i++) {
                EntityType<?> type = variantAt(level, p.pos());
                BlockPos spot = HordeSpawner.findSpot(level, type, center, 0.0, 3.0, null, RANDOM);
                if (spot == null && type == EntityType.DROWNED) {
                    type = landType(level, p.pos());
                    spot = HordeSpawner.findSpot(level, type, center, 0.0, 3.0, null, RANDOM);
                }
                if (spot != null) {
                    HordeSpawner.spawn(level, type, spot, RANDOM);
                }
            }
        }
    }

    // El zombi que toca en este sitio: ahogado en el agua; si no, el de tierra
    private static EntityType<?> variantAt(ServerLevel level, BlockPos pos) {
        if (level.getFluidState(pos).is(FluidTags.WATER)) {
            return EntityType.DROWNED;
        }
        return landType(level, pos);
    }

    // De tierra: momificado en biomas cálidos y secos; si no, zombi y a veces aldeano zombi (solo los que estén en la lista del mod,
    // para que tengan sus tareas de horda; si no, zombi normal)
    private static EntityType<?> landType(ServerLevel level, BlockPos pos) {
        Holder<Biome> biome = level.getBiome(pos);
        boolean hot = biome.is(Tags.Biomes.IS_DESERT) || biome.is(BiomeTags.IS_BADLANDS) || biome.value().getBaseTemperature() >= 1.5f;
        if (hot && Config.isScaryZombie(EntityType.HUSK)) {
            return EntityType.HUSK;
        }
        if (RANDOM.nextDouble() < VILLAGER_CHANCE && Config.isScaryZombie(EntityType.ZOMBIE_VILLAGER)) {
            return EntityType.ZOMBIE_VILLAGER;
        }
        return EntityType.ZOMBIE;
    }

    // ---- Más fuertes esa noche (modificadores "de paso": no se guardan en el mundo, y al amanecer se quitan)

    @SuppressWarnings("unchecked")
    private static final Holder<Attribute>[] BOOSTED = new Holder[] { Attributes.MOVEMENT_SPEED, Attributes.MAX_HEALTH, Attributes.ARMOR,
            Attributes.FOLLOW_RANGE };

    private static void empower(Mob mob) {
        boost(mob, Attributes.MOVEMENT_SPEED, Config.ZOMBIE_MOON_SPEED_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        boost(mob, Attributes.MAX_HEALTH, Config.ZOMBIE_MOON_HEALTH_BONUS.get(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        boost(mob, Attributes.ARMOR, 2.0, AttributeModifier.Operation.ADD_VALUE);
        boost(mob, Attributes.FOLLOW_RANGE, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        mob.setHealth(mob.getMaxHealth());
    }

    private static void boost(Mob mob, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null && amount != 0.0) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(BOOST, amount, operation));
        }
    }

    // Lo que multiplica cada golpe a una puerta esta noche (DoorBreaking)
    public static float doorDamage(Level level) {
        return active(level) ? Config.ZOMBIE_MOON_DOOR_DAMAGE.get().floatValue() : 1.0F;
    }
}
