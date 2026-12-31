package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfyscore.api.client.EmfPoses;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;

// Compatibilidad con Entity Model Features (EMF), el mod de los resource packs como Fresh Animations (y "FA+Player"),
// que recoloca brazos y piernas del jugador DESPUÉS de Player Animator y taparía los saltitos y las habilidades.
// Lo que habla con EMF (y con el puente EMF Compat) está ahora en Comfy's Core (api.client.EmfPoses); aquí solo se le dice CUÁNDO:
// 1) mientras el jugador brinca o lanza una habilidad, EMF pausa sus animaciones en él
// 2) con EMF Compat, la pose de brazos y piernas se le pasa como postura propia al terminar de colocar las piezas (mixin/PlayerModelMixin,
//    después de aplicar las proporciones del personaje: por eso la pasa este mod y no Core por su cuenta)
// (Antes este mod tenía su propia copia de todo esto)
public final class EmfCompat {
    // Nuestra "fuente" de posturas en EMF Compat (Movements y Combat usan las suyas: no se pisan)
    private static final String SOURCE = "comfystales";

    private EmfCompat() {
    }

    public static void register() {
        EmfPoses.pauseWhile(entity -> entity instanceof AbstractClientPlayer player && isAnimating(player));
    }

    // ¿Está brincando o lanzando una habilidad?
    private static boolean isAnimating(AbstractClientPlayer player) {
        return DeerStepAnimator.isAnimating(player) || AbilityAnimator.isAnimating(player);
    }

    // Lo llama PlayerModelMixin al terminar de colocar las piezas de un jugador
    public static void afterSetupAnim(PlayerModel<?> model, AbstractClientPlayer player) {
        EmfPoses.sharePose(SOURCE, model, player, isAnimating(player));
    }
}
