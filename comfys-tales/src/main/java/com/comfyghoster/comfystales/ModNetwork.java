package com.comfyghoster.comfystales;

import com.comfyghoster.comfystales.client.AbilityAnimator;
import com.comfyghoster.comfystales.client.ClientAbilities;
import com.comfyghoster.comfystales.client.ClientRaces;
import com.comfyghoster.comfystales.client.RootsRenderer;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Cliente y servidor tienen que llevar la misma versión del mod. "3": habilidades activas
        PayloadRegistrar registrar = event.registrar("3");
        // Los manejadores del cliente van dentro de una lambda para que esas clases solo se carguen en el cliente
        registrar.playToClient(RacePayloads.Sync.TYPE, RacePayloads.Sync.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientRaces.onSync(payload.player(), payload.race())));
        registrar.playToClient(RacePayloads.OpenScreen.TYPE, RacePayloads.OpenScreen.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientRaces.requestScreen(payload.firstTime())));
        registrar.playToServer(RacePayloads.Choose.TYPE, RacePayloads.Choose.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerRaces.choose(player, payload.race());
                    }
                }));
        // Habilidades activas
        registrar.playToServer(RacePayloads.UseAbility.TYPE, RacePayloads.UseAbility.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ServerAbilities.use(player, payload.index());
                    }
                }));
        registrar.playToClient(RacePayloads.Cooldown.TYPE, RacePayloads.Cooldown.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientAbilities.onCooldown(payload.index(), payload.remaining(),
                        payload.total())));
        registrar.playToClient(RacePayloads.Cast.TYPE, RacePayloads.Cast.CODEC,
                (payload, context) -> context.enqueueWork(() -> AbilityAnimator.onCast(payload.entityId(), payload.ability())));
        registrar.playToClient(RacePayloads.Rooted.TYPE, RacePayloads.Rooted.CODEC,
                (payload, context) -> context.enqueueWork(() -> RootsRenderer.onRooted(payload.entityId(), payload.ticks())));
    }
}
