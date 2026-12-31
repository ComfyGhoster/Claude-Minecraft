package com.comfyghoster.comfysatlas.network;

import com.comfyghoster.comfysatlas.ComfysAtlas;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Jugador → servidor: "llévame a este lugar del mapa", en la dimensión donde está. Va sin altura: el mapa no la guarda, y el suelo lo
// busca el servidor, que también comprueba que puede hacerlo
public record MapTeleportPayload(int x, int z) implements CustomPacketPayload {
    public static final Type<MapTeleportPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "map_teleport"));
    public static final StreamCodec<FriendlyByteBuf, MapTeleportPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MapTeleportPayload::x,
            ByteBufCodecs.VAR_INT, MapTeleportPayload::z,
            MapTeleportPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
