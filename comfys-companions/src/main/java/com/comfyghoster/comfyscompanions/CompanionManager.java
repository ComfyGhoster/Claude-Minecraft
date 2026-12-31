package com.comfyghoster.comfyscompanions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import org.slf4j.Logger;

import com.comfyghoster.comfyscompanions.CompanionData.Entry;
import com.comfyghoster.comfyscompanions.CompanionData.State;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// El "director" de las compañeras (solo servidor): decide cuándo aparecen, qué hace cada orden de tecla,
// qué pasa cuando mueren y dónde reaparecen. Todo lo que debe sobrevivir al cierre del mundo vive en CompanionData.
public final class CompanionManager {
    private static final Logger LOGGER = LogUtils.getLogger();

    // Si la compañera está a menos de esto, "Come on" solo la hace venir caminando
    private static final double NEAR_BLOCKS = 16.0;
    // Si está más lejos, aparece desvanecida a esta distancia del jugador y camina hasta él
    private static final double ARRIVAL_MIN = 18.0;
    private static final double ARRIVAL_MAX = 27.0;
    private static final double ARRIVAL_MIN_URGENT = 12.0;
    private static final double ARRIVAL_MAX_URGENT = 18.0;
    // Asha perdida contesta a la G como mucho una vez cada 8 s (aunque pulses G sin parar)
    private static final long LOST_REPLY_COOLDOWN_TICKS = 8 * 20;
    // A esta distancia (o menos) de Asha perdida, tu G hace que se levante y vuelva a seguirte
    private static final float RESCUE_BLOCKS = 3.5f;
    private static final java.util.Map<UUID, Long> LAST_LOST_REPLY = new java.util.HashMap<>();
    // Un "pase" temporal para que el juego cargue una zona descargada (dura 10 s) y poder encontrar a la compañera
    private static final TicketType<ChunkPos> SUMMON_TICKET =
            TicketType.create("comfyscompanions_summon", Comparator.comparingLong(ChunkPos::toLong), 200);

    private record Task(long runAt, Runnable action) {
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static long now;
    // Posición de cada jugador justo antes de cambiar de dimensión (para ver si su compañera estaba cerca)
    private static final java.util.Map<UUID, CompoundTag> PENDING_TRAVEL = new java.util.HashMap<>();

    private CompanionManager() {
    }

    // ---------------------------------------------------------------- tareas con retraso

    private static void later(int ticks, Runnable action) {
        TASKS.add(new Task(now + ticks, action));
    }

    public static void tick(MinecraftServer server) {
        now = server.getTickCount();
        if (TASKS.isEmpty()) {
            return;
        }
        List<Runnable> due = new ArrayList<>();
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext();) {
            Task task = it.next();
            if (task.runAt() <= now) {
                due.add(task.action());
                it.remove();
            }
        }
        due.forEach(Runnable::run);
    }

    public static void reset() {
        now = 0;
        TASKS.clear();
        PENDING_TRAVEL.clear();
    }

    // ---------------------------------------------------------------- aparición inicial

    // La primera vez que un jugador entra a un mundo, su compañera aparece a su lado
    public static void onLogin(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.given) {
            // Ya tenía a Asha de otras veces: a los 12 s de entrar (para no pisar el pensamiento de bienvenida de Comfy's
            // Thoughts) te saluda, si está por ahí cargada
            if (entry.companion != null && entry.state == State.FOLLOWING) {
                UUID companionId = entry.companion;
                later(240, () -> {
                    CompanionEntity companion = findLoaded(server, companionId);
                    if (companion != null && !companion.isLost() && !companion.isDismissing()) {
                        companion.onOwnerJoined();
                    }
                });
            }
            return;
        }
        entry.given = true;
        CompanionData.get(server).setDirty();
        later(60, () -> spawnInitial(server, player.getUUID()));
    }

    private static void spawnInitial(MinecraftServer server, UUID ownerId) {
        spawnInitial(server, ownerId, 0);
    }

    // Asha solo aparece con el jugador ya en suelo firme (o en el agua): si aún cae por el aire, espera (hasta 30 s) para no aparecer en el cielo
    private static void spawnInitial(MinecraftServer server, UUID ownerId, int tries) {
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
        if (owner == null) {
            return;
        }
        if (!owner.onGround() && !owner.isInWater() && !owner.getAbilities().flying && tries < 30) {
            later(20, () -> spawnInitial(server, ownerId, tries + 1));
            return;
        }
        ServerLevel level = owner.serverLevel();
        BlockPos spot = findArrival(level, owner, 2.0, 4.0);
        CompanionEntity companion = ModEntities.COMPANION.get().create(level);
        if (companion == null) {
            return;
        }
        companion.setOwner(ownerId);
        companion.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, owner.getYRot() + 180.0f, 0.0f);
        companion.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.MOB_SUMMONED, null);
        companion.startFadeIn();
        level.addFreshEntity(companion);

        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(ownerId);
        entry.companion = companion.getUUID();
        entry.state = State.FOLLOWING;
        remember(companion);
        data.setDirty();
    }

    // Una compañera de huevo de aparición, sin dueño, que un jugador acaba de adoptar con clic derecho
    public static void adopt(CompanionEntity companion, ServerPlayer owner) {
        CompanionData data = CompanionData.get(owner.getServer());
        Entry entry = data.entry(owner.getUUID());
        entry.given = true;
        entry.companion = companion.getUUID();
        entry.state = State.FOLLOWING;
        data.setDirty();
    }

    // Una compañera de huevo sin dueño acaba de aparecer junto a un jugador y lo adopta sola (sin esperar al clic derecho).
    // Siempre pasa a ser suya (lo sigue, lo defiende, no le hace daño...). Se anota como LA compañera del jugador (la que
    // obedece a G y B) solo si no tenía ya una; si la tenía, esta es una Asha adicional que lo acompaña sin recibir órdenes.
    // Devuelve true si quedó registrada
    public static boolean autoAdopt(CompanionEntity companion, ServerPlayer owner) {
        CompanionData data = CompanionData.get(owner.getServer());
        Entry entry = data.entry(owner.getUUID());
        if (entry.companion != null && entry.state != State.NONE) {
            return false;
        }
        adopt(companion, owner);
        return true;
    }

    // ---------------------------------------------------------------- órdenes (teclas G y B)

    public static void command(ServerPlayer player, int command) {
        // Sentarse / levantarse con Take a Seat (también cuenta si el jugador muere o cambia de modo estando sentado)
        if (command == CommandPayload.SIT_START || command == CommandPayload.SIT_STOP) {
            onOwnerSit(player, command == CommandPayload.SIT_START && player.isAlive() && !player.isSpectator());
            return;
        }
        // Canción para descansar de Comfy's Melodies sonando (o terminada) en el cliente de este jugador
        if (command == CommandPayload.MUSIC_REST_START || command == CommandPayload.MUSIC_REST_STOP) {
            MinecraftServer server = player.getServer();
            if (server != null) {
                Entry entry = CompanionData.get(server).entry(player.getUUID());
                CompanionEntity companion = entry.companion == null ? null : findLoaded(server, entry.companion);
                if (companion != null && companion.level() == player.level()) {
                    companion.onOwnerRestSong(command == CommandPayload.MUSIC_REST_START);
                }
            }
            return;
        }
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        if (command >= CommandPayload.INTERACT_BASE) {
            if (player.level().getEntity(command - CommandPayload.INTERACT_BASE) instanceof CompanionEntity asha
                    && asha.distanceTo(player) <= 6.0f) {
                ComfysCompanions.LOGGER.info("[servidor] clic derecho sobre Asha recibido por el respaldo del cliente");
                asha.handleInteraction(player, net.minecraft.world.InteractionHand.MAIN_HAND);
            }
            return;
        }
        // Con poca vida la orden es URGENTE: otras frases (gritos de apuro) y la compañera corre en vez de caminar
        boolean urgent = player.getHealth() <= Config.DANGER_HEALTH_POINTS.get();
        if (command == CommandPayload.OPEN_MENU) {
            openMenu(player);
            return;
        }
        if (command != CommandPayload.COME_ON && command != CommandPayload.GO_AWAY) {
            return;
        }
        // Perdida (murió y reapareció lejos): ver callWhileLost
        if (command == CommandPayload.COME_ON && CompanionData.get(player.getServer()).entry(player.getUUID()).state == State.LOST) {
            callWhileLost(player, urgent);
            return;
        }
        // Si Asha no puede obedecer (ya se fue o aún no existe) no se oye la frase:
        // solo sale el subtítulo "Parece que Asha no está cerca"
        if (!canObey(player, command)) {
            CompanionVoice.notifyNotNearby(player);
            return;
        }
        CompanionVoice.speak(player, Voice.of(command, urgent));
        if (command == CommandPayload.COME_ON) {
            comeOn(player, urgent);
        } else {
            goAway(player, urgent);
        }
    }

    // G con Asha perdida (está sentada junto a su fogata de señal):
    // - Lejos (más de ashaLostSenseBlocks, 40 por defecto): no te oye -> "Parece que Asha no está cerca", como siempre
    // - Cerca (ya te salió "Sientes que Asha está cerca"): gritas "Come on" y ella contesta "I'm here!" desde donde está,
    //   y brilla unos segundos a través de las paredes para que la veas
    // - A unos 3 bloques: se levanta y vuelve a seguirte
    private static void callWhileLost(ServerPlayer player, boolean urgent) {
        MinecraftServer server = player.getServer();
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        CompanionEntity asha = entry.companion != null ? findLoaded(server, entry.companion) : null;
        double sense = Config.ASHA_LOST_SENSE_BLOCKS.get();
        if (asha == null || asha.level() != player.level() || !asha.isLost() || asha.distanceToSqr(player) > sense * sense) {
            CompanionVoice.notifyNotNearby(player);
            return;
        }
        CompanionVoice.speak(player, Voice.of(CommandPayload.COME_ON, urgent));
        UUID ownerId = player.getUUID();
        UUID ashaId = asha.getUUID();

        if (asha.distanceTo(player) <= RESCUE_BLOCKS) {
            later(12, () -> {
                ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
                CompanionEntity found = findLoaded(server, ashaId);
                if (owner != null && found != null && found.isLost() && found.level() == owner.level()
                        && found.distanceTo(owner) <= RESCUE_BLOCKS + 2.0f) {
                    found.rescueFromLost(owner);
                }
            });
            return;
        }

        long tick = player.serverLevel().getGameTime();
        Long last = LAST_LOST_REPLY.get(ownerId);
        if (last != null && tick - last < LOST_REPLY_COOLDOWN_TICKS) {
            return;
        }
        LAST_LOST_REPLY.put(ownerId, tick);
        later(30, () -> {
            ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
            CompanionEntity found = findLoaded(server, ashaId);
            if (owner == null || found == null || !found.isLost() || found.level() != owner.level()) {
                return;
            }
            // Su "I'm here!" solo lo oyes tú. Si está a menos de 28 bloques suena desde ella misma; más lejos, desde su
            // dirección a 8 bloques de ti (el sonido normal no llegaría tan lejos)
            Vec3 eyes = owner.getEyePosition();
            Vec3 toAsha = found.getEyePosition().subtract(eyes);
            double distance = toAsha.length();
            Vec3 from = distance <= 28.0 ? found.getEyePosition() : eyes.add(toAsha.scale(8.0 / distance));
            float volume = distance <= 28.0 ? 2.0f : 1.0f;
            net.minecraft.sounds.SoundEvent reply = ModSounds.get(AshaLine.CALL_REPLY, 1); // variante 2: "I'm here!"
            owner.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                    net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(reply),
                    net.minecraft.sounds.SoundSource.VOICE, from.x, from.y, from.z, volume, 1.0f, owner.getRandom().nextLong()));
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(owner, new AshaLinePayload(AshaLine.CALL_REPLY.ordinal(), 2));
            found.glowNow();
        });
    }
    // Tecla V: abre el inventario de Asha si es la compañera de este jugador y está a menos de 6 bloques
    private static void openMenu(ServerPlayer player) {
        CompanionData.Entry entry = CompanionData.get(player.getServer()).entry(player.getUUID());
        if (entry.companion == null) {
            return;
        }
        CompanionEntity companion = findLoaded(player.getServer(), entry.companion);
        if (companion != null && companion.level() == player.level() && companion.distanceTo(player) <= 6.0f) {
            companion.openMenuFor(player);
        }
    }

    // "Come on" se puede obedecer si te acompaña o está guardada (se la llama); "Go away" solo si te acompaña
    private static boolean canObey(ServerPlayer player, int command) {
        State state = CompanionData.get(player.getServer()).entry(player.getUUID()).state;
        return command == CommandPayload.COME_ON ? (state == State.FOLLOWING || state == State.DISMISSED) : state == State.FOLLOWING;
    }

    private static void comeOn(ServerPlayer player, boolean urgent) {
        MinecraftServer server = player.getServer();
        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(player.getUUID());
        if (entry.state == State.NONE || entry.state == State.LOST || entry.companion == null) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion != null) {
            if (companion.isLost() || companion.isDismissing()) {
                return;
            }
            if (companion.level() == player.level()) {
                // Esté a la distancia que esté, viene hacia ti por su propio pie. Si no llega (está muy lejos) aparece a tu
                // lado sin más, como los lobos: ver CompanionEntity.FollowOwnerGoal. NUNCA se desvanece aquí
                companion.call(urgent);
                companion.onCallOrder(urgent);
                return;
            }
            // Se quedó en otra dimensión: se guarda y aparece a tu lado (sin desvanecerse), igual que al cruzar un portal
            store(entry, companion);
            data.setDirty();
            scheduleArrival(server, player.getUUID(), 80.0, urgent, false);
        } else if (entry.state == State.DISMISSED && entry.stored != null) {
            // La mandaste a irse (B) y ahora la llamas: este es uno de los dos casos en que reaparece desvanecida y desde lejos
            scheduleArrival(server, player.getUUID(), 60.0, urgent, true);
        } else if (entry.state == State.FOLLOWING) {
            loadAndSummon(server, player.getUUID(), entry, urgent);
        }
    }

    // El dueño se sienta o se levanta con Take a Seat: su compañera, si está con él, se sienta a su lado o se levanta
    private static void onOwnerSit(ServerPlayer player, boolean sitting) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.companion == null || entry.state != State.FOLLOWING) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion != null && companion.level() == player.level() && !companion.isLost() && !companion.isDismissing()) {
            companion.onOwnerSit(player, sitting);
        }
    }

    // El dueño acaba de saltar: su compañera, si está con él, puede imitarlo (si salta varias veces quieto)
    public static void onOwnerJumped(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.companion == null || entry.state != State.FOLLOWING) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion != null && companion.level() == player.level() && !companion.isLost() && !companion.isDismissing()) {
            companion.onOwnerJump(player);
        }
    }

    // Algo ataca (o va a atacar) al dueño: su compañera, si está con él, se lanza contra "attacker"
    public static void onOwnerThreatened(ServerPlayer player, net.minecraft.world.entity.LivingEntity attacker) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.companion == null || entry.state != State.FOLLOWING) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion != null && companion.level() == player.level() && !companion.isLost() && !companion.isDismissing()) {
            companion.defendOwner(attacker);
        }
    }

    // El dueño acaba de golpear a "victim": su compañera, si está con él, se une al combate si es un enemigo
    public static void onOwnerAttacked(ServerPlayer player, net.minecraft.world.entity.LivingEntity victim) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.companion == null || entry.state != State.FOLLOWING) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion != null && companion.level() == player.level() && !companion.isLost() && !companion.isDismissing()) {
            companion.assistOwner(victim);
        }
    }

    // La compañera de este jugador, si está cargada, en su misma dimensión y en condiciones de hablar (no perdida ni yéndose)
    private static CompanionEntity activeCompanion(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return null;
        }
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.companion == null || entry.state != State.FOLLOWING) {
            return null;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        return companion != null && companion.level() == player.level() && !companion.isLost() && !companion.isDismissing() ? companion : null;
    }

    // El dueño ha roto una mena: si Asha se la había señalado, lo celebra
    public static void onOwnerBrokeOre(ServerPlayer player, BlockPos pos) {
        CompanionEntity companion = activeCompanion(player);
        if (companion != null) {
            companion.onOwnerBrokeOre(pos);
        }
    }

    // El dueño ha recogido algo que su compañera le había tirado
    public static void onOwnerPickedUp(ServerPlayer player, net.minecraft.world.entity.item.ItemEntity item, net.minecraft.world.item.ItemStack stack) {
        if (item.getOwner() instanceof CompanionEntity companion && player.getUUID().equals(companion.getOwnerUUID())) {
            companion.onOwnerPickedUpFromHer(stack);
        }
    }

    // El dueño acaba de comer algo
    public static void onOwnerAte(ServerPlayer player) {
        CompanionEntity companion = activeCompanion(player);
        if (companion != null) {
            companion.onOwnerAte();
        }
    }

    // El dueño está cortando paja: Asha, si puede, le ayuda
    public static void onOwnerCutHay(ServerPlayer player, BlockPos pos) {
        MinecraftServer server = player.getServer();
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.companion == null || entry.state != State.FOLLOWING) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion != null && companion.level() == player.level() && !companion.isLost() && !companion.isDismissing()) {
            companion.noteOwnerCutHay(pos);
        }
    }

    private static void goAway(ServerPlayer player, boolean urgent) {
        MinecraftServer server = player.getServer();
        Entry entry = CompanionData.get(server).entry(player.getUUID());
        if (entry.state != State.FOLLOWING || entry.companion == null) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion == null || companion.isLost() || companion.isDismissing()) {
            return;
        }
        if (companion.level() == player.level() && companion.distanceTo(player) < 48.0) {
            companion.startDismiss(urgent);
        } else {
            // Está lejos y nadie la ve: se guarda sin más
            finishDismiss(companion);
        }
    }

    // Termina de irse: se guarda con todo su equipo en los datos del mundo y desaparece de la vista
    public static void finishDismiss(CompanionEntity companion) {
        UUID ownerId = companion.getOwnerUUID();
        MinecraftServer server = companion.getServer();
        if (ownerId == null || server == null) {
            return;
        }
        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(ownerId);
        if (!companion.getUUID().equals(entry.companion)) {
            return;
        }
        store(entry, companion);
        data.setDirty();
    }

    private static void store(Entry entry, CompanionEntity companion) {
        CompoundTag tag = new CompoundTag();
        companion.save(tag);
        entry.stored = tag;
        entry.state = State.DISMISSED;
        companion.discard();
    }

    // Retraso antes de que reaparezca: unos ticks más cuanto más lejos esté (la mitad si es urgente)
    private static void scheduleArrival(MinecraftServer server, UUID ownerId, double distance, boolean urgent, boolean fade) {
        int delay = (int) Math.max(8, Math.min(50, 8 + distance / 5.0));
        later(urgent ? Math.max(4, delay / 2) : delay, () -> arrive(server, ownerId, urgent, fade));
    }

    // La compañera guardada reaparece. Con "fade" (tras un Go away + Come on) sale desvanecida a unos 20-27 bloques del jugador
    // y viene hacia él; sin "fade" (portales, otra dimensión) aparece a su lado de golpe, como un lobo
    private static void arrive(MinecraftServer server, UUID ownerId, boolean urgent, boolean fade) {
        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(ownerId);
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
        if (owner == null || entry.state != State.DISMISSED || entry.stored == null) {
            return;
        }
        ServerLevel level = owner.serverLevel();
        Optional<Entity> created = EntityType.create(entry.stored, level);
        if (created.isEmpty() || !(created.get() instanceof CompanionEntity companion)) {
            LOGGER.error("No se pudo recrear a la compañera de {}", ownerId);
            return;
        }
        // Si es urgente aparece más cerca: en peligro no hay tiempo de esperar a que llegue desde lejos
        BlockPos spot;
        if (fade) {
            spot = urgent ? findArrival(level, owner, ARRIVAL_MIN_URGENT, ARRIVAL_MAX_URGENT) : findArrival(level, owner, ARRIVAL_MIN, ARRIVAL_MAX);
        } else {
            spot = findArrival(level, owner, 2.0, 4.0);
        }
        companion.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, owner.getYRot(), 0.0f);
        companion.setLost(false);
        if (fade) {
            companion.startFadeIn();
            companion.call(urgent);
        }
        level.addFreshEntity(companion);
        if (fade) {
            // Vuelve tras un Go away: te saluda cuando ya se la ve
            companion.onReturnedFromAway(urgent);
        }

        entry.stored = null;
        entry.state = State.FOLLOWING;
        entry.companion = companion.getUUID();
        remember(companion);
        data.setDirty();
    }

    // La compañera sigue "viva" pero en una zona descargada: se carga esa zona un momento para poder llamarla
    private static void loadAndSummon(MinecraftServer server, UUID ownerId, Entry entry, boolean urgent) {
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(entry.dimension));
        ServerLevel level = server.getLevel(dimension);
        if (level == null || entry.companion == null) {
            return;
        }
        ChunkPos chunk = new ChunkPos(BlockPos.containing(entry.x, entry.y, entry.z));
        level.getChunkSource().addRegionTicket(SUMMON_TICKET, chunk, 3, chunk);
        UUID companionId = entry.companion;
        for (int tries = 1; tries <= 20; tries++) {
            later(tries * 5, () -> {
                ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
                if (owner != null && findLoaded(server, companionId) != null) {
                    comeOn(owner, urgent);
                }
            });
        }
    }

    // ---------------------------------------------------------------- muerte y reaparición lejana

    public static void onCompanionDied(CompanionEntity companion) {
        UUID ownerId = companion.getOwnerUUID();
        MinecraftServer server = companion.getServer();
        if (ownerId == null || server == null) {
            return;
        }
        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(ownerId);
        if (!companion.getUUID().equals(entry.companion)) {
            return;
        }
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
        if (owner != null) {
            owner.sendSystemMessage(Component.translatable("message.comfyscompanions.fallen"));
        }
        entry.state = State.LOST;
        entry.stored = null;
        data.setDirty();
        // Con un pequeño retraso: generar terreno lejano en pleno tick de la muerte no es buena idea
        later(10, () -> spawnLost(server, ownerId));
    }

    // Reaparece en un punto aleatorio alrededor del dueño (entre ashaLostMinBlocks y ashaLostMaxBlocks: 50-120 por defecto),
    // solo con su espada de piedra, y enciende una fogata de señal a su lado
    private static void spawnLost(MinecraftServer server, UUID ownerId) {
        ServerLevel overworld = server.overworld();
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
        Vec3 center = owner != null && owner.level().dimension() == Level.OVERWORLD
                ? owner.position() : Vec3.atCenterOf(overworld.getSharedSpawnPos());
        RandomSource random = overworld.getRandom();

        BlockPos spot = null;
        for (int attempt = 0; attempt < 16 && spot == null; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double min = Config.ASHA_LOST_MIN_BLOCKS.get();
            double max = Math.max(min, Config.ASHA_LOST_MAX_BLOCKS.get());
            double distance = min + random.nextDouble() * (max - min);
            int x = (int) (center.x + Math.cos(angle) * distance);
            int z = (int) (center.z + Math.sin(angle) * distance);
            // getChunk carga la zona (y la genera si nadie ha pasado nunca por allí)
            overworld.getChunk(x >> 4, z >> 4);
            BlockPos candidate = new BlockPos(x, overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            boolean water = overworld.getBiome(candidate).is(BiomeTags.IS_OCEAN) || overworld.getBiome(candidate).is(BiomeTags.IS_RIVER);
            if (!water && overworld.getWorldBorder().isWithinBounds(candidate) && standable(overworld, candidate)) {
                spot = candidate;
            }
        }
        if (spot == null) {
            spot = overworld.getSharedSpawnPos();
        }

        CompanionEntity companion = ModEntities.COMPANION.get().create(overworld);
        if (companion == null) {
            return;
        }
        companion.setOwner(ownerId);
        companion.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, random.nextFloat() * 360.0f, 0.0f);
        companion.finalizeSpawn(overworld, overworld.getCurrentDifficultyAt(spot), MobSpawnType.MOB_SUMMONED, null);
        companion.setLost(true);
        // Reaparece desvanecida, lejos (uno de los dos casos en que Asha se desvanece)
        companion.startFadeIn();
        overworld.addFreshEntity(companion);
        if (Config.ASHA_LOST_SIGNAL_FIRE.get()) {
            companion.placeSignalFire();
        }

        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(ownerId);
        entry.companion = companion.getUUID();
        entry.state = State.LOST;
        remember(companion);
        data.setDirty();
        LOGGER.info("Compañera de {} perdida en {}", ownerId, spot);
    }

    // El dueño la ha encontrado: vuelve a seguirle
    public static void onFound(CompanionEntity companion, ServerPlayer owner) {
        CompanionData data = CompanionData.get(owner.getServer());
        Entry entry = data.entry(owner.getUUID());
        entry.companion = companion.getUUID();
        entry.state = State.FOLLOWING;
        data.setDirty();
        owner.sendSystemMessage(Component.translatable("message.comfyscompanions.found"));
    }

    // Apunta dónde está (cada 2 s) para poder cargar la zona más tarde si se la llama desde lejos
    public static void remember(CompanionEntity companion) {
        UUID ownerId = companion.getOwnerUUID();
        MinecraftServer server = companion.getServer();
        if (ownerId == null || server == null) {
            return;
        }
        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(ownerId);
        if (!companion.getUUID().equals(entry.companion) || companion.isRemoved()) {
            return;
        }
        entry.dimension = companion.level().dimension().location().toString();
        entry.x = companion.getX();
        entry.y = companion.getY();
        entry.z = companion.getZ();
        data.setDirty();
    }

    // ---------------------------------------------------------------- portales

    // Justo antes de que el jugador cruce a otra dimensión: si su compañera estaba cerca, se la guarda para que le siga
    public static void beforeDimensionChange(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        CompanionData data = CompanionData.get(server);
        Entry entry = data.entry(player.getUUID());
        if (entry.state != State.FOLLOWING || entry.companion == null) {
            return;
        }
        CompanionEntity companion = findLoaded(server, entry.companion);
        if (companion == null || companion.isLost() || companion.isDismissing()
                || companion.level() != player.level() || companion.distanceTo(player) > 24.0) {
            return;
        }
        store(entry, companion);
        data.setDirty();
        PENDING_TRAVEL.put(player.getUUID(), new CompoundTag());
    }

    // Ya en la dimensión nueva: su compañera llega tras un momento
    public static void afterDimensionChange(ServerPlayer player) {
        if (PENDING_TRAVEL.remove(player.getUUID()) != null) {
            MinecraftServer server = player.getServer();
            later(40, () -> arrive(server, player.getUUID(), false, false));
        }
    }

    // ---------------------------------------------------------------- utilidades

    @Nullable
    public static CompanionEntity findLoaded(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(id) instanceof CompanionEntity companion && companion.isAlive()) {
                return companion;
            }
        }
        return null;
    }

    // Un sitio donde una persona cabe de pie: suelo firme debajo, aire encima y sin líquido
    public static boolean standable(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.isFaceSturdy(level, below, Direction.UP) || !level.getFluidState(below).isEmpty() || !level.getFluidState(feet).isEmpty()) {
            return false;
        }
        return level.noCollision(new AABB(feet.getX() + 0.1, feet.getY(), feet.getZ() + 0.1, feet.getX() + 0.9, feet.getY() + 1.8, feet.getZ() + 0.9));
    }

    // Busca un sitio válido a entre min y max bloques del jugador, en un trozo de mundo ya cargado.
    // Recorre la altura desde un poco por encima del jugador hacia abajo (así también sirve dentro de cuevas)
    private static BlockPos findArrival(ServerLevel level, ServerPlayer owner, double min, double max) {
        RandomSource random = level.getRandom();
        BlockPos center = owner.blockPosition();
        for (int attempt = 0; attempt < 24; attempt++) {
            double distance = attempt < 16 ? min + random.nextDouble() * (max - min) : 3.0 + random.nextDouble() * 4.0;
            double angle = random.nextDouble() * Math.PI * 2.0;
            int x = (int) (center.getX() + Math.cos(angle) * distance);
            int z = (int) (center.getZ() + Math.sin(angle) * distance);
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            for (int y = center.getY() + 8; y >= center.getY() - 10; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (standable(level, pos)) {
                    return pos;
                }
            }
        }
        // Sin sitio cerca (por ejemplo, el jugador está en el aire): suelo firme bajo él, buscando hacia abajo; nunca el aire
        int x = center.getX();
        int z = center.getZ();
        for (int y = center.getY(); y >= Math.max(level.getMinBuildHeight(), center.getY() - 160); y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (standable(level, pos)) {
                return pos;
            }
        }
        BlockPos surface = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        return standable(level, surface) ? surface : level.getSharedSpawnPos();
    }
}
