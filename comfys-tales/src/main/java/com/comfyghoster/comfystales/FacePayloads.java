package com.comfyghoster.comfystales;

import java.util.UUID;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Los mensajes de las CARAS: cómo es la cara de cada uno y quién está hablando (para mover su boca en todos los ordenadores)
public final class FacePayloads {
    private FacePayloads() {
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, name));
    }

    // Servidor -> cliente: la cara de este jugador (a él y a todos los que le ven)
    public record Sync(UUID player, Face face) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = typeOf("face_sync");
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Sync::player,
                Face.STREAM_CODEC, Sync::face, Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: "esta es mi cara" (desde la pantalla de creación)
    public record Set(Face face) implements CustomPacketPayload {
        public static final Type<Set> TYPE = typeOf("face_set");
        public static final StreamCodec<ByteBuf, Set> CODEC = StreamCodec.composite(Face.STREAM_CODEC, Set::face, Set::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Cliente -> servidor: "estoy diciendo esto" (los pensamientos de Comfy's Thoughts solo suenan en tu ordenador; así los demás ven
    // moverse tu boca). durationMs: lo que dura, más o menos
    public record Speak(String text, int durationMs) implements CustomPacketPayload {
        public static final Type<Speak> TYPE = typeOf("face_speak");
        public static final StreamCodec<ByteBuf, Speak> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(256), Speak::text,
                ByteBufCodecs.VAR_INT, Speak::durationMs, Speak::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> los que le ven: "este jugador está diciendo esto"
    public record Spoke(int entityId, String text, int durationMs) implements CustomPacketPayload {
        public static final Type<Spoke> TYPE = typeOf("face_spoke");
        public static final StreamCodec<ByteBuf, Spoke> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Spoke::entityId,
                ByteBufCodecs.stringUtf8(256), Spoke::text, ByteBufCodecs.VAR_INT, Spoke::durationMs, Spoke::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
