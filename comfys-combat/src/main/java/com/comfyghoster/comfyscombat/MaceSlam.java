package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El AZOTE AL SUELO cargado del mazo (se carga como el hachazo: ServerSpin -> landCleave). El mazo cae delante con tanta fuerza que el suelo
// salta en una onda: los bloques de alrededor (SOLO un dibujo en los clientes, MaceFx: ningún bloque se mueve, se rompe ni se convierte en
// bloque que cae, así que tampoco toca las aldeas) y los mobs, que salen volando y, al caer, quedan DERRIBADOS (Knockdown). A los jefes y a
// los mobs enormes solo los empuja. Tiembla la pantalla y retumba
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class MaceSlam {
    private MaceSlam() {
    }

    // Cuánto por delante del jugador cae el mazo (el centro de la onda)
    private static final double FORWARD = 1.3;
    // Altura sobre y bajo el suelo del centro en la que alcanza la onda (va por el suelo: lo que vuela alto no lo nota)
    private static final double ABOVE = 2.2;
    private static final double BELOW = 1.5;
    // Lo que empuja hacia fuera desde el centro (bloques por tick)
    private static final double OUTWARD = 0.45;
    // Ticks que se espera a que un lanzado caiga para derribarlo (si no ha caído en este tiempo, no se derriba)
    private static final int LAND_WAIT_TICKS = 60;

    // Los que salieron volando por el azote y se derriban al caer
    private record Pending(ServerPlayer by, int until, boolean[] left) {
    }

    private static final Map<LivingEntity, Pending> PENDING = new WeakHashMap<>();

    static void clear() {
        PENDING.clear();
    }

    // El azote cargado (great = a carga completa)
    static void slam(ServerPlayer player, boolean great, ItemStack weapon) {
        ServerLevel level = player.serverLevel();
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        Vec3 center = new Vec3(player.getX() + fx * FORWARD, player.getY(), player.getZ() + fz * FORWARD);
        double radius = Config.MACE_SLAM_RADIUS.get() * (great ? 1.0 : 0.66);
        float lift = Config.MACE_SLAM_LIFT.get().floatValue() * (great ? 1.0f : 0.75f);
        float baseDamage = (float) (player.getAttributeValue(Attributes.ATTACK_DAMAGE) * Config.MACE_SLAM_DAMAGE_MULTIPLIER.get()
                * (great ? 1.0 : 0.7));
        List<LivingEntity> landed = strikeAround(player, center, radius, lift, baseDamage, weapon, fx, fz);
        groundEffects(player, center, radius, great, MaceFxPayload.SLAM, true);
        if (!landed.isEmpty()) {
            ServerHitStop.impact(player, landed, HitStopTimes.spin(great) + 2, 3, false, 0.4);
            if (player.getMainHandItem() == weapon) {
                weapon.hurtAndBreak(Math.min(3, landed.size()), player, EquipmentSlot.MAINHAND);
            }
        }
        player.causeFoodExhaustion(great ? 1.2f : 0.6f);
    }

    // Golpea y lanza por los aires a los que pilla la onda (más cuanto más cerca del centro); al caer quedan derribados. (fx, fz) = hacia dónde sale el
    // que está justo en el centro. Devuelve a quiénes dio
    private static List<LivingEntity> strikeAround(ServerPlayer player, Vec3 center, double radius, float lift, float baseDamage, ItemStack weapon,
            double fx, double fz) {
        ServerLevel level = player.serverLevel();
        DamageSource source = player.damageSources().playerAttack(player);
        AABB area = new AABB(center.x - radius, center.y - BELOW, center.z - radius, center.x + radius, center.y + ABOVE, center.z + radius);
        List<LivingEntity> landed = new ArrayList<>();
        int now = player.server.getTickCount();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, target -> ServerSpin.canHit(player, target))) {
            double dx = target.getX() - center.x;
            double dz = target.getZ() - center.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > radius + target.getBbWidth() * 0.5) {
                continue;
            }
            // (más daño y más alto cuanto más cerca del centro)
            double near = 1.0 - Math.min(1.0, dist / radius);
            float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, baseDamage) * (float) (0.55 + 0.45 * near);
            boolean wasDown = Knockdown.isDown(target);
            if (baseDamage > 0.0f && !target.hurt(source, damage)) {
                continue;
            }
            landed.add(target);
            double ox = dist > 0.05 ? dx / dist : fx;
            double oz = dist > 0.05 ? dz / dist : fz;
            boolean big = ServerFists.isBoss(target) || Knockdown.tooBig(target);
            if (big) {
                // Jefes y mobs enormes: solo el empujón
                target.knockback(0.8, -ox, -oz);
            } else {
                double up = lift * (0.7 + 0.3 * near);
                target.setDeltaMovement(ox * OUTWARD * (0.6 + 0.4 * near), up, oz * OUTWARD * (0.6 + 0.4 * near));
                target.hasImpulse = true;
                target.hurtMarked = true;
                if (Config.MACE_KNOCKDOWN.get() && !wasDown) {
                    PENDING.put(target, new Pending(player, now + LAND_WAIT_TICKS, new boolean[] { false }));
                }
            }
            EnchantmentHelper.doPostAttackEffects(level, target, source);
        }
        return landed;
    }

    // Un golpe al suelo de un combo (Strike.MACE_SLAM, MACE_GROUND_SMASH): solo la onda pequeña, el polvo y el ruido (el daño ya lo hace el
    // golpe)
    static void groundHit(ServerPlayer player, double radius) {
        double yaw = Math.toRadians(player.getYRot());
        Vec3 center = new Vec3(player.getX() - Math.sin(yaw) * 1.4, player.getY(), player.getZ() + Math.cos(yaw) * 1.4);
        groundEffects(player, center, radius, false, MaceFxPayload.HIT, true);
    }

    // El mazo amortigua una caída desde muy alto (MaceBounce): la onda sale de debajo del jugador. No daña ni levanta a nadie
    static void cushion(ServerPlayer player, double radius, boolean great) {
        // (sin la explosión de Minecraft: es una mancha gris plana que tapaba al personaje clavado sobre el mazo)
        groundEffects(player, player.position(), radius, great, MaceFxPayload.SLAM, false);
    }

    // Caer en creativo tras dejar de volar (CreativeLanding). force: de 0 (la caída más baja) a 1
    static void landing(ServerPlayer player, double radius, boolean great, double force) {
        float damage = (float) (Config.CREATIVE_LANDING_DAMAGE.get() * (0.1 + 0.9 * force));
        if (damage > 0.0f) {
            double yaw = Math.toRadians(player.getYRot());
            List<LivingEntity> landed = strikeAround(player, player.position(), radius, (float) (0.35 + 0.75 * force), damage, ItemStack.EMPTY,
                    -Math.sin(yaw), Math.cos(yaw));
            if (!landed.isEmpty()) {
                ServerHitStop.impact(player, landed, HitStopTimes.spin(great), 3, false, 0.4);
            }
        }
        groundEffects(player, player.position(), radius, great, MaceFxPayload.LANDING, false);
    }

    private static void groundEffects(ServerPlayer player, Vec3 center, double radius, boolean great, int kind, boolean blast) {
        ServerLevel level = player.serverLevel();
        BlockPos ground = BlockPos.containing(center.x, center.y - 0.2, center.z);
        BlockState state = level.getBlockState(ground);
        if (!state.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), center.x, center.y + 0.1, center.z,
                    kind != MaceFxPayload.HIT ? (great ? 120 : 70) : 30, radius * 0.35, 0.15, radius * 0.35, 0.25);
        }
        level.sendParticles(ParticleTypes.POOF, center.x, center.y + 0.2, center.z, kind != MaceFxPayload.HIT ? 24 : 8, radius * 0.3, 0.05,
                radius * 0.3, 0.06);
        if (kind != MaceFxPayload.HIT) {
            if (blast) {
                level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.3, center.z, great ? 3 : 1, 0.4, 0.1, 0.4, 0.0);
            }
            // (fuerte: se oye de lejos)
            level.playSound(null, center.x, center.y, center.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 2.5f, great ? 0.75f : 0.9f);
            level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, great ? 1.0f : 0.6f, 0.55f);
            level.playSound(null, center.x, center.y, center.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 0.5f);
        } else {
            level.playSound(null, center.x, center.y, center.z, SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.2f, 0.9f);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new MaceFxPayload(kind, player.getId(), center.x, center.y, center.z, (float) radius, great));
    }

    // Los que salieron volando: cuando vuelven a tocar el suelo, quedan derribados
    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        int now = event.getServer().getTickCount();
        Iterator<Map.Entry<LivingEntity, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Pending> entry = it.next();
            LivingEntity target = entry.getKey();
            Pending pending = entry.getValue();
            if (!target.isAlive() || now > pending.until() || pending.by().isRemoved()) {
                it.remove();
                continue;
            }
            if (!target.onGround()) {
                pending.left()[0] = true;
            } else if (pending.left()[0]) {
                it.remove();
                Knockdown.smash(pending.by(), target);
            }
        }
    }

    // Que quede derribado cuando caiga al suelo (el remate bumerán lo estrella contra el suelo)
    static void knockOnLanding(ServerPlayer by, LivingEntity target) {
        if (Config.MACE_KNOCKDOWN.get() && !Knockdown.isDown(target) && !ServerFists.isBoss(target)) {
            PENDING.put(target, new Pending(by, by.server.getTickCount() + LAND_WAIT_TICKS, new boolean[] { !target.onGround() }));
        }
    }

    // Pruebas (DevMaceTest): cuántos esperan caer derribados
    public static int devPending() {
        return PENDING.size();
    }
}
