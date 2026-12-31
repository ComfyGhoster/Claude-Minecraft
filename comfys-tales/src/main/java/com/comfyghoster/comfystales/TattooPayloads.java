package com.comfyghoster.comfystales;

import java.util.UUID;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Los mensajes de los TATUAJES: los de cada jugador (a todos los que le ven) y los tuyos (al servidor, desde la pantalla de creación)
public final class TattooPayloads {
    private TattooPayloads() {
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, name));
    }

    // Servidor -> cliente: los tatuajes de este jugador
    public record Sync(UUID player, Tattoos tattoos) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = typeOf("tattoo_sync");
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Sync::player,
                Tattoos.STREAM_CODEC, Sync::tattoos, Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: "estos son mis tatuajes"
    public record Set(Tattoos tattoos) implements CustomPacketPayload {
        public static final Type<Set> TYPE = typeOf("tattoo_set");
        public static final StreamCodec<ByteBuf, Set> CODEC = StreamCodec.composite(Tattoos.STREAM_CODEC, Set::tattoos, Set::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
