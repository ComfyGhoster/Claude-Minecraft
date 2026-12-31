package com.comfyghoster.comfystales;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import net.minecraft.world.item.ItemStack;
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

    // Si aún puede mandar la cara y los tatuajes del personaje que se está creando (una vez cada uno; llegan justo detrás de la raza)
    public static final Supplier<AttachmentType<Boolean>> CAN_SET_FACE = ATTACHMENTS.register("can_set_face",
            () -> AttachmentType.builder(() -> false).build());
    public static final Supplier<AttachmentType<Boolean>> CAN_SET_TATTOOS = ATTACHMENTS.register("can_set_tattoos",
            () -> AttachmentType.builder(() -> false).build());

    // Hasta qué tick del mundo está en recarga cada habilidad activa. Se guarda con el jugador: así cada mundo tiene sus recargas y no se
    // saltan saliendo y volviendo a entrar
    public static final Supplier<AttachmentType<Map<String, Long>>> COOLDOWNS = ATTACHMENTS.register("ability_cooldowns",
            () -> AttachmentType.<Map<String, Long>>builder(() -> Map.of()).serialize(Codec.unboundedMap(Codec.STRING, Codec.LONG))
                    .copyOnDeath().build());

    // Los bastones que un elfo no pierde al morir, desde que muere hasta que reaparece (ElfStaff). Se guardan con el jugador muerto: si cierra
    // el juego antes de reaparecer, le siguen esperando
    public static final Supplier<AttachmentType<List<ItemStack>>> KEPT_STAFFS = ATTACHMENTS.register("kept_staffs",
            () -> AttachmentType.<List<ItemStack>>builder(() -> List.of()).serialize(ItemStack.CODEC.listOf()).build());

    private ModAttachments() {
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
    }
}
