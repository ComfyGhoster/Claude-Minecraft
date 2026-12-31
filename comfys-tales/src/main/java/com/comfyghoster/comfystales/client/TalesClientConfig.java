package com.comfyghoster.comfystales.client;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del cliente (archivo config/comfystales-client.toml). Solo existe en el ordenador de cada jugador
public final class TalesClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue STORY_MENU = BUILDER
            .comment("Replace Minecraft's main menu with the cinematic story menu (forest, your character, menu on the side)")
            .define("storyMenu", true);

    public static final ModConfigSpec.BooleanValue INTRO = BUILDER
            .comment("Play the intro when the game starts (after the loading screen): your recorded intro",
                    "(/comfystales intro grabar) or the built-in cave exit. It ends on the main menu panorama")
            .define("intro", true);
    public static final ModConfigSpec.BooleanValue LOADING = BUILDER
            .comment("Use the Comfy's Tales loading screens: game loading (instead of the NeoForge/Mojang one), world generation,",
                    "terrain loading and saving")
            .define("loadingScreens", true);

    public static final ModConfigSpec.BooleanValue SHOW_ABILITY_HUD = BUILDER
            .comment("Draw the circular ability dial at the bottom right of the screen")
            .define("showAbilityHud", true);

    public static final ModConfigSpec.BooleanValue UNDERWEAR_BODY = BUILDER
            .comment("Draw every player's body in underwear (with the skin tone of their face) instead of the clothes painted on",
                    "their skin, so the Comfy's Tales garments from the wardrobe are what they wear. Off = the normal skin")
            .define("underwearBody", true);

    public static final ModConfigSpec.BooleanValue DEER_STEP_ANIMATION = BUILDER
            .comment("Elves run with the deer-step hop animation. Off = their normal running animation (or another mod's)")
            .define("deerStepAnimation", true);

    public static final ModConfigSpec.BooleanValue ABILITY_ANIMATION = BUILDER
            .comment("Players play an arm animation when casting an ability (like the elf's roots)")
            .define("abilityAnimation", true);

    public static final ModConfigSpec.BooleanValue FACES = BUILDER
            .comment("Animated faces: eyes that blink, mouths that move when talking (Comfy's Thoughts, Comfy's Voice, Plasmo Voice, Simple Voice",
                    "Chat) and expressions with a custom face. Off = the faces of the skins, still")
            .define("animatedFaces", true);

    public static final ModConfigSpec.BooleanValue GALLERY_DARK = BUILDER
            .comment("Dark mode for the screenshot gallery (the sun / moon button at the top) and the clothing slots of the inventory")
            .define("galleryDarkMode", false);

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

    public static boolean loadingScreens() {
        return !SPEC.isLoaded() || LOADING.get();
    }

    public static boolean intro() {
        return !SPEC.isLoaded() || INTRO.get();
    }

    public static boolean underwearBody() {
        return (!SPEC.isLoaded() || UNDERWEAR_BODY.get()) && ClientWardrobe.serverHasTales();
    }

    public static boolean deerStepAnimation() {
        return !SPEC.isLoaded() || DEER_STEP_ANIMATION.get();
    }

    public static boolean abilityAnimation() {
        return !SPEC.isLoaded() || ABILITY_ANIMATION.get();
    }

    public static boolean darkMode() {
        return SPEC.isLoaded() && GALLERY_DARK.get();
    }

    public static String lastRace() {
        return SPEC.isLoaded() ? LAST_RACE.get() : "human";
    }
}
