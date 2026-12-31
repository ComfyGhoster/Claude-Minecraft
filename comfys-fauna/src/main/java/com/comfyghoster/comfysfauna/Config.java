package com.comfyghoster.comfysfauna;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Fauna (config/comfysfauna-common.toml)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue STANDABLE_ANIMALS = BUILDER
            .comment("Standable animals: you can jump on a pig (and the animals in the comfysfauna:standable tag) and stay on top; it squashes",
                    "and bounces you, carries you as it walks and cushions your fall")
            .define("standablePigs", true);

    public static final ModConfigSpec.DoubleValue BOUNCE_STRENGTH = BUILDER
            .comment("How high the animal bounces you when you land on it (0 = no bounce, just stand)")
            .defineInRange("bounceStrength", 1.0, 0.0, 3.0);

    public static final ModConfigSpec.BooleanValue PIG_SOUND = BUILDER
            .comment("The animal squeals when you land on it")
            .define("pigSound", true);

    public static final ModConfigSpec.BooleanValue MOBS_STAND = BUILDER
            .comment("Other creatures (not only players) can also stand on these animals. Off by default: it can block their paths")
            .define("standableForMobs", false);

    public static final ModConfigSpec SPEC = BUILDER.build();

    // Copia rápida (la colisión se consulta muchísimas veces por tick: leer la config cada vez sería caro)
    public static volatile boolean standable = true;
    public static volatile boolean mobsStand;

    private Config() {
    }

    static void onLoad(ModConfigEvent.Loading event) {
        refresh(event);
    }

    static void onReload(ModConfigEvent.Reloading event) {
        refresh(event);
    }

    private static void refresh(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SPEC) {
            standable = STANDABLE_ANIMALS.get();
            mobsStand = MOBS_STAND.get();
        }
    }
}
