package com.comfyghoster.comfysvegetation;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Los mensajes de red de Comfy's Vegetation
public final class Payloads {
    private Payloads() {
    }

    // Cliente -> servidor: "quiero planear con la hoja (1), flotar con pétalos (2) o dejar de hacerlo (0)"
    public record GlideRequest(int mode) implements CustomPacketPayload {
        public static final Type<GlideRequest> TYPE = new Type<>(ComfysVegetation.id("glide_request"));
        public static final StreamCodec<FriendlyByteBuf, GlideRequest> CODEC = StreamCodec.of((buf, p) -> buf.writeVarInt(p.mode),
                buf -> new GlideRequest(buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> quien ve al jugador (y él mismo): "este jugador planea / flota / ya no" (para su animación y la hoja sobre la cabeza)
    public record GlideSync(int entityId, int mode) implements CustomPacketPayload {
        public static final Type<GlideSync> TYPE = new Type<>(ComfysVegetation.id("glide_sync"));
        public static final StreamCodec<FriendlyByteBuf, GlideSync> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeVarInt(p.entityId);
            buf.writeVarInt(p.mode);
        }, buf -> new GlideSync(buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Servidor -> el jugador que estaba dentro de una flor lanzadora: "¡sales disparado!" (el cliente es quien mueve al jugador)
    public record Launch(float power) implements CustomPacketPayload {
        public static final Type<Launch> TYPE = new Type<>(ComfysVegetation.id("launch"));
        public static final StreamCodec<FriendlyByteBuf, Launch> CODEC = StreamCodec.of((buf, p) -> buf.writeFloat(p.power),
                buf -> new Launch(buf.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
