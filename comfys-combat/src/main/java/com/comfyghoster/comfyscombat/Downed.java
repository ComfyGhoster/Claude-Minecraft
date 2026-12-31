package com.comfyghoster.comfyscombat;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Derribado y reanimación, estilo Fortnite (solo multijugador). Lo decide todo el servidor:
// - un jugador que iba a morir cae al suelo en vez de morir, si hay en su dimensión otro jugador que pueda ayudarle. No vale
//   para el vacío, /kill y demás daños que atraviesan todo, ni si lleva un tótem (el tótem va antes)
// - derribado: gatea (la postura de gatear de Minecraft; con Comfy's Movements, a cuatro patas), no puede atacar, usar
//   objetos ni romper o poner bloques, y no se cura. Con Espacio se da un empujón hacia delante (DownedClient)
// - se desangra: pasado el tiempo configurado muere de verdad (con el mensaje de muerte de lo que le derribó). Su vida de
//   derribado no baja sola: solo si otro jugador le golpea (y al llegar a 0, le remata). Los monstruos le ignoran (ni le
//   persiguen ni le hacen daño). Si todos los jugadores de la dimensión están derribados, mueren
// - reanimar: otro jugador mantiene clic derecho sobre él (Minecraft repite el clic cada 4 ticks mientras se mantiene).
//   Tiene que quedarse cerca y no puede moverse (se arrodilla a su lado); al soltar o alejarse, se corta. Mientras le
//   reaniman no se desangra. Al terminar se levanta con un poco de vida
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Downed {
    // Ticks sin recibir el clic del que reanima tras los que se da por cortada la reanimación (el clic llega cada 4)
    private static final int REVIVE_GAP_TICKS = 8;
    // Cada cuántos ticks se manda el estado a los clientes y se comprueba lo demás (monstruos, si queda alguien que ayude)
    private static final int SYNC_TICKS = 5;
    private static final int CHECK_TICKS = 10;
    // Distancia a la que los monstruos que le perseguían le olvidan (bloques)
    private static final double FORGET_RADIUS = 32.0;

    private static final class State {
        final DamageSource source;
        final long since;
        // Ticks que le quedan antes de desangrarse. Es un contador aparte y NO su vida: si la vida bajara un poco en cada
        // tick, Minecraft haría en su pantalla el destello rojo de daño y la sacudida de cámara sin parar
        int bleedTicks;
        UUID reviver;
        int progress;
        long lastReviveClick;
        long lastShove = Long.MIN_VALUE / 2;

        State(DamageSource source, long since) {
            this.source = source;
            this.since = since;
            this.bleedTicks = Config.toTicks(Config.DOWNED_SECONDS.get());
        }
    }

    // Servidor: los derribados (por UUID: así no se confunden con los del cliente, que tienen el mismo número de entidad)
    private static final Map<UUID, State> SERVER = new HashMap<>();
    // Cliente: los números de entidad de los jugadores derribados que conoce (los rellena DownedClient con DownedPayload)
    public static final Set<Integer> CLIENT_IDS = ConcurrentHashMap.newKeySet();
    // Solo para la prueba desde el proyecto (DevDownedTest): hace como si siempre hubiera otro jugador que pudiera ayudar
    public static volatile boolean devAlwaysHelper;

    private Downed() {
    }

    // ¿Está derribado? Vale en los dos lados (en el cliente, según lo último que dijo el servidor)
    public static boolean isDowned(Player player) {
        if (player.level().isClientSide()) {
            return CLIENT_IDS.contains(player.getId());
        }
        synchronized (SERVER) {
            return SERVER.containsKey(player.getUUID());
        }
    }

    private static State stateOf(Player player) {
        synchronized (SERVER) {
            return SERVER.get(player.getUUID());
        }
    }

    // ---- Caer

    // Prioridad baja: si otro mod salva al jugador (y cancela la muerte), aquí ya no llega
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // Ya derribado: esta sí es su muerte (le remataron o se desangró)
        State state;
        synchronized (SERVER) {
            state = SERVER.remove(player.getUUID());
        }
        if (state != null) {
            sync(player, false, null);
            return;
        }
        DamageSource source = event.getSource();
        if (!Config.DOWNED.get() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !hasHelper(player)) {
            return;
        }
        event.setCanceled(true);
        knockDown(player, source);
    }

    private static void knockDown(ServerPlayer player, DamageSource source) {
        long now = player.server.getTickCount();
        synchronized (SERVER) {
            SERVER.put(player.getUUID(), new State(source, now));
        }
        player.setHealth((float) Math.min(player.getMaxHealth(), Config.DOWNED_HEALTH.get()));
        player.stopUsingItem();
        player.stopRiding();
        player.stopFallFlying();
        player.setSprinting(false);
        player.resetFallDistance();
        player.invulnerableTime = 20;
        forgetByMobs(player);
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 1.0f, 0.8f);
        Component message = Component.translatable(ComfysCombat.MODID + ".downed.chat", player.getDisplayName());
        for (ServerPlayer other : level.players()) {
            other.sendSystemMessage(message);
        }
        sync(player, true, null);
    }

    // ¿Hay en su dimensión otro jugador que pueda reanimarle? (vivo, jugando y no derribado)
    private static boolean hasHelper(ServerPlayer player) {
        if (devAlwaysHelper) {
            return true;
        }
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other != player && other.isAlive() && !other.isSpectator() && !isDowned(other)) {
                return true;
            }
        }
        return false;
    }

    // ---- Mientras está en el suelo

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        State state = stateOf(player);
        if (state == null) {
            return;
        }
        if (!player.isAlive() || player.isRemoved()) {
            synchronized (SERVER) {
                SERVER.remove(player.getUUID());
            }
            return;
        }
        long now = player.server.getTickCount();
        if (player.isUsingItem()) {
            player.stopUsingItem();
        }
        player.setSprinting(false);

        ServerPlayer reviver = state.reviver != null ? player.server.getPlayerList().getPlayer(state.reviver) : null;
        boolean reviving = reviver != null && canRevive(reviver, player) && now - state.lastReviveClick <= REVIVE_GAP_TICKS;
        if (reviving) {
            state.progress++;
            if (state.progress >= Config.toTicks(Config.REVIVE_SECONDS.get())) {
                revive(player, reviver);
                return;
            }
        } else if (state.reviver != null) {
            // Soltó el clic o se alejó: se pierde lo avanzado
            state.reviver = null;
            state.progress = 0;
            sync(player, true, state);
        }

        // Se desangra (mientras le reanimen, no)
        if (!reviving && --state.bleedTicks <= 0) {
            bleedOut(player, state);
            return;
        }

        long age = now - state.since;
        if (age % CHECK_TICKS == 0) {
            forgetByMobs(player);
            // Nadie que pueda ayudar (todos derribados, o se fueron): se acabó
            if (!hasHelper(player)) {
                bleedOut(player, state);
                return;
            }
        }
        if (age % SYNC_TICKS == 0) {
            sync(player, true, state);
        }
    }

    private static boolean canRevive(ServerPlayer reviver, ServerPlayer downed) {
        return reviver != downed && reviver.isAlive() && !reviver.isSpectator() && !isDowned(reviver)
                && reviver.level() == downed.level() && reviver.distanceTo(downed) <= Config.REVIVE_RANGE.get();
    }

    // Muere de verdad, con el mensaje de muerte de lo que le derribó (se apunta de nuevo: el registro de daño de Minecraft
    // olvida los golpes pasados unos segundos)
    private static void bleedOut(ServerPlayer player, State state) {
        player.getCombatTracker().recordDamage(state.source, 1.0f);
        player.setHealth(0.0f);
        // Sigue en la lista de derribados: así onDeath la deja pasar como muerte de verdad (y la quita de la lista)
        player.die(state.source);
    }

    // Solo para la prueba desde el proyecto: que se desangre ya (en unos ticks)
    public static void devBleedSoon(ServerPlayer player) {
        State state = stateOf(player);
        if (state != null) {
            state.bleedTicks = Math.min(state.bleedTicks, 5);
        }
    }

    // Solo para la prueba desde el proyecto: levantarle como si le hubieran reanimado
    public static void devRevive(ServerPlayer player) {
        if (stateOf(player) != null) {
            revive(player, player);
        }
    }

    private static void revive(ServerPlayer player, ServerPlayer reviver) {
        synchronized (SERVER) {
            SERVER.remove(player.getUUID());
        }
        player.setHealth((float) Math.min(player.getMaxHealth(), Config.REVIVE_HEALTH.get()));
        player.invulnerableTime = 40;
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.4f);
        Component message = Component.translatable(ComfysCombat.MODID + ".downed.revived_chat", reviver.getDisplayName(),
                player.getDisplayName());
        for (ServerPlayer other : level.players()) {
            other.sendSystemMessage(message);
        }
        sync(player, false, null);
    }

    // Los monstruos que le perseguían le olvidan (los de "cerebro", como piglins o el warden, guardan el objetivo aparte)
    private static void forgetByMobs(ServerPlayer player) {
        for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(FORGET_RADIUS))) {
            if (mob.getTarget() == player) {
                mob.setTarget(null);
            }
            // (Preguntar por una memoria que ese monstruo no usa da error: primero se mira si la tiene)
            if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                    && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player) {
                mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            }
        }
    }

    // A él y a quienes le ven: cómo está (state = null si ya no está derribado)
    private static void sync(ServerPlayer player, boolean downed, State state) {
        float bleed = state == null ? 0.0f
                : Math.max(0.0f, Math.min(1.0f, (float) state.bleedTicks / Config.toTicks(Config.DOWNED_SECONDS.get())));
        int reviverId = -1;
        float progress = 0.0f;
        if (state != null && state.reviver != null) {
            ServerPlayer reviver = player.server.getPlayerList().getPlayer(state.reviver);
            if (reviver != null) {
                reviverId = reviver.getId();
                progress = (float) state.progress / Config.toTicks(Config.REVIVE_SECONDS.get());
            }
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new DownedPayload(player.getId(), downed, bleed, reviverId,
                progress));
    }

    // ---- Reanimar: clic derecho sobre un derribado (en los dos lados: en el cliente evita que se use el objeto de la mano)

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onInteractEntity(PlayerInteractEvent.EntityInteract event) {
        Player actor = event.getEntity();
        if (isDowned(actor)) {
            cancel(event);
            return;
        }
        if (!(event.getTarget() instanceof Player target) || !isDowned(target)) {
            return;
        }
        cancel(event);
        if (actor instanceof ServerPlayer reviver && target instanceof ServerPlayer downed) {
            reviveClick(reviver, downed);
        }
    }

    private static void reviveClick(ServerPlayer reviver, ServerPlayer downed) {
        State state = stateOf(downed);
        // Un poco de margen en la distancia: el clic llega desde donde el cliente le veía
        if (state == null || reviver == downed || !reviver.isAlive() || reviver.isSpectator() || isDowned(reviver)
                || reviver.level() != downed.level() || reviver.distanceTo(downed) > Config.REVIVE_RANGE.get() + 0.5) {
            return;
        }
        long now = reviver.server.getTickCount();
        boolean someoneElse = state.reviver != null && !state.reviver.equals(reviver.getUUID())
                && now - state.lastReviveClick <= REVIVE_GAP_TICKS;
        if (someoneElse) {
            return;
        }
        if (!reviver.getUUID().equals(state.reviver)) {
            state.reviver = reviver.getUUID();
            state.progress = 0;
            state.lastReviveClick = now;
            sync(downed, true, state);
            return;
        }
        state.lastReviveClick = now;
    }

    private static void cancel(PlayerInteractEvent event) {
        if (event instanceof net.neoforged.bus.api.ICancellableEvent cancellable) {
            cancellable.setCanceled(true);
        }
        if (event instanceof PlayerInteractEvent.EntityInteract interact) {
            interact.setCancellationResult(InteractionResult.CONSUME);
        } else if (event instanceof PlayerInteractEvent.RightClickItem item) {
            item.setCancellationResult(InteractionResult.FAIL);
        } else if (event instanceof PlayerInteractEvent.RightClickBlock block) {
            block.setCancellationResult(InteractionResult.FAIL);
        }
    }

    // ---- El empujón (Espacio): lo mueve el cliente; aquí el sonido y el polvo para todos

    public static void onShove(ServerPlayer player) {
        State state = stateOf(player);
        if (state == null) {
            return;
        }
        long now = player.server.getTickCount();
        // Margen de unos ticks: los mensajes no siempre llegan con el mismo retraso
        if (now - state.lastShove < Config.toTicks(Config.SHOVE_COOLDOWN_SECONDS.get()) - 4) {
            return;
        }
        state.lastShove = now;
        // Los que le ven hacen su voltereta en sus pantallas
        PacketDistributor.sendToPlayersTrackingEntity(player, new ShoveAnimPayload(player.getId()));
        ServerLevel level = player.serverLevel();
        BlockPos below = player.getOnPos();
        BlockState ground = level.getBlockState(below);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS,
                0.5f, 0.7f);
        if (!ground.isAir()) {
            SoundType sound = ground.getSoundType(level, below, player);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), sound.getStepSound(), SoundSource.PLAYERS,
                    sound.getVolume() * 0.8f, sound.getPitch() * 0.8f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), player.getX(), player.getY() + 0.05,
                    player.getZ(), 8, 0.3, 0.02, 0.3, 0.05);
        }
    }

    // ---- Lo que un derribado no puede hacer, y los monstruos

    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (isDowned(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (isDowned(event.getEntity())) {
            cancel(event);
        }
    }

    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (isDowned(event.getEntity())) {
            cancel(event);
        }
    }

    @SubscribeEvent
    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (isDowned(event.getEntity())) {
            cancel(event);
        }
    }

    @SubscribeEvent
    static void onInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (isDowned(event.getEntity()) || event.getTarget() instanceof Player target && isDowned(target)) {
            cancel(event);
        }
    }

    @SubscribeEvent
    static void onBreak(BlockEvent.BreakEvent event) {
        if (isDowned(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    // Derribado no se cura (ni comiendo ni con pociones): solo le salva que le reanimen
    @SubscribeEvent
    static void onHeal(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isDowned(player)) {
            event.setCanceled(true);
        }
    }

    // Los monstruos no le hacen daño (ni con flechas ni explotando); los jugadores sí pueden rematarle
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isDowned(player)) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity && !(attacker instanceof Player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player && isDowned(player)) {
            event.setCanceled(true);
        }
    }

    // Si sale de la partida derribado, se levanta con la vida que le quede (para los demás, deja de estar en el suelo)
    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            boolean was;
            synchronized (SERVER) {
                was = SERVER.remove(player.getUUID()) != null;
            }
            if (was) {
                sync(player, false, null);
            }
        }
    }
}
