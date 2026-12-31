package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: lo que se VE de la esgrima y del parry (lo pinta client.FencingClient). "kind" dice qué es:
// - CUE: el aviso del parry (a = quien va a golpear o el proyectil, value = ticks que faltan para el golpe). Solo al que van a golpear
// - BLOCK: una hoja para el golpe de otra (a = quien para, b = quien golpea, value = guardia que le queda en %)
// - DEFLECT: un parry perfecto (a = quien para, b = el atacante, value = ticks de la pausa de impacto); DEFLECT_GOOD, uno bueno
// - OPEN: alguien queda abierto (a = el abierto, b = quien lo abrió, value = ticks que dura)
// - POISE: la guardia de "a" vale "value" % (al que golpea, para el indicador junto a la mira)
public record FencingFxPayload(int kind, int a, int b, int value) implements CustomPacketPayload {
    public static final Type<FencingFxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fencing_fx"));
    public static final StreamCodec<ByteBuf, FencingFxPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FencingFxPayload::kind,
            ByteBufCodecs.VAR_INT, FencingFxPayload::a,
            ByteBufCodecs.VAR_INT, FencingFxPayload::b,
            ByteBufCodecs.VAR_INT, FencingFxPayload::value,
            FencingFxPayload::new);

    public static final int CUE = 0;
    public static final int BLOCK = 1;
    public static final int DEFLECT = 2;
    public static final int OPEN = 3;
    public static final int POISE = 4;
    // Un parry BUENO (a = quien para, b = el atacante o el proyectil, value = ticks de la pausa de impacto): el mismo desvío, más corto
    public static final int DEFLECT_GOOD = 5;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
