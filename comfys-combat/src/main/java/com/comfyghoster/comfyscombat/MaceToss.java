package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El remate BUMERÁN del mazo (Strike.MACE_TOSS, tras el lanzador): el jugador lanza el mazo girando al enemigo que está en el aire, le golpea
// (lo estrella contra el suelo: queda derribado al caer) y vuelve a sus manos. El mazo NUNCA sale del inventario: lo que vuela es un dibujo
// en los clientes (MaceFx) y el golpe lo hace el servidor cuando ese dibujo llega al enemigo. Así no se puede perder ni duplicar
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class MaceToss {
    private MaceToss() {
    }

    // Hasta dónde busca enemigo (bloques) y el medio ángulo del cono, alrededor de hacia donde se mira (grados)
    private static final double RANGE = 9.0;
    private static final double HALF_ANGLE = 38.0;
    // Velocidad del mazo dibujado (bloques por tick) y lo que tarda como poco / como mucho en llegar
    private static final double SPEED = 0.95;
    private static final int MIN_OUT = 4;
    private static final int MAX_OUT = 11;
    // Hacia abajo con el que estrella al golpeado (bloques por tick)
    private static final double SPIKE = -1.0;

    private record Toss(int targetId, int hitTick, ItemStack weapon) {
    }

    private static final Map<ServerPlayer, Toss> TOSSES = new WeakHashMap<>();

    static void forget(ServerPlayer player) {
        TOSSES.remove(player);
    }

    // Sale el mazo (en el tick de soltar de la animación)
    static void start(ServerPlayer player) {
        LivingEntity target = findTarget(player);
        Vec3 eye = player.getEyePosition();
        Vec3 aim = target != null ? target.getBoundingBox().getCenter() : eye.add(player.getLookAngle().scale(6.0));
        int out = Mth.clamp((int) Math.ceil(aim.distanceTo(eye) / SPEED), MIN_OUT, MAX_OUT);
        int back = out + 2;
        int now = player.server.getTickCount();
        TOSSES.put(player, new Toss(target == null ? -1 : target.getId(), now + out, player.getMainHandItem()));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new MaceTossPayload(player.getId(), target == null ? -1 : target.getId(), aim.x, aim.y, aim.z, out, back));
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0f, 0.6f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 0.5f);
    }

    // El enemigo al que va: el que esté en el aire (lanzado) en el cono de delante, el más cercano; si no hay ninguno en el aire, el más
    // cercano del cono
    private static LivingEntity findTarget(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double cos = Math.cos(Math.toRadians(HALF_ANGLE));
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        AABB area = player.getBoundingBox().inflate(RANGE, RANGE, RANGE);
        for (LivingEntity candidate : player.serverLevel().getEntitiesOfClass(LivingEntity.class, area, e -> ServerSpin.canHit(player, e))) {
            Vec3 to = candidate.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist > RANGE || dist < 0.1) {
                continue;
            }
            // (con la mira o algo por encima: el lanzador lo deja encima de la vista)
            Vec3 dir = to.scale(1.0 / dist);
            double dot = dir.dot(look);
            boolean above = dir.y > 0.2 && horizontalDot(dir, look) > cos;
            // (y si no, el que esté delante aunque se mire muy arriba o abajo: cuenta menos que los de la mira)
            boolean ahead = horizontalDot(dir, look) > cos;
            if (dot < cos && !above && !ahead) {
                continue;
            }
            double score = dist - (candidate.onGround() ? 0.0 : 6.0) + (dot < cos && !above ? 3.0 : 0.0);
            if (score < bestScore && player.hasLineOfSight(candidate)) {
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    private static double horizontalDot(Vec3 a, Vec3 b) {
        double la = Math.sqrt(a.x * a.x + a.z * a.z);
        double lb = Math.sqrt(b.x * b.x + b.z * b.z);
        if (la < 1.0E-4 || lb < 1.0E-4) {
            return 1.0;
        }
        return (a.x * b.x + a.z * b.z) / (la * lb);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Toss toss = TOSSES.get(player);
        if (toss == null || player.server.getTickCount() < toss.hitTick()) {
            return;
        }
        TOSSES.remove(player);
        if (toss.targetId() < 0 || !player.isAlive()) {
            return;
        }
        Entity entity = player.serverLevel().getEntity(toss.targetId());
        if (!(entity instanceof LivingEntity target) || !target.isAlive() || target.distanceTo(player) > RANGE + 4.0) {
            return;
        }
        land(player, target, toss.weapon());
    }

    private static void land(ServerPlayer player, LivingEntity target, ItemStack weapon) {
        ServerLevel level = player.serverLevel();
        DamageSource source = player.damageSources().playerAttack(player);
        float base = (float) (player.getAttributeValue(Attributes.ATTACK_DAMAGE) * Config.MACE_BOOMERANG_DAMAGE.get()
                * Config.MACE_DAMAGE_MULTIPLIER.get());
        boolean wasDown = Knockdown.isDown(target);
        float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, base) * Knockdown.damageBonus(Strike.MACE_TOSS, target);
        if (!target.hurt(source, damage)) {
            return;
        }
        boolean big = ServerFists.isBoss(target) || Knockdown.tooBig(target);
        if (!big) {
            // Lo estrella contra el suelo (y queda derribado al caer)
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x * 0.2, target.onGround() ? 0.15 : SPIKE, motion.z * 0.2);
            target.hasImpulse = true;
            target.hurtMarked = true;
            if (!wasDown) {
                MaceSlam.knockOnLanding(player, target);
            }
        }
        EnchantmentHelper.doPostAttackEffects(level, target, source);
        Vec3 c = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 14, 0.3, 0.3, 0.3, 0.4);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, 1.2f, 0.9f);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.7f);
        ServerHitStop.impact(player, java.util.List.of(target), HitStopTimes.of(Strike.MACE_TOSS, 0), 3, false, 0.5);
        if (player.getMainHandItem() == weapon) {
            weapon.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
    }
}
