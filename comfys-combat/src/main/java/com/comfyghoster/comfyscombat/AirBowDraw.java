package com.comfyghoster.comfyscombat;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

// TENSAR EL ARCO MÁS RÁPIDO EN EL AIRE (parte del arco en el aire, ver client/AirBowController). La fuerza del disparo depende de cuántos
// ticks lleva tensado el arco (lo que falta por usar baja de 1 en 1). En el aire se le restan ticks de más en cada tick, así se tensa
// airBowDrawSpeed veces más rápido. Pasa en el cliente Y en el servidor (los dos cuentan el tensado: si solo lo hiciera uno, el
// arco se vería tenso pero la flecha saldría floja)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class AirBowDraw {
    private AirBowDraw() {
    }

    @SubscribeEvent
    static void onUseTick(LivingEntityUseItemEvent.Tick event) {
        if (!(event.getEntity() instanceof Player player) || !(event.getItem().getItem() instanceof BowItem) || !Config.AIR_BOW.get()) {
            return;
        }
        if (player.onGround() || player.isInWater() || player.onClimbable() || player.getAbilities().flying || player.isFallFlying()
                || player.isPassenger()) {
            return;
        }
        // Ticks de más por tick (redondeado igual en el cliente y en el servidor, para que los dos cuenten lo mismo)
        int whole = (int) Math.round(Config.AIR_BOW_DRAW_SPEED.get() - 1.0);
        if (whole > 0) {
            event.setDuration(Math.max(1, event.getDuration() - whole));
        }
    }
}
