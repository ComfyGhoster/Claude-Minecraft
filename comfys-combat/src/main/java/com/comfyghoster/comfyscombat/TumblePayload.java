package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> el derribado y quienes le ven: en qué fase del DERRIBO está (Tumble.Phase: en el aire, tirado, levantándose,
// levantándose de un salto, recuperado al caer, o NONE = ya de pie), hacia dónde salió despedido (grados, para la animación) y la variante:
// en el aire y tirado, qué derribo es (Tumble.VARIANT_*: golpe fuerte o barrida); en la recuperación, hacia dónde rueda (Tumble.TECH_*)
public record TumblePayload(int entityId, int phase, float yaw, int variant) implements CustomPacketPayload {
    public static final Type<TumblePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tumble"));
    public static final StreamCodec<ByteBuf, TumblePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TumblePayload::entityId,
            ByteBufCodecs.VAR_INT, TumblePayload::phase,
            ByteBufCodecs.FLOAT, TumblePayload::yaw,
            ByteBufCodecs.VAR_INT, TumblePayload::variant,
            TumblePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
