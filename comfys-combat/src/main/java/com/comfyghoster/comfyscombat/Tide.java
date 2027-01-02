package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LA MAREA: el estilo del TRIDENTE. Cada golpe que acierta sube la marea (hasta MAX); mojado (lluvia o agua), el doble. Con la marea alta los golpes
// pegan algo más fuerte, y el remate (un barrido o un remolino con el mango, o la rompiente) la suelta toda en una OLA que corre por el suelo, arrastra a los enemigos y los apaga si arden. El
// giro cargado la suelta en círculo. Si se deja de acertar, baja sola.
// Aquí está lo que manda (servidor); lo que se ve (las gotas, la ola y el medidor), en client.TideFx
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Tide {
    public static final int MAX = 5;
    // Lo que aguanta la marea sin acertar antes de empezar a bajar, y cada cuánto baja uno (ticks)
    private static final int HOLD_TICKS = 70;
    private static final int EBB_TICKS = 12;
    // La ola: bloques por tick
    public static final double WAVE_SPEED = 0.55;
    private static final double WAVE_THICK = 0.9;

    private static final class State {
        int value;
        int changedAt;
    }

    private static final class Wave {
        ServerPlayer owner;
        ServerLevel level;
        Vec3 from;
        Vec3 dir;
        boolean ring;
        double length;
        double half;
        double at;
        int power;
        float damage;
        final Set<LivingEntity> hit = new HashSet<>();
    }

    private static final Map<ServerPlayer, State> STATES = new WeakHashMap<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    // Para las pruebas: {olas soltadas, enemigos arrastrados}
    public static final int[] STATS = new int[2];

    private Tide() {
    }

    public static int value(ServerPlayer player) {
        State state = STATES.get(player);
        return state == null ? 0 : state.value;
    }

    // Cuánto multiplica el daño la marea que se lleva
    static double power(ServerPlayer player) {
        return 1.0 + value(player) * Config.TIDE_DAMAGE_PER_LEVEL.get();
    }

    private static void set(ServerPlayer player, int value) {
        State state = STATES.computeIfAbsent(player, p -> new State());
        state.changedAt = player.server.getTickCount();
        value = Mth.clamp(value, 0, MAX);
        if (state.value != value) {
            state.value = value;
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, TidePayload.level(player.getId(), value));
        }
    }

    // Tras cada impacto de un golpe del tridente (ServerStrikes)
    static void afterStrike(ServerPlayer player, Strike strike, int index, int hits) {
        // Los remates sueltan la ola: la rompiente siempre; los del mango, con algo de marea y en su último impacto
        if (strike == Strike.TIDE_CRASH || strike.isShaftHit() && index == strike.impactCount() - 1 && value(player) >= 2) {
            crash(player);
            return;
        }
        if (hits > 0) {
            set(player, value(player) + (player.isInWaterRainOrBubble() ? 2 : 1));
        }
    }

    // Se lleva toda la marea para otra cosa (la ola montada) y dice cuánta había
    static int take(ServerPlayer player) {
        int value = value(player);
        set(player, 0);
        return value;
    }

    // La ola que lleva encima al jugador: la ven todos los de alrededor
    static void sendRide(ServerPlayer player, int ticks, double half, int power) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new TidePayload(TidePayload.RIDE, player.getId(), power, player.getX(), player.getY(), player.getZ(),
                -Mth.sin(yaw), Mth.cos(yaw), ticks, (float) half));
    }

    // El remate: suelta la ola hacia delante. Sin marea, solo un chapoteo corto
    private static void crash(ServerPlayer player) {
        int value = value(player);
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        wave(player, dir, false, 2.5 + 1.25 * value, 1.5 + 0.35 * value, value);
        set(player, 0);
    }

    // El giro cargado: la ola sale en círculo
    static void onSpin(ServerPlayer player, boolean great) {
        int value = value(player);
        if (value <= 0 && !great) {
            return;
        }
        wave(player, new Vec3(0.0, 0.0, 1.0), true, (great ? 3.2 : 2.4) + 0.5 * value, 0.0, value);
        set(player, 0);
    }

    private static void wave(ServerPlayer player, Vec3 dir, boolean ring, double length, double half, int power) {
        if (!Config.TIDE_WAVE.get()) {
            return;
        }
        Wave wave = new Wave();
        wave.owner = player;
        wave.level = player.serverLevel();
        wave.from = player.position();
        wave.dir = dir;
        wave.ring = ring;
        wave.length = length;
        wave.half = half;
        wave.at = ring ? 0.8 : 1.0;
        wave.power = power;
        wave.damage = (float) (player.getAttributeValue(Attributes.ATTACK_DAMAGE) * Config.TIDE_WAVE_DAMAGE.get() * (0.4 + 0.12 * power));
        WAVES.add(wave);
        STATS[0]++;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, TidePayload.wave(player.getId(), ring, wave.from, dir, (float) length, (float) half, power));
        wave.level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 0.5f + 0.12f * power,
                1.15f - 0.07f * power);
        if (power >= 3) {
            wave.level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.PLAYERS, 0.5f, 0.8f);
        }
    }

    // ¿Está dentro del frente de la ola?
    private static boolean reached(Wave wave, LivingEntity target) {
        double dx = target.getX() - wave.from.x;
        double dz = target.getZ() - wave.from.z;
        double body = target.getBbWidth() * 0.5;
        if (wave.ring) {
            return Math.abs(Math.sqrt(dx * dx + dz * dz) - wave.at) <= WAVE_THICK + body;
        }
        double ahead = dx * wave.dir.x + dz * wave.dir.z;
        double across = Math.abs(dx * wave.dir.z - dz * wave.dir.x);
        return Math.abs(ahead - wave.at) <= WAVE_THICK + body && across <= wave.half + body;
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        // La marea baja sola
        for (Map.Entry<ServerPlayer, State> entry : new ArrayList<>(STATES.entrySet())) {
            State state = entry.getValue();
            if (state.value > 0 && (now - state.changedAt > HOLD_TICKS || !Weapons.isTridentWeapon(entry.getKey().getMainHandItem()))) {
                set(entry.getKey(), state.value - 1);
                state.changedAt = now - HOLD_TICKS + EBB_TICKS;
            }
        }
        WAVES.removeIf(Tide::advance);
    }

    // true = la ola se acabó
    private static boolean advance(Wave wave) {
        if (wave.owner.hasDisconnected() || wave.owner.level() != wave.level) {
            return true;
        }
        wave.at += WAVE_SPEED;
        if (wave.at > wave.length) {
            return true;
        }
        // (un muro de dos bloques la para)
        if (!wave.ring) {
            BlockPos ahead = BlockPos.containing(wave.from.x + wave.dir.x * wave.at, wave.from.y + 1.1, wave.from.z + wave.dir.z * wave.at);
            if (wave.level.getBlockState(ahead).isCollisionShapeFullBlock(wave.level, ahead)) {
                return true;
            }
        }
        double reach = wave.at + wave.half + 2.0;
        AABB area = new AABB(wave.from, wave.from).inflate(reach, 0.0, reach).expandTowards(0.0, 1.6, 0.0).expandTowards(0.0, -1.6, 0.0);
        for (LivingEntity target : wave.level.getEntitiesOfClass(LivingEntity.class, area,
                t -> FistTargets.canHit(wave.owner, t) && !wave.hit.contains(t) && reached(wave, t))) {
            wave.hit.add(target);
            if (wave.damage > 0.0f) {
                target.invulnerableTime = 0;
                if (!target.hurt(wave.owner.damageSources().playerAttack(wave.owner), wave.damage)) {
                    continue;
                }
            }
            STATS[1]++;
            target.clearFire();
            Vec3 push = wave.ring ? new Vec3(target.getX() - wave.from.x, 0.0, target.getZ() - wave.from.z).normalize() : wave.dir;
            double strength = (0.45 + 0.13 * wave.power) * (1.0 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            if (!ServerFists.isBoss(target)) {
                target.setDeltaMovement(push.x * strength, Math.max(target.getDeltaMovement().y, 0.18 + 0.05 * wave.power), push.z * strength);
                target.hasImpulse = true;
                target.hurtMarked = true;
            }
        }
        return false;
    }

    static void forget(ServerPlayer player) {
        STATES.remove(player);
        WAVES.removeIf(wave -> wave.owner == player);
    }

    static void clear() {
        STATES.clear();
        WAVES.clear();
    }
}
