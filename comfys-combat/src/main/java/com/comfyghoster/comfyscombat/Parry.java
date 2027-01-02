package com.comfyghoster.comfyscombat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EL PARRY MEJORADO (en el servidor). La ventana es la de siempre (perfectGuardWindow desde que levantas la guardia, con 2 ticks de margen
// por la red: ServerGuard.parryNow) y tiene DOS NIVELES: los primeros perfectParryTicks son el parry PERFECTO; el resto, el BUENO.
// Ninguno de los dos gasta cargas de parry (ParryCharges): las cargas solo las desgastan los bloqueos normales. Además:
//  a) se AVISA: un destello pixelado con un "clink" junto al arma del enemigo (o en la flecha), a tiempo para el perfecto (cue). Los mobs que iban a golpear en
//     cuanto te alcanzan esperan ese instante primero (MeleeAttackGoalMixin), así su golpe siempre se ve venir
//  b) se SIENTE: pausa de impacto de los dos, desvío de la hoja (animación), chispas y sonido (FencingClient / ClashFx). El perfecto con
//     el "TING" fuerte y destellos dorados; el bueno con un "tang" más corto, chispas plateadas y una pausa corta
//  c) RECOMPENSA: el perfecto deja al atacante abierto y aturdido parryOpenSeconds y tu primer golpe le hace x parryCounterMultiplier; el
//     bueno solo lo frena goodParryOpenSeconds, sin daño extra (Openings)
//  d) DESGASTA SU GUARDIA: el perfecto le quita perfectParryPoiseDamage de aguante y el bueno goodParryPoiseDamage (Fencing.damagePoise,
//     también a los mobs sin espada). Si se le acaba, su guardia se ROMPE: queda abierto parryBreakOpenSeconds y tu primer golpe es un
//     remate pesado (x parryBreakMultiplier)
//  e) PROYECTILES: con una hoja o a puño, el perfecto devuelve flechas, tridentes y bolas de fuego a quien los lanzó; el bueno los aparta hacia el
//     suelo
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Parry {
    // Para las pruebas: {parries perfectos cuerpo a cuerpo, proyectiles devueltos, avisos mandados, parries buenos cuerpo a cuerpo,
    // proyectiles apartados (parry bueno)}
    public static final int[] STATS = new int[5];
    // Para las pruebas: hacia dónde salió el último proyectil devuelto (x1000) y a quién apuntaba
    public static volatile String lastDeflect = "";

    private Parry() {
    }

    // Lo que se tarda en ver el destello y tener la guardia arriba (0,3 s): si la subes al verlo, el parry es el PERFECTO
    private static final int REACTION_TICKS = 6;
    // Con menos ticks que estos ya no da tiempo a reaccionar: un destello ahí solo confunde (los golpes rápidos de en medio de un combo)
    private static final int MIN_CUE_TICKS = 6;

    // Cuántos ticks antes del golpe sale el destello
    public static int cueLead() {
        return Config.PERFECT_PARRY_TICKS.get() + REACTION_TICKS;
    }

    // Un golpe que, si empezara ya, haría daño dentro de "impactTicks": lo avisa y devuelve cuántos ticks tiene que ESPERAR para empezar, para
    // que dé tiempo a reaccionar (0 = ninguno). La usa también Comfy's Scary Monsters por reflexión: NO renombrar
    public static int announce(Entity attacker, LivingEntity target, int impactTicks) {
        // (en un duelo no hay golpes que parar)
        if (!Config.PARRY_CUE.get() || !(target instanceof ServerPlayer) || com.comfyghoster.comfyscombat.duel.TangleCrowd.inDuel(target)) {
            return 0;
        }
        int ticks = Math.max(impactTicks, cueLead());
        cue(attacker, target, ticks);
        return ticks - impactTicks;
    }

    // Avisa a "target" (si es un jugador) de que "attacker" le golpeará dentro de "ticks" ticks: su pantalla saca el destello y el "clink" justo a tiempo para el
    // parry perfecto (ClashFx.cue).
    public static void cue(Entity attacker, LivingEntity target, int ticks) {
        if (!Config.PARRY_CUE.get() || !(target instanceof ServerPlayer player) || attacker == null || ticks < MIN_CUE_TICKS
                || com.comfyghoster.comfyscombat.duel.TangleCrowd.inDuel(player)) {
            return;
        }
        // Solo si el parry es posible con lo que lleva en la mano (los proyectiles, solo con una hoja o a puño) y a un golpe que la guardia
        // cubre (no a los que van a las piernas)
        if (!Config.PERFECT_GUARD.get() || !ServerGuard.canParry(player)
                || (attacker instanceof LivingEntity living ? LowBlows.passesUnder(player, living) : !ParryCharges.guardHand(player))) {
            return;
        }
        STATS[2]++;
        PacketDistributor.sendToPlayer(player, new FencingFxPayload(FencingFxPayload.CUE, attacker.getId(), player.getId(), ticks));
    }

    // La pausa de impacto del parry BUENO (la del perfecto es parryHitStopTicks)
    static final int GOOD_PARRY_HIT_STOP_TICKS = 2;

    // Parry a un golpe cuerpo a cuerpo (lo llama ServerGuard), perfecto o bueno
    static void parry(ServerPlayer player, DamageSource source, Vec3 chest, ServerGuard.ParryLevel tier) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == player || source.getDirectEntity() != attacker) {
            return;
        }
        boolean perfect = tier == ServerGuard.ParryLevel.PERFECT;
        STATS[perfect ? 0 : 3]++;
        ServerLevel level = player.serverLevel();
        // Le gasta la guardia al atacante (con o sin espada). Si se la rompe, ya queda abierto con la apertura larga del remate
        float poiseDamage = (perfect ? Config.PERFECT_PARRY_POISE_DAMAGE : Config.GOOD_PARRY_POISE_DAMAGE).get().floatValue();
        boolean broke = Fencing.damagePoise(attacker, player, poiseDamage, true);
        int ticks;
        float bonus;
        if (broke) {
            ticks = Config.toTicks(Config.PARRY_BREAK_OPEN_SECONDS.get());
            bonus = Config.PARRY_BREAK_MULTIPLIER.get().floatValue();
        } else if (perfect) {
            ticks = Config.toTicks(Config.PARRY_OPEN_SECONDS.get());
            bonus = Config.PARRY_COUNTER_MULTIPLIER.get().floatValue();
            Openings.open(attacker, player, ticks, bonus, Openings.PARRY);
        } else {
            // (el bueno: solo un frenazo corto, sin daño extra)
            ticks = Config.GOOD_PARRY_OPEN_SECONDS.get() > 0.0 ? Config.toTicks(Config.GOOD_PARRY_OPEN_SECONDS.get()) : 0;
            bonus = 1.0f;
            if (ticks > 0) {
                Openings.open(attacker, player, ticks, bonus, Openings.GOOD_PARRY);
            }
        }
        // (apenas se aparta: se queda a tu alcance para el contraataque; el bueno lo aparta un poco más, para que se note que no lo has
        // desarmado)
        attacker.knockback(perfect ? 0.15f : 0.3f, player.getX() - attacker.getX(), player.getZ() - attacker.getZ());
        attacker.hurtMarked = true;
        // El golpe del atacante se queda clavado contra tu hoja: la pausa de impacto (los dos, en los clientes) y su golpe en camino se pierde
        int stop = perfect ? Config.PARRY_HIT_STOP_TICKS.get() : GOOD_PARRY_HIT_STOP_TICKS;
        ServerHitStop.pauseAttacker(attacker, stop);
        ServerHitStop.pauseAttacker(player, stop);
        if (attacker instanceof ServerPlayer other) {
            ServerFists.cancelPending(other);
        }
        if (perfect) {
            level.playSound(null, chest.x, chest.y, chest.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new FencingFxPayload(
                perfect ? FencingFxPayload.DEFLECT : FencingFxPayload.DEFLECT_GOOD, player.getId(), attacker.getId(), stop));
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[parry] {} contra {}: guardia -{} ({}% queda{}), abierto {} ticks, castigo x{}",
                    perfect ? "PERFECTO" : "BUENO", attacker.getName().getString(), poiseDamage,
                    Math.round(Fencing.poiseFraction(attacker) * 100.0f), broke ? ", ROTA" : "", ticks, bonus);
        }
    }

    // Para las pruebas de desarrollo: levantar o bajar la guardia ya
    public static void devGuard(ServerPlayer player, boolean up) {
        ServerGuard.devGuard(player, up);
    }

    // ---- Proyectiles

    // Una flecha (o bola de fuego, tridente...) que un mob lanza hacia un jugador: se le avisa con el destello en el proyectil
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Projectile projectile) || !Config.PARRY_CUE.get()) {
            return;
        }
        if (!(projectile.getOwner() instanceof Mob mob) || !(mob.getTarget() instanceof ServerPlayer player)) {
            return;
        }
        Vec3 velocity = projectile.getDeltaMovement();
        double speed = velocity.length();
        Vec3 to = player.getEyePosition().subtract(projectile.position());
        if (speed < 0.05 || to.length() > 48.0 || velocity.normalize().dot(to.normalize()) < 0.85) {
            return;
        }
        cue(projectile, player, (int) Math.round(to.length() / speed));
    }

    // Un proyectil que va a dar a un jugador cubierto con la hoja justo a tiempo: el perfecto lo devuelve, el bueno lo aparta al suelo
    @SubscribeEvent
    static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!Config.PARRY_PROJECTILES.get() || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Projectile projectile = event.getProjectile();
        if (projectile.level().isClientSide() || !ParryCharges.guardHand(player)) {
            return;
        }
        ServerGuard.ParryLevel tier = ServerGuard.parryNow(player);
        if (!tier.any()) {
            return;
        }
        // Solo lo que llega por delante (el mismo ángulo de la guardia que con los golpes: guardArcDegrees)
        Vec3 motion = projectile.getDeltaMovement();
        // (hacia dónde mira en horizontal, por el giro: también vale mirando recto arriba o abajo)
        Vec3 flatLook = Vec3.directionFromRotation(0.0f, player.getYRot());
        Vec3 flatComing = new Vec3(-motion.x, 0.0, -motion.z);
        if (flatLook.lengthSqr() < 1.0E-4 || flatComing.lengthSqr() < 1.0E-6
                || flatComing.normalize().dot(flatLook.normalize()) < ServerGuard.guardMinFacing()) {
            return;
        }
        event.setCanceled(true);
        // (ningún parry gasta cargas: ni el perfecto ni el bueno)
        if (tier == ServerGuard.ParryLevel.PERFECT) {
            deflect(player, projectile);
        } else {
            knockAside(player, projectile);
        }
    }

    // Parry BUENO a un proyectil: no vuelve al tirador; la hoja lo aparta hacia un lado y hacia el suelo (cae a tus pies, a un lado), ya
    // sin hacer daño a nadie
    static void knockAside(ServerPlayer player, Projectile projectile) {
        STATS[4]++;
        ServerLevel level = player.serverLevel();
        Entity shooter = projectile.getOwner();
        Vec3 look = player.getViewVector(1.0f);
        Vec3 flatLook = new Vec3(look.x, 0.0, look.z).normalize();
        // (la derecha de quien mira hacia flatLook; hacia el lado de la mano de la hoja)
        double side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1.0 : -1.0;
        Vec3 right = new Vec3(-flatLook.z, 0.0, flatLook.x).scale(side);
        Vec3 from = player.getEyePosition().add(flatLook.scale(0.8)).add(0.0, -0.45, 0.0);
        Vec3 dir = right.scale(0.8).add(flatLook.scale(0.25)).add(0.0, -0.55, 0.0).normalize();
        double speed = Math.min(0.6, Math.max(0.3, projectile.getDeltaMovement().length() * 0.25));
        projectile.setPos(from.x, from.y, from.z);
        // (ya es tuyo: si rebota en alguien no cuenta como del tirador)
        setOwnerKeepPickup(projectile, player);
        if (projectile instanceof AbstractHurtingProjectile fireball) {
            fireball.accelerationPower = 0.0;
        }
        projectile.setDeltaMovement(dir.scale(speed));
        if (projectile instanceof AbstractArrow arrow) {
            arrow.setCritArrow(false);
            arrow.setBaseDamage(0.0);
        }
        projectile.hasImpulse = true;
        projectile.hurtMarked = true;
        Vec3 chest = player.position().add(0.0, player.getBbHeight() * 0.7, 0.0).add(look.scale(0.6));
        CombatFx.goodParry(level, chest, shooter, player, true);
        ServerHitStop.pauseAttacker(player, GOOD_PARRY_HIT_STOP_TICKS);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new FencingFxPayload(FencingFxPayload.DEFLECT_GOOD, player.getId(),
                projectile.getId(), GOOD_PARRY_HIT_STOP_TICKS));
        ServerFists.noteBlocked(player);
        lastDeflect = String.format("%s APARTADO dir=(%d,%d,%d)", projectile.getType().toShortString(), Math.round(dir.x * 1000),
                Math.round(dir.y * 1000), Math.round(dir.z * 1000));
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[parry] proyectil apartado (parry bueno): {}", lastDeflect);
        }
    }

    // El proyectil pasa a ser del jugador, pero una flecha que no se podía recoger (la de un esqueleto) sigue sin poder recogerse: parar
    // flechas no regala flechas
    private static void setOwnerKeepPickup(Projectile projectile, ServerPlayer player) {
        AbstractArrow.Pickup pickup = projectile instanceof AbstractArrow arrow ? arrow.pickup : null;
        projectile.setOwner(player);
        if (projectile instanceof AbstractArrow arrow && pickup != null) {
            arrow.pickup = pickup;
        }
    }

    static void deflect(ServerPlayer player, Projectile projectile) {
        STATS[1]++;
        ServerLevel level = player.serverLevel();
        Entity shooter = projectile.getOwner();
        double speed = Math.max(1.2, projectile.getDeltaMovement().length()) * 1.1;
        Vec3 from = player.getEyePosition().add(player.getViewVector(1.0f).scale(0.9)).add(0.0, -0.25, 0.0);
        Vec3 dir;
        if (shooter instanceof LivingEntity living && living.isAlive() && living.distanceToSqr(player) < 48.0 * 48.0 && living != player) {
            // A quien lo lanzó (al pecho), con un poco de caída compensada para las flechas
            Vec3 target = living.position().add(0.0, living.getBbHeight() * 0.6, 0.0);
            dir = target.subtract(from);
            if (projectile instanceof AbstractArrow) {
                dir = dir.add(0.0, dir.horizontalDistance() * 0.05, 0.0);
            }
            dir = dir.normalize();
        } else {
            dir = projectile.getDeltaMovement().scale(-1.0).normalize();
        }
        projectile.setPos(from.x, from.y, from.z);
        setOwnerKeepPickup(projectile, player);
        if (projectile instanceof AbstractHurtingProjectile fireball) {
            fireball.accelerationPower = 0.1;
            fireball.setDeltaMovement(dir.scale(Math.max(0.8, speed)));
        } else {
            projectile.setDeltaMovement(dir.scale(speed));
        }
        if (projectile instanceof AbstractArrow arrow) {
            arrow.setCritArrow(true);
        }
        projectile.hasImpulse = true;
        projectile.hurtMarked = true;
        Vec3 chest = player.position().add(0.0, player.getBbHeight() * 0.7, 0.0).add(player.getViewVector(1.0f).scale(0.6));
        CombatFx.parry(level, chest, shooter, player, true);
        ServerHitStop.pauseAttacker(player, 3);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new FencingFxPayload(FencingFxPayload.DEFLECT, player.getId(),
                projectile.getId(), 3));
        ServerFists.noteBlocked(player);
        lastDeflect = String.format("%s dir=(%d,%d,%d) hacia %s", projectile.getType().toShortString(), Math.round(dir.x * 1000),
                Math.round(dir.y * 1000), Math.round(dir.z * 1000), shooter != null ? shooter.getName().getString() : "-");
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[parry] proyectil devuelto: {}", lastDeflect);
        }
    }
}
