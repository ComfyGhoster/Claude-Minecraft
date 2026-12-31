package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// La pausa de impacto en tu pantalla: qué personajes están "congelados" y hasta cuándo.
// Cada personaje tiene su propio reloj, que se para mientras está congelado: las estelas y las animaciones de los golpes
// usan ese reloj, así que se quedan quietas un instante al acertar y luego siguen donde estaban (no se saltan nada)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class HitStop {
    // Ticks sin pausas tras los que se olvida el reloj de un personaje (las estelas viven mucho menos)
    private static final double FORGET_AFTER_TICKS = 200.0;

    // offset = tiempo total que ha estado congelado (pausas ya terminadas); from/until = la pausa actual o la última
    private static final class Clock {
        double offset;
        double from = Double.NaN;
        double until = Double.NaN;
    }

    private static final Map<Integer, Clock> CLOCKS = new HashMap<>();

    private HitStop() {
    }

    // Congela al personaje con esta id "ticks" ticks desde ahora (si ya lo estaba, se alarga)
    public static void freeze(int entityId, double ticks) {
        if (ticks <= 0.0) {
            return;
        }
        double now = FxClock.now();
        Clock clock = CLOCKS.computeIfAbsent(entityId, id -> new Clock());
        if (!Double.isNaN(clock.from)) {
            if (now < clock.until) {
                clock.until = Math.max(clock.until, now + ticks);
                return;
            }
            clock.offset += clock.until - clock.from;
        }
        clock.from = now;
        clock.until = now + ticks;
    }

    // Empieza un golpe nuevo: la pausa que quedara (del golpe anterior, de un choque de hojas...) se acaba ya. Si no, el golpe nuevo nacía
    // congelado y se le pasaba el tiempo sin verse
    public static void release(int entityId) {
        double now = FxClock.now();
        Clock clock = CLOCKS.get(entityId);
        if (clock != null && !Double.isNaN(clock.from) && now >= clock.from && now < clock.until) {
            clock.until = now;
        }
    }

    public static boolean isFrozen(int entityId) {
        return isFrozen(entityId, FxClock.now());
    }

    public static boolean isFrozen(int entityId, double now) {
        Clock clock = CLOCKS.get(entityId);
        return clock != null && !Double.isNaN(clock.from) && now >= clock.from && now < clock.until;
    }

    // El reloj propio del personaje: el de siempre menos el tiempo que ha pasado congelado
    public static double localTime(int entityId, double now) {
        Clock clock = CLOCKS.get(entityId);
        if (clock == null) {
            return now;
        }
        double frozen = clock.offset;
        if (!Double.isNaN(clock.from)) {
            frozen += Math.max(0.0, Math.min(now, clock.until) - clock.from);
        }
        return now - frozen;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (CLOCKS.isEmpty()) {
            return;
        }
        double now = FxClock.now();
        Iterator<Clock> iterator = CLOCKS.values().iterator();
        while (iterator.hasNext()) {
            Clock clock = iterator.next();
            if (!Double.isNaN(clock.until) && now - clock.until > FORGET_AFTER_TICKS) {
                iterator.remove();
            }
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        CLOCKS.clear();
    }
}
