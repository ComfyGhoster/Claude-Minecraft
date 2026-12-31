package com.comfyghoster.comfysmelodies;

import java.util.Locale;

import org.jetbrains.annotations.Nullable;

// Las situaciones musicales. El orden NO es la prioridad: la prioridad la decide SituationDetector
// al construir la lista de situaciones activas (jefe > asalto > combate > lugar > día/noche)
public enum Situation {
    MENU(false),
    BOSS(true),
    RAID(true),
    // Luna zombie (evento de Comfy's Scary Monsters): su tema suena toda la noche, también en las peleas. No es "intensa": entra y
    // sale con un fundido suave (ver MusicDirector) y no deja silencios (no está en situationsWithPauses)
    ZOMBIE_MOON(false),
    COMBAT(true),
    UNDERWATER(false),
    CAVE(false),
    NETHER(false),
    END(false),
    NIGHT(false),
    DAY(false);

    // "Intensa": entra rápido, ignora el tiempo de estabilidad y, al terminar, deja unos segundos de silencio
    public final boolean intense;

    Situation(boolean intense) {
        this.intense = intense;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static Situation byName(String name) {
        for (Situation s : values()) {
            if (s.id().equals(name.toLowerCase(Locale.ROOT))) {
                return s;
            }
        }
        return null;
    }

    // ¿Hay silencio entre canciones en esta situación? (lista configurable)
    public boolean hasPauses() {
        // Silencios dinámicos apagados: música siempre, sin pausas (como Terraria); los bucles de bioma tampoco se apagan solos
        return Config.DYNAMIC_SILENCES.get() && Config.SITUATIONS_WITH_PAUSES.get().contains(id());
    }
}
