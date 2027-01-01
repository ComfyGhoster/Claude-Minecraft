package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Los barridos de pierna (estilo ágil): por dónde pasa la pierna y lo que pasa a la vez en el mundo:
// - la estela HD que sigue a la pierna (la dibuja SwingTrails con los arcos de aquí)
// - en los barridos que arrastran por el suelo: la sombra en el suelo blando (SweepMarks), el remolino de Rustling Leaves si está
//   instalado (LeavesCompat) y un aviso (LegSweepEvents) para que otros mods levanten hojas
// Se calcula en cada cliente cuando ve empezar el golpe (también para otros jugadores).
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class LegTrail {
    // Un arco de pierna: empieza "delay" ticks después del golpe y dura "duration"; va de "from" a "to" (grados a la izquierda
    // de hacia donde mira; negativo = a la derecha), a la altura "height", desde "inner" (bloques desde el centro) y con una cola
    // de "tail" grados. "trail" = deja estela; "leavesRadius" > 0 = levanta hojas y marca el suelo
    record Arc(int delay, int duration, double from, double to, double height, double inner, double outer, double tail,
            boolean trail, double leavesRadius) {
    }

    static Arc[] arcsOf(Strike strike) {
        return switch (strike) {
            // A ras de suelo, de derecha a izquierda; arrastra las hojas
            case LOW_SWEEP -> new Arc[] { new Arc(2, 3, -50, 85, 0.12, 0.5, 1.9, 110, true, 2.6) };
            // A la altura del muslo
            case ROUNDHOUSE -> new Arc[] { new Arc(2, 3, -50, 65, 0.9, 0.6, 2.1, 90, true, 0) };
            // Vuelta entera, baja
            case SPIN_SWEEP -> new Arc[] { new Arc(1, 5, 0, 360, 0.3, 0.5, 2.2, 230, true, 3.0) };
            // Solo el barrido hacia delante del final (la patada de arriba no deja estela), y levanta hojas al saltar y al
            // barrer
            case BACKFLIP_KICK -> new Arc[] { new Arc(5, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, false, 2.2),
                    new Arc(12, 3, -60, 60, 0.45, 0.6, 2.0, 90, true, 2.6) };
            // Patada giratoria en el aire: solo el último tramo de la vuelta, el de delante, a la altura del pecho; sin hojas
            case AIR_SPIN_KICK -> new Arc[] { new Arc(5, 3, -70, 25, 1.0, 0.6, 2.1, 90, true, 0) };
            // El talonazo, a la altura de la cabeza, de izquierda a derecha; la mariposa, casi la vuelta entera en el aire
            case FLOW_HEEL -> new Arc[] { new Arc(4, 4, 150, -70, 1.45, 0.6, 2.1, 170, true, 0) };
            case FLOW_BUTTERFLY -> new Arc[] { new Arc(4, 5, -250, 60, 1.3, 0.6, 2.1, 220, true, 2.4) };
            default -> new Arc[0];
        };
    }

    // Arcos esperando a llegar (para las hojas y la marca del suelo)
    private record Pending(int entityId, long startTick, Arc arc, boolean[] fired) {
    }

    private static final List<Pending> PENDING = new ArrayList<>();

    private LegTrail() {
    }

    // Un barrido de pierna acaba de empezar (el tuyo o el de otro jugador)
    static void start(net.minecraft.world.entity.LivingEntity player, Strike strike) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (Arc arc : arcsOf(strike)) {
            if (arc.leavesRadius() > 0.0) {
                PENDING.add(new Pending(player.getId(), level.getGameTime(), arc, new boolean[1]));
            }
        }
    }

    public static void clear() {
        PENDING.clear();
    }

    // Cada tick: lo que ocurre al llegar el arco (hojas, sombra en el suelo, aviso a otros mods) y limpiar lo viejo
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            PENDING.clear();
            return;
        }
        long now = level.getGameTime();
        Iterator<Pending> iterator = PENDING.iterator();
        while (iterator.hasNext()) {
            Pending pending = iterator.next();
            Entity entity = level.getEntity(pending.entityId());
            long age = now - pending.startTick();
            if (entity == null || age > pending.arc().delay() + pending.arc().duration() + 10) {
                iterator.remove();
                continue;
            }
            if (!pending.fired()[0] && age >= pending.arc().delay()) {
                pending.fired()[0] = true;
                Vec3 feet = entity.position();
                LeavesCompat.spin(feet, pending.arc().leavesRadius());
                SweepMarks.add(level, feet, pending.arc().leavesRadius() * 0.7);
                LegSweepEvents.fire(entity);
            }
        }
    }
}
