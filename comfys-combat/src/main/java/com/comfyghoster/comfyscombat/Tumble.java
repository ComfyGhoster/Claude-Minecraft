package com.comfyghoster.comfyscombat;

import java.util.Map;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EL DERRIBO: un golpe FUERTE (una buena parte de la vida, una explosión, o el puñetazo de un gólem, un devastador, un guardián...) te
// lanza por los aires; la PATADA DESLIZANTE te barre las piernas (un derribo corto y bajo: caes de espaldas). Fases (el servidor manda;
// cada cambio se avisa a ti y a quienes te ven con TumblePayload):
//  - AIR: sales despedido dando tumbos, sin control. El vuelo es corto y rápido (gravedad extra: knockdownFlightGravity)
//  - LYING: al tocar el suelo caes TIRADO un momento. Espacio: te levantas de un salto (QUICK_RISE). Tirado eres vulnerable a los
//    remates de mirar abajo (Knockdown.isDown)
//  - RISING / QUICK_RISE: te incorporas; después, un momento en que otro golpe fuerte no te vuelve a tumbar (para no quedar atrapado)
//  - TECH: la RECUPERACIÓN tipo Smash Bros: pulsaste ESQUIVAR justo antes de tocar el suelo (knockdownTechWindowTicks): aterrizas rodando
//    (hacia delante o atrás con las teclas de andar) o apoyando una mano, y quedas de pie al instante. Pulsar demasiado pronto bloquea la
//    tecla un rato (knockdownTechLockoutTicks): pulsar a lo loco no vale
// Mientras dura no se ataca ni se usan objetos. (Solo jugadores; los mobs barridos caen tirados con Knockdown)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Tumble {
    // (su número viaja por la red: añadir solo al FINAL)
    public enum Phase { NONE, AIR, LYING, RISING, QUICK_RISE, TECH }

    // Qué derribo es (viaja en TumblePayload.variant): el de un golpe fuerte o la barrida de la patada deslizante (corto, de espaldas)
    public static final int VARIANT_LAUNCH = 0;
    public static final int VARIANT_SWEEP = 1;
    // En la fase TECH, la variante dice hacia dónde: TECH_IN_PLACE (apoyando una mano), TECH_FORWARD o TECH_BACK (rodando)
    public static final int TECH_IN_PLACE = 0;
    public static final int TECH_FORWARD = 1;
    public static final int TECH_BACK = 2;

    private static final int QUICK_RISE_TICKS = 6;
    // Tirado, Espacio no vale los primeros ticks (el golpe contra el suelo)
    private static final int QUICK_RISE_DELAY = 3;
    // Tras levantarse, ticks sin poder volver a ser derribado
    private static final int IMMUNE_TICKS = 50;
    // Si en el aire no toca el suelo en este tiempo (cae a un barranco, al agua...), se acaba el derribo
    private static final int MAX_AIR_TICKS = 80;
    // La recuperación: lo que dura (rodando o de un salto) y cuánto se mueve rodando (bloques por tick)
    public static final int TECH_TICKS = 8;
    private static final double TECH_ROLL_SPEED = 0.42;
    // Una pulsación que llega justo DESPUÉS de tocar el suelo (lo que tarda el mensaje) aún vale estos ticks
    private static final int TECH_LATE_TICKS = 2;

    private static final class State {
        Phase phase = Phase.AIR;
        int since;
        float yaw;
        int variant = VARIANT_LAUNCH;
        // La recuperación: cuándo se pulsó esquivar (null = no se pulsó), hacia dónde y hasta cuándo no vale otra pulsación
        Integer techPressAt;
        int techDir;
        int techLockUntil;
        boolean pressedEarly;
    }

    private static final Map<UUID, State> SERVER = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> IMMUNE_UNTIL = new ConcurrentHashMap<>();
    // Para las pruebas: {recuperaciones acertadas, fallidas por pulsar pronto, barridas}
    public static final int[] STATS = new int[3];
    // En los clientes, la fase de cada jugador que se ve la lleva client.TumbleClient (por número de entidad); aquí solo se le pregunta.
    // Así esta clase, que también está en el servidor dedicado, no guarda nada del cliente
    private static volatile java.util.function.IntFunction<Phase> clientPhases = id -> Phase.NONE;

    private Tumble() {
    }

    // (lo llama ComfysCombatClient al arrancar el cliente)
    public static void setClientPhases(java.util.function.IntFunction<Phase> phases) {
        clientPhases = phases;
    }

    public static Phase phaseOf(Player player) {
        if (player.level().isClientSide) {
            return clientPhases.apply(player.getId());
        }
        State s = SERVER.get(player.getUUID());
        return s == null ? Phase.NONE : s.phase;
    }

    public static boolean isTumbling(Player player) {
        return phaseOf(player) != Phase.NONE;
    }

    // ¿Está en el suelo (o cayendo a él) a merced de los remates? Volando derribado, tirado y levantándose despacio, sí; levantándose de
    // un salto o recuperado al caer, no
    public static boolean isVulnerable(Player player) {
        Phase phase = phaseOf(player);
        return phase == Phase.AIR || phase == Phase.LYING || phase == Phase.RISING;
    }

    private static int riseTicks() {
        return Config.toTicks(Config.KNOCKDOWN_RISE_SECONDS.get());
    }

    // ---- ¿Es un golpe que derriba?
    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !Config.KNOCKDOWN.get()) {
            return;
        }
        float damage = event.getNewDamage();
        DamageSource source = event.getSource();
        if (damage <= 0.0f || !canFall(player)) {
            return;
        }
        // Ni las caídas, ni el fuego, ni el hambre, ni ahogarse...: solo golpes con un origen (alguien o algo que empuja)
        Vec3 from = source.getSourcePosition();
        if (from == null || source.is(DamageTypeTags.BYPASSES_ARMOR) && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            return;
        }
        boolean strong = damage >= player.getMaxHealth() * Config.KNOCKDOWN_HEALTH_FRACTION.get();
        boolean explosion = source.is(DamageTypeTags.IS_EXPLOSION) && damage >= 4.0f;
        boolean brute = isBrute(source.getEntity()) && damage >= 3.0f;
        if (!strong && !explosion && !brute) {
            return;
        }
        // Con muchos enemigos alrededor, es más difícil que uno te derribe (y si lo hace, sales menos lejos)
        double crowd = Crowd.factor(player);
        if (crowd < 1.0 && player.getRandom().nextDouble() > crowd) {
            return;
        }
        launch(player, from, damage * (float) Math.max(0.5, crowd));
    }

    // ¿Puede caer ahora? (vivo, no en creativo, no derribado ya, ni montado, ni planeando, ni recién levantado)
    private static boolean canFall(ServerPlayer player) {
        if (!player.isAlive() || player.isCreative() || player.isSpectator() || Downed.isDowned(player) || player.isPassenger()
                || player.isFallFlying() || SERVER.containsKey(player.getUUID())) {
            return false;
        }
        return IMMUNE_UNTIL.getOrDefault(player.getUUID(), 0) <= player.server.getTickCount();
    }

    // Los que pegan tan fuerte que siempre tumban
    private static boolean isBrute(Entity attacker) {
        if (attacker == null) {
            return false;
        }
        EntityType<?> type = attacker.getType();
        return type == EntityType.IRON_GOLEM || type == EntityType.RAVAGER || type == EntityType.WARDEN || type == EntityType.HOGLIN
                || type == EntityType.ZOGLIN || attacker.getBbWidth() >= 1.9f;
    }

    private static Vec3 awayFrom(ServerPlayer player, Vec3 from) {
        Vec3 away = player.position().subtract(from);
        away = new Vec3(away.x, 0.0, away.z);
        if (away.lengthSqr() < 1.0E-4) {
            away = player.getLookAngle().scale(-1.0);
            away = new Vec3(away.x, 0.0, away.z);
        }
        return away.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : away.normalize();
    }

    private static void launch(ServerPlayer player, Vec3 from, float damage) {
        Vec3 away = awayFrom(player, from);
        double power = Config.KNOCKDOWN_POWER.get();
        // (el combate es frenético: el vuelo es más corto y más bajo que antes, 0,55-1,35 de lado y 0,42-0,75 hacia arriba)
        double horizontal = Mth.clamp(0.5 + damage * 0.04, 0.5, 1.1) * power;
        double up = Mth.clamp(0.34 + damage * 0.015, 0.34, 0.55) * Math.sqrt(power);
        start(player, away, horizontal, up, VARIANT_LAUNCH);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                SoundSource.PLAYERS, 1.0f, 0.7f);
    }

    // LA BARRIDA de la patada deslizante (Knockdown.sweep): las piernas se van hacia delante y cae de espaldas, casi en el sitio. true si
    // cayó (no si ya estaba derribado, recién levantado, en creativo...)
    public static boolean sweep(ServerPlayer player, Vec3 from) {
        if (!canFall(player)) {
            return false;
        }
        Vec3 away = awayFrom(player, from);
        start(player, away, 0.22, 0.3, VARIANT_SWEEP);
        STATS[2]++;
        return true;
    }

    // EL REMATE DE LA RÁFAGA ASCENDENTE POTENTE (UpFlurry): sale despedido HACIA ARRIBA (poco de lado) y cae derribado. true si cayó
    public static boolean launchUp(ServerPlayer player, Vec3 from, double horizontal, double up) {
        if (!Config.KNOCKDOWN.get() || !canFall(player)) {
            return false;
        }
        start(player, awayFrom(player, from), horizontal, up, VARIANT_LAUNCH);
        return true;
    }

    private static void start(ServerPlayer player, Vec3 away, double horizontal, double up, int variant) {
        player.setDeltaMovement(away.x * horizontal, up, away.z * horizontal);
        player.hurtMarked = true;
        player.hasImpulse = true;
        player.setSprinting(false);
        player.stopUsingItem();
        player.resetFallDistance();
        State s = new State();
        s.since = player.server.getTickCount();
        s.variant = variant;
        // Hacia dónde sale despedido (grados de Minecraft)
        s.yaw = (float) (Mth.atan2(-away.x, away.z) * Mth.RAD_TO_DEG);
        SERVER.put(player.getUUID(), s);
        sync(player, s);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        State s = SERVER.get(player.getUUID());
        if (s == null) {
            return;
        }
        int now = player.server.getTickCount();
        int age = now - s.since;
        if (!player.isAlive() || Downed.isDowned(player) || player.isSpectator()) {
            end(player, false);
            return;
        }
        switch (s.phase) {
            case AIR -> {
                // Toca el suelo (dejando pasar un par de ticks: el primero aún está en el suelo)
                if (age > 2 && player.onGround()) {
                    // ¿Pulsó esquivar a tiempo? Recuperado: de pie al instante
                    if (techInTime(s, now)) {
                        tech(player, s, now);
                        return;
                    }
                    s.phase = Phase.LYING;
                    s.since = now;
                    landImpact(player);
                    sync(player, s);
                    // Pulsó, pero demasiado pronto: solo se cuenta (sin mensaje en pantalla, a petición del usuario: solo se avisa
                    // cuando la recuperación sale bien)
                    if (s.pressedEarly) {
                        STATS[1]++;
                    }
                } else if (age > MAX_AIR_TICKS || player.isInWater() || player.onClimbable()) {
                    end(player, true);
                }
            }
            case LYING -> {
                // Tirado: quieto (lo que quede del empujón se frena enseguida)
                Vec3 m = player.getDeltaMovement();
                player.setDeltaMovement(m.x * 0.5, m.y, m.z * 0.5);
                double lying = s.variant == VARIANT_SWEEP ? Config.SWEEP_LYING_SECONDS.get() : Config.KNOCKDOWN_LYING_SECONDS.get();
                if (age >= Config.toTicks(lying)) {
                    s.phase = Phase.RISING;
                    s.since = now;
                    sync(player, s);
                }
            }
            case RISING -> {
                if (age >= riseTicks()) {
                    end(player, true);
                }
            }
            case QUICK_RISE -> {
                if (age >= QUICK_RISE_TICKS) {
                    end(player, true);
                }
            }
            case TECH -> {
                // Rodando: el impulso se mantiene hasta media voltereta y luego frena
                if (age >= TECH_TICKS) {
                    end(player, true);
                }
            }
            default -> {
            }
        }
    }

    // ¿La pulsación de esquivar vale para recuperarse al tocar el suelo ahora?
    private static boolean techInTime(State s, int now) {
        return Config.KNOCKDOWN_TECH.get() && s.techPressAt != null && now - s.techPressAt <= Config.KNOCKDOWN_TECH_WINDOW_TICKS.get();
    }

    // El jugador pulsó ESQUIVAR (TumbleTechPayload) estando derribado: dir = hacia dónde quiere rodar (TECH_*), yaw = hacia dónde mira
    public static void onTechPress(ServerPlayer player, int dir, float yaw) {
        // (el ángulo llega de la red: uno que no sea un número acabaría en la velocidad del jugador)
        if (!Float.isFinite(yaw)) {
            yaw = player.getYRot();
        }
        State s = SERVER.get(player.getUUID());
        if (s == null || !Config.KNOCKDOWN_TECH.get()) {
            return;
        }
        int now = player.server.getTickCount();
        // (bloqueada: la pulsación de antes no ha caducado aún; así machacar la tecla no sirve)
        if (now < s.techLockUntil) {
            return;
        }
        int window = Config.KNOCKDOWN_TECH_WINDOW_TICKS.get();
        s.techLockUntil = now + window + Config.KNOCKDOWN_TECH_LOCKOUT_TICKS.get();
        s.techDir = Mth.clamp(dir, TECH_IN_PLACE, TECH_BACK);
        if (s.phase == Phase.AIR) {
            s.techPressAt = now;
            // (si al final no toca el suelo dentro de la ventana, esta pulsación fue demasiado pronto)
            s.pressedEarly = true;
            pendingYaw.put(player.getUUID(), yaw);
        } else if (s.phase == Phase.LYING && now - s.since <= TECH_LATE_TICKS) {
            // Justo al caer (el mensaje llegó un pelín tarde): aún vale
            pendingYaw.put(player.getUUID(), yaw);
            tech(player, s, now);
        }
    }

    private static final Map<UUID, Float> pendingYaw = new ConcurrentHashMap<>();

    // ¡Recuperado! Aterriza rodando (o apoyando una mano) y queda de pie
    private static void tech(ServerPlayer player, State s, int now) {
        STATS[0]++;
        s.phase = Phase.TECH;
        s.since = now;
        s.pressedEarly = false;
        float look = pendingYaw.getOrDefault(player.getUUID(), player.getYRot());
        pendingYaw.remove(player.getUUID());
        // La voltereta va hacia donde mira (o al revés); en el sitio, nada. El cuerpo mira hacia donde mira el jugador
        s.yaw = look;
        double speed = s.techDir == TECH_FORWARD ? TECH_ROLL_SPEED : s.techDir == TECH_BACK ? -TECH_ROLL_SPEED : 0.0;
        double rad = Math.toRadians(look);
        Vec3 m = player.getDeltaMovement();
        player.setDeltaMovement(-Math.sin(rad) * speed, s.techDir == TECH_IN_PLACE ? 0.2 : Math.max(m.y, 0.05), Math.cos(rad) * speed);
        player.hurtMarked = true;
        player.resetFallDistance();
        ServerLevel level = player.serverLevel();
        // Lo que se ve y se oye: un destello claro (para ti y para el rival, que ve que te has recuperado)
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.6, player.getZ(), 10, 0.35, 0.3, 0.35, 0.06);
        level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 8, 0.4, 0.02, 0.4, 0.04);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.4f, 1.6f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1.6f);
        player.displayClientMessage(Component.translatable("comfyscombat.tumble.tech"), true);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new TumblePayload(player.getId(), s.phase.ordinal(), s.yaw, s.techDir));
    }

    // El golpe contra el suelo: polvo del bloque y un golpe sordo
    private static void landImpact(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos below = player.blockPosition().below();
        BlockState state = level.getBlockState(below);
        if (!state.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), player.getX(), player.getY() + 0.1, player.getZ(), 24,
                    0.5, 0.05, 0.5, 0.12);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 0.9f, 0.9f);
        player.resetFallDistance();
    }

    // Espacio estando tirado: arriba de un salto
    public static void onQuickRise(ServerPlayer player) {
        State s = SERVER.get(player.getUUID());
        int now = player.server.getTickCount();
        if (s == null || s.phase != Phase.LYING || now - s.since < QUICK_RISE_DELAY) {
            return;
        }
        s.phase = Phase.QUICK_RISE;
        s.since = now;
        Vec3 m = player.getDeltaMovement();
        player.setDeltaMovement(m.x, 0.36, m.z);
        player.hurtMarked = true;
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                0.5f, 1.5f);
        sync(player, s);
    }

    private static void end(ServerPlayer player, boolean immune) {
        State s = SERVER.remove(player.getUUID());
        pendingYaw.remove(player.getUUID());
        if (immune) {
            // (más rato sin poder volver a ser derribado cuantos más enemigos haya; tras una barrida, lo de knockdownImmuneSeconds)
            int ticks = s != null && s.variant == VARIANT_SWEEP ? Config.toTicks(Config.KNOCKDOWN_IMMUNE_SECONDS.get()) : IMMUNE_TICKS;
            IMMUNE_UNTIL.put(player.getUUID(), player.server.getTickCount() + (int) (ticks / Crowd.factor(player)));
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new TumblePayload(player.getId(), Phase.NONE.ordinal(), 0.0f, 0));
    }

    private static void sync(ServerPlayer player, State s) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new TumblePayload(player.getId(), s.phase.ordinal(), s.yaw, s.variant));
    }

    // ---- Mientras dura: ni atacar ni usar nada
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (isTumbling(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (isTumbling(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (isTumbling(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SERVER.remove(event.getEntity().getUUID());
        IMMUNE_UNTIL.remove(event.getEntity().getUUID());
        pendingYaw.remove(event.getEntity().getUUID());
    }

    // (para las pruebas)
    public static void devLaunch(ServerPlayer player, Vec3 from, float damage) {
        IMMUNE_UNTIL.remove(player.getUUID());
        launch(player, from, damage);
    }

    public static void devSweep(ServerPlayer player, Vec3 from) {
        IMMUNE_UNTIL.remove(player.getUUID());
        sweep(player, from);
    }
}
