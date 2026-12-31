package com.comfyghoster.comfysreload;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Reload (config/comfysreload-client.toml)
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Partial reloads when you change resource packs: if only textures (same size), language or sounds change, only that is",
                    "reloaded. Off = always the normal full reload of Minecraft")
            .define("enabled", true);

    public static final ModConfigSpec.BooleanValue SHOW_NOTICE = BUILDER
            .comment("Show a small notice after changing packs: how many textures were swapped and how long it took, or why a full reload",
                    "was needed")
            .define("showNotice", true);

    public static final ModConfigSpec.BooleanValue MEMORY_GUARD = BUILDER
            .comment("Before a full reload, check that there is enough free memory. If not, do not reload (the game would close with",
                    "OutOfMemoryError): the new pack list is kept and applied on restart, or in the main menu if it fits there")
            .define("memoryGuard", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }

    // (si la configuración aún no está cargada, se usa el valor por defecto)
    public static boolean enabled() {
        return !SPEC.isLoaded() || ENABLED.get();
    }

    public static boolean showNotice() {
        return !SPEC.isLoaded() || SHOW_NOTICE.get();
    }

    public static boolean memoryGuard() {
        return !SPEC.isLoaded() || MEMORY_GUARD.get();
    }
}
