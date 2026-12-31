package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// EL TAJAZO A LA CARRERA (en el servidor, que decide el golpe). Con espada, soltando el giro o el gran giro MIENTRAS SE CORRE sale un único
// tajo enorme hacia delante, de arriba a la derecha hasta abajo a la izquierda, con una zancada larga:
// - golpea UNA vez a todo lo que haya en un abanico delante (no alrededor, como el giro), más lejos y más fuerte que el giro
// - empuja lejos hacia delante; el grande, además, los levanta un poco del suelo
// Los tiempos los comparten la animación (client.SpinAnimations.runSlash) y la estela (client.SwingTrails.runSlash)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class RunSlash {
    // Ticks (desde que se suelta) en los que llega el tajo, y lo que dura la animación entera
    private static final int IMPACT = 4;
    private static final int GREAT_IMPACT = 5;
    private static final int LENGTH = 15;
    private static final int GREAT_LENGTH = 19;
    // Alcance (bloques, del centro del jugador al borde del enemigo) y medio ángulo del abanico (grados)
    private static final double REACH = 4.0;
    private static final double GREAT_REACH = 5.4;
    public static final double HALF_ANGLE = 70.0;
    // Lo que está pegado a ti cuenta aunque quede algo de lado
    private static final double NEAR = 1.0;
    private static final double VERTICAL_REACH = 1.5;
    private static final float KNOCKBACK = 1.0f;
    private static final float GREAT_KNOCKBACK = 1.5f;
    private static final double GREAT_LIFT = 0.38;

    private record Slash(int hitTick, boolean great, ItemStack weapon) {
    }

    private static final Map<ServerPlayer, Slash> ACTIVE = new WeakHashMap<>();

    private RunSlash() {
    }

    static void forget(ServerPlayer player) {
        ACTIVE.remove(player);
    }

    public static int impactTick(boolean great) {
        return great ? GREAT_IMPACT : IMPACT;
    }

    public static int lengthTicks(boolean great) {
        return great ? GREAT_LENGTH : LENGTH;
    }

    public static double reach(boolean great) {
        return great ? GREAT_REACH : REACH;
    }

    static void start(ServerPlayer player, boolean great) {
        ACTIVE.put(player, new Slash(player.server.getTickCount() + impactTick(great), great, player.getMainHandItem()));
        player.causeFoodExhaustion(great ? 1.0f : 0.5f);
        player.resetAttackStrengthTicker();
        // El grito del giro (Comfy's Voice, si está) y el silbido de la espada al alzarse
        VoiceCompat.spinAttack(player, great);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                0.8f, 1.3f);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (ACTIVE.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Slash slash = ACTIVE.get(player);
        if (slash == null || player.server.getTickCount() < slash.hitTick()) {
            return;
        }
        ACTIVE.remove(player);
        // (si ha cambiado de arma antes del golpe, no hay golpe)
        if (player.isAlive() && !Downed.isDowned(player) && player.getMainHandItem() == slash.weapon()) {
            land(player, slash);
        }
    }

    private static void land(ServerPlayer player, Slash slash) {
        ServerLevel level = player.serverLevel();
        boolean great = slash.great();
        double reach = reach(great);
        double cosLimit = Math.cos(Math.toRadians(HALF_ANGLE));
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        float multiplier = (float) ((great ? Config.GREAT_SPIN_DAMAGE_MULTIPLIER.get() : Config.SPIN_DAMAGE_MULTIPLIER.get())
                * Config.RUN_SLASH_DAMAGE_MULTIPLIER.get());
        float baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        DamageSource source = player.damageSources().playerAttack(player);
        AABB area = player.getBoundingBox().inflate(reach + 1.0, VERTICAL_REACH, reach + 1.0);
        List<LivingEntity> landed = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, t -> ServerSpin.canHit(player, t))) {
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist - target.getBbWidth() * 0.5 > reach || dist > NEAR && (dx * fx + dz * fz) / dist < cosLimit) {
                continue;
            }
            // (llega lejos: que no atraviese paredes)
            if (!player.hasLineOfSight(target)) {
                continue;
            }
            float damage = EnchantmentHelper.modifyDamage(level, slash.weapon(), target, source, baseDamage) * multiplier;
            if (!target.hurt(source, damage)) {
                continue;
            }
            landed.add(target);
            target.knockback(great ? GREAT_KNOCKBACK : KNOCKBACK, -fx, -fz);
            if (great && !(target instanceof Player) && !ServerFists.isBoss(target)) {
                double resist = 1.0 - Math.min(1.0, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                Vec3 motion = target.getDeltaMovement();
                target.setDeltaMovement(motion.x, Math.max(motion.y, GREAT_LIFT * resist), motion.z);
                target.hasImpulse = true;
            }
            EnchantmentHelper.doPostAttackEffects(level, target, source);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f,
                great ? 0.6f : 0.75f);
        if (great) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.7f);
        }
        if (!landed.isEmpty()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f,
                    great ? 0.65f : 0.8f);
            // Pausa de impacto: los golpeados (y tú) clavados un instante antes de salir despedidos
            ServerHitStop.impact(player, landed, HitStopTimes.spin(great), 3, true, 1.1);
            // 1 de durabilidad por cada enemigo golpeado
            slash.weapon().hurtAndBreak(landed.size(), player, EquipmentSlot.MAINHAND);
        }
    }
}
