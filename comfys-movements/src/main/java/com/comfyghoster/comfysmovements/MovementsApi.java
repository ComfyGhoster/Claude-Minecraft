package com.comfyghoster.comfysmovements;

import net.minecraft.server.level.ServerPlayer;

// Lo que otros mods de la serie pueden pedirle a Comfy's Movements (lo usan por reflexión, así que no cambiar los nombres
// ni los parámetros de estos métodos):
// - Comfy's Scary Monsters: el salto de un zombi se esquiva con E
public final class MovementsApi {
    private MovementsApi() {
    }

    // Algo "golpea" al jugador sin hacer daño normal (p. ej. un zombi que se le tira encima). Si el jugador está esquivando
    // en ese momento, devuelve true (y si es justo a tiempo, cuenta como esquive perfecto: cámara lenta y "¡Esquivado!")
    public static boolean tryDodge(ServerPlayer player) {
        return ServerDodge.tryDodge(player);
    }
}
