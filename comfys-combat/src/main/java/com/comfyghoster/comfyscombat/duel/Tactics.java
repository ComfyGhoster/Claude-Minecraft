package com.comfyghoster.comfyscombat.duel;

import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfyscombat.Config;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

// La cabeza de cada zombi duelista y de su manada. Cada zombi tiene su PERSONALIDAD (sale de su identidad, siempre la misma): valentía,
// miedo a los golpes, ganas de esquivar y de saltarte encima. Los que van contra el mismo objetivo forman una "cuadrilla" que decide cada
// pocos segundos cuántos atacan a la vez (1, 2, 3 o todos a la vez: carga en grupo); los demás rodean al jugador en círculos, se reposicionan
// o se apartan por su cuenta cuando el jugador se acerca a pegarles. El papel de cada zombi (State.role) dura unos segundos y luego se
// vuelve a decidir
final class Tactics {
    static final int ENGAGE = 0;
    static final int CIRCLE = 1;
    static final int RETREAT = 2;

    // Los zombis que van contra un mismo objetivo
    private static final class Crew {
        int slots = 2;
        int rollAt;
        int rushUntil;
        int lastDodge = -1000;
        // Zombi -> último tick en que se le vio activo contra este objetivo
        final Map<Zombie, Integer> seen = new WeakHashMap<>();
        final Map<Zombie, Boolean> engaged = new WeakHashMap<>();
    }

    private static final Map<LivingEntity, Crew> CREWS = new WeakHashMap<>();

    private Tactics() {
    }

    // Un número fijo de 0 a 1 de ese zombi para cada rasgo (la sal distingue unos rasgos de otros)
    static float trait(Zombie zombie, int salt) {
        int h = zombie.getUUID().hashCode() * 0x9E3779B1 + salt * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return Math.floorMod(h, 1000) / 1000.0f;
    }

    static float boldness(Zombie z) {
        return trait(z, 1);
    }

    static float skittish(Zombie z) {
        return trait(z, 2);
    }

    static float dodgy(Zombie z) {
        return trait(z, 3);
    }

    static float hesitant(Zombie z) {
        return trait(z, 4);
    }

    static float jumpy(Zombie z) {
        return trait(z, 5);
    }

    private static Crew crew(LivingEntity target, int now) {
        Crew crew = CREWS.computeIfAbsent(target, k -> new Crew());
        if (now >= crew.rollAt) {
            crew.rollAt = now + 80 + (int) (Math.random() * 80);
            double r = Math.random();
            if (r < 0.15) {
                // Todos a la vez, un rato
                crew.rushUntil = now + 80 + (int) (Math.random() * 60);
                crew.slots = 99;
            } else {
                crew.slots = r < 0.60 ? 2 : r < 0.85 ? 3 : 1;
            }
        }
        return crew;
    }

    // Se llama cada tick de un zombi activo: lo apunta en la cuadrilla
    static void touch(Zombie zombie, LivingEntity target, int now) {
        Crew crew = crew(target, now);
        crew.seen.put(zombie, now);
    }

    // Cuántos zombis hay contra este objetivo
    static int crowd(Zombie zombie, LivingEntity target, int now) {
        Crew crew = crew(target, now);
        int count = 0;
        for (int seenAt : crew.seen.values()) {
            if (now - seenAt < 40) {
                count++;
            }
        }
        return count;
    }

    // Cuántos de ellos están ahora rodeando
    static int circling(LivingEntity target, int now) {
        Crew crew = CREWS.get(target);
        if (crew == null) {
            return 0;
        }
        int count = 0;
        for (Map.Entry<Zombie, Integer> entry : crew.seen.entrySet()) {
            if (now - entry.getValue() < 40 && !crew.engaged.containsKey(entry.getKey())) {
                Duel.State st = Duel.state(entry.getKey());
                if (st.role == CIRCLE) {
                    count++;
                }
            }
        }
        return count;
    }

    static void release(Zombie zombie, LivingEntity target) {
        Crew crew = target == null ? null : CREWS.get(target);
        if (crew != null) {
            crew.engaged.remove(zombie);
            crew.seen.remove(zombie);
        }
    }

    // ¿Hace poco que otro zombi de la cuadrilla esquivó? (para que no esquiven todos a la vez)
    static boolean dodgedRecently(LivingEntity target, int now) {
        Crew crew = CREWS.get(target);
        return crew != null && now - crew.lastDodge < 14;
    }

    static void noteDodge(LivingEntity target, int now) {
        Crew crew = CREWS.get(target);
        if (crew != null) {
            crew.lastDodge = now;
        }
    }

    // Decide el papel cuando se acaba el anterior (o no hay)
    static void update(Zombie zombie, LivingEntity target, Duel.State st, int now) {
        if (!Config.MOB_TACTICS.get()) {
            st.role = ENGAGE;
            return;
        }
        if (st.role >= 0 && now < st.roleUntil) {
            return;
        }
        Crew crew = crew(target, now);
        crew.engaged.remove(zombie);
        int size = crowd(zombie, target, now);
        float bold = boldness(zombie);
        int taken = 0;
        for (Zombie other : crew.engaged.keySet()) {
            if (other.isAlive()) {
                taken++;
            }
        }
        boolean rushing = now < crew.rushUntil;
        boolean free = rushing || taken < crew.slots;
        double engageP = size <= 1 ? 0.8 + 0.15 * bold : free ? 0.5 + 0.4 * bold : 0.04;
        // El jugador está en pleno duelo (cualquiera de los tres) con otro: los demás esperan, rodeando, y no se le tiran encima
        if (TangleCrowd.inDuel(target) && !Duel.inTangle(zombie) && !com.comfyghoster.comfyscombat.BladeLock.involved(zombie)) {
            engageP = 0.0;
        }
        if (zombie.getRandom().nextDouble() < engageP) {
            st.role = ENGAGE;
            st.roleUntil = now + 60 + zombie.getRandom().nextInt(80);
            crew.engaged.put(zombie, Boolean.TRUE);
        } else {
            st.role = CIRCLE;
            st.roleUntil = now + 40 + zombie.getRandom().nextInt(70);
            st.circleDir = zombie.getRandom().nextBoolean() ? 1 : -1;
            st.ring = 3.8 + zombie.getRandom().nextDouble() * 2.6;
        }
    }

    // Se aparta por su cuenta: huye a un sitio lejos del jugador y de ahí volverá a decidir
    static boolean retreat(Zombie zombie, LivingEntity target, Duel.State st, int now) {
        Vec3 away = DefaultRandomPos.getPosAway(zombie, 13, 5, target.position());
        if (away == null) {
            return false;
        }
        Crew crew = CREWS.get(target);
        if (crew != null) {
            crew.engaged.remove(zombie);
        }
        st.role = RETREAT;
        st.retreatPos = away;
        st.roleUntil = now + 30 + zombie.getRandom().nextInt(30);
        st.retreatCooldownUntil = now + 90 + zombie.getRandom().nextInt(60);
        return true;
    }

    // Un punto del círculo alrededor del objetivo, un paso por delante de donde está el zombi
    static Vec3 circlePoint(Zombie zombie, LivingEntity target, Duel.State st) {
        double angle = Math.atan2(zombie.getZ() - target.getZ(), zombie.getX() - target.getX()) + st.circleDir * 0.6;
        return new Vec3(target.getX() + Math.cos(angle) * st.ring, target.getY(), target.getZ() + Math.sin(angle) * st.ring);
    }

    // Cada cuánto, y con qué probabilidad, el que rodea se lanza encima (más probable mientras rodea con otros)
    static double pounceChance(Zombie zombie, LivingEntity target, int now) {
        double base = 0.03 + 0.09 * jumpy(zombie);
        if (circling(target, now) >= 2) {
            base *= 1.6;
        }
        return base * Config.MOB_POUNCE_SCALE.get();
    }
}
