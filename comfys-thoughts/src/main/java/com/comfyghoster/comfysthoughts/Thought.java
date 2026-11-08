package com.comfyghoster.comfysthoughts;

// Cada situación del juego que puede provocar un pensamiento.
// - id: nombre de los audios (<id>_<n>.ogg), de las claves de idioma y de la opción en el config
// - variants: cuántos audios distintos hay
// - defaultChance: probabilidad de que el pensamiento suene cuando se da la situación (0.7 = 70 %)
// - zoom: cuánto se acerca la cámara mientras habla (0.05 = el campo de visión baja un 5 %). 0 = sin zoom
// - cooldownSeconds: tiempo mínimo antes de que ESTA situación pueda volver a sonar
// - ignoresGlobalCooldown: si es true, no espera a la pausa general entre pensamientos
// - interrupts: si es true, corta el pensamiento que esté sonando (solo la herramienta rota)
// - cinematic: si es true, mientras habla se baja el volumen del resto, sale la viñeta y puede haber zoom, y al terminar
//   empieza la pausa general. Las frases de combate son false: solo se ve el subtítulo (si bajara el volumen en plena
//   pelea no oirías los golpes) y no bloquean a los demás pensamientos
public enum Thought {
    // La bienvenida es "de cine" (baja el volumen del resto) pero sin viñeta ni zoom: acabas de entrar y quieres ver el mundo
    JOIN_WORLD("join_world", 8, 0.7, 0f, 0, true, false, true, false),
    NIGHT("night", 3, 0.7, 0.035f, 0, false, false, true),
    DAWN("dawn", 3, 0.7, 0.05f, 0, false, false, true),
    LOW_HEALTH("low_health", 4, 0.7, 0f, 60, false, false, true),
    HUNGRY("hungry", 3, 0.7, 0f, 120, false, false, true),
    FALL_SURVIVED("fall_survived", 2, 0.7, 0f, 30, false, false, true),
    // Caída desde muy alto que te deja con poca vida (si coincide con una caída normal, gana esta)
    FALL_CRITICAL("fall_critical", 1, 0.85, 0f, 30, false, false, true),
    CREEPER("creeper", 3, 0.7, 0f, 45, false, false, true),
    DEEP_CAVE("deep_cave", 3, 0.7, 0.05f, 180, false, false, true),
    DARK("dark", 3, 0.7, 0f, 120, false, false, true),
    // Cuarta pared: respuesta a que pongas una luz poco después de una frase "dark" (ver ThoughtTriggers)
    DARK_RELIEF("dark_relief", 5, 0.85, 0f, 0, true, false, true),
    NETHER("nether", 3, 0.7, 0.05f, 0, true, false, true),
    END("end", 3, 0.7, 0.05f, 0, true, false, true),
    RAIN("rain", 3, 0.7, 0.035f, 180, false, false, true),
    // El diamante tiene reglas propias (primera vez 100 %, luego 30 %, pausa larga): ver ThoughtTriggers
    DIAMOND("diamond", 3, 0.3, 0.05f, 0, false, false, true),
    RESPAWN("respawn", 3, 0.7, 0.035f, 0, true, false, true),
    INVENTORY_FULL("inventory_full", 3, 0.7, 0f, 120, false, false, true),
    // La herramienta que llevas en la mano está a punto de romperse (poca durabilidad)
    TOOL_LOW("tool_low", 3, 0.7, 0f, 120, false, false, true),
    // La herramienta se acaba de romper del todo: siempre suena y corta cualquier otro pensamiento
    TOOL_BROKEN("tool_broken", 6, 1.0, 0f, 0, true, true, true),
    // Grito de ataque al golpear a un enemigo hostil (la pausa de 15 s es la opción combatCooldownSeconds). Sin efectos de cine
    COMBAT("combat", 8, 0.5, 0f, 15, true, false, false),
    // Frase al matar a un enemigo, muy espaciada. Sin efectos de cine
    KILL("kill", 3, 0.5, 0f, 30, true, false, false);

    private final String id;
    private final int variants;
    private final double defaultChance;
    private final float zoom;
    private final int cooldownSeconds;
    private final boolean ignoresGlobalCooldown;
    private final boolean interrupts;
    private final boolean cinematic;
    private final boolean vignette;

    Thought(String id, int variants, double defaultChance, float zoom, int cooldownSeconds,
            boolean ignoresGlobalCooldown, boolean interrupts, boolean cinematic) {
        this(id, variants, defaultChance, zoom, cooldownSeconds, ignoresGlobalCooldown, interrupts, cinematic, true);
    }

    Thought(String id, int variants, double defaultChance, float zoom, int cooldownSeconds,
            boolean ignoresGlobalCooldown, boolean interrupts, boolean cinematic, boolean vignette) {
        this.id = id;
        this.vignette = vignette;
        this.variants = variants;
        this.defaultChance = defaultChance;
        this.zoom = zoom;
        this.cooldownSeconds = cooldownSeconds;
        this.ignoresGlobalCooldown = ignoresGlobalCooldown;
        this.interrupts = interrupts;
        this.cinematic = cinematic;
    }

    public String id() {
        return id;
    }

    public int variants() {
        return variants;
    }

    public double defaultChance() {
        return defaultChance;
    }

    public float zoom() {
        return zoom;
    }

    public int cooldownSeconds() {
        return cooldownSeconds;
    }

    public boolean ignoresGlobalCooldown() {
        return ignoresGlobalCooldown;
    }

    public boolean interrupts() {
        return interrupts;
    }

    public boolean cinematic() {
        return cinematic;
    }

    // Si sale la viñeta en los bordes mientras habla (solo tiene sentido si es cinematic)
    public boolean vignette() {
        return vignette;
    }

    // Clave de la opción de probabilidad en el config: "join_world" -> "joinWorldChance"
    public String chanceConfigKey() {
        StringBuilder key = new StringBuilder();
        boolean upper = false;
        for (char c : id.toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                key.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return key + "Chance";
    }

    // Clave de idioma del subtítulo de la variante número "variant" (empezando en 1)
    public String subtitleKey(int variant) {
        return "comfysthoughts.thought." + id + "." + variant;
    }
}
