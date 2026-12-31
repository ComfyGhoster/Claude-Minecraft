package com.comfyghoster.comfysscarymonsters.moon;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: "la noche número 'night' del Overworld tiene este evento lunar" (0 = ninguno, 1 = luna zombie).
// Hace falta porque la luna zombie depende de la SEMILLA del mundo, que el cliente no conoce (en multijugador no se manda). Se manda
// al entrar al mundo y cada vez que cambia (nueva noche, o un /scarymonsters zombiemoon). Ocupa unos pocos bytes
public record MoonSyncPayload(long night, byte event) implements CustomPacketPayload {
    public static final byte NONE = 0;
    public static final byte ZOMBIE_MOON = 1;

    public static final Type<MoonSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "moon_sync"));
    public static final StreamCodec<ByteBuf, MoonSyncPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, MoonSyncPayload::night,
            ByteBufCodecs.BYTE, MoonSyncPayload::event,
            MoonSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
