package com.comfyghoster.comfysvoice;

import java.util.EnumMap;
import java.util.Map;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod. Los comentarios (.comment) aparecen en el archivo .toml que ve el jugador
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue VOLUME = BUILDER
            .comment("Volume of the voice sounds (1.0 = normal). Higher values can also be heard from further away")
            .defineInRange("volume", 1.0, 0.0, 4.0);

    public static final ModConfigSpec.IntValue COOLDOWN_MS = BUILDER
            .comment("Minimum time between two voice sounds of the same player, in milliseconds (1000 = 1 second). Prevents sounds from overlapping")
            .defineInRange("cooldownMs", 700, 0, 5000);

    public static final ModConfigSpec.IntValue HOLD_ATTACK_INTERVAL_MS = BUILDER
            .comment("While holding the attack button, a new attack voice plays every this many milliseconds. Keep it higher than cooldownMs")
            .defineInRange("holdAttackIntervalMs", 1000, 0, 5000);

    public static final ModConfigSpec.DoubleValue HEAVY_DAMAGE = BUILDER
            .comment("Damage (in half hearts) from which the 'heavy hurt' voice is used instead of the normal one. 6 = three hearts")
            .defineInRange("heavyDamage", 6.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue PANT_START_SECONDS = BUILDER
            .comment("Seconds of continuous sprinting before the character starts panting")
            .defineInRange("pantStartSeconds", 30, 1, 120);

    public static final ModConfigSpec.IntValue PANT_INTERVAL_SECONDS = BUILDER
            .comment("Seconds between two pants while still sprinting")
            .defineInRange("pantIntervalSeconds", 4, 1, 60);

    public static final ModConfigSpec.IntValue BURN_INTERVAL_SECONDS = BUILDER
            .comment("While burning, the burn voice plays when you catch fire and then every this many seconds")
            .defineInRange("burnIntervalSeconds", 3, 1, 60);

    public static final ModConfigSpec.IntValue PROJECTILE_FAR_DISTANCE = BUILDER
            .comment("Distance in blocks between the shooter and you from which a projectile hit counts as 'far' (loud scream) instead of 'near' (stifled grunt)")
            .defineInRange("projectileFarDistance", 10, 1, 128);

    public static final ModConfigSpec.IntValue HUNGER_FOOD_LEVEL = BUILDER
            .comment("The hunger voice plays once when your food level drops to this value or lower (20 = full bar, 6 = the point where you can no longer sprint)")
            .defineInRange("hungerFoodLevel", 6, 0, 20);

    public static final ModConfigSpec.BooleanValue ATTACK_SYNC = BUILDER
            .comment("Wait for the weapon to recharge before playing another attack voice: the minimum time between two attack sounds follows the attack speed of what you hold (an axe is slow, fists are fast). Keeps the voice in step with the attack animation (also with Better Combat)")
            .define("attackSync", true);

    public static final ModConfigSpec.DoubleValue ATTACK_SYNC_FACTOR = BUILDER
            .comment("Fraction of the weapon recharge time to wait between attack voices (1.0 = the full recharge, 0.8 = a bit earlier so the next swing is never missed)")
            .defineInRange("attackSyncFactor", 0.9, 0.1, 2.0);

    public static final ModConfigSpec.IntValue JUMP_STREAK_WINDOW_MS = BUILDER
            .comment("Jumps closer together than this many milliseconds count as one streak of consecutive jumps (pillar jumping, bridging...)")
            .defineInRange("jumpStreakWindowMs", 1500, 100, 10000);

    public static final ModConfigSpec.DoubleValue JUMP_SKIP_STEP = BUILDER
            .comment("Each consecutive jump of a streak adds this chance that the jump voice stays silent (0.15 = 15 % on the 2nd jump, 30 % on the 3rd...). 0 = disabled")
            .defineInRange("jumpSkipStep", 0.15, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue JUMP_SKIP_MAX = BUILDER
            .comment("The chance that a jump voice is skipped never goes above this value, however long the streak is")
            .defineInRange("jumpSkipMax", 0.75, 0.0, 1.0);

    // Una probabilidad por cada acción (0.0 = nunca, 1.0 = siempre)
    public static final Map<VoiceAction, ModConfigSpec.DoubleValue> CHANCES = new EnumMap<>(VoiceAction.class);

    static {
        for (VoiceAction action : VoiceAction.values()) {
            CHANCES.put(action, BUILDER
                    .comment("Chance to play the '" + action.id() + "' voice (0.0 = never, 1.0 = always)")
                    .defineInRange(action.chanceConfigKey(), action.defaultChance(), 0.0, 1.0));
        }
    }

    static final ModConfigSpec SPEC = BUILDER.build();
}
