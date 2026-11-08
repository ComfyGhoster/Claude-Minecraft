package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Movements (por reflexión: si no está instalado, no hace nada):
// - pulsar sus teclas de esquivar o de dash corta el combo y baja la guardia, y la guardia no vuelve hasta que termine su
//   animación (para que se vea entera)
// - tras una caída muy alta te quedas aturdido en el suelo: entonces no se puede golpear ni cubrirse
final class MovementsCompat {
    private static boolean resolved;
    private static KeyMapping dodgeKey;
    private static KeyMapping dashKey;
    private static Method isStunned;
    private static Method isAnimating;
    private static Method[] busyChecks;
    private static Field diving;

    private MovementsCompat() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfysmovements")) {
            return;
        }
        try {
            Class<?> controller = Class.forName("com.comfyghoster.comfysmovements.client.MovementController");
            dodgeKey = (KeyMapping) controller.getField("DODGE_KEY").get(null);
            dashKey = (KeyMapping) controller.getField("DASH_KEY").get(null);
            isStunned = controller.getMethod("isStunned");
            isAnimating = Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimator")
                    .getMethod("isAnimating", AbstractClientPlayer.class);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            ComfysCombat.LOGGER.warn("Comfy's Movements is installed but could not be reached; dodging will not cancel punch combos", e);
        }
        try {
            String base = "com.comfyghoster.comfysmovements.client.";
            Method climbing = Class.forName(base + "ClimbController").getDeclaredMethod("isClimbing");
            Method wallRunning = Class.forName(base + "WallRunController").getDeclaredMethod("isRunning");
            Method wallSliding = Class.forName(base + "WallSlideController").getDeclaredMethod("isSliding");
            for (Method method : new Method[] { climbing, wallRunning, wallSliding }) {
                method.setAccessible(true);
            }
            busyChecks = new Method[] { climbing, wallRunning, wallSliding };
            diving = Class.forName(base + "MovementController").getDeclaredField("diving");
            diving.setAccessible(true);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Could not read Comfy's Movements wall states; the air smash will not check them", e);
        }
    }

    // ¿Está pulsando esquivar o dash?
    static boolean isEvadePressed() {
        resolve();
        return (dodgeKey != null && dodgeKey.isDown()) || (dashKey != null && dashKey.isDown());
    }

    static boolean isStunned() {
        resolve();
        if (isStunned == null) {
            return false;
        }
        try {
            return (boolean) isStunned.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            isStunned = null;
            return false;
        }
    }

    // ¿Está en la pared (corriendo, agarrado o deslizándose) o zambulléndose? Entonces no se hace el martillazo; tras
    // saltar de la pared, sí
    static boolean isBusyInAir() {
        resolve();
        if (busyChecks == null) {
            return false;
        }
        try {
            for (Method check : busyChecks) {
                if ((boolean) check.invoke(null)) {
                    return true;
                }
            }
            return diving != null && diving.getBoolean(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            busyChecks = null;
            return false;
        }
    }

    // ¿Tiene puesta ahora una animación de Movements (esquive, dash...)?
    static boolean isAnimating(AbstractClientPlayer player) {
        resolve();
        if (isAnimating == null) {
            return false;
        }
        try {
            return (boolean) isAnimating.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            isAnimating = null;
            return false;
        }
    }
}
