package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// QUEDAR ABIERTO (en el servidor): tras un parry, una guardia de hoja rota o perder las hojas trabadas, el combatiente queda
// "abierto" un momento: su hoja ya no para nada (Fencing no le deja bloquear), un mob queda además aturdido (no anda ni golpea) y el PRIMER
// golpe que recibe hace más daño (el castigo, el contraataque). Un jugador abierto no se queda quieto: se le baja y bloquea la guardia.
// El parry BUENO abre sin daño extra (bonus 1: solo lo frena); una guardia rota por un parry abre más rato y con el remate pesado
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Openings {
    public static final int PARRY = 0;
    public static final int GUARD_BREAK = 1;
    public static final int LOCK = 2;
    // Parry bueno (apertura corta, sin daño extra) y guardia rota por un parry (apertura larga, remate pesado)
    public static final int GOOD_PARRY = 3;
    public static final int PARRY_BREAK = 4;
    // Estampado contra una pared por la embestida cargada (ServerRush)
    public static final int WALL_SLAM = 5;
    // Su patada deslizante la cubrió un jugador agachado (Knockdown.cover): queda expuesto un instante, a merced del contraataque
    public static final int SWEEP_COVERED = 6;

    private record Open(int until, float bonus, boolean used, int kind) {
    }

    private static final Map<LivingEntity, Open> OPEN = new WeakHashMap<>();
    // Para las pruebas: {veces abierto, golpes con castigo, daño del último golpe con castigo x100}
    public static final int[] STATS = new int[3];

    private Openings() {
    }

    static int now(LivingEntity entity) {
        return entity.getServer() != null ? entity.getServer().getTickCount() : 0;
    }

    // "target" queda abierto "ticks" ticks por culpa de "by"; su siguiente golpe recibido hace x"bonus"
    public static void open(LivingEntity target, LivingEntity by, int ticks, float bonus, int kind) {
        if (!(target.level() instanceof ServerLevel level) || !target.isAlive()) {
            return;
        }
        STATS[0]++;
        OPEN.put(target, new Open(now(target) + ticks, bonus, false, kind));
        boolean boss = target.getType().is(Tags.EntityTypes.BOSSES);
        if (target instanceof Mob mob) {
            // (un jefe no se queda quieto: solo pierde la guardia de la hoja y recibe el castigo)
            if (!boss) {
                mob.addEffect(new MobEffectInstance(ModEffects.STUNNED, ticks, 0, false, true, false));
                mob.getNavigation().stop();
            }
            com.comfyghoster.comfyscombat.duel.Duel.openUp(mob, ticks);
        } else if (target instanceof ServerPlayer player) {
            ServerFists.breakGuard(player);
            ServerFists.cancelPending(player);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(target, new FencingFxPayload(FencingFxPayload.OPEN, target.getId(),
                by != null ? by.getId() : -1, ticks));
        // (si la guardia se ha roto, el escudito del rival encima de la mira de quien lo abrió se parte; tras un parry que no la rompe, ese
        // escudito enseña lo que le queda: lo manda Fencing.damagePoise)
        if (by instanceof ServerPlayer opener && (kind == GUARD_BREAK || kind == LOCK || kind == PARRY_BREAK)) {
            PacketDistributor.sendToPlayer(opener, new FencingFxPayload(FencingFxPayload.POISE, target.getId(), opener.getId(), 0));
        }
        Vec3 head = target.position().add(0.0, target.getBbHeight() * 0.9, 0.0);
        level.sendParticles(ParticleTypes.CRIT, head.x, head.y, head.z, 6, 0.25, 0.15, 0.25, 0.05);
    }

    public static boolean isOpen(LivingEntity target) {
        Open open = OPEN.get(target);
        if (open == null) {
            return false;
        }
        if (now(target) > open.until()) {
            OPEN.remove(target);
            return false;
        }
        return true;
    }

    // ¿Tiene "target" una apertura con daño extra aún sin usar? (el contraataque de un bloqueo normal no se suma a ella: ServerStrikes)
    public static boolean hasPendingBonus(LivingEntity target) {
        if (!isOpen(target)) {
            return false;
        }
        Open open = OPEN.get(target);
        return open != null && !open.used() && open.bonus() > 1.0001f;
    }

    // Lo último (después de la guardia, el duelo y la esgrima): el primer golpe a un abierto hace más daño
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (OPEN.isEmpty() || !isOpen(target) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == target) {
            return;
        }
        Open open = OPEN.get(target);
        // (una apertura sin daño extra, la del parry bueno, solo frena: el golpe entra normal y sin efectos de castigo)
        if (open == null || open.used() || open.bonus() <= 1.0001f) {
            return;
        }
        OPEN.put(target, new Open(open.until(), open.bonus(), true, open.kind()));
        event.setAmount(event.getAmount() * open.bonus());
        STATS[1]++;
        STATS[2] = Math.round(event.getAmount() * 100.0f);
        if (target.level() instanceof ServerLevel level) {
            Vec3 at = target.position().add(0.0, target.getBbHeight() * 0.6, 0.0);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 14, 0.3, 0.3, 0.3, 0.2);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.0f, 1.2f);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.8f);
        }
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[esgrima] castigo a {} (abierto por {}): x{} -> {} de daño", target.getName().getString(),
                    switch (open.kind()) {
                        case PARRY -> "parry perfecto";
                        case GOOD_PARRY -> "parry bueno";
                        case PARRY_BREAK -> "guardia rota por un parry: REMATE";
                        case GUARD_BREAK -> "guardia rota";
                        case WALL_SLAM -> "estampado contra la pared";
                        case SWEEP_COVERED -> "barrida cubierta";
                        default -> "hojas trabadas";
                    }, open.bonus(),
                    String.format("%.2f", event.getAmount()));
        }
    }
}
