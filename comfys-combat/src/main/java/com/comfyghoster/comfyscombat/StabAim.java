package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

// LAS ESTOCADAS VAN A UN ENEMIGO. Cualquier estocada, con la espada o con otra arma, se dirige a quien tiene delante: el golpe le llega a él, y el brazo,
// el arma y la estela le apuntan (client.StabGuide). Las que pinchan varias veces (la ráfaga de esgrima, la doble del tridente) se REPARTEN: con varios
// enemigos delante, una a cada uno, por turnos.
// Pero con varios PEGADOS a él, todas van al de enfrente (el más centrado en la mira), para que no se vayan adonde no quiere: entonces solo se reparten
// mientras barre la cámara de lado a lado (client.LookSweep)
// El servidor (que golpea) y los clientes (que lo dibujan) usan esta misma regla, así lo que se ve es lo que pasa
public final class StabAim {
    private static final Set<Strike> STABS = EnumSet.of(Strike.THRUST, Strike.LUNGE_STAB, Strike.FLURRY, Strike.GUARD_THRUST, Strike.RIPOSTE, Strike.SHOVEL_THRUST,
            Strike.TIDE_THRUST, Strike.TIDE_STAB, Strike.TIDE_STAB_LOW, Strike.TIDE_STAB_HIGH, Strike.TIDE_STAB_DOUBLE);
    // Hasta dónde se gira para pinchar a alguien (grados a cada lado)
    public static final double CONE = 62.0;
    // (las que se reparten llegan algo más a los lados)
    private static final double SHARED_CONE = 80.0;

    // "Muy cerca": lo que hay de cuerpo a cuerpo (bloques), y cuántos tienen que estar así
    private static final double CROWD_GAP = 1.5;
    private static final int CROWD = 2;

    // Quién está barriendo la cámara ahora (lo manda su ordenador: LookSweepPayload). En un mundo propio, servidor y cliente van en hilos distintos
    private static final Set<UUID> SWEEPING = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> SWEEPING_CLIENT = ConcurrentHashMap.newKeySet();

    private StabAim() {
    }

    public static void setSweeping(Player player, boolean on) {
        Set<UUID> set = player.level().isClientSide ? SWEEPING_CLIENT : SWEEPING;
        if (on) {
            set.add(player.getUUID());
        } else {
            set.remove(player.getUUID());
        }
    }

    public static boolean isSweeping(Player player) {
        return (player.level().isClientSide ? SWEEPING_CLIENT : SWEEPING).contains(player.getUUID());
    }

    public static void clearClient() {
        SWEEPING_CLIENT.clear();
    }

    // ¿Pelea contra él? (un aldeano o una vaca al lado no cuentan)
    private static boolean isFoe(Player player, LivingEntity one) {
        return one instanceof Enemy || one instanceof Player || one instanceof Mob mob && mob.getTarget() == player;
    }

    // Lo que se aparta del centro de la mira, en grados (vista desde arriba)
    private static double aside(Player player, LivingEntity one) {
        double yaw = Math.toDegrees(Math.atan2(-(one.getX() - player.getX()), one.getZ() - player.getZ()));
        return Math.abs(Mth.wrapDegrees(yaw - player.getYRot()));
    }

    private static double gap(Player player, LivingEntity one) {
        return Math.hypot(one.getX() - player.getX(), one.getZ() - player.getZ()) - (one.getBbWidth() + player.getBbWidth()) * 0.5;
    }

    public static boolean directed(Strike strike) {
        return STABS.contains(strike) && Config.DIRECTED_STABS.get();
    }

    // A quién va el pinchazo número "index" (null = a nadie: sale al frente). hint = el enemigo señalado, que siempre va primero
    public static LivingEntity target(Player player, Strike strike, int index, int hint) {
        double reach = Config.SWORD_REACH.get() + strike.reachBonus;
        List<LivingEntity> near = FistTargets.findWithHint(player, hint, strike.impactCount() > 1 ? SHARED_CONE : CONE, reach, 0.0, true);
        if (near.isEmpty()) {
            return null;
        }
        LivingEntity first = near.get(0);
        // Varios pegados y sin barrer la cámara: al de enfrente, siempre
        if (near.stream().filter(one -> isFoe(player, one) && gap(player, one) <= CROWD_GAP).count() >= CROWD && !isSweeping(player)) {
            return near.stream().filter(one -> isFoe(player, one)).min(Comparator.comparingDouble(one -> aside(player, one))).orElse(first);
        }
        if (strike.impactCount() == 1) {
            return first;
        }
        // Por turnos, solo entre los que pelean contra él (que un aldeano o una vaca al lado no se lleve una). En un orden que no cambia aunque se muevan
        List<LivingEntity> foes = new ArrayList<>();
        for (LivingEntity one : near) {
            if (one != first && isFoe(player, one)) {
                foes.add(one);
            }
        }
        foes.sort(Comparator.comparingInt(LivingEntity::getId));
        foes.add(0, first);
        return foes.get(index % foes.size());
    }

    // A qué altura del enemigo apunta (0 = los pies, 1 = la coronilla)
    public static double heightOn(Strike strike) {
        return switch (strike) {
            case TIDE_STAB_LOW -> 0.28;
            case TIDE_STAB_HIGH -> 0.88;
            default -> 0.62;
        };
    }
}
