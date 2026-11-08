package com.comfyghoster.comfysvoice;

// Las acciones que tienen voz. Cada combinación voz + acción tiene su propio grupo de sonidos,
// por ejemplo "voice.male.attack.1", "voice.male.attack.2"...
// El segundo valor es la probabilidad por defecto de que suene (1.0 = siempre); se puede cambiar en la config.
public enum VoiceAction {
    ATTACK("attack", 1.0, Kind.ATTACK),         // clic izquierdo con la mano vacía o un arma
    JUMP("jump", 1.0, Kind.NORMAL),             // salto normal
    JUMP_HIGH("jump_high", 1.0, Kind.NORMAL),   // salto con el efecto Salto mejorado
    PANT("pant", 1.0, Kind.NORMAL),             // jadeo mientras se corre mucho rato seguido
    RECOVER("recover", 1.0, Kind.NORMAL),       // exhalación al dejar de correr cansado
    HURT("hurt", 1.0, Kind.PAIN),               // daño normal
    HURT_HEAVY("hurt_heavy", 1.0, Kind.PAIN),   // daño fuerte
    FALL("fall", 1.0, Kind.PAIN),               // daño de caída
    DEATH("death", 1.0, Kind.DEATH),            // muerte
    DROWN("drown", 1.0, Kind.PAIN),             // daño por ahogo
    GASP("gasp", 1.0, Kind.NORMAL),             // bocanada al volver a respirar
    EAT("eat", 0.5, Kind.NORMAL),               // comer o beber (con menos probabilidad para no cansar)
    YAWN("yawn", 1.0, Kind.NORMAL),             // despertar de la cama
    COLD("cold", 0.6, Kind.PAIN),               // daño por congelación
    BURN("burn", 1.0, Kind.PAIN),               // quemarse con fuego, lava o suelo ardiente
    PROJECTILE_NEAR("projectile_near", 1.0, Kind.PAIN), // impacto de proyectil disparado desde cerca (gruñido contenido)
    PROJECTILE_FAR("projectile_far", 1.0, Kind.PAIN),   // impacto de proyectil disparado desde lejos (grito fuerte)
    HUNGER("hunger", 1.0, Kind.NORMAL),                 // tarareo de hambre al quedarse con poca comida
    THROW_POTION("throw_potion", 1.0, Kind.NORMAL),     // lanzar una poción arrojadiza o persistente
    HARD_LANDING("hard_landing", 1.0, Kind.PAIN),       // caída fuerte que deja aturdido (la avisa Comfy's Movements); sustituye a FALL
    SPIN("spin", 1.0, Kind.ATTACK),                     // grito al soltar el giro de espada (lo avisa Comfy's Combat)
    GREAT_SPIN("great_spin", 1.0, Kind.ATTACK);         // grito más largo al soltar el gran giro

    // Importancia de cada voz cuando dos quieren sonar a la vez:
    //   DEATH  - la muerte: corta cualquier otro sonido y nada la corta a ella
    //   PAIN   - daño: nada la corta (salvo la muerte) y corta a todo lo demás
    //   ATTACK - el ataque: corta a los sonidos normales (jadeo, recuperación, salto...), pero no al daño
    //   NORMAL - el resto: nunca cortan a nadie; si ya suena otra voz, esperan o se descartan
    public enum Kind {
        DEATH, PAIN, ATTACK, NORMAL
    }

    private final String id;
    private final double defaultChance;
    private final Kind kind;

    VoiceAction(String id, double defaultChance, Kind kind) {
        this.id = id;
        this.defaultChance = defaultChance;
        this.kind = kind;
    }

    public String id() {
        return id;
    }

    public Kind kind() {
        return kind;
    }

    public double defaultChance() {
        return defaultChance;
    }

    // Nombre de la opción en la config: "jump_high" -> "jumpHighChance"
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
        return key.append("Chance").toString();
    }
}
