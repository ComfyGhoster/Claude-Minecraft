package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.joml.Vector3f;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LA EMBESTIDA CARGADA en el servidor, que es quien decide los golpes (ver Rush). Comprueba que de verdad se cargó (contado desde que el
// jugador avisó), que corría al empezar, el arma y el cooldown. El impulso hacia delante lo pone el cliente (en Minecraft el movimiento del
// jugador lo calcula su ordenador); aquí, mientras dura la embestida, cada tick se mira qué hay delante y se golpea a todos los del arco
// (una vez cada uno). Al acertar, la embestida se para (pausa de impacto) y los golpeados que salen empujados se vigilan unos ticks: si
// chocan con una pared, quedan ATURDIDOS (Openings: el mismo "abierto" de la esgrima, con el siguiente golpe más fuerte)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ServerRush {
    // Margen (ticks) que se perdona en la carga y el cooldown: los mensajes no siempre llegan con el mismo retraso
    private static final int SLACK_TICKS = 4;
    // Ticks de más que dura la embestida en el servidor: la posición del jugador le llega algo tarde
    private static final int LATENCY_TICKS = 3;
    // Ticks que se vigila a cada golpeado por si choca con una pared (además de su pausa de impacto)
    private static final int SLAM_WATCH_TICKS = 12;
    // Daño extra del golpe contra la pared (a carga completa) y lo que vale el siguiente golpe a un estampado (x1,25)
    private static final float SLAM_DAMAGE = 3.0f;
    private static final float SLAM_OPEN_BONUS = 1.25f;
    // Las estrellas doradas que giran sobre la cabeza del aturdido
    private static final DustParticleOptions STAR = new DustParticleOptions(new Vector3f(1.0f, 0.86f, 0.45f), 0.9f);

    private record Charge(int start, int kind) {
    }

    // Una embestida en marcha: hasta cuándo, con qué arma y carga, hacia dónde y a quién ya golpeó
    private static final class Lunge {
        final int until;
        final int kind;
        final float power;
        final Vec3 dir;
        final ItemStack weapon;
        final Set<Integer> hit = new HashSet<>();

        Lunge(int until, int kind, float power, Vec3 dir, ItemStack weapon) {
            this.until = until;
            this.kind = kind;
            this.power = power;
            this.dir = dir;
            this.weapon = weapon;
        }
    }

    // Un golpeado que sale empujado: quién lo empujó, hacia dónde, hasta cuándo se vigila y con cuánta fuerza
    private record Slam(ServerPlayer by, Vec3 dir, int until, float power) {
    }

    // Un aturdido por la pared: hasta cuándo salen las estrellas
    private static final Map<LivingEntity, Integer> DAZED = new WeakHashMap<>();
    private static final Map<ServerPlayer, Charge> CHARGES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> LAST_RUSH = new WeakHashMap<>();
    private static final Map<ServerPlayer, Lunge> LUNGES = new WeakHashMap<>();
    private static final Map<LivingEntity, Slam> SLAMS = new WeakHashMap<>();

    // (para las pruebas: {embestidas, golpes, estampados contra la pared})
    public static final int[] STATS = new int[3];

    private ServerRush() {
    }

    static void forget(ServerPlayer player) {
        CHARGES.remove(player);
        LAST_RUSH.remove(player);
        LUNGES.remove(player);
    }

    static void clear() {
        SLAMS.clear();
    }

    public static void handle(ServerPlayer player, int action, int clientCharged) {
        if (!player.isAlive() || player.isSpectator() || (Downed.isDowned(player) && action != Rush.CHARGE_CANCEL)) {
            return;
        }
        int now = player.server.getTickCount();
        switch (action) {
            case Rush.CHARGE_START -> {
                int kind = Rush.kindOf(player);
                Integer last = LAST_RUSH.get(player);
                boolean cooled = last == null || now - last >= Config.toTicks(Config.RUSH_COOLDOWN_SECONDS.get()) - SLACK_TICKS;
                if (!Config.RUSH.get() || kind == Rush.NONE || !player.isSprinting() || !cooled || player.isPassenger()) {
                    broadcast(player, Rush.CHARGE_CANCEL, kind, 0, -1, true);
                    return;
                }
                CHARGES.put(player, new Charge(now, kind));
                broadcast(player, Rush.CHARGE_START, kind, 0, -1, false);
            }
            case Rush.CHARGE_CANCEL -> {
                Charge charge = CHARGES.remove(player);
                broadcast(player, Rush.CHARGE_CANCEL, charge != null ? charge.kind() : Rush.NONE, 0, -1, false);
            }
            case Rush.RELEASE -> {
                Charge charge = CHARGES.remove(player);
                int kind = Rush.kindOf(player);
                // (derribado no se ataca: Tumble)
                if (charge == null || kind != charge.kind() || !Config.RUSH.get() || Tumble.isTumbling(player)) {
                    broadcast(player, Rush.CHARGE_CANCEL, kind, 0, -1, true);
                    return;
                }
                // Lo cargado: lo que contó el servidor (con margen), nunca más de lo que dice el cliente
                int charged = Math.min(now - charge.start() + SLACK_TICKS, Math.max(0, clientCharged));
                if (charged < Rush.minChargeTicks()) {
                    broadcast(player, Rush.CHARGE_CANCEL, kind, 0, -1, true);
                    return;
                }
                float power = Rush.power(charged);
                LAST_RUSH.put(player, now);
                double yaw = Math.toRadians(player.getYRot());
                Vec3 dir = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
                LUNGES.put(player, new Lunge(now + Rush.LUNGE_TICKS + LATENCY_TICKS, kind, power, dir, player.getMainHandItem()));
                STATS[0]++;
                player.causeFoodExhaustion(Config.RUSH_EXHAUSTION.get().floatValue());
                player.resetAttackStrengthTicker();
                // Se lanza: el grito (Comfy's Voice) y el silbido del arma (más grave con el hacha y el escudo)
                VoiceCompat.spinAttack(player, power > 0.8f);
                ServerLevel level = player.serverLevel();
                float pitch = switch (kind) {
                    case Rush.AXE -> 0.6f;
                    case Rush.SHIELD -> 0.5f;
                    case Rush.SHOVEL -> 0.9f;
                    default -> 1.05f;
                };
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                        1.0f, pitch);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                        SoundSource.PLAYERS, 0.4f + 0.3f * power, 1.2f);
                broadcast(player, Rush.RELEASE, kind, Math.round(power * 100.0f), -1, false);
            }
            default -> {
            }
        }
    }

    // Cada tick de cada jugador: si está embistiendo, golpea lo que tenga delante
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Lunge lunge = LUNGES.get(player);
        if (lunge == null) {
            return;
        }
        int now = player.server.getTickCount();
        if (now > lunge.until || !player.isAlive() || Downed.isDowned(player)) {
            LUNGES.remove(player);
            return;
        }
        if (strikeAhead(player, lunge)) {
            // Al acertar, la embestida se para (el cliente frena al jugador al recibir el aviso HIT)
            LUNGES.remove(player);
        }
    }

    // Alcance (bloques por delante del cuerpo) y medio ángulo del arco (grados) de cada arma
    private static double reach(int kind) {
        return switch (kind) {
            case Rush.AXE -> 2.4;
            case Rush.SHIELD -> 1.7;
            case Rush.SHOVEL -> 2.6;
            default -> 2.9;
        };
    }

    private static double halfAngle(int kind) {
        return switch (kind) {
            case Rush.AXE -> 45.0;
            case Rush.SHIELD -> 50.0;
            case Rush.SHOVEL -> 75.0;
            default -> 80.0;
        };
    }

    // Golpea a todos los del arco delante (los que aún no golpeó). Devuelve true si acertó a alguien
    private static boolean strikeAhead(ServerPlayer player, Lunge lunge) {
        ServerLevel level = player.serverLevel();
        double reach = reach(lunge.kind);
        double cosLimit = Math.cos(Math.toRadians(halfAngle(lunge.kind)));
        AABB area = player.getBoundingBox().inflate(reach + 0.5, 1.0, reach + 0.5);
        DamageSource source = player.damageSources().playerAttack(player);
        float base = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float scale = 0.55f + 0.45f * lunge.power;
        float multiplier = Config.RUSH_DAMAGE_MULTIPLIER.get().floatValue() * scale * switch (lunge.kind) {
            case Rush.AXE -> 1.35f * Config.AXE_DAMAGE_MULTIPLIER.get().floatValue();
            case Rush.SHOVEL -> 0.7f;
            default -> 1.0f;
        };
        float knock = Config.RUSH_KNOCKBACK.get().floatValue() * (0.6f + 0.4f * lunge.power) * switch (lunge.kind) {
            case Rush.SHIELD -> 2.0f;
            case Rush.AXE -> 1.25f;
            case Rush.SHOVEL -> 0.8f;
            default -> 0.9f;
        };
        List<LivingEntity> landed = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                t -> ServerSpin.canHit(player, t) && !lunge.hit.contains(t.getId()))) {
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            // (desde el borde de su cuerpo; lo que está pegado a ti cuenta aunque quede algo de lado)
            if (dist - target.getBbWidth() * 0.5 > reach + 0.3 || (dist > 0.9 && (dx * lunge.dir.x + dz * lunge.dir.z) / dist < cosLimit)) {
                continue;
            }
            lunge.hit.add(target.getId());
            float damage;
            if (lunge.kind == Rush.SHIELD) {
                // El escudo apenas hace daño: es un empujón
                damage = 1.0f + 2.0f * lunge.power;
            } else {
                damage = EnchantmentHelper.modifyDamage(level, lunge.weapon, target, source, base) * multiplier;
            }
            if (!target.hurt(source, damage)) {
                continue;
            }
            landed.add(target);
            STATS[1]++;
            // Empuja en la dirección de la embestida (knockback empuja al revés de lo que se le pasa)
            target.knockback(knock, -lunge.dir.x, -lunge.dir.z);
            if (lunge.kind == Rush.SHOVEL && !(target instanceof Player)) {
                // La pala lo levanta por los aires
                Vec3 motion = target.getDeltaMovement();
                target.setDeltaMovement(motion.x, Math.max(motion.y, 0.45 + 0.25 * lunge.power), motion.z);
            }
            target.hurtMarked = true;
            target.hasImpulse = true;
            if (lunge.kind == Rush.AXE) {
                // El hacha rompe la guardia (y el escudo)
                ServerFists.breakGuard(target);
            }
            EnchantmentHelper.doPostAttackEffects(level, target, source);
            // Destellos en cruz color crema (el estallido blanco del impacto lo dibuja ImpactFx en los clientes, con la pausa de impacto)
            Vec3 center = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, 10, 0.3, 0.3, 0.3, 0.35);
            level.sendParticles(STAR, center.x, center.y + 0.2, center.z, 8, 0.35, 0.35, 0.35, 0.0);
            SLAMS.put(target, new Slam(player, lunge.dir, player.server.getTickCount() + SLAM_WATCH_TICKS + HitStopTimes.spin(false),
                    lunge.power));
            // Si ya estaba pegado a una pared, se estampa en el acto
            checkSlam(target, SLAMS.get(target));
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new RushAnimPayload(player.getId(), Rush.HIT, lunge.kind, Math.round(lunge.power * 100.0f), target.getId()));
        }
        if (landed.isEmpty()) {
            return false;
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                lunge.kind == Rush.SHIELD ? SoundEvents.SHIELD_BLOCK : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f,
                lunge.kind == Rush.SHIELD ? 0.6f : 0.8f);
        if (lunge.kind == Rush.SHIELD) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0f, 0.8f);
        }
        ServerHitStop.impact(player, landed, lunge.kind == Rush.SHIELD ? HitStopTimes.bash() : HitStopTimes.spin(lunge.power > 0.8f),
                3, false, lunge.kind == Rush.SHOVEL ? 0.5 : 1.0);
        if (lunge.kind != Rush.SHIELD && player.getMainHandItem() == lunge.weapon) {
            lunge.weapon.hurtAndBreak(landed.size(), player, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    // Los golpeados que salen empujados: si chocan con una pared, se estampan
    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        if (!SLAMS.isEmpty()) {
            Iterator<Map.Entry<LivingEntity, Slam>> it = SLAMS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<LivingEntity, Slam> entry = it.next();
                LivingEntity target = entry.getKey();
                Slam slam = entry.getValue();
                if (!target.isAlive() || now > slam.until() || checkSlam(target, slam)) {
                    it.remove();
                }
            }
        }
        if (!DAZED.isEmpty()) {
            Iterator<Map.Entry<LivingEntity, Integer>> it = DAZED.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<LivingEntity, Integer> entry = it.next();
                LivingEntity target = entry.getKey();
                if (!target.isAlive() || now > entry.getValue()) {
                    it.remove();
                    continue;
                }
                if (now % 3 == 0 && target.level() instanceof ServerLevel level) {
                    // Estrellas doradas girando alrededor de la cabeza
                    double angle = now * 0.55;
                    double r = target.getBbWidth() * 0.6 + 0.15;
                    double y = target.getY() + target.getBbHeight() + 0.2;
                    for (int i = 0; i < 3; i++) {
                        double a = angle + i * Math.PI * 2.0 / 3.0;
                        level.sendParticles(STAR, target.getX() + Math.cos(a) * r, y, target.getZ() + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
                    }
                }
            }
        }
    }

    // ¿Choca ya con una pared en la dirección del empujón? Entonces se estampa: daño, aturdido, polvo de la pared y golpe seco
    private static boolean checkSlam(LivingEntity target, Slam slam) {
        if (slam == null || !(target.level() instanceof ServerLevel level)) {
            return true;
        }
        AABB ahead = target.getBoundingBox().move(slam.dir().x * 0.35, 0.0, slam.dir().z * 0.35);
        if (level.noCollision(target, ahead)) {
            return false;
        }
        STATS[2]++;
        float damage = SLAM_DAMAGE * (0.5f + 0.5f * slam.power());
        target.invulnerableTime = 0;
        target.hurt(slam.by().damageSources().flyIntoWall(), damage);
        // Rebota un poco hacia atrás y se queda quieto
        target.setDeltaMovement(-slam.dir().x * 0.15, Math.max(0.0, target.getDeltaMovement().y), -slam.dir().z * 0.15);
        target.hurtMarked = true;
        int stunTicks = Config.RUSH_STUN_SECONDS.get() > 0.0 ? Config.toTicks(Config.RUSH_STUN_SECONDS.get()) : 0;
        if (stunTicks > 0 && !ServerFists.isBoss(target)) {
            Openings.open(target, slam.by(), stunTicks, SLAM_OPEN_BONUS, Openings.WALL_SLAM);
            DAZED.put(target, level.getServer().getTickCount() + stunTicks);
        }
        // Trozos de la pared y un golpe seco
        Vec3 at = target.position().add(slam.dir().scale(target.getBbWidth() * 0.5 + 0.2)).add(0.0, target.getBbHeight() * 0.5, 0.0);
        BlockState wall = level.getBlockState(BlockPos.containing(at));
        if (!wall.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wall), at.x, at.y, at.z, 30, 0.25, 0.5, 0.25, 0.15);
        }
        level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 6, 0.2, 0.3, 0.2, 0.03);
        level.sendParticles(STAR, at.x, at.y + 0.3, at.z, 12, 0.3, 0.4, 0.3, 0.0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.0f, 0.8f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 0.6f);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(slam.by(), new RushAnimPayload(slam.by().getId(), Rush.SLAM, Rush.NONE,
                Math.round(slam.power() * 100.0f), target.getId()));
        return true;
    }

    // Los demás ven su animación; "self" = también a él (para corregir su pantalla cuando el servidor dice que no)
    private static void broadcast(ServerPlayer player, int action, int kind, int power, int target, boolean self) {
        RushAnimPayload payload = new RushAnimPayload(player.getId(), action, kind, power, target);
        if (self) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, payload);
        } else {
            PacketDistributor.sendToPlayersTrackingEntity(player, payload);
        }
    }

    // ¿Está cargando la embestida? (Comfy's Voice y los combos lo pueden preguntar)
    public static boolean isCharging(ServerPlayer player) {
        return CHARGES.containsKey(player);
    }
}
