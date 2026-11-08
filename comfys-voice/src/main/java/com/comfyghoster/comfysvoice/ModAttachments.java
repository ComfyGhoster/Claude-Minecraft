package com.comfyghoster.comfysvoice;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// Los "attachments" son datos extra que NeoForge nos deja pegar a una entidad, en este caso al jugador
public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ComfysVoice.MODID);

    // La voz elegida. Por defecto es la de hombre. Se guarda en el mundo (serialize) y se conserva al morir (copyOnDeath)
    public static final Supplier<AttachmentType<VoiceType>> VOICE = ATTACHMENT_TYPES.register("voice",
            () -> AttachmentType.builder(() -> VoiceType.MALE).serialize(VoiceType.CODEC).copyOnDeath().build());

    // Qué variante sonó la última vez en cada acción, para no repetir el mismo sonido dos veces seguidas.
    // No hace falta guardarlo
    public static final Supplier<AttachmentType<Map<VoiceAction, Integer>>> LAST_VARIANT = ATTACHMENT_TYPES.register("last_variant",
            () -> AttachmentType.<Map<VoiceAction, Integer>>builder(() -> new EnumMap<>(VoiceAction.class)).build());

    // Datos temporales: correr, respirar y qué voz suena ahora (ver VoiceState). No hace falta guardarlos
    public static final Supplier<AttachmentType<VoiceState>> STATE = ATTACHMENT_TYPES.register("state",
            () -> AttachmentType.builder(VoiceState::new).build());

    private ModAttachments() {
    }
}
