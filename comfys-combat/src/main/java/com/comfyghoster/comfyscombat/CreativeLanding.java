package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// POR DIVERSIÓN, SOLO EN CREATIVO: si dejas de volar en el aire y caes al suelo, o bajas volando hasta él, los bloques saltan en una onda como con el azote del mazo, más grande
// cuanto más alto caes. Daña y lanza a las criaturas de
// alrededor, también más cuanto más alto (MaceSlam.landing; a tus mascotas y aliados no). No rompe bloques, y lo ven todos.
// Volando cuenta la última bajada seguida (no lo que volaste antes). Caerse andando por un borde no cuenta
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class CreativeLanding {
    // Desde qué altura (bloques) y con cuánta ya es lo más fuerte
    private static final double MIN_FALL = 3.0;
    private static final double MAX_FALL = 80.0;
    private static final double MIN_RADIUS = 2.5;
    private static final double MAX_RADIUS = 14.0;
    // Desde aquí, además, el estruendo grande
    private static final double GREAT_FALL = 20.0;

    // Ticks que se puede parar a mitad de la bajada sin que vuelva a contar desde ahí
    private static final int PAUSE_TICKS = 5;
    private static final double GROUND_GAP = 0.2;

    // Por jugador: desde qué altura baja (NaN: no viene de volar), dónde estaba en el tick anterior y cuánto lleva sin bajar
    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private static final class State {
        double from = Double.NaN;
        double lastY;
        int level;
    }

    // Para las pruebas: el radio de la última onda
    public static volatile double lastRadius;
    public static volatile double lastGap;

    private CreativeLanding() {
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.isCreative() || !Config.CREATIVE_LANDING.get()) {
            STATES.remove(player.getUUID());
            return;
        }
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        double y = player.getY();
        boolean flying = player.getAbilities().flying;
        if (player.isPassenger() || player.isInWater() || player.isInLava() || player.isFallFlying() || player.onClimbable()) {
            state.from = Double.NaN;
        } else if (player.onGround() && !standing(player)) {
            // (dice que pisa suelo pero está en el aire: ni da el golpe ni se olvida desde dónde cae)
            state.lastY = y;
            return;
        } else if (player.onGround()) {
            double fallen = state.from - y;
            state.from = Double.NaN;
            // (NaN no es mayor que nada: quien no viene de volar no da el golpe)
            if (fallen >= MIN_FALL) {
                // (con la raíz: de 5 a 10 bloques se nota tanto como de 40 a 80)
                double force = Math.sqrt(Mth.clamp((fallen - MIN_FALL) / (MAX_FALL - MIN_FALL), 0.0, 1.0));
                lastRadius = Mth.lerp(force, MIN_RADIUS, MAX_RADIUS);
                lastGap = gap(player);
                MaceSlam.landing(player, lastRadius, fallen >= GREAT_FALL, force);
            }
        } else if (flying) {
            state.level = y < state.lastY - 0.01 ? 0 : state.level + 1;
            if (Double.isNaN(state.from) || y > state.from || state.level > PAUSE_TICKS) {
                state.from = y;
            }
        } else if (!Double.isNaN(state.from)) {
            // (si algo lo sube mientras cae, cuenta desde lo más alto)
            state.from = Math.max(state.from, y);
        }
        state.lastY = y;
    }

    // ¿Hay un bloque de verdad justo bajo los pies? Lo de "en el suelo" lo dice la pantalla de cada jugador y a veces sale en plena caída: la onda
    // reventaba en el aire
    private static boolean standing(ServerPlayer player) {
        return player.level().getBlockCollisions(player, player.getBoundingBox().move(0.0, -GROUND_GAP, 0.0)).iterator().hasNext();
    }

    // (pruebas) Lo que hay de los pies al suelo
    private static double gap(ServerPlayer player) {
        double down = 0.0;
        while (down < 20.0 && player.level().noCollision(player, player.getBoundingBox().move(0.0, -down - 0.05, 0.0))) {
            down += 0.05;
        }
        return down;
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    // (teletransportarse a otra dimensión no es caer)
    @SubscribeEvent
    static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }
}
