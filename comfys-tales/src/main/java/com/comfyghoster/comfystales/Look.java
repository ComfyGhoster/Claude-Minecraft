package com.comfyghoster.comfystales;

import java.util.UUID;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// EL ASPECTO que se elige en "Personalizar" (client/PersonalizeScreen): la skin (un PNG de 64x64; vacío = la de su cuenta), si es de brazos finos, si se ve
// la ropa pintada en ella (si no, solo su cabeza y su tono de piel: el cuerpo lo viste el guardarropa) y qué piezas de la armadura no se dibujan
// (bits: 1 casco, 2 peto, 4 pantalones, 8 botas; protegen igual). Lo guarda cada uno en su ordenador y se lo cuenta al servidor, que lo reparte
public record Look(byte[] skin, boolean slim, boolean clothes, int hidden) {
    // Una skin normal ocupa de 1 a 6 KB; con esto sobra, y un mensaje al servidor no puede pasar de 32 KB
    public static final int MAX_BYTES = 24 * 1024;
    public static final int SIZE = 64;
    public static final Look DEFAULT = new Look(new byte[0], false, false, 0);

    public static final StreamCodec<ByteBuf, Look> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(MAX_BYTES), Look::skin, ByteBufCodecs.BOOL,
            Look::slim, ByteBufCodecs.BOOL, Look::clothes, ByteBufCodecs.VAR_INT, Look::hidden, Look::new);

    public boolean hasSkin() {
        return skin.length > 0;
    }

    public boolean hides(int armorBit) {
        return (hidden & 1 << armorBit) != 0;
    }

    public Look sanitized() {
        return new Look(isSkinPng(skin) ? skin : new byte[0], slim, clothes, hidden & 15);
    }

    // ¿Es de verdad un PNG de 64x64? Se mira solo la cabecera (firma y medidas), sin abrir la imagen: lo comprueban el servidor y quien lo recibe
    public static boolean isSkinPng(byte[] data) {
        int[] start = { 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, 0, SIZE, 0, 0, 0, SIZE };
        if (data.length < 57 || data.length > MAX_BYTES) {
            return false;
        }
        for (int i = 0; i < start.length; i++) {
            if ((data[i] & 0xFF) != start[i]) {
                return false;
            }
        }
        return true;
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, name));
    }

    // Cliente -> servidor: "este es mi aspecto"
    public record Set(Look look) implements CustomPacketPayload {
        public static final Type<Set> TYPE = typeOf("look_set");
        public static final StreamCodec<ByteBuf, Set> CODEC = StreamCodec.composite(STREAM_CODEC, Set::look, Set::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> los que le ven (y él)
    public record Sync(UUID player, Look look) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = typeOf("look_sync");
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Sync::player, STREAM_CODEC, Sync::look, Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
