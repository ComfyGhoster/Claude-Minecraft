package com.comfyghoster.comfysbehaviours;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Behaviours: una por mecánica. COMMON: el servidor y los jugadores deben tener el mismo valor (si una
// colisión no coincide, el servidor corrige el movimiento del jugador)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue FENCE_HITBOX = BUILDER
            .comment("Jumpable fences: for players, fences, fence gates and walls only collide up to their visible height (1 block instead of",
                    "1.5), so you can jump over them and stand on top without floating. Mobs and animals still get the tall collision")
            .define("fenceHitbox", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
