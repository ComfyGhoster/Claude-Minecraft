package com.comfyghoster.comfyscompanions;

// AUTOGENERADO por herramientas\generar-asha.ps1 a partir de herramientas\asha-frases.json: no se edita a mano.
// Las frases que dice Asha. Cada variante tiene su subtítulo (comfyscompanions.asha.<id>.<n>) y su audio (sonido asha.<id>.<n>,
// si existe). 'overlap' = puede sonar a la vez que otras voces; si no, espera su turno en la cola (ver CompanionVoice).
public enum AshaLine {
    SIT_START("sit_start", 3, false, false),  // se sienta a descansar
    SIT_ABANDONED("sit_abandoned", 2, false, false),  // te fuiste mientras descansaba
    ORE_COAL("ore_coal", 2, false, false),
    ORE_IRON("ore_iron", 2, false, false),
    ORE_COPPER("ore_copper", 2, false, false),
    ORE_GOLD("ore_gold", 2, false, false),
    ORE_REDSTONE("ore_redstone", 2, false, false),
    ORE_LAPIS("ore_lapis", 2, false, false),
    ORE_DIAMOND("ore_diamond", 2, false, false),
    ORE_EMERALD("ore_emerald", 2, false, false),
    ORE_DEBRIS("ore_debris", 2, false, false),
    GIVE_TORCH("give_torch", 4, false, false),  // pide una antorcha (oscuridad)
    TORCH_THANKS("torch_thanks", 3, false, false),  // le diste la antorcha
    TORCH_IGNORED("torch_ignored", 2, false, false),  // insiste: no le diste la antorcha
    TORCH_SULK("torch_sulk", 1, false, false),  // se rinde con la antorcha
    IS_THAT_YOU("is_that_you", 3, false, false),  // te acercas a ella estando perdida
    FOUND_THANKS("found_thanks", 3, false, false),  // la encuentras (clic derecho)
    LOST_ALONE("lost_alone", 3, false, false),  // perdida y sola
    DEATH("death", 2, true, false),
    WOOD_OFFER("wood_offer", 3, false, false),  // te va a tirar la madera
    WOOD_START("wood_start", 3, false, false),
    WOOD_TAKEN("wood_taken", 2, false, false),
    WOOD_KEPT("wood_kept", 2, false, true),
    HAY_HELP("hay_help", 3, false, false),
    HAY_DONE("hay_done", 2, false, true),
    ORE_FOLLOWUP("ore_followup", 3, false, false),  // rompes la mena que te señaló
    ORE_DIAMOND_FOLLOWUP("ore_diamond_followup", 2, false, false),
    HURT("hurt", 7, true, false),  // la hieren
    HURT_LOW("hurt_low", 3, true, false),  // la hieren y le queda poca vida
    FOOD_ASK("food_ask", 5, false, false),  // débil, te pide comida
    FOOD_HUNT("food_hunt", 3, false, false),
    WEAK("weak", 3, false, false),
    FALL_DANGER("fall_danger", 3, false, false),  // te tiras a un hueco y ella no aguantaría la caída
    GEAR_FOOD("gear_food", 7, false, false),  // le pones comida en su bolsa desde su inventario
    GEAR_WEAPON("gear_weapon", 7, false, false),  // le cambias el arma de la mano principal
    GEAR_ARMOR("gear_armor", 7, false, false),  // le cambias una pieza de armadura
    PICK_WEAK("pick_weak", 4, false, false),  // avisó de una mena pero su pico no puede romperla
    FOOD_THANKS("food_thanks", 4, false, false),
    REST_WEAK("rest_weak", 3, false, false),  // débil y sin comida: descansa
    FOOD_REJECT("food_reject", 3, false, false),
    EAT_SELF("eat_self", 3, false, true),
    COMBAT_START("combat_start", 4, true, false),
    DEFEND_OWNER("defend_owner", 3, true, false),
    KILL_CHEER("kill_cheer", 3, false, true),
    CREEPER_WARN("creeper_warn", 3, true, false),
    OWNER_HURT("owner_hurt", 3, false, false),
    OWNER_BETTER("owner_better", 2, false, false),
    OWNER_HUNGRY("owner_hungry", 3, false, false),
    OWNER_EATING("owner_eating", 2, false, false),
    OWNER_HIT("owner_hit", 3, false, false),
    OWNER_HIT_AGAIN("owner_hit_again", 3, false, false),
    FORGIVE("forgive", 3, false, false),
    CALL_REPLY("call_reply", 4, false, false),  // responde a tu G
    CALL_REPLY_URGENT("call_reply_urgent", 3, false, false),  // responde a tu G cuando estás en peligro
    CALL_SPAM("call_spam", 3, false, false),
    AWAY_REPLY("away_reply", 3, false, false),  // responde a tu B
    AWAY_REPLY_URGENT("away_reply_urgent", 3, false, false),  // responde a tu B cuando estás en peligro
    AWAY_SPAM("away_spam", 2, false, false),
    RETURN_HELLO("return_hello", 3, false, false),
    FOOD_GIVE("food_give", 3, false, false),  // te da comida de su bolsa
    REST_IDLE("rest_idle", 3, false, true),
    REST_END("rest_end", 3, false, false),
    SIT_TOGETHER("sit_together", 3, false, false),
    DIVE_START("dive_start", 2, false, true),
    DROWNING("drowning", 2, true, false),
    BREATH("breath", 2, true, false),
    MIMIC("mimic", 3, false, true),
    STRAY_LEAVE("stray_leave", 2, false, true),
    STRAY_RETURN("stray_return", 3, false, true),
    JOIN_WORLD("join_world", 4, false, false),
    NIGHT("night", 3, false, true),
    DAWN("dawn", 3, false, true),
    RAIN("rain", 3, false, true),
    NETHER("nether", 2, false, true),
    DEEP_CAVE("deep_cave", 2, false, true),
    IDLE("idle", 6, false, true),
    ITEM_FOUND("item_found", 3, false, true);

    private final String id;
    private final int variants;
    private final boolean overlap;
    private final boolean ambient;

    AshaLine(String id, int variants, boolean overlap, boolean ambient) {
        this.id = id;
        this.variants = variants;
        this.overlap = overlap;
        this.ambient = ambient;
    }

    public String id() {
        return id;
    }

    public int variants() {
        return variants;
    }

    // true = puede sonar a la vez que otras voces (gritos de dolor, avisos urgentes...)
    public boolean overlap() {
        return overlap;
    }

    // true = charla de relleno: si ya suena otra voz, se descarta en vez de esperar en la cola
    public boolean ambient() {
        return ambient;
    }

    // Clave de idioma del subtítulo de la variante número "variant" (empezando en 1)
    public String subtitleKey(int variant) {
        return "comfyscompanions.asha." + id + "." + variant;
    }

    // Nombre del evento de sonido de la variante número "variant" (empezando en 1)
    public String soundName(int variant) {
        return "asha." + id + "." + variant;
    }

    // Clave de esa variante en durations.json
    public String durationKey(int variant) {
        return "asha." + id + "." + variant;
    }
}
