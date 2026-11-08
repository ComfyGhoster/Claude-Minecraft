package com.comfyghoster.comfyscompanions;

import com.kltyton.playeranimationlibrarymorerotation.client.PalMoreClientAnimations;
import com.zigythebird.playeranim.animation.PlayerAnimResources;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.SpeedModifier;
import com.zigythebird.playeranimcore.easing.EasingType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// Los gestos con Player Animation Library. Solo se carga si PalCompat comprueba que las librerías están.
// Las animaciones son los JSON de assets/comfyscompanions/player_animations (los mismos movimientos del brazo que los
// gestos de Gesture, más el "bend" del codo). La librería las registra como "comfyscompanions:<id del gesto>".
final class PalImpl {
    private static final int FADE_IN_TICKS = 5;

    // El modificador de velocidad que hemos puesto en el controlador (null si no hay) y cuándo quitarlo
    private static SpeedModifier speedModifier;
    private static double speedUntil;

    private PalImpl() {
    }

    private static double gameTime() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0.0 : mc.level.getGameTime();
    }

    static boolean play(AbstractClientPlayer player, Gesture gesture, float speed) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, gesture.id());
        if (!PlayerAnimResources.hasAnimation(id)) {
            return false;
        }
        PlayerAnimationController controller = PalMoreClientAnimations.getController(player);
        if (controller == null) {
            return false;
        }
        removeSpeed(controller);
        // Entra fundiéndose desde la pose en la que esté el brazo (como el fundido de entrada de los gestos de siempre)
        if (!controller.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, EasingType.EASE_OUT_SINE), id)) {
            return false;
        }
        // Va el último (pegado a la animación): solo acelera el gesto y el fundido de entrada sigue a velocidad normal
        if (Math.abs(speed - 1.0f) > 0.01f) {
            speedModifier = new SpeedModifier(speed);
            controller.addModifierLast(speedModifier);
            speedUntil = gameTime() + gesture.lengthTicks() / speed + 15.0;
        }
        return true;
    }

    static void tick(AbstractClientPlayer player) {
        if (speedModifier == null || gameTime() < speedUntil) {
            return;
        }
        PlayerAnimationController controller = PalMoreClientAnimations.getController(player);
        if (controller != null) {
            removeSpeed(controller);
        }
        speedModifier = null;
    }

    private static void removeSpeed(PlayerAnimationController controller) {
        if (speedModifier != null) {
            SpeedModifier old = speedModifier;
            controller.removeModifierIf(modifier -> modifier == old);
            speedModifier = null;
        }
    }
}
