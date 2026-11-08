package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: "el jugador con este id empuja con el escudo" (leftArm = el escudo va en el brazo izquierdo),
// para que lo vea él y todos los que le tienen a la vista
public record ShieldBashPayload(int entityId, boolean leftArm) implements CustomPacketPayload {
    public static final Type<ShieldBashPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "shield_bash"));
    public static final StreamCodec<ByteBuf, ShieldBashPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShieldBashPayload::entityId,
            ByteBufCodecs.BOOL, ShieldBashPayload::leftArm,
            ShieldBashPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
