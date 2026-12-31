package com.comfyghoster.comfysmovements;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> jugadores que lo ven: "este jugador tiene hambre (o ya no)". Minecraft no manda el hambre de los demás a cada
// cliente, así que sin esto la cojera por hambre (HungerLimp, de Comfy's Animations) solo se vería en el propio jugador. En el cliente se
// guarda en client/OtherPlayersHunger y Animations lo pregunta a MovementsClientApi.isHungry
public record HungerPayload(int playerId, boolean hungry) implements CustomPacketPayload {
    public static final Type<HungerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "hunger"));
    public static final StreamCodec<FriendlyByteBuf, HungerPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.playerId);
                buf.writeBoolean(p.hungry);
            },
            buf -> new HungerPayload(buf.readVarInt(), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
