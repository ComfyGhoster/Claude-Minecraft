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
        // misma versión del mod). Versión "8": combos nuevos (12-19) y el salto con espada (acciones nuevas). Versión "9": el
        // aviso de golpe acertado (HitPayload) para la pausa de impacto. Versión "10": derribado y reanimación
        // Versión "14": los golpes y combos de la espada según la postura (cambian los números de los golpes del hacha que viajan en los duelos)
        // Versión "15": la esgrima, las hojas trabadas y el parry mejorado (mensajes nuevos)
        // Versión "16": las cargas de parry (ParryChargesPayload)
        // Versión "17": el parry en dos niveles (FencingFxPayload.DEFLECT_GOOD, ClashFxPayload.GOOD_PARRY) y sin el aviso REFUND de las cargas
        // Versión "18": la embestida cargada corriendo rápido (RushPayload y RushAnimPayload)
        // Versión "19": la barrida derriba (KnockdownPayload), la recuperación al caer (TumbleTechPayload, fase TECH), la variante del derribo
        // en TumblePayload y los combos nuevos de mirar abajo y arriba (golpes y combos con números nuevos)
        // Versión "20": el MAZO (golpes y combos con números nuevos, MaceFxPayload, MaceTossPayload, MaceThrowPayload y el mazo lanzado)
        // Versión "21": la ráfaga ascendente de la espada (SpinAction.UP_FLURRY / UP_GREAT_FLURRY, al final de la lista)
        // Versión "22": el tajazo a la carrera (SpinAction.RUN_*, al final de la lista)
        // Versión "23": los combos hacia arriba y aéreos (combos con números nuevos) y la caída en estrella (KnockdownPayload.style)
        // Versión "25": el giro y el gran giro en el aire (SpinAction.AIR_*, al final de la lista)
        // Versión "26": el mazazo en picado que golpea el suelo (FistAction.MACE_DIVE_LAND, al final de la lista)
        // Versión "27": el mazo amortigua la caída (FistAction.MACE_DIVE_TURN y MACE_DIVE_CUSHION, al final de la lista)
        // Versión "28": el "¡Bloqueado!" al parar un filo con los puños (BlockedPayload)
        // Versión "29": el TRIDENTE (golpes y combos con números nuevos, TidePayload)
        // Versión "30": la ola montada del tridente (SpinAction.TIDE_*, TidePayload.RIDE) y su ataque deslizándose
        // Versión "31": a quién apunta el golpe de otro jugador (FistAnimPayload.target)
        // Versión "32": el tridente clavado que se suelta (TridentPayload)
        PayloadRegistrar registrar = event.registrar("32");
        // El mazo: el azote al suelo y el remate bumerán (servidor -> quienes lo ven)
        registrar.playToClient(MaceFxPayload.TYPE, MaceFxPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.MaceFx.onFx(payload)));
        registrar.playToClient(MaceTossPayload.TYPE, MaceTossPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.MaceFx.onToss(payload)));
        // La marea del tridente: cuánta lleva y las olas que suelta (servidor -> quienes lo ven)
        registrar.playToClient(TidePayload.TYPE, TidePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.TideFx.onPayload(payload)));
        // El tridente clavado que empieza a soltarse o cae (servidor -> quienes lo ven)
        registrar.playToClient(TridentPayload.TYPE, TridentPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.MaceFx.onTrident(payload)));
        // Barrer la cámara de lado a lado (jugador -> servidor -> los que lo ven)
        registrar.playBidirectional(LookSweepPayload.TYPE, LookSweepPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StabAim.setSweeping(player, payload.on());
                        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(player, new LookSweepPayload(player.getId(), payload.on()));
                    } else {
                        com.comfyghoster.comfyscombat.client.LookSweep.onPayload(payload);
                    }
                }));
        // El lanzamiento libre del mazo: alzar / bajar / lanzar (en los dos sentidos)
        registrar.playBidirectional(MaceThrowPayload.TYPE, MaceThrowPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        MaceThrow.handle(player, payload.action());
                    } else {
                        com.comfyghoster.comfyscombat.client.MaceThrowClient.onPayload(payload);
                    }
                }));
        // La barrida: un mob cae tirado (servidor -> quienes lo ven)
        registrar.playToClient(KnockdownPayload.TYPE, KnockdownPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.KnockdownClient.onPayload(payload)));
        // Derribado, pulsó esquivar: la recuperación al caer (jugador -> servidor)
        registrar.playToServer(TumbleTechPayload.TYPE, TumbleTechPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        Tumble.onTechPress(player, payload.dir(), payload.yaw());
                    }
                }));
        // La embestida cargada: carga / cancela / suelta (jugador -> servidor) y lo que ven todos (servidor -> clientes)
        registrar.playToServer(RushPayload.TYPE, RushPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerRush.handle(player, payload.action(), payload.charged());
                    }
                }));
        registrar.playToClient(RushAnimPayload.TYPE, RushAnimPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.RushController.onPayload(payload)));
        registrar.playToClient(ParryChargesPayload.TYPE, ParryChargesPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.ParryChargesHud.onPayload(payload)));
        // Esgrima y parry: lo que se ve (servidor -> clientes); hojas trabadas (servidor -> clientes) y sus pulsaciones (jugador -> servidor)
        registrar.playToClient(FencingFxPayload.TYPE, FencingFxPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.FencingClient.onPayload(payload)));
        registrar.playToClient(BladeLockPayload.TYPE, BladeLockPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.BladeLockClient.onPayload(payload)));
        registrar.playToServer(BladeLockInputPayload.TYPE, BladeLockInputPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        BladeLock.onPress(player, payload.key());
                    }
                }));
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
        // Duelo con los mobs: posturas y golpes de los zombis, choques de espadas y paradas (servidor -> clientes), la secuencia de golpes
        // seguidos (servidor -> jugador) y los clics con los que se gana (jugador -> servidor)
        registrar.playToClient(DuelFxPayload.TYPE, DuelFxPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onDuelFx(payload)));
        // Parry, bloqueos, guardias rotas y choques de armas: sus efectos en pantalla (servidor -> jugadores cercanos)
        registrar.playToClient(ClashFxPayload.TYPE, ClashFxPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.ClashFx.onPayload(payload)));
        registrar.playToClient(TanglePayload.TYPE, TanglePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onTangle(payload)));
        registrar.playToServer(MashPayload.TYPE, MashPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        com.comfyghoster.comfyscombat.duel.Duel.onMash(player);
                    }
                }));
        // Servidor -> quien nada: se enganchó a un enemigo (o se soltó)
        registrar.playToClient(LatchPayload.TYPE, LatchPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onLatch(payload)));
        // Servidor -> jugador: su estilo de combate a mano (lo decide otro mod, p. ej. según la raza)
        registrar.playToClient(StylePayload.TYPE, StylePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> Styles.setLocal(Strike.Style.byOrdinal(payload.style()))));
        // Cliente -> servidor: el estilo de combate que el jugador eligió en su config (vale si ningún otro mod le asigna uno)
        registrar.playToServer(StylePreferencePayload.TYPE, StylePreferencePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        Styles.choose(player, Strike.Style.byOrdinal(payload.style()));
                    }
                }));
        // Servidor -> quien empuja y quienes le ven: se agotó su escudo y empuja con él
        registrar.playToClient(ShieldBashPayload.TYPE, ShieldBashPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onShieldBash(payload)));
        // Servidor -> quien para un filo con los puños y quienes le ven
        registrar.playToClient(BlockedPayload.TYPE, BlockedPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onBlocked(payload)));
        // Servidor -> quien golpea y quienes le ven: un golpe acertó (pausa de impacto, destello, sacudida)
        registrar.playToClient(HitPayload.TYPE, HitPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onHit(payload)));
        // Servidor -> el derribado por un golpe fuerte y quienes le ven: su fase (en el aire, tirado, levantándose)
        registrar.playToClient(TumblePayload.TYPE, TumblePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyscombat.client.TumbleClient.onPayload(payload)));
        // Cliente -> servidor: tirado, pulsó Espacio (levantarse de un salto)
        registrar.playToServer(TumbleRisePayload.TYPE, TumbleRisePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        Tumble.onQuickRise(player);
                    }
                }));
        // Servidor -> el derribado y quienes le ven: cómo está (en el suelo, desangrándose, reanimándole...)
        registrar.playToClient(DownedPayload.TYPE, DownedPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onDowned(payload)));
        // Servidor -> quienes le ven: el derribado se dio un empujón (su voltereta)
        registrar.playToClient(ShoveAnimPayload.TYPE, ShoveAnimPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onShoveAnim(payload)));
        // Cliente -> servidor: el derribado se dio un empujón con Espacio
        registrar.playToServer(ShovePayload.TYPE, ShovePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        Downed.onShove(player);
                    }
                }));
    }
}
