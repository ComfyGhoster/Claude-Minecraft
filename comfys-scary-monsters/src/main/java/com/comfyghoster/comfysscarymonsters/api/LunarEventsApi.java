package com.comfyghoster.comfysscarymonsters.api;

import com.comfyghoster.comfysscarymonsters.moon.MoonRules;
import com.comfyghoster.comfysscarymonsters.moon.ZombieMoon;

import net.minecraft.world.level.Level;

// API PÚBLICA DE LOS EVENTOS LUNARES (para otros mods: Comfy's Atmosphere dibuja la luna verde, Comfy's Melodies pone su tema...).
// Funciona en el servidor y en el cliente (en el cliente, con lo que mandó el servidor). Para no depender de este mod, se puede
// llamar por reflexión: Class.forName("com.comfyghoster.comfysscarymonsters.api.LunarEventsApi").getMethod("isZombieMoon", Level.class)
//
// - tonight(level): el evento lunar de esta noche que decide este mod: "zombie_moon" o "none" (aunque aún sea de día: lo que toca)
// - isZombieMoon(level): ¿esta noche es de luna zombie? (solo el Overworld)
// - isZombieMoonActive(level): ¿y es ya de noche (la luna zombie está en marcha)?
// - isBloodMoonNight(nightIndex): la regla de la luna de sangre de Atmosphere (copiada), para saber si esa noche le tocaría
// - nightIndex(level): el número de la noche (cambia a mediodía; la primera noche es la 0)
public final class LunarEventsApi {
    private LunarEventsApi() {
    }

    public static String tonight(Level level) {
        return ZombieMoon.isZombieMoon(level) ? "zombie_moon" : "none";
    }

    public static boolean isZombieMoon(Level level) {
        return ZombieMoon.isZombieMoon(level);
    }

    public static boolean isZombieMoonActive(Level level) {
        return ZombieMoon.active(level);
    }

    public static boolean isBloodMoonNight(long nightIndex) {
        return MoonRules.bloodMoon(nightIndex);
    }

    public static long nightIndex(Level level) {
        return MoonRules.nightIndex(level.getDayTime());
    }
}
