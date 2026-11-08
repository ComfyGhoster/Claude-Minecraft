package com.comfyghoster.comfyscompanions;

import javax.annotation.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// Recibe el clic derecho sobre Asha ANTES que cualquier otro mod (prioridad máxima) y lo atiende directamente.
// En el pack hay mods que se meten en las interacciones con entidades y el clic nunca llegaba al código de Asha.
// En el cliente solo se anota en el log (no se cancela nada: si se cancelara allí, el clic ni siquiera se enviaría al servidor).
@EventBusSubscriber(modid = ComfysCompanions.MODID)
public class InteractionEvents {
    private InteractionEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        InteractionResult result = handle(event, event.getTarget());
        if (result != null) {
            event.setCancellationResult(result);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        InteractionResult result = handle(event, event.getTarget());
        if (result != null) {
            event.setCancellationResult(result);
            event.setCanceled(true);
        }
    }

    // Devuelve el resultado si Asha se ha ocupado del clic (y hay que cancelar el evento), o null si no
    @Nullable
    private static InteractionResult handle(PlayerInteractEvent event, Entity target) {
        if (!(target instanceof CompanionEntity companion) || event.getHand() != InteractionHand.MAIN_HAND) {
            return null;
        }
        if (event.getLevel().isClientSide()) {
            ComfysCompanions.LOGGER.info("[cliente] clic derecho sobre Asha ({})", event.getClass().getSimpleName());
            return null;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            ComfysCompanions.LOGGER.info("[servidor] clic derecho sobre Asha ({}) de {}", event.getClass().getSimpleName(), player.getName().getString());
            InteractionResult result = companion.handleInteraction(player, event.getHand());
            return result.consumesAction() ? result : null;
        }
        return null;
    }
}
