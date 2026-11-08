package com.comfyghoster.comfystales;

import java.lang.reflect.Method;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Combat (por reflexión: si no está instalado, no hace nada). Tales decide qué raza lleva qué
// ESTILO de combate a mano y se lo dice a Combat; Combat pone los combos. Así ningún mod depende del otro:
// - Elfo -> estilo "agile": pelea con las piernas (patadas, barridos con estela y voltereta) y golpea en el aire con las dos
//   piernas
// - las demás razas -> "default" (los combos de siempre)
// Se manda cada vez que se sincroniza la raza (al entrar, al reaparecer, al elegir), porque Combat no lo guarda
public final class CombatCompat {
    private static final String COMBAT_API = "com.comfyghoster.comfyscombat.CombatApi";

    private static boolean resolved;
    private static Method setFightingStyle;

    private CombatCompat() {
    }

    public static String styleOf(String raceId) {
        return Races.ELF.id().equals(raceId) ? "agile" : "default";
    }

    static void apply(ServerPlayer player) {
        resolve();
        if (setFightingStyle == null) {
            return;
        }
        try {
            setFightingStyle.invoke(null, player, styleOf(ServerRaces.raceOf(player)));
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Comfy's Combat is installed but its fighting style could not be set", e);
            setFightingStyle = null;
        }
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfyscombat")) {
            return;
        }
        try {
            setFightingStyle = Class.forName(COMBAT_API).getMethod("setFightingStyle", ServerPlayer.class, String.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysTales.LOGGER.warn("Comfy's Combat is installed but its API could not be reached; elves will not get leg combos", e);
        }
    }
}
