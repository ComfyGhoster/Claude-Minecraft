package com.comfyghoster.comfysscarymonsters.stealth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.door.HouseWatch;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// SIGILO: los monstruos ya no te notan en cuanto estás cerca, en cualquier dirección. Tienen un CAMPO DE VISIÓN en forma de cono
// (VisionCone) y una SOSPECHA hacia ti (de 0 a 1):
// - Sube si te ven: dentro de su cono, con línea de visión y a menos de su alcance, que depende de lo visible que estés (Concealment:
//   agachado, escondido en plantas u hojas, a oscuras...). Cuanto más cerca, más deprisa. Pegado a ellos te notan aunque estén de
//   espaldas (agachado, solo si casi les tocas).
// - Sube si te OYEN (pasos, saltos, aterrizajes, golpes, bloques, puertas, cofres, disparos...; agachado casi no haces ruido): se giran y van a mirar de dónde vino el ruido. Solo con oírte no
//   te descubren: tienen que verte.
// - Al llegar a 1 te DESCUBREN: te persiguen (antes no: se les impide ponerte de objetivo, ver onChangeTarget) y los que están cerca
//   se ponen en guardia y miran hacia ti.
// - Si te pierden de vista unos segundos (loseSeconds), dejan de perseguirte y te BUSCAN (SearchGoal): van a donde te vieron por
//   última vez, miran alrededor y rebuscan un rato (searchSeconds). Si eran zombis y te metiste en una casa, usan su mecánica de puertas
//   (llamar y aporrear). Si te vuelven a ver mientras buscan, te descubren antes.
// - Golpearles te descubre al momento.
// Afecta a todos los monstruos hostiles (también de otros mods), salvo los jefes, los neutrales (endermans, piglins zombis...) y los de
// la etiqueta comfysscarymonsters:ignores_stealth (Warden, ghasts, phantoms...: los que ven o sienten de otra manera).
// Cada jugador recibe cómo de alerta está cada monstruo cercano para el indicador (StealthPayload, client.StealthClient)
public final class Stealth {
    public enum State {
        UNAWARE, SUSPICIOUS, ALERTED, SEARCHING
    }

    public static final TagKey<EntityType<?>> IGNORES_STEALTH = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "ignores_stealth"));

    // Lo que sabe un monstruo del jugador al que sigue (cada monstruo sigue a uno: al que más ha notado)
    public static final class Watch {
        public UUID player;
        public State state = State.UNAWARE;
        public float awareness;
        // De dónde vino lo último que notó (lo que vio u oyó) y dónde te vio por última vez estando descubierto
        public Vec3 investigate;
        public Vec3 lastKnown;
        long lastSeen;
        long searchUntil;
        // Hasta cuándo sigue atento aunque la sospecha baje (tras oír algo: le da tiempo a girarse y mirar)
        long holdUntil;
    }

    private static final Map<Mob, Watch> WATCHES = new WeakHashMap<>();
    // Cada cuántos ticks se recalcula lo que ve cada monstruo (el indicador se manda cada dos veces)
    private static final int UPDATE_TICKS = 4;
    private static final float DT = UPDATE_TICKS / 20.0f;
    // Distancia a la que te notan aunque no te miren (pegado a ellos), de pie y agachado
    private static final double TOUCH = 2.2;
    private static final double TOUCH_CROUCHING = 1.0;
    // Lo que baja la sospecha por segundo cuando ya no notan nada
    private static final float DECAY = 0.2f;
    // Solo con oírte, la sospecha no pasa de aquí (para descubrirte tienen que verte)
    private static final float HEARING_MAX = 0.9f;
    // Tras oír algo, sigue atento (girado hacia allí) al menos este rato aunque la sospecha baje
    private static final int HEAR_HOLD_TICKS = 50;
    // Persiguiéndote se fijan más: su cono se abre a casi todo lo que tienen delante y te ven más lejos
    private static final double CHASE_HALF_ANGLE = 100.0;
    private static final double CHASE_RANGE = 1.5;
    // Buscándote, te descubren más deprisa
    private static final float SEARCH_BOOST = 1.5f;
    // Al descubrirte, los monstruos a esta distancia se ponen en guardia
    private static final double WARN_RADIUS = 10.0;

    private Stealth() {
    }

    public static boolean enabled() {
        return Config.STEALTH.get();
    }

    // ¿Usa el sigilo este mob? Los monstruos hostiles, salvo jefes, neutrales y los de la etiqueta ignores_stealth
    public static boolean eligible(Mob mob) {
        return enabled() && kind(mob) && !mob.isNoAi();
    }

    private static boolean kind(Mob mob) {
        return mob instanceof Enemy && !(mob instanceof NeutralMob) && !mob.getType().is(Tags.EntityTypes.BOSSES)
                && !mob.getType().is(IGNORES_STEALTH);
    }

    public static Watch watch(Mob mob) {
        return WATCHES.get(mob);
    }

    // Descubre al jugador de golpe (le han golpeado, sabe que está en la casa...): ya puede perseguirle
    public static void alert(Mob mob, Player player) {
        if (!eligible(mob)) {
            return;
        }
        Watch w = WATCHES.computeIfAbsent(mob, m -> new Watch());
        w.player = player.getUUID();
        w.awareness = 1.0f;
        w.state = State.ALERTED;
        w.lastKnown = player.position();
        w.lastSeen = mob.level().getGameTime();
    }

    // ¿Le ve ahora mismo? (cono, línea de visión y alcance según lo visible que esté) Lo usan otras mecánicas (te vieron entrar en casa)
    public static boolean canSee(Mob mob, Player player) {
        if (!eligible(mob)) {
            return mob.getSensing().hasLineOfSight(player);
        }
        return sightGain(mob, player, Concealment.visibility(player), false) > 0.0f;
    }

    // ---- Lo que ve: cuánto sube la sospecha por segundo (0 = no le ve)

    private static float sightGain(Mob mob, Player player, double visibility, boolean chasing) {
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return 0.0f;
        }
        Vec3 chest = VisionCone.chest(player);
        double dist = mob.getEyePosition().distanceTo(chest);
        if (dist <= (player.isCrouching() ? TOUCH_CROUCHING : TOUCH)) {
            return 4.0f;
        }
        double range = Config.STEALTH_SIGHT_RANGE.get() * visibility * (chasing ? CHASE_RANGE : 1.0);
        if (dist > range) {
            return 0.0f;
        }
        double half = chasing ? CHASE_HALF_ANGLE : Config.STEALTH_VISION_ANGLE.get() * 0.5;
        if (!VisionCone.contains(mob, chest, half) || !mob.getSensing().hasLineOfSight(player)) {
            return 0.0f;
        }
        // Cerca: casi al momento; en el límite de su vista: casi 2 segundos
        return (float) (0.6 + 2.6 * (1.0 - dist / range));
    }

    // ---- Cada tick del servidor

    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % UPDATE_TICKS != 0) {
            return;
        }
        if (!enabled()) {
            // Opción apagada en mitad de la partida: se olvida todo y se quitan los ojos de la pantalla
            if (!WATCHES.isEmpty()) {
                WATCHES.clear();
                sendIndicators(event.getServer().getPlayerList().getPlayers());
            }
            return;
        }
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        // Lo que ve cada monstruo cerca de cada jugador: el jugador al que más nota
        Map<Mob, ServerPlayer> best = new HashMap<>();
        Map<Mob, Float> bestGain = new HashMap<>();
        // Los que siguen viendo al jugador al que ya seguían: otro jugador más visible no hace que le pierdan
        Set<Mob> keeps = new HashSet<>();
        double reach = Config.STEALTH_SIGHT_RANGE.get() * CHASE_RANGE * 1.4;
        for (ServerPlayer player : players) {
            if (player.isSpectator() || player.isCreative() || !player.isAlive()) {
                continue;
            }
            double visibility = Concealment.visibility(player);
            AABB area = player.getBoundingBox().inflate(reach);
            for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && eligible(m))) {
                Watch w = WATCHES.get(mob);
                boolean chasing = w != null && w.state == State.ALERTED && player.getUUID().equals(w.player);
                float gain = sightGain(mob, player, visibility, chasing);
                boolean follows = gain > 0.0f && w != null && w.state != State.UNAWARE && player.getUUID().equals(w.player);
                if (follows || (gain > bestGain.getOrDefault(mob, 0.0f) && !keeps.contains(mob))) {
                    if (follows) {
                        keeps.add(mob);
                    }
                    best.put(mob, player);
                    bestGain.put(mob, gain);
                }
                if (w == null && gain > 0.0f) {
                    WATCHES.put(mob, new Watch());
                }
            }
        }
        // Se pone al día cada monstruo que sigue a alguien
        for (Map.Entry<Mob, Watch> entry : new ArrayList<>(WATCHES.entrySet())) {
            Mob mob = entry.getKey();
            if (mob == null) {
                continue;
            }
            if (!mob.isAlive() || mob.isRemoved()) {
                WATCHES.remove(mob);
                continue;
            }
            update(mob, entry.getValue(), best.get(mob), bestGain.getOrDefault(mob, 0.0f));
        }
        if (event.getServer().getTickCount() % (UPDATE_TICKS * 2) == 0) {
            sendIndicators(players);
        }
    }

    private static void update(Mob mob, Watch w, ServerPlayer seen, float gain) {
        long now = mob.level().getGameTime();
        ServerPlayer tracked = w.player != null && mob.level() instanceof ServerLevel level
                && level.getPlayerByUUID(w.player) instanceof ServerPlayer p ? p : null;
        // Empieza a seguir a otro jugador si no perseguía a nadie (si aún viera al que seguía, "seen" sería ese: ver onServerTick)
        if (seen != null && (w.state != State.ALERTED || tracked == null)) {
            w.player = seen.getUUID();
            tracked = seen;
        }
        boolean seesTracked = gain > 0.0f && seen != null && seen == tracked;
        switch (w.state) {
            case ALERTED -> {
                if (tracked == null || !tracked.isAlive() || tracked.isCreative() || tracked.isSpectator()) {
                    forget(mob, w);
                    return;
                }
                if (seesTracked) {
                    w.lastSeen = now;
                    w.lastKnown = tracked.position();
                    if (mob.getTarget() == null) {
                        mob.setTarget(tracked);
                    }
                } else if (now - w.lastSeen > Config.STEALTH_LOSE_SECONDS.get() * 20L || mob.getTarget() != tracked) {
                    // Te perdió: deja de perseguirte y te busca donde te vio por última vez
                    w.state = State.SEARCHING;
                    w.awareness = 0.6f;
                    w.searchUntil = now + Config.STEALTH_SEARCH_SECONDS.get() * 20L;
                    if (mob.getTarget() == tracked) {
                        mob.setTarget(null);
                    }
                }
            }
            case SEARCHING -> {
                if (seesTracked) {
                    // ¡Ahí estás! Buscándote, te descubren antes
                    w.awareness += gain * DT * SEARCH_BOOST;
                    w.investigate = tracked.position();
                    if (w.awareness >= 1.0f) {
                        discover(mob, w, tracked);
                    }
                } else if (now > w.searchUntil || tracked == null) {
                    forget(mob, w);
                }
            }
            default -> {
                if (seesTracked) {
                    w.awareness += gain * DT;
                    w.investigate = tracked.position();
                    w.state = State.SUSPICIOUS;
                    if (w.awareness >= 1.0f) {
                        discover(mob, w, tracked);
                    }
                } else if (now > w.holdUntil) {
                    w.awareness -= DECAY * DT;
                    if (w.awareness <= 0.0f) {
                        forget(mob, w);
                    }
                }
            }
        }
    }

    private static void discover(Mob mob, Watch w, ServerPlayer player) {
        w.awareness = 1.0f;
        w.state = State.ALERTED;
        w.lastSeen = mob.level().getGameTime();
        w.lastKnown = player.position();
        mob.setTarget(player);
        // Los de alrededor se ponen en guardia y miran hacia allí (todavía tienen que verte)
        AABB area = mob.getBoundingBox().inflate(WARN_RADIUS);
        for (Mob other : mob.level().getEntitiesOfClass(Mob.class, area, m -> m != mob && m.isAlive() && eligible(m))) {
            Watch ow = WATCHES.computeIfAbsent(other, m -> new Watch());
            if (ow.state == State.UNAWARE || ow.state == State.SUSPICIOUS) {
                ow.player = player.getUUID();
                ow.state = State.SUSPICIOUS;
                ow.investigate = player.position();
                ow.awareness = Math.max(ow.awareness, 0.5f);
            }
        }
    }

    private static void forget(Mob mob, Watch w) {
        w.state = State.UNAWARE;
        w.awareness = 0.0f;
        w.investigate = null;
        w.lastKnown = null;
        WATCHES.remove(mob);
    }

    // La búsqueda llegó a donde te vio y tú estás dentro de una casa: si es un zombi, va a la puerta (llamar y aporrearla)
    static boolean trySiege(Mob mob, Watch w) {
        if (w.player == null || !(mob.level() instanceof ServerLevel level) || !(level.getPlayerByUUID(w.player) instanceof ServerPlayer player)) {
            return false;
        }
        if (Config.isScaryZombie(mob.getType()) && HouseWatch.siegeNearDoor(mob, player, mob.blockPosition())) {
            forget(mob, w);
            return true;
        }
        return false;
    }

    // ---- Lo que oye: el RUIDO que hace el jugador
    // Los ruidos llegan de los "eventos de juego" de Minecraft (pasos, aterrizajes, bloques, puertas, cofres, golpes, disparos...) y de
    // dos eventos más de NeoForge: saltar (onJump) y caer de alto (onFall). Cada ruido tiene un ALCANCE en bloques (noiseRadius) que
    // luego se ajusta:
    // - por el suelo que pisas (pasos, saltos y aterrizajes): lana, alfombra, hierba o nieve amortiguan; piedra o metal resuenan
    // - por el ambiente: la lluvia y las tormentas tapan el ruido; bajo tierra, en silencio, llega algo más lejos
    // - por las paredes: si entre el ruido y el monstruo hay un bloque sólido, solo lo oye a la mitad de distancia
    // - por la opción stealthNoiseRange (multiplica todo)
    // Oírte sube su sospecha (hasta HEARING_MAX: para descubrirte tienen que verte) y les hace girarse a mirar de dónde vino

    public static void onGameEvent(VanillaGameEvent event) {
        if (!(event.getContext().sourceEntity() instanceof ServerPlayer player)) {
            return;
        }
        Holder<GameEvent> type = event.getVanillaEvent();
        double radius = noiseRadius(type, player);
        if (type.is(GameEvent.STEP.key()) || type.is(GameEvent.HIT_GROUND.key())) {
            radius *= groundFactor(player);
        }
        makeNoise(player, event.getEventPosition(), radius);
    }

    // Saltar hace ruido (el impulso y, después, el aterrizaje). Corriendo, más
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            double radius = player.isCrouching() ? 2.0 : player.isSprinting() ? 9.0 : 6.0;
            makeNoise(player, player.position(), radius * groundFactor(player));
        }
    }

    // Aterrizar FUERTE (caer de más de 3 bloques): cuanto más alto, más lejos se oye
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getDistance() > 3.0f) {
            double radius = Math.min(20.0, 6.0 + event.getDistance() * 1.5);
            makeNoise(player, player.position(), radius * groundFactor(player));
        }
    }

    // Un ruido del jugador en "at" que se oye hasta "radius" bloques (antes de paredes, ambiente y la opción)
    public static void makeNoise(ServerPlayer player, Vec3 at, double radius) {
        if (!enabled() || !Config.STEALTH_HEARING.get() || player.isCreative() || player.isSpectator()
                || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        radius *= Config.STEALTH_NOISE_RANGE.get() * ambientFactor(level, at);
        if (radius <= 0.3) {
            return;
        }
        AABB area = new AABB(at, at).inflate(radius);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && eligible(m))) {
            double dist = mob.getEyePosition().distanceTo(at);
            // Con una pared en medio, el ruido llega amortiguado: solo a la mitad de distancia
            if (dist > radius) {
                continue;
            }
            double heard = muffled(level, mob, at) ? radius * WALL_MUFFLE : radius;
            if (dist > heard) {
                continue;
            }
            Watch w = WATCHES.computeIfAbsent(mob, m -> new Watch());
            if (w.state == State.ALERTED || (w.player != null && !w.player.equals(player.getUUID()) && w.state != State.UNAWARE)) {
                continue;
            }
            w.player = player.getUUID();
            w.investigate = at;
            if (w.state == State.UNAWARE) {
                w.state = State.SUSPICIOUS;
            }
            if (w.state == State.SEARCHING) {
                // Buscándote, un ruido le dice dónde mirar ahora
                w.lastKnown = at;
            }
            float add = 0.1f + 0.3f * (float) (1.0 - dist / heard);
            w.holdUntil = level.getGameTime() + HEAR_HOLD_TICKS;
            w.awareness = Math.max(w.awareness, Math.min(HEARING_MAX, w.awareness + add));
        }
    }

    // Fracción del alcance que queda si hay una pared en medio
    private static final double WALL_MUFFLE = 0.5;

    // ¿Hay un bloque sólido entre los oídos del monstruo y el ruido? (un rayo, como la línea de visión pero hasta el punto del ruido)
    private static boolean muffled(ServerLevel level, Mob mob, Vec3 at) {
        Vec3 to = at.add(0.0, 0.5, 0.0);
        BlockHitResult hit = level.clip(new ClipContext(mob.getEyePosition(), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(BlockPos.containing(to));
    }

    // El suelo que pisas: lana, alfombras, hierba, musgo, nieve o arena amortiguan los pasos; piedra, metal o madera dura resuenan
    private static double groundFactor(ServerPlayer player) {
        BlockPos below = player.getOnPos();
        BlockState state = player.level().getBlockState(below);
        // Una alfombra o capa de nieve encima del bloque cuenta como el suelo
        BlockState above = player.level().getBlockState(below.above());
        if (above.is(BlockTags.WOOL_CARPETS) || above.is(Blocks.MOSS_CARPET) || above.is(Blocks.SNOW)) {
            return 0.5;
        }
        if (state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS)) {
            return 0.5;
        }
        SoundType sound = state.getSoundType(player.level(), below, player);
        if (sound == SoundType.GRASS || sound == SoundType.MOSS || sound == SoundType.MOSS_CARPET || sound == SoundType.SNOW
                || sound == SoundType.SAND || sound == SoundType.WOOL || sound == SoundType.ROOTED_DIRT || sound == SoundType.AZALEA_LEAVES) {
            return 0.7;
        }
        if (sound == SoundType.METAL || sound == SoundType.ANVIL || sound == SoundType.COPPER || sound == SoundType.CHAIN
                || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.STONE || sound == SoundType.DEEPSLATE
                || sound == SoundType.DEEPSLATE_BRICKS || sound == SoundType.POLISHED_DEEPSLATE || sound == SoundType.TUFF
                || sound == SoundType.GLASS) {
            return 1.25;
        }
        return 1.0;
    }

    // El ambiente: la lluvia tapa el ruido (y una tormenta más); bajo techo sin lluvia, en silencio, se oye algo más lejos
    private static double ambientFactor(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        if (level.isThundering() && level.isRainingAt(pos.above())) {
            return 0.6;
        }
        if (level.isRaining() && level.isRainingAt(pos.above())) {
            return 0.75;
        }
        return level.canSeeSky(pos.above()) ? 1.0 : 1.15;
    }

    // Hasta dónde se oye cada ruido (bloques). Agachado, tus pasos casi no se oyen
    private static double noiseRadius(Holder<GameEvent> event, ServerPlayer player) {
        if (event.is(GameEvent.STEP.key())) {
            return player.isCrouching() ? 5.0 * Config.STEALTH_CROUCH_NOISE.get() : player.isSprinting() ? 10.0 : 5.0;
        }
        if (event.is(GameEvent.HIT_GROUND.key())) {
            return player.isCrouching() ? 1.5 : 5.0;
        }
        if (event.is(GameEvent.BLOCK_DESTROY.key()) || event.is(GameEvent.BLOCK_PLACE.key())) {
            return 9.0;
        }
        if (event.is(GameEvent.BLOCK_OPEN.key()) || event.is(GameEvent.BLOCK_CLOSE.key())) {
            return 8.0;
        }
        if (event.is(GameEvent.CONTAINER_OPEN.key()) || event.is(GameEvent.CONTAINER_CLOSE.key())) {
            return 7.0;
        }
        if (event.is(GameEvent.PROJECTILE_SHOOT.key()) || event.is(GameEvent.SPLASH.key())) {
            return 8.0;
        }
        if (event.is(GameEvent.ENTITY_DAMAGE.key())) {
            return 12.0;
        }
        if (event.is(GameEvent.EAT.key()) || event.is(GameEvent.DRINK.key())) {
            return 4.0;
        }
        return 0.0;
    }

    // ---- Objetivos: sin haberte descubierto, no pueden ponerte de objetivo

    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(event.getNewAboutToBeSetTarget() instanceof ServerPlayer player) || !eligible(mob)) {
            return;
        }
        Watch w = WATCHES.get(mob);
        if (w != null && w.state == State.ALERTED && player.getUUID().equals(w.player)) {
            return;
        }
        // Le acabas de golpear: te ha descubierto
        if (mob.getLastHurtByMob() == player && mob.tickCount - mob.getLastHurtByMobTimestamp() < 100) {
            alert(mob, player);
            return;
        }
        event.setCanceled(true);
    }

    // Golpearle (con lo que sea) te descubre al momento. Pero ANTES se mira si ha sido un ATAQUE POR LA ESPALDA (backstab)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getSource().getEntity() instanceof ServerPlayer player && eligible(mob)) {
            backstab(event, mob, player);
            alert(mob, player);
        }
    }

    // ---- Ataque por la espalda
    // Si le golpeas cuerpo a cuerpo desde FUERA de su cono de visión y no te estaba persiguiendo, el golpe hace más daño:
    // - stealthBackstabMultiplier (x1.75) si ya sospechaba algo
    // - stealthSneakAttackMultiplier (x2.5) si ibas agachado o no sospechaba nada
    // Al acertar: un sonido de crítico flojito y unas pocas partículas pequeñas (nada de pantallazos)
    private static void backstab(LivingIncomingDamageEvent event, Mob mob, ServerPlayer player) {
        if (!Config.STEALTH_BACKSTAB.get() || event.getSource().getDirectEntity() != player || event.getAmount() <= 0.0f) {
            return;
        }
        Watch w = WATCHES.get(mob);
        boolean chasing = mob.getTarget() == player || (w != null && w.state == State.ALERTED && player.getUUID().equals(w.player));
        if (chasing || VisionCone.contains(mob, player, Config.STEALTH_VISION_ANGLE.get() * 0.5)) {
            return;
        }
        boolean unaware = w == null || w.state == State.UNAWARE || !player.getUUID().equals(w.player);
        boolean sneak = player.isCrouching() || unaware;
        double multiplier = sneak ? Config.STEALTH_SNEAK_ATTACK_MULTIPLIER.get() : Config.STEALTH_BACKSTAB_MULTIPLIER.get();
        event.setAmount((float) (event.getAmount() * multiplier));
        if (mob.level() instanceof ServerLevel level) {
            Vec3 at = VisionCone.chest(mob);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.5f, sneak ? 0.7f : 0.85f);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, sneak ? 7 : 4, 0.2, 0.2, 0.2, 0.05);
        }
        ComfysScaryMonsters.LOGGER.debug("[Stealth] backstab x{} on {}", multiplier, mob.getName().getString());
        LAST_BACKSTAB = multiplier;
    }

    // Para las pruebas: el multiplicador del último ataque por la espalda (0 = ninguno)
    public static double LAST_BACKSTAB;

    // Cada monstruo que aparece aprende a buscar, y deja de girarse hacia ti sin haberte notado
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof PathfinderMob mob) || !kind(mob)) {
            return;
        }
        for (WrappedGoal wrapped : new ArrayList<>(mob.goalSelector.getAvailableGoals())) {
            if (wrapped.getGoal() instanceof LookAtPlayerGoal look) {
                mob.goalSelector.removeGoal(look);
                mob.goalSelector.addGoal(wrapped.getPriority(), new GatedLookGoal(mob, look));
            }
        }
        // (si el mismo monstruo vuelve a entrar, ya la tiene)
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof SearchGoal)) {
            mob.goalSelector.addGoal(5, new SearchGoal(mob));
        }
    }

    // Al cerrar el mundo
    public static void clear() {
        WATCHES.clear();
        LAST_SENT.clear();
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        WATCHES.entrySet().removeIf(entry -> id.equals(entry.getValue().player));
        LAST_SENT.remove(id);
    }

    // ---- El indicador: a cada jugador, cómo de alerta está cada monstruo cercano que le ha notado

    private static final Map<UUID, Integer> LAST_SENT = new HashMap<>();

    private static void sendIndicators(List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            List<StealthPayload.Entry> entries = new ArrayList<>();
            for (Map.Entry<Mob, Watch> entry : WATCHES.entrySet()) {
                Mob mob = entry.getKey();
                Watch w = entry.getValue();
                if (mob == null || !mob.isAlive() || w.state == State.UNAWARE || !player.getUUID().equals(w.player)
                        || mob.level() != player.level() || mob.distanceToSqr(player) > 48.0 * 48.0) {
                    continue;
                }
                entries.add(new StealthPayload.Entry(mob.getId(), (byte) w.state.ordinal(), (byte) Math.round(w.awareness * 100.0f)));
            }
            int hash = entries.hashCode();
            Integer last = LAST_SENT.get(player.getUUID());
            if (last != null && last == hash) {
                continue;
            }
            LAST_SENT.put(player.getUUID(), hash);
            PacketDistributor.sendToPlayer(player, new StealthPayload(entries));
        }
    }

    // Para las pruebas: el estado de un monstruo como texto
    public static String describe(Mob mob) {
        Watch w = WATCHES.get(mob);
        return w == null ? "UNAWARE 0.00" : w.state + String.format(" %.2f", w.awareness);
    }
}
