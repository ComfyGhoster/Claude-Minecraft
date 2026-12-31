package com.comfyghoster.comfysclimate;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// La red de Comfy's Climate: el servidor le cuenta a cada jugador su temperatura (para los orbes del HUD y los efectos en pantalla)
public final class ClimateNetwork {
    private ClimateNetwork() {
    }

    // body = la temperatura del cuerpo (-100 a 100); ambient = la del sitio donde está (sin la ropa); wet = lo mojado que está (0 a 1);
    // warmth = los puntos de abrigo de lo que lleva puesto (ropa de Comfy's Tales y armadura de cuero)
    public record ClimatePayload(float body, float ambient, float wet, float warmth) implements CustomPacketPayload {
        public static final Type<ClimatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysClimate.MODID, "climate"));
        public static final StreamCodec<ByteBuf, ClimatePayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeFloat(p.body());
                    buf.writeFloat(p.ambient());
                    buf.writeFloat(p.wet());
                    buf.writeFloat(p.warmth());
                },
                buf -> new ClimatePayload(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        // (opcional: si el servidor no tiene el mod, el cliente simplemente no recibe nada y los orbes se quedan vacíos)
        PayloadRegistrar registrar = event.registrar("2").optional();
        registrar.playToClient(ClimatePayload.TYPE, ClimatePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfysclimate.client.ClientClimate.receive(payload)));
    }
}
