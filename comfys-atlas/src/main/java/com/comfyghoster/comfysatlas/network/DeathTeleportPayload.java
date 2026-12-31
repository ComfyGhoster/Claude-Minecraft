package com.comfyghoster.comfysatlas.network;

import com.comfyghoster.comfysatlas.ComfysAtlas;

import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Jugador → servidor: "llévame a este punto de muerte" (dimensión y bloque). El servidor comprueba que puede hacerlo
public record DeathTeleportPayload(GlobalPos pos) implements CustomPacketPayload {
    public static final Type<DeathTeleportPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "death_teleport"));
    public static final StreamCodec<FriendlyByteBuf, DeathTeleportPayload> CODEC = StreamCodec.composite(
            GlobalPos.STREAM_CODEC, DeathTeleportPayload::pos,
            DeathTeleportPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
