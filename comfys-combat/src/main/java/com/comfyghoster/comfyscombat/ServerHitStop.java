package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La pausa de impacto en el servidor. Cuando un golpe acierta:
// - los golpeados se quedan clavados un instante (los ticks de la pausa) y DESPUÉS salen despedidos con el empujón que les dio
//   el golpe. Así se nota el golpe antes de que vuelen. Los jugadores (su movimiento lo lleva su propio ordenador) y los jefes
//   no se quedan clavados
// - se avisa a los clientes (HitPayload) para que hagan la parte visual: congelar la animación y la estela del que golpea,
//   el temblor del golpeado, el destello y la sacudida de cámara
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ServerHitStop {
    // Un golpeado clavado: hasta qué tick, y con qué movimiento sale al soltarse
    private record Held(int until, Vec3 release) {
    }

    private static final Map<LivingEntity, Held> HELD = new WeakHashMap<>();

    private ServerHitStop() {
    }

    // Tras un impacto que acertó, con el empujón, el lanzamiento y demás YA aplicados a los golpeados. "height" = altura del golpe
    // sobre los pies de quien golpea (para el destello)
    public static void impact(LivingEntity attacker, List<LivingEntity> hits, int ticks, int strength, boolean freezeAttacker,
            double height) {
        if (hits.isEmpty()) {
            return;
        }
        if (ticks > 0) {
            int now = attacker.level().getServer().getTickCount();
            for (LivingEntity target : hits) {
                hold(target, now, ticks);
            }
        }
        List<Integer> ids = new ArrayList<>(hits.size());
        for (LivingEntity target : hits) {
            ids.add(target.getId());
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(attacker, new HitPayload(attacker.getId(), ticks, strength,
                freezeAttacker, (float) height, ids));
    }

    // Solo para quien golpea: su animación y su estela se quedan quietas "ticks" ticks (el giro, en cada enemigo que golpea)
    public static void pauseAttacker(LivingEntity attacker, int ticks) {
        if (ticks > 0) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(attacker, new HitPayload(attacker.getId(), ticks, 0, true, 0.0f, List.of()));
        }
    }

    private static void hold(LivingEntity target, int now, int ticks) {
        if (!target.isAlive() || target instanceof Player || target.getType().is(Tags.EntityTypes.BOSSES)) {
            return;
        }
        // Si ya estaba clavado por otro golpe (la ráfaga, un combo muy rápido), los dos empujones se suman (el de antes, a medias,
        // como hace Minecraft con los empujones seguidos)
        Held previous = HELD.get(target);
        Vec3 release = target.getDeltaMovement();
        if (previous != null) {
            release = release.add(previous.release().scale(0.5));
        }
        // +1: el golpe llega al final de un tick del servidor; así se queda quieto exactamente "ticks" ticks
        HELD.put(target, new Held(now + ticks + 1, release));
        target.setDeltaMovement(Vec3.ZERO);
    }

    // Antes de que se mueva cada golpeado clavado: quieto (sin moverse ni caminar) hasta que se suelta con su empujón
    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Pre event) {
        if (HELD.isEmpty() || !(event.getEntity() instanceof LivingEntity living) || living.level().isClientSide) {
            return;
        }
        Held held = HELD.get(living);
        if (held == null) {
            return;
        }
        int now = living.getServer() != null ? living.getServer().getTickCount() : held.until();
        if (now >= held.until() || !living.isAlive()) {
            HELD.remove(living);
            living.setDeltaMovement(held.release());
            living.hasImpulse = true;
            // Para que el empujón se envíe ya a los clientes
            living.hurtMarked = true;
            return;
        }
        living.setDeltaMovement(Vec3.ZERO);
        if (living instanceof Mob mob) {
            mob.getNavigation().stop();
        }
    }
}
