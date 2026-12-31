package com.comfyghoster.comfystales;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// Datos pegados a cada jugador (NeoForge los llama "attachments")
public final class ModAttachments {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ComfysTales.MODID);

    // La raza elegida ("" = todavía ninguna). Se guarda en el mundo y se conserva al morir
    public static final Supplier<AttachmentType<String>> RACE = ATTACHMENTS.register("race",
            () -> AttachmentType.builder(() -> "").serialize(Codec.STRING).copyOnDeath().build());

    // Cómo es su personaje (pantalla de creación). Se guarda en el mundo y se conserva al morir
    public static final Supplier<AttachmentType<Appearance>> APPEARANCE = ATTACHMENTS.register("appearance",
            () -> AttachmentType.builder(() -> Appearance.DEFAULT).serialize(Appearance.CODEC).copyOnDeath().build());

    // Su cara (pantalla de creación, pestaña "Cara"). Se guarda en el mundo y se conserva al morir
    public static final Supplier<AttachmentType<Face>> FACE = ATTACHMENTS.register("face",
            () -> AttachmentType.builder(() -> Face.DEFAULT).serialize(Face.CODEC).copyOnDeath().build());

    // Sus tatuajes (pantalla de creación, pestaña "Tatuajes"). Se guardan en el mundo y se conservan al morir
    public static final Supplier<AttachmentType<Tattoos>> TATTOOS = ATTACHMENTS.register("tattoos",
            () -> AttachmentType.builder(() -> Tattoos.NONE).serialize(Tattoos.CODEC).copyOnDeath().build());

    // El guardarropa: las prendas aprendidas y las puestas. Se guarda en el mundo y se conserva al morir
    public static final Supplier<AttachmentType<WardrobeData>> WARDROBE = ATTACHMENTS.register("wardrobe",
            () -> AttachmentType.builder(() -> WardrobeData.EMPTY).serialize(WardrobeData.CODEC).copyOnDeath().build());

    // Si ahora mismo puede elegir (o cambiar) de raza. No se guarda: solo dura mientras la pantalla está abierta.
    // Más adelante lo activará el lago mítico
    public static final Supplier<AttachmentType<Boolean>> CAN_CHOOSE = ATTACHMENTS.register("can_choose",
            () -> AttachmentType.builder(() -> false).build());

    private ModAttachments() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
    }
}
