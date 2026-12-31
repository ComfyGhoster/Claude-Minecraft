package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> TU cliente: cuántas cargas de parry te quedan (lo pinta client.ParryChargesHud).
// value = cargas que quedan (con decimales: la carga a medias es la que se está desgastando), max = cuántas caben,
// event = qué acaba de pasar (para la animación), perTick = lo que se recarga cada tick ahora mismo (0 si no se está recargando: el
// cliente lo va sumando entre mensaje y mensaje para que la recarga se vea suave)
public record ParryChargesPayload(float value, int max, int event, float perTick) implements CustomPacketPayload {
    public static final Type<ParryChargesPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "parry_charges"));
    public static final StreamCodec<ByteBuf, ParryChargesPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, ParryChargesPayload::value,
            ByteBufCodecs.VAR_INT, ParryChargesPayload::max,
            ByteBufCodecs.VAR_INT, ParryChargesPayload::event,
            ByteBufCodecs.FLOAT, ParryChargesPayload::perTick,
            ParryChargesPayload::new);

    // Solo ponerse al día (recarga, al entrar...)
    public static final int SYNC = 0;
    // (el 1 y el 3 eran "levantar la guardia gasta una carga" y "el parry la devuelve": ya no existen, ni levantar la guardia ni el parry
    // gastan nada)
    // Un golpe te alcanzó con la guardia levantada, fuera del parry y sin cargas: entra entero (el icono tiembla)
    public static final int EMPTY = 2;
    // Paraste un golpe con la espada: la carga se desgasta
    public static final int WEAR = 4;
    // El desgaste vació la última carga (la guardia cede)
    public static final int BREAK = 5;
    // El sistema está apagado (el icono se esconde)
    public static final int OFF = 6;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
