package com.comfyghoster.comfyscombat;

import com.comfyghoster.comfyscombat.client.ClientPayloadHandler;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Versión "7": además de el objetivo de los golpes (6), el estilo de combate (cliente y servidor tienen que llevar la
        // misma versión del mod). Versión "8": combos nuevos (12-19) y el salto con espada (acciones nuevas)
        PayloadRegistrar registrar = event.registrar("8");
        // Cliente -> servidor: carga, cancelación o giro
        registrar.playToServer(SpinPayload.TYPE, SpinPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    SpinAction action = SpinAction.byId(payload.action());
                    if (action != null && context.player() instanceof ServerPlayer player) {
                        ServerSpin.handle(player, action);
                    }
                }));
        // Servidor -> clientes: otro jugador carga o gira; se anima su personaje.
        // El manejador va dentro de una lambda para que la clase del cliente solo se cargue en el cliente
        registrar.playToClient(SpinAnimPayload.TYPE, SpinAnimPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onSpinAnim(payload)));
        // Combate a mano: golpes y guardia (cliente -> servidor) y sus animaciones para los demás (servidor -> clientes)
        registrar.playToServer(FistPayload.TYPE, FistPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    FistAction action = FistAction.byId(payload.action());
                    if (action != null && context.player() instanceof ServerPlayer player) {
                        ServerFists.handle(player, action, payload.combo(), payload.step(), payload.target());
                    }
                }));
        registrar.playToClient(FistAnimPayload.TYPE, FistAnimPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onFistAnim(payload)));
        // Servidor -> quien golpeó: su martillazo o su patada voladora acertó, rebota
        registrar.playToClient(FistBouncePayload.TYPE, FistBouncePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onFistBounce(payload)));
        // Servidor -> jugador: su estilo de combate a mano (lo decide otro mod, p. ej. según la raza)
        registrar.playToClient(StylePayload.TYPE, StylePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> Styles.setLocal(Strike.Style.byOrdinal(payload.style()))));
        // Servidor -> quien empuja y quienes le ven: se agotó su escudo y empuja con él
        registrar.playToClient(ShieldBashPayload.TYPE, ShieldBashPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onShieldBash(payload)));
    }
}
