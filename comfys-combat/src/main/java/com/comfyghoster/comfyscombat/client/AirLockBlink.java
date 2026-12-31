package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

// El PARPADEO tras el último remate en el aire (la patada en diagonal tras el martillazo, el martillazo que no acierta o la estocada en
// picado): hasta tocar el suelo no se puede volver a golpear, y para que se note, el personaje desaparece y aparece muy deprisa (como la
// invencibilidad de los juegos clásicos). En tercera persona parpadea el cuerpo; en primera persona, la mano
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class AirLockBlink {
    // Cada 200 ms: 120 visible y 80 escondido
    private static final long PERIOD_MS = 200L;
    private static final long HIDDEN_MS = 80L;

    private AirLockBlink() {
    }

    private static boolean hiddenNow() {
        Minecraft mc = Minecraft.getInstance();
        return FistController.isAirBlinking(mc.player) && Util.getMillis() % PERIOD_MS < HIDDEN_MS;
    }

    @SubscribeEvent
    static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (event.getEntity() == Minecraft.getInstance().player && hiddenNow()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onRenderHand(RenderHandEvent event) {
        if (hiddenNow()) {
            event.setCanceled(true);
        }
    }
}
