package com.comfyghoster.comfysvoice;

import com.mojang.serialization.Codec;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

// Los tipos de voz que puede tener un jugador. Para añadir una voz nueva basta con añadirla aquí,
// más su entrada en sounds.json y sus traducciones en lang/
public enum VoiceType implements StringRepresentable {
    NONE("none"),
    MALE("male"),
    FEMALE("female"),
    ELF("elf");        // la voz del elfo: Comfy's Tales la pone sola al elegir la raza elfo

    // El Codec sirve para guardar y leer la voz en el archivo del jugador (dentro del mundo)
    public static final Codec<VoiceType> CODEC = StringRepresentable.fromEnum(VoiceType::values);

    private final String name;

    VoiceType(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    // La voz que suena cuando a esta le falta el audio de una acción (así nunca se queda en silencio mientras se graban los
    // audios que faltan). null = sin respaldo (la voz femenina sigue callada donde no tiene sonidos)
    public VoiceType fallback() {
        return this == ELF ? MALE : null;
    }

    // Nombre traducido para mostrar en el chat (ver voice.comfysvoice.* en lang/). Si quien lo lee no tiene el mod, ve el nombre interno
    public Component displayName() {
        return Component.translatableWithFallback("voice.comfysvoice." + name, name);
    }
}
