package com.comfyghoster.comfyscombat;

// Cuánto dura la pausa de impacto ("hitstop") de cada golpe que acierta, en ticks (1 tick = 50 milisegundos), y lo fuerte que se
// siente. Es lo que hace que un golpe "pese": los golpes rápidos paran un instante y los remates, bastante más.
// La configuración (hitStop) lo escala: 0 = sin pausa, 1 = lo normal, 2 = el doble
public final class HitStopTimes {
    private HitStopTimes() {
    }

    // El impacto número "index" de este golpe
    public static int of(Strike strike, int index) {
        double base = switch (strike.power) {
            // Golpes rápidos a mano: un tick
            case NORMAL -> 1.0;
            // Tajos y estocadas de espada
            case SLASH, STAB -> 2.0;
            // Remates, patadas fuertes, martillazo y patada voladora
            case FINISHER, HEAVY, KICK, AIR_SMASH, DROPKICK -> 3.0;
            // La estocada del salto: la que más
            case LEAP -> 4.0;
            // La ráfaga: muy poco en cada estocada (son seis seguidas) y mucho en la última
            case FLURRY -> index == strike.impactCount() - 1 ? 3.0 : 1.0;
        };
        // El hacha pesa más: su golpe se para un poco más
        if (strike.isAxe()) {
            base += 1.0;
        }
        return scaled(base);
    }

    public static int spin(boolean great) {
        return scaled(great ? 8.0 : 6.0);
    }

    // Lo que se para el propio giro en cada enemigo que golpea (a la vez que el golpeado se queda clavado, más rato)
    public static int spinPause(boolean great) {
        return scaled(great ? 4.0 : 3.0);
    }

    public static int bash() {
        return scaled(3.0);
    }

    // 0 suave, 1 normal, 2 fuerte, 3 muy fuerte (para el destello y la sacudida de cámara)
    public static int strength(Strike strike, int index) {
        if (strike.isAxe()) {
            return strike.power == Strike.Power.HEAVY ? 3 : 2;
        }
        return switch (strike.power) {
            case NORMAL -> 0;
            case SLASH, STAB -> 1;
            case FLURRY -> index == strike.impactCount() - 1 ? 2 : 0;
            case FINISHER, HEAVY, KICK, DROPKICK -> 2;
            case AIR_SMASH, LEAP -> 3;
        };
    }

    private static int scaled(double base) {
        double scale = Config.HIT_STOP.get();
        if (scale <= 0.0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(base * scale));
    }
}
