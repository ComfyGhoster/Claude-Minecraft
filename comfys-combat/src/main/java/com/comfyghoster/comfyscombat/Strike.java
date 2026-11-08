package com.comfyghoster.comfyscombat;

// Cada golpe del combate cuerpo a cuerpo (a mano y con espada). Lo usan el cliente (cuándo se puede encadenar el siguiente) y
// el servidor (cuándo golpea y cómo). Tiempos en ticks (20 = 1 segundo):
// - length: lo que dura su animación
// - impact: en qué tick de la animación llega el golpe (el servidor golpea entonces). Si hay varios impactos (el remate de
//   esgrima, el tajo en cruz), es el último
// - power: qué daño y aturdimiento usa (golpe normal, final de combo, patada, tajo de espada...)
// - knockback: empujón (0,4 = el de un golpe normal de Minecraft)
// - lift: impulso hacia arriba (la patada usa el de la configuración)
// - wide: si alcanza a todos los que estén justo delante (si no, solo al enemigo al que se apunta)
// - impacts / angles: (espada) los ticks de cada impacto y hacia dónde va cada uno, en grados a la izquierda de donde se mira
// - reachBonus: (espada) alcance extra, para las estocadas
public enum Strike {
    JAB(6, 2, Power.NORMAL, 0.3f, 0.0f, false),
    CROSS(7, 3, Power.NORMAL, 0.3f, 0.0f, false),
    HOOK(10, 4, Power.FINISHER, 0.9f, 0.0f, true),
    RIGHT_HOOK(7, 3, Power.NORMAL, 0.3f, 0.0f, false),
    UPPERCUT(11, 5, Power.FINISHER, 0.4f, 0.45f, true),
    ELBOW(8, 4, Power.NORMAL, 0.35f, 0.0f, false),
    DOUBLE_PALM(11, 5, Power.FINISHER, 1.3f, 0.1f, true),
    PALM(7, 3, Power.NORMAL, 0.4f, 0.0f, false),
    RISING_KICK(16, 6, Power.KICK, 0.2f, 0.0f, true),
    // Golpes sueltos (no forman parte de los combos): el martillazo en el aire (los dos puños juntos de arriba abajo) y la
    // patada voladora al golpear corriendo (los dos pies por delante)
    AIR_SMASH(9, 4, Power.AIR_SMASH, 0.5f, 0.0f, false),
    DROPKICK(12, 4, Power.DROPKICK, 1.1f, 0.1f, true),

    // ---- Espadas (el número del golpe en la red es su posición en los combos de abajo)
    // Tajo de derecha a izquierda y revés de izquierda a derecha: barren a los de delante
    SLASH_R(8, 3, Power.SLASH, 0.35f, 0.0f, true),
    SLASH_L(8, 3, Power.SLASH, 0.35f, 0.0f, true),
    // Tajo desde arriba: remate fuerte a un enemigo
    OVERHEAD(12, 5, Power.HEAVY, 0.9f, 0.0f, false),
    // Tajo ascendente desde abajo: levanta un poco
    RISING_SLASH(10, 4, Power.HEAVY, 0.3f, 0.4f, false),
    // Estocadas de esgrima: más alcance, a un solo enemigo
    THRUST(7, 3, Power.STAB, 0.3f, 0.0f, false, new int[] { 3 }, new int[] { 0 }, 0.6),
    LUNGE_STAB(9, 4, Power.STAB, 0.5f, 0.0f, false, new int[] { 4 }, new int[] { 0 }, 0.9),
    // Dos tajos seguidos, de un lado y de vuelta
    X_SLASH(14, 7, Power.HEAVY, 0.9f, 0.0f, true, new int[] { 3, 7 }, new int[] { 0, 0 }, 0.0),
    // Ráfaga de esgrima: 6 estocadas muy rápidas en abanico (en V) delante; cada una alcanza a los de su dirección
    FLURRY(16, 12, Power.FLURRY, 0.1f, 0.0f, true, new int[] { 2, 4, 6, 8, 10, 12 }, new int[] { -38, 38, -18, 20, -6, 0 }, 0.5),
    // Estocada al caer de un salto corriendo con la espada (como Link en Ocarina of Time): recta, estrecha y más larga que una
    // estocada normal; golpea a todos los que estén en línea delante. No va en ningún combo: la lanza JumpStabController
    // (22 ticks: el impacto es en el 2, al tocar el suelo; luego se queda tumbado y se levanta)
    JUMP_STAB(22, 2, Power.LEAP, 0.9f, 0.0f, true, new int[] { 2 }, new int[] { 0 }, 1.7),

    // ---- Estilo ÁGIL (a mano, con las piernas; lo usa quien tenga ese estilo, p. ej. el elfo de Comfy's Tales)
    // Patada frontal recta
    FRONT_KICK(8, 3, Power.NORMAL, 0.45f, 0.0f, false),
    // Patada circular: la pierna barre de lado a lado delante del cuerpo
    ROUNDHOUSE(9, 4, Power.NORMAL, 0.6f, 0.0f, true),
    // Barrido bajo: se agacha y la pierna barre por el suelo; tira a los de delante
    LOW_SWEEP(10, 4, Power.NORMAL, 0.25f, 0.0f, true),
    // Barrido giratorio (remate): una vuelta entera con la pierna estirada, golpea a todos los de alrededor delante
    SPIN_SWEEP(13, 5, Power.FINISHER, 1.0f, 0.0f, true),
    // Patada de voltereta atrás: patada hacia arriba que levanta al enemigo (impacto 1) y, ya en el aire, barrido de pierna hacia
    // delante al caer (impacto 2)
    BACKFLIP_KICK(22, 14, Power.KICK, 0.3f, 0.0f, true, new int[] { 7, 14 }, new int[] { 0, 0 }, 0.4),
    // Golpe en el aire de este estilo: lo mismo que el martillazo (misma mecánica y rebote) pero con las dos piernas
    AIR_STOMP(9, 4, Power.AIR_SMASH, 0.5f, 0.0f, false),
    // Golpe en el aire de este estilo cuando NO se cae desde suficiente altura para el martillazo: la patada giratoria (una vuelta
    // entera) pero que solo golpea a los de delante (no en radio), sin rebote. Va como un combo de un solo golpe (AIR_COMBO)
    AIR_SPIN_KICK(11, 7, Power.NORMAL, 0.6f, 0.0f, true);

    public enum Power { NORMAL, FINISHER, KICK, AIR_SMASH, DROPKICK, SLASH, HEAVY, STAB, FLURRY, LEAP }

    // Con qué se pelea: a puñetazos o con espada
    public enum Kind { FIST, SWORD }

    // Estilos de combate a mano: qué combos usa quien pelea sin arma. Comfy's Combat no sabe de razas: otros mods (Comfy's Tales)
    // le dicen qué estilo lleva cada jugador (CombatApi.setFightingStyle). NO cambiar el orden: viaja por la red
    public enum Style {
        DEFAULT("default"), AGILE("agile");

        public final String id;

        Style(String id) {
            this.id = id;
        }

        public static Style byId(String id) {
            for (Style style : values()) {
                if (style.id.equalsIgnoreCase(id)) {
                    return style;
                }
            }
            return DEFAULT;
        }

        public static Style byOrdinal(int ordinal) {
            Style[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : DEFAULT;
        }
    }

    // Los combos: al empezar a golpear se elige uno al azar de los de lo que se lleva en la mano (nunca el mismo dos veces
    // seguidas). El número de combo y de golpe viajan por la red: NO cambiar el orden, solo añadir al final
    private static final Strike[][] COMBOS = {
            // Boxeo: jab, directo y gancho
            { JAB, CROSS, HOOK },
            // Uppercut: jab, crochet y uppercut que levanta un poco
            { JAB, RIGHT_HOOK, UPPERCUT },
            // Codazo: directo, codazo giratorio y palmada doble que empuja lejos
            { CROSS, ELBOW, DOUBLE_PALM },
            // Taijutsu: jab, directo, palma y patada alta que lanza por los aires
            { JAB, CROSS, PALM, RISING_KICK },
            // ---- Espada
            // Tajo: derecha, revés y tajo desde arriba
            { SLASH_R, SLASH_L, OVERHEAD },
            // Cruz: revés, tajo y dos tajos en cruz que barren
            { SLASH_L, SLASH_R, X_SLASH },
            // Esgrima: estocada, estocada con zancada y ráfaga en abanico
            { THRUST, LUNGE_STAB, FLURRY },
            // Ascendente: tajo, revés, tajo que sube y remate desde arriba
            { SLASH_R, SLASH_L, RISING_SLASH, OVERHEAD },
            // ---- Estilo ágil (combos 8-10)
            // Barrido bajo: patada frontal, barrido bajo y barrido giratorio
            { FRONT_KICK, LOW_SWEEP, SPIN_SWEEP },
            // Voltereta: patada circular, patada frontal y patada de voltereta atrás con barrido hacia delante
            { ROUNDHOUSE, FRONT_KICK, BACKFLIP_KICK },
            // Remolino: barrido bajo, patada circular y barrido giratorio
            { LOW_SWEEP, ROUNDHOUSE, SPIN_SWEEP },
            // ---- Golpe en el aire del estilo ágil (combo 11: nunca sale al azar, lo elige el cliente al golpear sin tocar el suelo)
            { AIR_SPIN_KICK },
            // ---- Combos nuevos SIN lanzar al enemigo por los aires (12-19). Van al final para no cambiar los números de los demás
            // A mano (12-14)
            // Ráfaga: jab, directo, otro jab y gancho
            { JAB, CROSS, JAB, HOOK },
            // Castigo: directo, crochet, codazo y palmada doble
            { CROSS, RIGHT_HOOK, ELBOW, DOUBLE_PALM },
            // Cuerpo a cuerpo: palma, codazo y gancho
            { PALM, ELBOW, HOOK },
            // Estilo ágil (15-16)
            // Torbellino: patada frontal, circular, barrido bajo y barrido giratorio
            { FRONT_KICK, ROUNDHOUSE, LOW_SWEEP, SPIN_SWEEP },
            // Patadas rápidas: dos frontales seguidas, circular y barrido giratorio
            { FRONT_KICK, FRONT_KICK, ROUNDHOUSE, SPIN_SWEEP },
            // Espada (17-19)
            // Estocada, revés y tajos en cruz
            { THRUST, SLASH_R, X_SLASH },
            // Revés, estocada, tajo y remate desde arriba
            { SLASH_L, THRUST, SLASH_R, OVERHEAD },
            // Zancada, revés y tajos en cruz
            { LUNGE_STAB, SLASH_L, X_SLASH },
    };

    // El combo del golpe en el aire del estilo ágil (no entra en el sorteo de combos)
    public static final int AIR_COMBO = 11;

    // Ticks de pausa tras el último golpe de un combo antes de poder empezar otro
    public static final int RECOVERY_TICKS = 4;

    public final int length;
    public final int impact;
    public final Power power;
    public final float knockback;
    public final float lift;
    public final boolean wide;
    public final Kind kind;
    // Siempre al menos un impacto (el de "impact")
    private final int[] impacts;
    private final int[] angles;
    public final double reachBonus;

    Strike(int length, int impact, Power power, float knockback, float lift, boolean wide) {
        this(length, impact, power, knockback, lift, wide, new int[] { impact }, new int[] { 0 }, 0.0);
    }

    Strike(int length, int impact, Power power, float knockback, float lift, boolean wide, int[] impacts, int[] angles,
            double reachBonus) {
        this.length = length;
        this.impact = impact;
        this.power = power;
        this.knockback = knockback;
        this.lift = lift;
        this.wide = wide;
        this.kind = power == Power.SLASH || power == Power.HEAVY || power == Power.STAB || power == Power.FLURRY
                || power == Power.LEAP ? Kind.SWORD : Kind.FIST;
        this.impacts = impacts;
        this.angles = angles;
        this.reachBonus = reachBonus;
    }

    // Desde qué tick de este golpe se puede lanzar el siguiente (justo después de que llegue)
    public int chainTick() {
        return impact + 1;
    }

    public int impactCount() {
        return impacts.length;
    }

    // El tick (de la animación) del impacto número "index"
    public int impactTick(int index) {
        return impacts[index];
    }

    // Grados a la izquierda de donde mira hacia los que va el impacto número "index"
    public int impactAngle(int index) {
        return angles[index];
    }

    public static int comboCount() {
        return COMBOS.length;
    }

    public static int comboLength(int combo) {
        return COMBOS[combo].length;
    }

    // Con qué se pelea en este combo
    public static Kind kindOf(int combo) {
        return COMBOS[combo][0].kind;
    }

    // A qué estilo pertenece un combo (los de espada y los clásicos a mano son del estilo por defecto)
    public static Style styleOf(int combo) {
        // Se sabe por el primer golpe: los golpes del estilo ágil son los que van desde FRONT_KICK en el enum
        return COMBOS[combo][0].ordinal() >= FRONT_KICK.ordinal() ? Style.AGILE : Style.DEFAULT;
    }

    // Los números de combo que hay para lo que se lleva en la mano (con el estilo por defecto)
    public static int[] combosOf(Kind kind) {
        return combosOf(kind, Style.DEFAULT);
    }

    // Lo mismo para un estilo: a mano, solo los combos de ese estilo; con espada, los de espada
    public static int[] combosOf(Kind kind, Style style) {
        int count = 0;
        for (int combo = 0; combo < COMBOS.length; combo++) {
            if (fits(combo, kind, style)) {
                count++;
            }
        }
        int[] result = new int[count];
        int at = 0;
        for (int combo = 0; combo < COMBOS.length; combo++) {
            if (fits(combo, kind, style)) {
                result[at++] = combo;
            }
        }
        return result;
    }

    private static boolean fits(int combo, Kind kind, Style style) {
        return combo != AIR_COMBO && kindOf(combo) == kind && (kind == Kind.SWORD || styleOf(combo) == style);
    }

    // ¿Este golpe deja una estela de pierna (y levanta hojas)? Con cuánto de las piernas se barre
    // Tajos de espada que barren hacia los costados (poco alcance delante, mucho a los lados)
    public boolean isSwordSweep() {
        return this == SLASH_R || this == SLASH_L || this == X_SLASH;
    }

    public boolean isLegSweep() {
        return this == LOW_SWEEP || this == SPIN_SWEEP || this == ROUNDHOUSE || this == BACKFLIP_KICK || this == AIR_SPIN_KICK;
    }

    // El golpe "step" del combo "combo", o null si no existe (mensaje de otra versión del mod)
    public static Strike of(int combo, int step) {
        if (combo < 0 || combo >= COMBOS.length || step < 0 || step >= COMBOS[combo].length) {
            return null;
        }
        return COMBOS[combo][step];
    }

    public static boolean isLast(int combo, int step) {
        return step == COMBOS[combo].length - 1;
    }
}
