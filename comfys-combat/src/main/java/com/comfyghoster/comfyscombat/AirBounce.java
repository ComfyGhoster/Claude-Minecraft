package com.comfyghoster.comfyscombat;

import static com.comfyghoster.comfyscombat.ServerFists.*;
import static com.comfyghoster.comfyscombat.ServerStrikes.*;
import static com.comfyghoster.comfyscombat.ServerGuard.*;
import static com.comfyghoster.comfyscombat.Juggle.*;
import static com.comfyghoster.comfyscombat.ServerWaterLatch.*;

import java.util.ArrayList;
import java.util.List;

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
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Los golpes que caen desde el aire (parte de ServerFists): la estocada en picado, el rebote tras el martillazo, la patada
// voladora y la pisada en diagonal (con la cadena de remates de cada salto) y la caída sin daño tras ellos
@EventBusSubscriber(modid = ComfysCombat.MODID)
final class AirBounce {
    private AirBounce() {
    }

    // Estocada en picado: lo mínimo entre una y otra, el tiempo máximo en el aire, y el alcance del golpe (radio alrededor y profundidad bajo los pies, en bloques)
    static final int PLUNGE_MIN_GAP_TICKS = 8;
    static final int PLUNGE_MAX_TICKS = 120;
    static final double PLUNGE_RADIUS = 1.6;
    static final double PLUNGE_DEPTH = 2.5;
    static final double AIR_SMASH_BOUNCE_BACK = 0.2;
    static final double DROPKICK_BOUNCE_BACK = 0.3;
    // Ticks tras el rebote en los que la protección de caída no se quita aunque aún figure en el suelo (el rebote lo aplica
    // su ordenador y tarda un poco en verse aquí)
    static final int SAFE_LANDING_GRACE_TICKS = 5;

    // La estocada en picado vale con espada y a mano (con el pie)
    static boolean canPlunge(Player player) {
        return canUse(player, Strike.Kind.SWORD) || canUse(player, Strike.Kind.FIST);
    }

    // La estocada en picado al llegar abajo: a todo lo que haya debajo y alrededor (daño de la espada por plungeMultiplier,
    // con sus encantamientos, más a los pequeños). Si acierta, rebota hacia arriba
    // (con un poco de impulso hacia donde mira, para llegar a otro enemigo) y devuelve true
    static boolean plunge(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ItemStack weapon = player.getMainHandItem();
        List<LivingEntity> targets = FistTargets.findBelow(player, PLUNGE_RADIUS, PLUNGE_DEPTH);
        boolean sword = Fists.kindOf(weapon) == Strike.Kind.SWORD;
        // a mano, el daño es el de una patada fuerte (como el resto de golpes a mano)
        double raw = sword ? player.getAttributeValue(Attributes.ATTACK_DAMAGE)
                : player.getAttributeValue(Attributes.ATTACK_DAMAGE) + Math.max(Config.FIST_DAMAGE.get(), Config.LEG_DAMAGE.get()) - 1.0;
        float baseDamage = (float) (raw * Config.PLUNGE_MULTIPLIER.get());
        DamageSource source = player.damageSources().playerAttack(player);
        List<LivingEntity> landed = new ArrayList<>();
        int now = player.server.getTickCount();
        for (LivingEntity target : targets) {
            float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, baseDamage) * smallBonus(Strike.PLUNGE, target);
            boolean wasJuggled = isJuggled(target, now);
            if (hit(player, target, source, damage, juggleKnockback(Strike.PLUNGE.knockback, wasJuggled))) {
                landed.add(target);
                juggleAfterHit(target, false, wasJuggled, now);
                EnchantmentHelper.doPostAttackEffects(level, target, source);
                Vec3 center = target.getBoundingBox().getCenter();
                level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, 8, 0.25, 0.25, 0.25, 0.3);
            }
        }
        if (!landed.isEmpty()) {
            if (sword) {
                weapon.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }
            int pause = HitStopTimes.of(Strike.PLUNGE, 0);
            ServerHitStop.impact(player, landed, pause, HitStopTimes.strength(Strike.PLUNGE, 0), true, 0.3);
            delay(player, pause);
            // Rebote hacia arriba (lo aplica su ordenador) y sin daño de caída hasta volver a tocar el suelo
            player.resetFallDistance();
            FightState.of(player).safeLanding = now;
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            Vec3 drift = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(PLUNGE_BOUNCE_DRIFT) : Vec3.ZERO;
            if (mayBounce(player, true)) {
                // (la patada martillo con el pie rebota menos: hammerBounce)
                float plungeUp = Config.PLUNGE_BOUNCE.get().floatValue();
                if (!sword && Integer.valueOf(HAMMER_USED).equals(FightState.of(player).airFinisher)) {
                    plungeUp *= Config.HAMMER_BOUNCE.get().floatValue();
                    ComfysCombat.LOGGER.debug("[hammer] plunge bounce: {}", plungeUp);
                }
                PacketDistributor.sendToPlayer(player, new FistBouncePayload((float) drift.x, plungeUp, (float) drift.z));
                // La patada martillo (con el pie) acertó y rebota: tras el mortal, queda la patada en diagonal hacia abajo
                if (!sword && Integer.valueOf(HAMMER_USED).equals(FightState.of(player).airFinisher)) {
                    FightState.of(player).airFinisher = HAMMER_BOUNCED_STAGE;
                }
            }
        }
        player.causeFoodExhaustion(0.1f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                landed.isEmpty() ? SoundEvents.PLAYER_ATTACK_SWEEP : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 0.75f);
        return !landed.isEmpty();
    }

    // Impulso hacia donde mira al rebotar de la estocada en picado (bloques por tick)
    static final double PLUNGE_BOUNCE_DRIFT = 0.12;

    // Los golpes martillo (la patada martillo y la estocada en picado) solo hacen rebotar UNA vez por salto: hasta volver al suelo, los
    // siguientes aciertan igual pero no rebotan (FightState.hammerBounced)
    // La cadena de remates en el aire de cada salto, al estilo Sonic (el cliente hace lo mismo y además hace parpadear al personaje):
    // 1 = dio la patada martillo; 2 = el martillazo acertó y rebotó: queda la patada en diagonal hacia abajo; 3 = ya no queda nada hasta tocar
    // el suelo (tras la patada en diagonal, o la estocada en picado con espada). Antes se encadenaban martillazos rebotando sin fin (FightState.airFinisher)
    static final int HAMMER_USED = 1;
    static final int HAMMER_BOUNCED_STAGE = 2;
    static final int AIR_DONE = 3;

    static boolean mayBounce(ServerPlayer player, boolean hammer) {
        if (!hammer) {
            return true;
        }
        if ((FightState.of(player).hammerBounced != null)) {
            return false;
        }
        FightState.of(player).hammerBounced = Boolean.TRUE;
        return true;
    }

    @SubscribeEvent
    static void onHammerGround(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.onGround()) {
            FightState fight = FightState.peek(player);
            if (fight != null) {
                fight.hammerBounced = null;
                fight.airFinisher = null;
            }
        }
    }

    // Rebote tras acertar: hacia arriba y un poco hacia atrás (alejándose de lo golpeado). Lo aplica su ordenador, que es
    // quien lleva su movimiento. Hasta tocar el suelo, no recibe daño de caída
    static void bounce(ServerPlayer player, Strike strike, Vec3 from, boolean forceAir) {
        Vec3 away = new Vec3(player.getX() - from.x, 0.0, player.getZ() - from.z);
        if (away.lengthSqr() < 1.0E-4) {
            Vec3 look = player.getViewVector(1.0f);
            away = new Vec3(-look.x, 0.0, -look.z);
        }
        away = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize();
        boolean air = forceAir || strike.power == Strike.Power.AIR_SMASH || (strike == Strike.DIVE_KICK && (FightState.of(player).diagonalStomp != null));
        double back = air ? AIR_SMASH_BOUNCE_BACK : DROPKICK_BOUNCE_BACK;
        float up = (air ? Config.AIR_SMASH_BOUNCE.get() : Config.DROPKICK_BOUNCE.get()).floatValue();
        // El martillazo (hammer) rebota menos: hammerBounce
        if (strike.power == Strike.Power.AIR_SMASH && Integer.valueOf(HAMMER_USED).equals(FightState.of(player).airFinisher)) {
            up *= Config.HAMMER_BOUNCE.get().floatValue();
            ComfysCombat.LOGGER.debug("[hammer] hammer fist bounce: {}", up);
        }
        player.resetFallDistance();
        FightState.of(player).safeLanding = player.server.getTickCount();
        if (mayBounce(player, strike.power == Strike.Power.AIR_SMASH)) {
            PacketDistributor.sendToPlayer(player, new FistBouncePayload((float) (away.x * back), up, (float) (away.z * back)));
            // El martillazo acertó y rebota: tras el mortal, queda la patada en diagonal hacia abajo
            if (strike.power == Strike.Power.AIR_SMASH && Integer.valueOf(HAMMER_USED).equals(FightState.of(player).airFinisher)) {
                FightState.of(player).airFinisher = HAMMER_BOUNCED_STAGE;
            }
        }
    }

    // Tras acertar un martillazo o una patada voladora: la próxima caída no hace daño (ni la "caída fuerte" de Comfy's
    // Movements, que también va con este evento y queda cancelada)
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FightState fight = FightState.peek(player);
            if (fight != null && fight.safeLanding != null) {
                fight.safeLanding = null;
                event.setCanceled(true);
            }
        }
    }
}
