package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.MaceThrowPayload;
import com.comfyghoster.comfyscombat.TridentThrow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.TridentItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El clic izquierdo mientras se apunta con el tridente: lo lanza (ver TridentThrow). Si aún no está listo (medio segundo), se lanza en cuanto lo esté
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class TridentThrowClient {
    private static boolean wanted;

    private TridentThrowClient() {
    }

    // (antes de que Minecraft mire las teclas: mientras se usa un objeto, tira a la basura los clics izquierdos)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || mc.screen != null || !player.isUsingItem() || !(player.getUseItem().getItem() instanceof TridentItem)) {
            wanted = false;
            return;
        }
        while (mc.options.keyAttack.consumeClick()) {
            wanted = true;
        }
        if (!wanted || player.getTicksUsingItem() < TridentThrow.READY_TICKS) {
            return;
        }
        wanted = false;
        TridentThrow.allow(player);
        // (el permiso llega al servidor antes que el "soltar": van por el mismo camino y en orden)
        PacketDistributor.sendToServer(new MaceThrowPayload(player.getId(), MaceThrowPayload.TRIDENT));
        // (con Propulsión acuática no sale de la mano: gira él. El latigazo es del brazo principal)
        boolean whip = player.getUsedItemHand() == InteractionHand.MAIN_HAND && !TridentThrow.riptide(player, player.getUseItem());
        mc.gameMode.releaseUsingItem(player);
        MaceThrowClient.afterTrident(player, whip);
    }
}
