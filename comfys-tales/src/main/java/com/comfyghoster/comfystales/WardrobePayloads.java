package com.comfyghoster.comfystales;

import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Los mensajes del guardarropa entre cliente y servidor
public final class WardrobePayloads {
    private WardrobePayloads() {
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, name));
    }

    // Servidor -> cliente: "abre la pantalla del guardarropa"
    public record Open() implements CustomPacketPayload {
        public static final Type<Open> TYPE = typeOf("open_wardrobe");
        public static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.unit(new Open());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> cliente: tu guardarropa (las prendas que has aprendido y las que llevas puestas)
    public record Mine(List<String> learned, List<String> equipped) implements CustomPacketPayload {
        public static final Type<Mine> TYPE = typeOf("wardrobe_mine");
        public static final StreamCodec<ByteBuf, Mine> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Mine::learned,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Mine::equipped, Mine::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> cliente: lo que lleva puesto un jugador (el tuyo o uno que tienes cerca), para dibujarlo
    public record Worn(int entityId, List<String> equipped) implements CustomPacketPayload {
        public static final Type<Worn> TYPE = typeOf("wardrobe_worn");
        public static final StreamCodec<ByteBuf, Worn> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Worn::entityId,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Worn::equipped, Worn::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: clic en un hueco de la barra de ropa del inventario (slot = Garments.Slot; shift = con mayúsculas)
    public record ClickSlot(int slot, boolean shift) implements CustomPacketPayload {
        public static final Type<ClickSlot> TYPE = typeOf("wardrobe_click_slot");
        public static final StreamCodec<ByteBuf, ClickSlot> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ClickSlot::slot,
                ByteBufCodecs.BOOL, ClickSlot::shift, ClickSlot::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: mayúsculas + clic en una prenda del inventario (menuSlot = el número de hueco del menú abierto): ponérsela
    public record WearFromSlot(int menuSlot) implements CustomPacketPayload {
        public static final Type<WearFromSlot> TYPE = typeOf("wardrobe_wear_from_slot");
        public static final StreamCodec<ByteBuf, WearFromSlot> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, WearFromSlot::menuSlot, WearFromSlot::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor (antiguo, de la pantalla del guardarropa): ya no hace nada (la ropa se pone desde el inventario)
    public record Toggle(String garment) implements CustomPacketPayload {
        public static final Type<Toggle> TYPE = typeOf("wardrobe_toggle");
        public static final StreamCodec<ByteBuf, Toggle> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), Toggle::garment, Toggle::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
