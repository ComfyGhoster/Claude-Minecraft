package com.comfyghoster.comfysatmosphere.sky;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.world.level.Level;

// EVENTOS DEL CIELO: noches raras, decididas con el número de la noche (como los eventos lunares: en multijugador todos ven lo mismo sin
// red). Con lluvia no se ven (lo apaga quien los dibuja). Para añadir otro: un valor más en Event y su probabilidad en current()
//  - METEOR_SHOWER: lluvia de meteoros: muchas estelas cruzando el cielo desde el mismo punto y uno o dos cometas grandes y lentos
//  - INTENSE_AURORA: aurora fuerte y segura esa noche, aunque no haga frío
//  - PLANET_ALIGNMENT: los planetas del cielo fantasioso se ponen en fila (solo con el cielo fantasioso)
public final class SkyEvents {
    public enum Event {
        NONE,
        METEOR_SHOWER,
        INTENSE_AURORA,
        PLANET_ALIGNMENT
    }

    // Para las pruebas: fuerza un evento (null = lo normal)
    public static Event forced;

    private SkyEvents() {
    }

    public static Event current(Level level) {
        if (level == null || level.dimensionType().hasFixedTime()) {
            return Event.NONE;
        }
        if (forced != null) {
            return forced;
        }
        if (!Config.SKY_EVENTS.get()) {
            return Event.NONE;
        }
        long night = LunarEvents.nightIndex(level);
        double h = LunarEvents.hash(night, 0x51E7);
        if (h < 0.12) {
            return Event.METEOR_SHOWER;
        } else if (h < 0.21) {
            return Event.INTENSE_AURORA;
        } else if (h < 0.28 && Config.FANTASY_SKY.get()) {
            return Event.PLANET_ALIGNMENT;
        }
        return Event.NONE;
    }
}
