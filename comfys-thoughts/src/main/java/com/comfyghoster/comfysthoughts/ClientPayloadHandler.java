package com.comfyghoster.comfysthoughts;

import net.neoforged.neoforge.network.handling.IPayloadContext;

// Qué hace el cliente al recibir los mensajes del servidor. Está en una clase aparte para que un servidor
// dedicado (que no tiene clases de cliente) nunca necesite cargarla
public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    public static void handle(ToolBrokenPayload payload, IPayloadContext context) {
        if (payload.armor() && !Config.TOOL_BROKEN_ARMOR.get()) {
            return;
        }
        ThoughtManager.onToolBroken();
    }

    public static void handleKill(KillPayload payload, IPayloadContext context) {
        ThoughtManager.onEnemyKilled();
    }
}
