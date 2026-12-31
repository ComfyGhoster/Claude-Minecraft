package com.comfyghoster.comfyscore;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Core: config/comfyscore-client.toml (solo del cliente: son de cómo se ve el juego).
// OJO: sus nombres ("limbBends"...) los lee Comfy's HUD en su pestaña Animaciones; no renombrarlos.
// Las tres venían de Comfy's Movements (limbBends y las de primera persona) y de Comfy's Combat (las de primera persona): la primera vez
// se copian los valores que tenía el jugador (ver client/ConfigMigration)
public final class CoreConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // LOS DOBLECES (codos y rodillas con bendy-lib) de TODAS las animaciones de Player Animator: apagado, las extremidades se quedan
    // rectas (ver client/BendGate, por donde pasan todos los dobleces)
    public static final ModConfigSpec.BooleanValue LIMB_BENDS = BUILDER
            .comment("Bent elbows and knees in the animations of the Comfy's mods (and any other Player Animator animation).",
                    "Off = arms and legs stay straight (like vanilla)")
            .define("limbBends", true);

    // El AHORRO de los dobleces (client/BendGate): más lejos de la cámara que esto, o más pequeños que este ángulo, no se calculan (no se
    // notarían). Antes eran fijos (32 bloques y 2°)
    public static final ModConfigSpec.DoubleValue BEND_MAX_DISTANCE = BUILDER
            .comment("Elbows and knees of characters farther than this (blocks) from the camera are drawn straight, to save work",
                    "(at that distance a bent knee is a couple of pixels). Higher = bends visible from farther away, a bit slower")
            .defineInRange("bendMaxDistance", 32.0, 8.0, 256.0);

    public static final ModConfigSpec.DoubleValue BEND_MIN_ANGLE = BUILDER
            .comment("Bends smaller than this (degrees) are drawn straight, to save work. 0 = draw every bend")
            .defineInRange("bendMinAngle", 2.0, 0.0, 15.0);

    // Brazos en primera persona (client/FirstPersonArms): durante ataques y movimientos de los mods Comfy's se ven tus brazos animados.
    // Sin efecto si está Comfy's First Person (que lleva su propia primera persona)
    public static final ModConfigSpec.BooleanValue FIRST_PERSON_ANIMATIONS = BUILDER
            .comment("First-person animations: during Comfy's attacks and moves (punches, sword, guard, dash, wall moves, vault...) you see",
                    "your real animated arms instead of the usual hands. Not used with Comfy's First Person (it has its own).",
                    "Turns itself off if the First-person Model mod is installed")
            .define("firstPersonAnimations", true);

    public static final ModConfigSpec.BooleanValue FIRST_PERSON_YIELD_TO_PUNCHY = BUILDER
            .comment("With Punchy (Punchy Moves / Punchy First Person) installed: the first-person arms only take over during attacks and",
                    "moves; walking, idle, swimming, eating... are left to Punchy")
            .define("firstPersonYieldToPunchy", true);

    public static final ModConfigSpec CLIENT_SPEC = BUILDER.build();

    private CoreConfig() {
    }
}
