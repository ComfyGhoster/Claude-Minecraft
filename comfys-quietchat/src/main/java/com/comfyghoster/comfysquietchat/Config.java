package com.comfyghoster.comfysquietchat;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod (archivo config/comfysquietchat-client.toml). También se editan dentro del juego:
// menú Mods > Comfy's Quiet Chat > Config. Los textos de esa pantalla están en lang/ (comfysquietchat.configuration.*)
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue HIDE_VANILLA_CHAT = BUILDER
            .comment("Hide the vanilla chat messages that pop up at the bottom-left of the screen",
                    "(e.g. \"Respawn point set\"). Chat mods with their own window, like E33Chat, keep working")
            .define("hideVanillaChat", true);

    public static final ModConfigSpec.BooleanValue SHOW_WHILE_TYPING = BUILDER
            .comment("Still show the vanilla chat while the VANILLA chat screen is open (typing with T).",
                    "Only matters if you turn your chat mod off; E33Chat's own window is not affected by this")
            .define("showWhileTyping", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
