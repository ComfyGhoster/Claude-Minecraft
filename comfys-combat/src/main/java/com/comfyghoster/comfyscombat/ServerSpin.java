package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerLevel;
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
import net.neoforged.neoforge.network.PacketDistributor;

// El giro en el servidor, que es quien decide los golpes. Comprueba que de verdad se cargó el tiempo necesario (contado
// desde que el jugador avisó de que empezaba a cargar) y que el cooldown pasó, y golpea a todo lo que haya alrededor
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

    public static void handle(ServerPlayer player, SpinAction action) {
        if (!player.isAlive() || player.isSpectator()) {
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
            case SPIN, GREAT_SPIN -> {
                Integer start = CHARGE_START.remove(player);
                if (start == null || (!Swords.canSpin(player.getMainHandItem()) && !canKick(player))) {
                    broadcast(player, SpinAction.CHARGE_CANCEL);
                    return;
                }
                int charged = now - start;
                boolean great = action == SpinAction.GREAT_SPIN && Config.GREAT_SPIN.get()
                        && charged >= Config.greatSpinChargeTicks() - SLACK_TICKS;
                Integer last = LAST_SPIN.get(player);
                boolean cooled = last == null || now - last >= Config.toTicks(Config.SPIN_COOLDOWN_SECONDS.get()) - SLACK_TICKS;
                if (charged < Config.spinChargeTicks() - SLACK_TICKS || !cooled) {
                    broadcast(player, SpinAction.CHARGE_CANCEL);
                    return;
                }
                LAST_SPIN.put(player, now);
                spin(player, great);
                broadcast(player, great ? SpinAction.GREAT_SPIN : SpinAction.SPIN);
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

    private static void spin(ServerPlayer player, boolean great) {
        boolean kick = isKick(player);
        ServerLevel level = player.serverLevel();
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
        DamageSource source = player.damageSources().playerAttack(player);
        AABB area = player.getBoundingBox().inflate(radius, VERTICAL_REACH, radius);

        int hits = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, target -> canHit(player, target))) {
            double dx = player.getX() - target.getX();
            double dz = player.getZ() - target.getZ();
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            // Filo, Castigo, Perdición de los artrópodos... cuentan como en un golpe normal
            float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, baseDamage) * multiplier;
            if (target.hurt(source, damage)) {
                hits++;
                // Empuja hacia fuera, alejándolo de quien gira
                target.knockback(great ? GREAT_KNOCKBACK : KNOCKBACK, dx, dz);
                // Aspecto ígneo y demás efectos de los encantamientos al golpear
                EnchantmentHelper.doPostAttackEffects(level, target, source);
            }
        }
        // 1 de durabilidad por cada enemigo golpeado, como si fueran golpes normales
        if (hits > 0 && !kick) {
            weapon.hurtAndBreak(hits, player, EquipmentSlot.MAINHAND);
        }
        player.causeFoodExhaustion(great ? 1.0f : 0.5f);
        player.resetAttackStrengthTicker();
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
        }
        PacketDistributor.sendToPlayersTrackingEntity(player, new SpinAnimPayload(player.getId(), action.ordinal()));
    }
}

