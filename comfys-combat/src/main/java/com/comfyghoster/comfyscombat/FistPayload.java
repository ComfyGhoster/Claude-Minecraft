package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: "doy este golpe de este combo" o "levanto / bajo la guardia". "target" es la id de la entidad a
// la que apunta el golpe (el enemigo fijado o el más cercano delante), o -1 si no hay: el servidor la comprueba y, si vale, el
// golpe va a ella aunque el cono no la alcance del todo
public record FistPayload(int action, int combo, int step, int target) implements CustomPacketPayload {
    public static final Type<FistPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fist"));
    public static final StreamCodec<ByteBuf, FistPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FistPayload::action,
            ByteBufCodecs.VAR_INT, FistPayload::combo,
            ByteBufCodecs.VAR_INT, FistPayload::step,
            ByteBufCodecs.INT, FistPayload::target,
            FistPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
