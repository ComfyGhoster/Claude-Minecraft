package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Riders;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

// Montado en un animal y a mano limpia, el clic izquierdo a un ser vivo (o al aire) no hace nada: ni golpe ni brazo que se mueve (el
// servidor también lo impide, ver Riders). A un bloque sí: se puede picar como siempre. La primera vez sale un aviso discreto
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class MountedBareHands {
    private static boolean warned;

    private MountedBareHands() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator() || !Riders.blocksBareHands(player)) {
            return;
        }
        HitResult hit = mc.hitResult;
        boolean living = hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity;
        if (!living && hit != null && hit.getType() != HitResult.Type.MISS) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (living && !warned) {
            warned = true;
            player.displayClientMessage(Component.translatable("comfyscombat.mounted.no_bare_hands"), true);
        }
    }
}
