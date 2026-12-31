package com.comfyghoster.comfyscompanions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: "el jugador ha pulsado una tecla de orden". El servidor es quien mueve a los compañeros
public record CommandPayload(int command) implements CustomPacketPayload {
    public static final int COME_ON = 0;
    public static final int GO_AWAY = 1;
    // Tecla V: abre el inventario de Asha si está cerca (alternativa al clic derecho)
    public static final int OPEN_MENU = 2;
    // El jugador se ha sentado / se ha levantado con el mod Take a Seat (lo detecta el cliente, ver client/TakeASeatCompat)
    public static final int SIT_START = 3;
    public static final int SIT_STOP = 4;
    // Empieza / termina en el cliente una canción para descansar de Comfy's Melodies (ver client/MelodiesCompat)
    public static final int MUSIC_REST_START = 5;
    public static final int MUSIC_REST_STOP = 6;
    // Clic derecho sobre Asha detectado en el cliente (respaldo por si otro mod se come el clic): se manda INTERACT_BASE + id
    // de la entidad. El servidor lo atiende igual que un clic normal (y descarta el duplicado si el clic normal también llegó)
    public static final int INTERACT_BASE = 1000;

    public static final Type<CommandPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "command"));
    public static final StreamCodec<ByteBuf, CommandPayload> CODEC = ByteBufCodecs.VAR_INT.map(CommandPayload::new, CommandPayload::command);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
