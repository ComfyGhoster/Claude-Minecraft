package com.comfyghoster.comfysscarymonsters;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones solo visuales (archivo config/comfysscarymonsters-client.toml): cada jugador elige las suyas
public class ClientConfig {
    // Qué hacer con Entity Model Features (Fresh Animations) mientras un zombi está en una animación de este mod
    public enum FreshAnimationsMode {
        // Pausar sus animaciones en ese zombi: se sigue viendo su modelo, pero con nuestras posturas
        PAUSE,
        // Dibujar ese zombi con el modelo vanilla mientras dura la animación (por si el modelo del pack se ve roto)
        VANILLA_MODEL,
        // No tocar EMF (lo más probable es que entonces nuestras animaciones no se vean)
        OFF
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.EnumValue<FreshAnimationsMode> FRESH_ANIMATIONS_MODE = BUILDER
            .comment("What to do with resource pack animations (Entity Model Features, e.g. Fresh Animations) while a zombie",
                    "is in one of this mod's animations (crawling, roaring...): PAUSE them, draw that zombie with the",
                    "VANILLA_MODEL, or leave them alone (OFF)")
            .defineEnum("freshAnimationsMode", FreshAnimationsMode.PAUSE);

    public static final ModConfigSpec.BooleanValue GRAB_CAMERA_SHAKE = BUILDER
            .comment("While a zombie has you grabbed the camera shakes and sways as you struggle (with a jolt on each bite)")
            .define("grabCameraShake", true);

    public static final ModConfigSpec.BooleanValue GRAB_HEAD_JERKS = BUILDER
            .comment("While a zombie rides on your head it yanks it around: your view jerks now and then (you can fight it with the mouse)")
            .define("grabHeadJerks", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }
}
