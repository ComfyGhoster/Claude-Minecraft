package com.comfyghoster.comfysthoughts;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Registra los paquetes de red del mod, tanto en cliente como en servidor
@EventBusSubscriber(modid = ComfysThoughts.MODID)
public class ModNetwork {
    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        // "1" es la versión del protocolo; cámbiala si algún día cambia el formato de los paquetes.
        // "optional" permite entrar a servidores que no tengan el mod (simplemente no habrá frases al romperse una herramienta ni al matar)
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(ToolBrokenPayload.TYPE, ToolBrokenPayload.STREAM_CODEC, ClientPayloadHandler::handle);
        registrar.playToClient(KillPayload.TYPE, KillPayload.STREAM_CODEC, ClientPayloadHandler::handleKill);
    }

    // Avisa a un jugador, solo si su juego tiene este mod: mandárselo a quien no lo tiene da un error en el servidor.
    // Los FakePlayer son jugadores "de mentira" que usan las máquinas de otros mods: no tienen conexión
    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (!(player instanceof FakePlayer) && player.connection != null && player.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
