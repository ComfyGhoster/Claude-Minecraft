package com.comfyghoster.comfyscombat;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

// Servidor -> quienes lo ven: un tridente clavado en un techo o una pared empieza a soltarse (loose = false) o se suelta, desde dónde y con qué velocidad
public record TridentPayload(int trident, boolean loose, Vec3 at, Vec3 velocity) implements CustomPacketPayload {
    public static final Type<TridentPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "trident"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Vec3> VEC = StreamCodec.of((buf, v) -> buf.writeVec3(v), buf -> buf.readVec3());
    public static final StreamCodec<RegistryFriendlyByteBuf, TridentPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT,
            TridentPayload::trident, ByteBufCodecs.BOOL, TridentPayload::loose, VEC, TridentPayload::at, VEC, TridentPayload::velocity, TridentPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
