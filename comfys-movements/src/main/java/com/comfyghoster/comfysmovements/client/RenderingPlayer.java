package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfyscore.api.client.RenderedEntity;

import net.minecraft.client.player.AbstractClientPlayer;

// El jugador que se está dibujando ahora mismo. Lo necesita el parche de Punchy Moves (PunchySwimMixin), que no recibe quién es el jugador
// en el sitio donde se le corta el nado. Quién se dibuja lo apunta Comfy's Core (api.client.RenderedEntity)
public final class RenderingPlayer {
    private RenderingPlayer() {
    }

    // ¿Hay que quitarle a Punchy Moves su animación de nado al jugador que se dibuja? Sí cuando es la nuestra la que lo anima
    public static boolean swimIsOurs() {
        return RenderedEntity.current() instanceof AbstractClientPlayer player && SwimAnimator.isAnimating(player);
    }
}
