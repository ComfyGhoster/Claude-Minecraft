package com.comfyghoster.comfysvoice;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Lo que le piden a Comfy's Voice los otros mods de la serie EN EL CLIENTE (VoiceApi es lo mismo, en el servidor). La llaman por
// reflexión: NO cambiar el nombre de la clase ni de los métodos
public final class ClientVoiceApi {
    private ClientVoiceApi() {
    }

    // Comfy's Combat: tu golpe acaba de salir, con su animación y su estela. Si Comfy's Thoughts dice ahora un grito de combate, esa es ya
    // la voz del golpe
    public static void strike() {
        if (!ThoughtsCompat.thoughtsHandlesAttack()) {
            send(new StrikePayload());
        }
    }

    // Manda un aviso al servidor, pero solo si el servidor también tiene Comfy's Voice (si no, Minecraft daría un error). True si se mandó
    static boolean send(CustomPacketPayload payload) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || !connection.hasChannel(payload.type())) {
            return false;
        }
        connection.send(payload);
        return true;
    }
}
