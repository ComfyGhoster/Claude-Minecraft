package com.comfyghoster.comfysanimations.client;

import java.lang.reflect.Method;
import java.util.function.Function;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Punchy Moves (por reflexión). Punchy tiene una API pública (AnimationIntent) para que otros mods le digan "esto lo
// animo yo": mientras un jugador camina con los pasos procedurales (StepAnimator), se declara una "acción especial" y Punchy se aparta de
// la locomoción de ese jugador en vez de ponerle su caminar encima. Si Punchy no está (o cambia su API), no pasa nada.
// (Comfy's Movements hace lo mismo con su nado: cada mod declara lo suyo)
public final class PunchyCompat {
    private PunchyCompat() {
    }

    public static void register() {
        if (!ModList.get().isLoaded("punchy_moves")) {
            return;
        }
        try {
            Class<?> intent = Class.forName("punchymoves.api.client.AnimationIntent");
            @SuppressWarnings({ "unchecked", "rawtypes" })
            Object special = Enum.valueOf((Class) Class.forName("punchymoves.api.client.AnimationIntent$Kind"), "SPECIAL_ACTION");
            @SuppressWarnings({ "unchecked", "rawtypes" })
            Object none = Enum.valueOf((Class) Class.forName("punchymoves.api.client.AnimationIntent$Kind"), "UNSPECIFIED");
            Method register = intent.getMethod("register", Function.class);
            Function<AbstractClientPlayer, Object> reader = player -> StepAnimator.isAnimating(player) ? special : none;
            register.invoke(null, reader);
            ComfysAnimations.LOGGER.debug("Punchy Moves found: the procedural steps are declared as a special action so it does not cover them");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysAnimations.LOGGER.warn("Punchy Moves is installed but its animation intent API could not be used", e);
        }
    }
}
