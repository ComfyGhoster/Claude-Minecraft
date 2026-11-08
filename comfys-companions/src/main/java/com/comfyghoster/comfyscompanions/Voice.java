package com.comfyghoster.comfyscompanions;

// Las frases que dice el jugador al dar una orden. Cada una tiene 5 variantes de audio (voice.<id>.<n>) y su subtítulo
// (comfyscompanions.voice.<id>.<n>). Las "urgentes" se usan cuando el jugador tiene poca vida
public enum Voice {
    COME_ON("come_on", 5),
    COME_ON_URGENT("come_on_urgent", 5),
    GO_AWAY("go_away", 5),
    GO_AWAY_URGENT("go_away_urgent", 5);

    private final String id;
    private final int variants;

    Voice(String id, int variants) {
        this.id = id;
        this.variants = variants;
    }

    public String id() {
        return id;
    }

    public int variants() {
        return variants;
    }

    // Nombre del evento de sonido de la variante número "variant" (empezando en 1)
    public String soundName(int variant) {
        return "voice." + id + "." + variant;
    }

    // Clave de idioma del subtítulo de la variante número "variant" (empezando en 1)
    public String subtitleKey(int variant) {
        return "comfyscompanions.voice." + id + "." + variant;
    }

    // Clave de esa variante en durations.json
    public String durationKey(int variant) {
        return id + "." + variant;
    }

    public static Voice of(int command, boolean urgent) {
        if (command == CommandPayload.COME_ON) {
            return urgent ? COME_ON_URGENT : COME_ON;
        }
        return urgent ? GO_AWAY_URGENT : GO_AWAY;
    }
}
