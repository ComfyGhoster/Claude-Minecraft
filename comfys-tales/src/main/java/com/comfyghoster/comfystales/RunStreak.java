package com.comfyghoster.comfystales;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.player.Player;

// Cuánto lleva un elfo corriendo SEGUIDO. Los brincos del Paso de ciervo (DeerHopController, los reales; y DeerStepAnimation, los
// que se ven) solo empiezan tras DeerStep.HOP_AFTER_TICKS corriendo sin parar: así, en un combate (donde se corre y se para, y
// atacar corta el correr) no se está brincando todo el rato.
// Se cuenta una vez por tick de cada jugador (da igual cuántas veces se pregunte en ese tick), tanto para el tuyo como para los
// de los demás (el "corriendo" se sincroniza con el servidor). Un par de ticks sueltos sin correr no cortan la racha.
public final class RunStreak {
    // Ticks que se perdonan sin correr antes de cortar la racha
    private static final int GRACE_TICKS = 2;

    // {ticks seguidos corriendo, último tickCount del jugador contado, ticks de gracia que quedan}
    // (Sincronizado: en un mundo individual el cliente y el servidor comparten memoria y corren en hilos distintos.) Y un mapa
    // para cada lado: el jugador del cliente y el del servidor son objetos distintos con el mismo número de entidad, y
    // Minecraft los da por iguales; con un solo mapa se contaban los dos en la misma racha
    private static final Map<Player, int[]> CLIENT = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, int[]> SERVER = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private RunStreak() {
    }

    // Cuenta este tick (si aún no estaba contado) y devuelve los ticks seguidos corriendo
    public static int update(Player player) {
        Map<Player, int[]> streaks = player.level().isClientSide() ? CLIENT : SERVER;
        int[] state = streaks.computeIfAbsent(player, p -> new int[] { 0, -1, 0 });
        if (state[1] == player.tickCount) {
            return state[0];
        }
        state[1] = player.tickCount;
        if (player.isSprinting() && DeerStep.canUse(player) && !player.isCrouching()) {
            state[0]++;
            state[2] = GRACE_TICKS;
        } else if (state[2] > 0) {
            state[2]--;
        } else {
            state[0] = 0;
        }
        return state[0];
    }

    // ¿Lleva ya el tiempo suficiente corriendo para empezar a brincar?
    public static boolean hopsReady(Player player) {
        return update(player) >= DeerStep.HOP_AFTER_TICKS;
    }
}
