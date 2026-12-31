package com.comfyghoster.comfysmodmenu;

import net.neoforged.neoforge.common.ModConfigSpec;

// Lo que recuerda la lista de mods entre partidas
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // Modo noche (el botón del sol / la luna, arriba)
    public static final ModConfigSpec.BooleanValue DARK_MODE = BUILDER
            .comment("Dark mode for the mod list (the sun / moon button at the top)")
            .define("darkMode", false);

    // Sustituir la pantalla de Mods (la de NeoForge y la de otros mods de lista de mods)
    public static final ModConfigSpec.BooleanValue REPLACE_MOD_LIST = BUILDER
            .comment("Replace the Mods screen (NeoForge's and other mod list mods') with Comfy's Mod Menu")
            .define("replaceModList", true);

    // Buscar en Modrinth si los mods tienen una versión nueva (una vez por partida, al abrir la lista de mods)
    public static final ModConfigSpec.BooleanValue CHECK_UPDATES = BUILDER
            .comment("Check Modrinth for mod updates (once per session, when the mod list is opened)")
            .define("checkUpdates", true);

    // Conectarse a Modrinth. Apagado, el mod no usa internet: ni tienda, ni páginas, ni categorías, ni avisos de versión
    public static final ModConfigSpec.BooleanValue USE_MODRINTH = BUILDER
            .comment("Connect to Modrinth (shop, mod pages, categories and update checks). Off: this mod never uses the internet")
            .define("useModrinth", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
