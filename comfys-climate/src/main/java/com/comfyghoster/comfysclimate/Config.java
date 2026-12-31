package com.comfyghoster.comfysclimate;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones de Comfy's Climate (las del juego: valen para todos los jugadores del mundo)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Turn the cold and heat system on or off")
            .define("enabled", true);

    public static final ModConfigSpec.DoubleValue STRENGTH = BUILDER
            .comment("How strongly the weather affects you (1 = normal, 0.5 = half as much, 2 = twice as much)")
            .defineInRange("strength", 1.0, 0.25, 3.0);

    public static final ModConfigSpec.BooleanValue GAMEPLAY_EFFECTS = BUILDER
            .comment("Soft penalties when you are very cold or very hot: you get hungry sooner and, close to the limit, slowness (cold) or "
                    + "weakness (heat)")
            .define("gameplayEffects", true);

    public static final ModConfigSpec.BooleanValue DAMAGE = BUILDER
            .comment("Freezing or heatstroke damage, only at the very limit (a little every few seconds)")
            .define("damage", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
