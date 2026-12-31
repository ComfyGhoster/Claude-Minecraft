package com.comfyghoster.comfyscinematics;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Jugador -> servidor: "paso a esta fase de mi caída" (1 = empiezo a caer, 2 = tumbado, 3 = levantándome, 0 = terminé). El servidor se lo
// cuenta a los demás, hace gritar al jugador mientras cae y le quita la invulnerabilidad al terminar
public record FallStagePayload(int mode) implements CustomPacketPayload {
    public static final Type<FallStagePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "fall_stage"));
    public static final StreamCodec<ByteBuf, FallStagePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FallStagePayload::mode,
            FallStagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}