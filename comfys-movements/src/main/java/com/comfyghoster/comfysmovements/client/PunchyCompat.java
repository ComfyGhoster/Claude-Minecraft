package com.comfyghoster.comfysmovements.client;

import java.lang.reflect.Method;
import java.util.function.Function;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Punchy Moves (por reflexión). Punchy tiene una API pública (AnimationIntent) para que otros mods le digan "esto lo
// animo yo": mientras un jugador nada con la animación de nado de Comfy's Movements, se declara una "acción especial" y Punchy se aparta de
// la locomoción de ese jugador en vez de ponerle su nado encima. Si Punchy no está (o cambia su API), no pasa nada
// (Los pasos procedurales, que ahora son de Comfy's Animations, los declara Animations por su cuenta)
public final class PunchyCompat {
    private static java.lang.reflect.Method customSwimming;
    private static boolean resolved;

    private PunchyCompat() {
    }

    // ¿Está Punchy Moves instalado?
    static boolean present() {
        return ModList.get().isLoaded("punchy_moves");
    }

    // ¿Pone Punchy a 0 la inclinación de nado de Minecraft (porque tiene su propia animación de nado cargada)? (ver PunchySwimLeanMixin)
    public static boolean zeroesSwimLean() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("punchy_moves")) {
                try {
                    customSwimming = Class.forName("punchymoves.client.PlayerAnimationEngine").getMethod("hasCustomSwimming");
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    customSwimming = null;
                }
            }
        }
        if (customSwimming == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(customSwimming.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            // No se vuelve a intentar: se pregunta en cada fotograma
            customSwimming = null;
            return false;
        }
    }

    public static void register() {
        if (!ModList.get().isLoaded("punchy_moves")) {
            return;
        }
        try {
            Class<?> intent = Class.forName("punchymoves.api.client.AnimationIntent");
            @SuppressWarnings({ "unchecked", "rawtypes" })
            Object special = Enum.valueOf((Class) Class.forName("punchymoves.api.client.AnimationIntent$Kind"), "SPECIAL_ACTION");
            Object none = Enum.valueOf((Class) Class.forName("punchymoves.api.client.AnimationIntent$Kind"), "UNSPECIFIED");
            Method register = intent.getMethod("register", Function.class);
            Function<AbstractClientPlayer, Object> reader = player -> SwimAnimator.isAnimating(player) ? special : none;
            register.invoke(null, reader);
            ComfysMovements.LOGGER.debug("Punchy Moves found: swimming is declared as a special action so Punchy does not cover it");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysMovements.LOGGER.warn("Punchy Moves is installed but its animation intent API could not be used", e);
        }
    }
}
