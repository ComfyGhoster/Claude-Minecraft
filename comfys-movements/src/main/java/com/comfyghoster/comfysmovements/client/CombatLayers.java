package com.comfyghoster.comfysmovements.client;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// ¿Está Comfy's Combat en pleno golpe (también el mazo en picado)? Se mira su capa de animación: sin Combat no existe y es que no
final class CombatLayers {
    private static final ResourceLocation STRIKES = ResourceLocation.fromNamespaceAndPath("comfyscombat", "fists");

    private CombatLayers() {
    }

    static boolean striking(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(STRIKES) instanceof IAnimation strikes && strikes.isActive();
    }
}
