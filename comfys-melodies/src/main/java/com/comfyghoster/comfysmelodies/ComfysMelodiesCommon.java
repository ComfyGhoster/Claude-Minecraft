package com.comfyghoster.comfysmelodies;

import com.comfyghoster.comfysmelodies.net.MelodiesNetwork;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

// La parte COMÚN del mod (cliente y servidor). Casi todo Melodies es solo de cliente (ver ComfysMelodies), pero para elegir la
// canción desde la pausa en multijugador hace falta un pequeño "mensaje de red": el administrador elige, el servidor lo comprueba y
// avisa a todos los jugadores que tengan el mod para que suene a la vez. Es opcional: sin el mod en el servidor, la elección es local
@Mod(ComfysMelodies.MODID)
public class ComfysMelodiesCommon {
    public ComfysMelodiesCommon(IEventBus modEventBus) {
        modEventBus.addListener(MelodiesNetwork::register);
    }
}
