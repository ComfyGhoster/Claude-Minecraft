package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El giro en el servidor, que es quien decide los golpes. Comprueba que de verdad se cargó el tiempo necesario (contado
// desde que el jugador avisó de que empezaba a cargar) y que el cooldown pasó, y golpea a todo lo que haya alrededor (a cada uno
// cuando el arma pasa por él: ver Sweep)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ServerSpin {
    // Margen (ticks) que se perdona en la carga y en el cooldown: los mensajes no siempre llegan con el mismo retraso
    private static final int SLACK_TICKS = 4;
    // Altura (bloques) por encima y por debajo de los pies en la que alcanza el giro
    private static final double VERTICAL_REACH = 1.0;
    private static final float KNOCKBACK = 0.6f;
    private static final float GREAT_KNOCKBACK = 0.9f;

    // Cuándo empezó a cargar cada jugador y cuándo hizo su último giro (ticks del servidor)
    private static final Map<ServerPlayer, Integer> CHARGE_START = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> LAST_SPIN = new WeakHashMap<>();

    private ServerSpin() {
    }

    static void forget(ServerPlayer player) {
        CHARGE_START.remove(player);
        LAST_SPIN.remove(player);
        SWEEPS.remove(player);
        CLEAVES.remove(player);
    }

    public static void handle(ServerPlayer player, SpinAction action) {
        if (!player.isAlive() || player.isSpectator() || Downed.isDowned(player) && action != SpinAction.CHARGE_CANCEL) {
            return;
        }
        int now = player.server.getTickCount();
        switch (action) {
            case CHARGE_START -> {
                if (!Swords.canSpin(player.getMainHandItem()) && !canKick(player)) {
                    return;
                }
                CHARGE_START.put(player, now);
                broadcast(player, action);
            }
            case CHARGE_CANCEL -> {
                CHARGE_START.remove(player);
                broadcast(player, action);
            }
            case KICK_CHARGE_UP, KICK_CHARGE_START -> {
                // Cambio de pose al cargar la patada (apuntar arriba o abajo): solo se avisa a los demás, la carga sigue
                if (CHARGE_START.containsKey(player) && canKick(player)) {
                    broadcast(player, action);
                }
            }
            case SPIN, GREAT_SPIN, UP_SPIN, UP_GREAT_SPIN, RUN_SPIN, RUN_GREAT_SPIN, AIR_SPIN, AIR_GREAT_SPIN -> {
                Integer start = CHARGE_START.remove(player);
                // (derribado no se ataca: Tumble)
                if (start == null || Tumble.isTumbling(player) || (!Swords.canSpin(player.getMainHandItem()) && !canKick(player))) {
                    broadcast(player, SpinAction.CHARGE_CANCEL);
                    return;
                }
                int charged = now - start;
                boolean great = action.isGreat() && Config.GREAT_SPIN.get()
                        && charged >= Config.greatSpinChargeTicks() - SLACK_TICKS;
                Integer last = LAST_SPIN.get(player);
                boolean cooled = last == null || now - last >= Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get()) - SLACK_TICKS;
                if (charged < Config.spinChargeTicks() - SLACK_TICKS || !cooled) {
                    broadcast(player, SpinAction.CHARGE_CANCEL);
                    return;
                }
                LAST_SPIN.put(player, now);
                // Con hacha: el hachazo hacia delante en vez del giro (broadcast ya lo convierte en su versión con hacha)
                if (isCleave(player)) {
                    cleave(player, great);
                    broadcast(player, great ? SpinAction.GREAT_SPIN : SpinAction.SPIN);
                    return;
                }
                boolean upRequest = action == SpinAction.UP_SPIN || action == SpinAction.UP_GREAT_SPIN;
                // Con espada y apuntando arriba: la RÁFAGA ASCENDENTE en vez del giro (tres tajos hacia arriba: UpFlurry). La patada
                // hacia arriba, el hachazo y el azote del mazo siguen igual (el hachazo y el azote ya salieron arriba)
                if (upRequest && !isKick(player) && UpFlurry.wants(player)) {
                    UpFlurry.start(player, great);
                    PacketDistributor.sendToPlayersTrackingEntity(player, new SpinAnimPayload(player.getId(),
                            (great ? SpinAction.UP_GREAT_FLURRY : SpinAction.UP_FLURRY).ordinal()));
                    return;
                }
                // Con el tridente y en movimiento: la OLA MONTADA (TideRide)
                if ((action == SpinAction.RUN_SPIN || action == SpinAction.RUN_GREAT_SPIN) && TideRide.wants(player)) {
                    TideRide.start(player, great);
                    PacketDistributor.sendToPlayersTrackingEntity(player, new SpinAnimPayload(player.getId(),
                            (great ? SpinAction.TIDE_GREAT_RIDE : SpinAction.TIDE_RIDE).ordinal()));
                    return;
                }
                // Con espada y corriendo: el TAJAZO A LA CARRERA hacia delante (RunSlash)
                if ((action == SpinAction.RUN_SPIN || action == SpinAction.RUN_GREAT_SPIN) && !isKick(player) && Config.RUN_SLASH.get()) {
                    RunSlash.start(player, great);
                    PacketDistributor.sendToPlayersTrackingEntity(player, new SpinAnimPayload(player.getId(),
                            (great ? SpinAction.RUN_GREAT_SLASH : SpinAction.RUN_SLASH).ordinal()));
                    return;
                }
                spin(player, great);
                // Apuntando arriba (solo la patada): se lanza como un trompo y la caída no hace daño
                boolean up = upRequest && isKick(player);
                if (up) {
                    ServerFists.markSafeLanding(player);
                }
                if (action.isAirSpin() && !isKick(player)) {
                    broadcast(player, great ? SpinAction.AIR_GREAT_SPIN : SpinAction.AIR_SPIN);
                    return;
                }
                broadcast(player, up ? (great ? SpinAction.KICK_GREAT_SPIN_UP : SpinAction.KICK_SPIN_UP)
                        : great ? SpinAction.GREAT_SPIN : SpinAction.SPIN);
            }
        }
    }

    // ¿Gira con una patada? Estilo ágil (Comfy's Tales lo pone al elfo), sin espada y peleando a mano
    private static boolean canKick(ServerPlayer player) {
        return Config.KICK_SPIN.get() && !Swords.canSpin(player.getMainHandItem()) && Styles.of(player) == Strike.Style.AGILE
                && Fists.fightsWith(player.getMainHandItem());
    }

    private static boolean isKick(ServerPlayer player) {
        return !Swords.canSpin(player.getMainHandItem()) && canKick(player);
    }

    // Un giro en marcha. Los enemigos no reciben el golpe todos a la vez al soltar: cada uno lo recibe cuando el arma pasa por
    // donde está, así que con un arma pesada (que gira más despacio) los golpes llegan más tarde. "facing" = hacia dónde miraba
    // el cuerpo al empezar (el giro se cuenta desde ahí); "hit" = a quién ya ha golpeado (una vez cada uno por giro)
    private static final class Sweep {
        // (no es final: cada golpe que acierta para el giro un instante y lo que queda de vueltas se retrasa lo mismo)
        int start;
        final int spinTicks;
        final double total;
        final float facing;
        final boolean great;
        final boolean kick;
        final double radius;
        final float multiplier;
        final float baseDamage;
        final ItemStack weapon;
        final java.util.Set<Integer> hit = new java.util.HashSet<>();

        Sweep(int start, int spinTicks, int turns, float facing, boolean great, boolean kick, double radius, float multiplier,
                float baseDamage, ItemStack weapon) {
            this.start = start;
            this.spinTicks = spinTicks;
            this.total = 360.0 * turns + CHARGE_TWIST;
            this.facing = facing;
            this.great = great;
            this.kick = kick;
            this.radius = radius;
            this.multiplier = multiplier;
            this.baseDamage = baseDamage;
            this.weapon = weapon;
        }
    }

    // El giro sale de la pose de carga con el torso girado 35° a la derecha, y el arma va a la derecha del cuerpo (-90°): empieza
    // detrás a la derecha (-125°) y da la vuelta hacia la izquierda (como la animación y la estela del cliente)
    private static final double CHARGE_TWIST = 35.0;
    private static final double BLADE_START = -90.0 - CHARGE_TWIST;

    private static final Map<ServerPlayer, Sweep> SWEEPS = new WeakHashMap<>();

    private static void spin(ServerPlayer player, boolean great) {
        boolean kick = isKick(player);
        double radius = great ? Config.GREAT_SPIN_RADIUS.get() : Config.SPIN_RADIUS.get();
        float multiplier = (great ? Config.GREAT_SPIN_DAMAGE_MULTIPLIER.get() : Config.SPIN_DAMAGE_MULTIPLIER.get()).floatValue();
        ItemStack weapon = player.getMainHandItem();
        // El daño de un golpe normal con esa espada (el de la espada y los efectos que lleve, como Fuerza)
        float baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (kick) {
            // A mano el daño base es el de un puñetazo (ATTACK_DAMAGE sin arma vale 1)
            // (el estilo ágil, que es el único que patea, tiene como mínimo legDamage: sus piernas son fuertes)
            baseDamage += (float) Math.max(Config.FIST_DAMAGE.get(), Config.LEG_DAMAGE.get()) - 1.0f;
        }
        // (el tridente gira pegando con el mango)
        if (!kick && Weapons.isTridentWeapon(weapon)) {
            multiplier *= Config.TRIDENT_SHAFT_DAMAGE.get().floatValue();
        }
        // Lo que tarda en dar las vueltas, igual que la animación (más con armas pesadas: Swords.spinSlowness)
        SpinAction action = great ? SpinAction.GREAT_SPIN : SpinAction.SPIN;
        double slowness = kick ? 1.0 : Swords.spinSlowness(weapon);
        int spinTicks = action.spinTicks(slowness);
        Sweep sweep = new Sweep(player.server.getTickCount(), spinTicks, action.turns(), player.yBodyRot, great, kick, radius,
                multiplier, baseDamage, weapon);
        SWEEPS.put(player, sweep);
        // Lo que ya está al alcance del arma en el primer instante, se golpea ya
        sweepTick(player, sweep);
        player.causeFoodExhaustion(great ? 1.0f : 0.5f);
        ServerLevel level = player.serverLevel();
        player.resetAttackStrengthTicker();
        // Con el tridente, el giro suelta la marea en círculo
        if (!kick && Weapons.isTridentWeapon(weapon)) {
            Tide.onSpin(player, great);
        }
        // El grito del giro (Comfy's Voice, si está)
        VoiceCompat.spinAttack(player, great);

        // (Sin partículas de barrido de Minecraft: el giro ya lleva su estela en HD, SpinTrail/LegTrail en el cliente; la estela
        // vanilla se queda solo para los golpes normales)
        // Doble espadazo (el gran giro, con un golpe fuerte además)
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.8f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.2f);
        if (great) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 0.7f);
        }
    }

    // Cada tick del giro: golpea a los que el arma acaba de alcanzar. Devuelve false cuando ya ha dado todas las vueltas
    private static boolean sweepTick(ServerPlayer player, Sweep sweep) {
        ServerLevel level = player.serverLevel();
        int elapsed = player.server.getTickCount() - sweep.start + 1;
        double progress = Math.min(1.0, (double) elapsed / sweep.spinTicks);
        // Grados que lleva girados: rápido al principio y frenando al final, con la misma curva que la animación
        double swept = sweep.total * (1.0 - (1.0 - progress) * (1.0 - progress));
        // Delante y a la izquierda del cuerpo al empezar (en Minecraft, mirando con "yaw", delante es (-sen, cos))
        double yaw = Math.toRadians(sweep.facing);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double lx = Math.cos(yaw);
        double lz = Math.sin(yaw);
        DamageSource source = player.damageSources().playerAttack(player);
        AABB area = player.getBoundingBox().inflate(sweep.radius, VERTICAL_REACH, sweep.radius);
        List<LivingEntity> landed = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                target -> canHit(player, target) && !sweep.hit.contains(target.getId()))) {
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            if (dx * dx + dz * dz > sweep.radius * sweep.radius) {
                continue;
            }
            // Hacia dónde está (grados, positivo = a la izquierda) y cuánto tiene que girar el arma para llegar hasta él
            double angle = Math.toDegrees(Math.atan2(dx * lx + dz * lz, dx * fx + dz * fz));
            if (Mth.positiveModulo(angle - BLADE_START, 360.0) > swept) {
                continue;
            }
            sweep.hit.add(target.getId());
            // Filo, Castigo, Perdición de los artrópodos... cuentan como en un golpe normal
            float damage = EnchantmentHelper.modifyDamage(level, sweep.weapon, target, source, sweep.baseDamage) * sweep.multiplier;
            if (target.hurt(source, damage)) {
                landed.add(target);
                // Empuja hacia fuera, alejándolo de quien gira
                target.knockback(sweep.great ? GREAT_KNOCKBACK : KNOCKBACK, -dx, -dz);
                // Aspecto ígneo y demás efectos de los encantamientos al golpear
                EnchantmentHelper.doPostAttackEffects(level, target, source);
            }
        }
        if (!landed.isEmpty()) {
            // Pausa de impacto: los golpeados se quedan clavados un instante antes de salir despedidos (un buen rato:
            // el impacto del giro es el más marcado)
            ServerHitStop.impact(player, landed, HitStopTimes.spin(sweep.great), 3, false, sweep.kick ? 0.5 : 1.0);
            // Y el que gira también se para un instante en cada golpe (como en Zelda): lo que queda del giro se retrasa lo mismo, así los
            // siguientes golpes siguen llegando cuando el arma pasa por cada enemigo
            int pause = HitStopTimes.spinPause(sweep.great);
            if (pause > 0) {
                sweep.start += pause;
                ServerHitStop.pauseAttacker(player, pause);
            }
            // 1 de durabilidad por cada enemigo golpeado, como si fueran golpes normales (si sigue con esa arma en la mano)
            if (!sweep.kick && player.getMainHandItem() == sweep.weapon) {
                sweep.weapon.hurtAndBreak(landed.size(), player, EquipmentSlot.MAINHAND);
            }
        }
        return progress < 1.0;
    }

    // ---- El HACHAZO cargado (con hacha en vez del giro): el hacha sube sobre la cabeza al cargar y, al soltar, baja con todo el
    // cuerpo hacia delante. Golpea a todo lo que haya en un cono delante (no alrededor), más fuerte que el giro, empuja lejos, rompe la
    // guardia y hace temblar el suelo. El golpe llega cuando el hacha toca el suelo en la animación (CLEAVE_IMPACT_TICKS)
    private static final int CLEAVE_IMPACT_TICKS = 4;
    private static final int GREAT_CLEAVE_IMPACT_TICKS = 5;
    // Alcance (bloques) y medio ángulo del cono (grados)
    private static final double CLEAVE_REACH = 3.6;
    private static final double GREAT_CLEAVE_REACH = 4.8;
    private static final double CLEAVE_HALF_ANGLE = 40.0;
    private static final double GREAT_CLEAVE_HALF_ANGLE = 55.0;
    // Cuánto más que el giro equivalente (al ir solo hacia delante, pega más)
    private static final float CLEAVE_BONUS = 1.35f;
    private static final float CLEAVE_KNOCKBACK = 1.1f;
    private static final float GREAT_CLEAVE_KNOCKBACK = 1.6f;

    private record Cleave(int hitTick, boolean great, ItemStack weapon) {
    }

    private static final Map<ServerPlayer, Cleave> CLEAVES = new WeakHashMap<>();

    private static boolean isCleave(ServerPlayer player) {
        return Swords.chargesCleave(player.getMainHandItem()) && !isKick(player);
    }

    private static void cleave(ServerPlayer player, boolean great) {
        int now = player.server.getTickCount();
        CLEAVES.put(player, new Cleave(now + (great ? GREAT_CLEAVE_IMPACT_TICKS : CLEAVE_IMPACT_TICKS), great, player.getMainHandItem()));
        player.causeFoodExhaustion(great ? 1.0f : 0.5f);
        player.resetAttackStrengthTicker();
        VoiceCompat.spinAttack(player, great);
        ServerLevel level = player.serverLevel();
        // El silbido del hacha al bajar
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.6f);
    }

    private static void landCleave(ServerPlayer player, Cleave cleave) {
        // Con el MAZO no es un hachazo en cono: AZOTA EL SUELO y todo alrededor salta (MaceSlam)
        if (Swords.isMace(cleave.weapon())) {
            MaceSlam.slam(player, cleave.great(), cleave.weapon());
            return;
        }
        ServerLevel level = player.serverLevel();
        boolean great = cleave.great();
        double reach = great ? GREAT_CLEAVE_REACH : CLEAVE_REACH;
        double cosLimit = Math.cos(Math.toRadians(great ? GREAT_CLEAVE_HALF_ANGLE : CLEAVE_HALF_ANGLE));
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        float multiplier = (great ? Config.GREAT_SPIN_DAMAGE_MULTIPLIER.get() : Config.SPIN_DAMAGE_MULTIPLIER.get()).floatValue()
                * Config.AXE_DAMAGE_MULTIPLIER.get().floatValue() * CLEAVE_BONUS;
        float baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier;
        DamageSource source = player.damageSources().playerAttack(player);
        AABB area = player.getBoundingBox().inflate(reach, 1.5, reach);
        List<LivingEntity> landed = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, target -> canHit(player, target))) {
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            // (lo que está pegado a ti cuenta aunque quede algo de lado)
            if (dist > reach + target.getBbWidth() * 0.5 || dist > 0.8 && (dx * fx + dz * fz) / dist < cosLimit) {
                continue;
            }
            float damage = EnchantmentHelper.modifyDamage(level, cleave.weapon(), target, source, baseDamage);
            if (target.hurt(source, damage)) {
                landed.add(target);
                target.knockback(great ? GREAT_CLEAVE_KNOCKBACK : CLEAVE_KNOCKBACK, -fx, -fz);
                if (!(target instanceof Player)) {
                    var motion = target.getDeltaMovement();
                    target.setDeltaMovement(motion.x, Math.max(motion.y, great ? 0.45 : 0.3), motion.z);
                    target.hasImpulse = true;
                }
                // Tan fuerte que deja sin guardia (y sin escudo) un rato
                ServerFists.breakGuard(target);
                EnchantmentHelper.doPostAttackEffects(level, target, source);
            }
        }
        // El golpe contra el suelo: polvo y trozos del bloque donde cae el hacha, y su estruendo
        double ix = player.getX() + fx * 1.8;
        double iz = player.getZ() + fz * 1.8;
        net.minecraft.core.BlockPos ground = net.minecraft.core.BlockPos.containing(ix, player.getY() - 0.5, iz);
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(ground);
        if (!state.isAir()) {
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, state),
                    ix, player.getY() + 0.1, iz, great ? 70 : 35, great ? 1.2 : 0.6, 0.1, great ? 1.2 : 0.6, 0.15);
        }
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, ix, player.getY() + 0.2, iz, great ? 14 : 6, 0.6, 0.05, 0.6, 0.04);
        level.playSound(null, ix, player.getY(), iz, great ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND,
                SoundSource.PLAYERS, 1.0f, great ? 0.8f : 1.0f);
        if (!landed.isEmpty()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 0.7f);
            ServerHitStop.impact(player, landed, HitStopTimes.spin(great) + 1, 3, false, 1.0);
            if (player.getMainHandItem() == cleave.weapon()) {
                cleave.weapon().hurtAndBreak(landed.size(), player, EquipmentSlot.MAINHAND);
            }
        }
    }

    // ---- El GIRO normal como remate de un combo del hacha (Torbellino, Strike.AXE_WHIRL): sin cargar, una vuelta con el alcance del giro
    // normal (antes era el gran giro de dos vueltas, con demasiado alcance para un combo); golpea a cada uno cuando el hacha pasa por él,
    // con el daño de un giro normal (más el extra del hacha)
    public static void comboGreatSpin(ServerPlayer player, int spinTicks) {
        float multiplier = Config.SPIN_DAMAGE_MULTIPLIER.get().floatValue() * Config.AXE_DAMAGE_MULTIPLIER.get().floatValue();
        float baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Sweep sweep = new Sweep(player.server.getTickCount(), Math.max(1, spinTicks), 1, player.yBodyRot, false, false,
                Config.SPIN_RADIUS.get(), multiplier, baseDamage, player.getMainHandItem());
        SWEEPS.put(player, sweep);
        sweepTick(player, sweep);
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.7f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.1f);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Cleave cleave = CLEAVES.get(player);
        if (cleave != null && player.server.getTickCount() >= cleave.hitTick()) {
            CLEAVES.remove(player);
            if (player.isAlive() && !Downed.isDowned(player)) {
                landCleave(player, cleave);
            }
        }
        Sweep sweep = SWEEPS.get(player);
        if (sweep != null && (!player.isAlive() || Downed.isDowned(player) || !sweepTick(player, sweep))) {
            SWEEPS.remove(player);
        }
    }

    // Como el barrido de Minecraft: nada de uno mismo, sus aliados, sus mascotas ni los soportes de armadura "marcador";
    // a otros jugadores solo si el servidor permite el PvP
    static boolean canHit(ServerPlayer player, LivingEntity target) {
        if (target == player || !target.isAlive() || !target.isAttackable() || player.isAlliedTo(target)) {
            return false;
        }
        if (target instanceof ArmorStand stand && stand.isMarker()) {
            return false;
        }
        if (target instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID())) {
            return false;
        }
        return !(target instanceof Player other) || player.canHarmPlayer(other);
    }

    // Los demás jugadores que le tienen a la vista ven su animación (él ya la ve en su pantalla)
    private static void broadcast(ServerPlayer player, SpinAction action) {
        if (isKick(player)) {
            action = action.asKick();
        } else if (isCleave(player)) {
            action = action.asAxe();
        }
        PacketDistributor.sendToPlayersTrackingEntity(player, new SpinAnimPayload(player.getId(), action.ordinal()));
    }
}

