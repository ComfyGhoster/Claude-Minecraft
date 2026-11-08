package com.comfyghoster.comfystales.client;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del cliente (archivo config/comfystales-client.toml). Solo existe en el ordenador de cada jugador
public final class TalesClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue STORY_MENU = BUILDER
            .comment("Replace Minecraft's main menu with the cinematic story menu (forest, your character, menu on the side)")
            .define("storyMenu", true);

    public static final ModConfigSpec.BooleanValue SHOW_ABILITY_HUD = BUILDER
            .comment("Draw the circular ability dial at the bottom right of the screen")
            .define("showAbilityHud", true);

    // El menú principal no tiene mundo cargado y no sabe qué raza eres: se guarda la última que tuviste para enseñarla
    public static final ModConfigSpec.ConfigValue<String> LAST_RACE = BUILDER
            .comment("The race your character had the last time you played (used by the main menu). You don't need to edit this")
            .define("lastRace", "human");

    public static final ModConfigSpec SPEC = BUILDER.build();

    private TalesClientConfig() {
    }

    // Minecraft abre su primera pantalla dentro de su propio constructor, a veces ANTES de que NeoForge cargue esta config
    // (y leerla entonces hace crashear el juego). Estos lectores usan el valor por defecto mientras no esté cargada
    public static boolean storyMenu() {
        return !SPEC.isLoaded() || STORY_MENU.get();
    }

    public static String lastRace() {
        return SPEC.isLoaded() ? LAST_RACE.get() : "human";
    }
}
