package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Swords;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;

// Con una espada en la mano, el campo de visión (FOV) se abre un poco: se ve más alrededor y da sensación de combate.
// Es el mismo mecanismo que usa Minecraft al esprintar: el cambio entra y sale suave (sin tirones) y respeta la opción de
// accesibilidad "Efectos de FOV" (a 0, nada). Solo en tu pantalla
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class SwordFov {
    private SwordFov() {
    }

    @SubscribeEvent
    static void onComputeFov(ComputeFovModifierEvent event) {
        double extra = Config.SWORD_FOV.get();
        if (extra <= 0.0 || event.getPlayer() != Minecraft.getInstance().player
                || !Swords.isSword(event.getPlayer().getMainHandItem())) {
            return;
        }
        double scale = Minecraft.getInstance().options.fovEffectScale().get();
        event.setNewFovModifier(event.getNewFovModifier() * (float) (1.0 + extra * scale));
    }
}
