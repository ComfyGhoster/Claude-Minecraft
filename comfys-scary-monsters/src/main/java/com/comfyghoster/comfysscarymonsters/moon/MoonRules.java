package com.comfyghoster.comfysscarymonsters.moon;

// LAS REGLAS DE LOS EVENTOS LUNARES: funciones "puras" (solo números: ni mundo, ni cliente, ni servidor), así dan lo mismo en
// cualquier sitio y se pueden reutilizar.
//
// - El NÚMERO DE LA NOCHE cambia a mediodía: toda una noche (de 12000 a 24000 y de 0 a 6000 del día siguiente) es la misma.
//   La primera noche del mundo es la 0.
// - LUNA ZOMBIE: sale al azar, pero de forma determinista: depende de la SEMILLA del mundo y del número de la noche, así cada mundo
//   tiene sus propias noches y todos los jugadores ven la misma (el servidor la calcula y se la manda a los clientes).
//   Puede salir desde la primera noche, nunca dos noches seguidas y nunca una noche en la que toque luna de sangre.
// - LUNA DE SANGRE: la decide Comfy's Atmosphere (es solo visual y está en el cliente). Aquí solo se COPIA su regla para que la luna
//   zombie no caiga en la misma noche. OJO: si se cambia la regla en Atmosphere (sky/LunarEvents: hash, bloodRaw y pick), hay que
//   cambiarla aquí igual. Se duplica a propósito: Atmosphere es solo del cliente y debe funcionar sin este mod, y este mod debe
//   funcionar sin Atmosphere (en un servidor dedicado Atmosphere ni siquiera se carga)
public final class MoonRules {
    private MoonRules() {
    }

    // El número de la noche para este momento del mundo (getDayTime)
    public static long nightIndex(long dayTime) {
        return Math.floorDiv(dayTime - 6000L, 24000L);
    }

    // Un número "al azar" entre 0 y 1, siempre el mismo para (n, salt). IGUAL que LunarEvents.hash de Atmosphere
    public static double hash(long n, long salt) {
        long h = n * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    // ---- Luna de sangre (copia de la regla de Atmosphere: mantener igual)

    private static boolean bloodRaw(long night) {
        // Luna llena (fase 0): 1 de cada 5; las demás: 1 de cada 14
        int phase = (int) Math.floorMod(night, 8L);
        double chance = phase == 0 ? 0.2 : 0.07;
        return night > 0 && hash(night, 0x5A9E) < chance;
    }

    // ¿Toca luna de sangre esta noche? (si el jugador la tiene encendida en Atmosphere)
    public static boolean bloodMoon(long night) {
        return bloodRaw(night) && !bloodRaw(night - 1);
    }

    // ---- Luna zombie

    // La "sal" del mundo: la semilla mezclada (así no se puede adivinar la semilla a partir de las noches)
    public static long worldSalt(long seed) {
        long h = seed ^ 0x2B992DDFA23249D6L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return h;
    }

    private static boolean zombieRaw(long salt, long night, double chance) {
        return night >= 0 && hash(night ^ salt, 0x2E0B1E) < chance;
    }

    // ¿Toca luna zombie esta noche? chance = la probabilidad de cada noche (por ejemplo 1/9)
    public static boolean zombieMoon(long salt, long night, double chance) {
        if (!zombieRaw(salt, night, chance) || bloodMoon(night)) {
            return false;
        }
        // Nunca dos seguidas: en una racha de noches afortunadas salen una sí y una no (la 1.ª, la 3.ª...). Antes solo salía la 1.ª,
        // y con la probabilidad cerca de 1 no había luna casi nunca
        if (chance >= 1.0) {
            return night % 2 == 0;
        }
        int streak = 1;
        while (zombieRaw(salt, night - streak, chance)) {
            streak++;
        }
        return streak % 2 == 1;
    }
}
