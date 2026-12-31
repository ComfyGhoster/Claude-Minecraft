package com.comfyghoster.comfysanimations.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// LO QUE ANIMATIONS LE PREGUNTA A COMFY'S COMBAT, si está instalado (por reflexión, como MovementsBridge): ¿se está cubriendo este jugador?
// Cubriéndose se anda mucho más despacio, y con la zancada larga de andar normal las piernas apenas se movían (ver StepAnimator)
final class CombatBridge {
    private static boolean resolved;
    private static MethodHandle guarding;
    private static MethodHandle midStrike;

    private CombatBridge() {
    }

    private static void resolve() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    guarding = MethodHandles.publicLookup().findStatic(Class.forName("com.comfyghoster.comfyscombat.client.FistAnimator"),
                            "isGuarding", MethodType.methodType(boolean.class, AbstractClientPlayer.class));
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysAnimations.LOGGER.warn("Comfy's Combat is installed but its guard could not be read; walking while guarding will use "
                            + "the normal steps", e);
                }
                try {
                    midStrike = MethodHandles.publicLookup().findStatic(Class.forName("com.comfyghoster.comfyscombat.client.FistAnimator"),
                            "isMidStrike", MethodType.methodType(boolean.class, AbstractClientPlayer.class));
                } catch (ReflectiveOperationException | LinkageError e) {
                    // Versión de Combat sin ese aviso: los muelles van igual en los golpes
                }
            }
        }
    }

    // ¿Está dando un golpe de Combat ahora mismo? (false con una versión de Combat sin el método)
    static boolean isMidStrike(AbstractClientPlayer player) {
        resolve();
        if (midStrike == null) {
            return false;
        }
        try {
            return (boolean) midStrike.invokeExact(player);
        } catch (Throwable t) {
            midStrike = null;
            return false;
        }
    }

    static boolean isGuarding(AbstractClientPlayer player) {
        resolve();
        if (guarding == null) {
            return false;
        }
        try {
            return (boolean) guarding.invokeExact(player);
        } catch (Throwable t) {
            guarding = null;
            return false;
        }
    }
}
