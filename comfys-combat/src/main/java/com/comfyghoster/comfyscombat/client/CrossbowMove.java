package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

// RECARGAR LA BALLESTA SIN FRENARSE. Minecraft, mientras usas un objeto (comer, tensar, recargar...), multiplica tu movimiento por 0,2
// justo DESPUÉS de este evento. Aquí, solo si lo que usas es una ballesta que se está cargando, se multiplica antes por 5: así el 0,2
// lo deja igual que andando normal. Correr (sprint) sigue sin poderse mientras recargas, como en Minecraft
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class CrossbowMove {
    private CrossbowMove() {
    }

    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (!Config.CROSSBOW_FREE_MOVE.get()) {
            return;
        }
        var player = event.getEntity();
        if (!player.isUsingItem() || player.isPassenger()) {
            return;
        }
        ItemStack using = player.getUseItem();
        if (using.getItem() instanceof CrossbowItem && !CrossbowItem.isCharged(using)) {
            event.getInput().leftImpulse *= 5.0f;
            event.getInput().forwardImpulse *= 5.0f;
        }
    }
}
