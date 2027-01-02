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
    private static Method isActing;
    private static Method currentMove;
    private static Method dashing;
    private static Method isOnAllFours;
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
            try {
                isActing = Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimator")
                        .getMethod("isActing", AbstractClientPlayer.class);
            } catch (NoSuchMethodException e) {
                // (versión de Movements sin ella: se usa isAnimating)
                isActing = isAnimating;
            }
            try {
                currentMove = Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimator").getMethod("current", AbstractClientPlayer.class);
            } catch (NoSuchMethodException e) {
                currentMove = null;
            }
            try {
                dashing = Class.forName("com.comfyghoster.comfysmovements.client.MovementsClientApi").getMethod("isDashing", AbstractClientPlayer.class);
            } catch (ReflectiveOperationException e) {
                dashing = null;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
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
        try {
            isOnAllFours = Class.forName("com.comfyghoster.comfysmovements.client.CrawlAnimator")
                    .getMethod("isAnimating", AbstractClientPlayer.class);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            // Versión de Movements sin gateo a cuatro patas: el derribado solo se desliza al empujarse
            isOnAllFours = null;
        }
        try {
            Class<?> controller = Class.forName("com.comfyghoster.comfysmovements.client.MovementController");
            airDashedRecently = controller.getMethod("airDashedRecently");
            consumeAirDash = controller.getMethod("consumeAirDash");
            isBackflipping = controller.getMethod("isBackflipping");
            consumeBackflip = controller.getMethod("consumeBackflip");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            // Versión de Movements sin estos avisos: ni barrido tras el dash en el aire ni giro tras el mortal
            airDashedRecently = null;
            isBackflipping = null;
        }
    }

    private static Method slidingCheck;
    private static Method slideEnd;
    private static Method swimDashReady;
    private static Method swimDashConsume;
    private static Method doubleJumpReady;
    private static Method doubleJumpConsume;
    private static Method backflipStart;
    private static Method bounceFlipStart;
    private static boolean slideResolved;

    private static void resolveSlide() {
        if (slideResolved) {
            return;
        }
        slideResolved = true;
        if (!ModList.get().isLoaded("comfysmovements")) {
            return;
        }
        try {
            Class<?> controller = Class.forName("com.comfyghoster.comfysmovements.client.MovementController");
            slidingCheck = controller.getMethod("isSliding");
            slideEnd = controller.getMethod("endSlideForAttack");
            doubleJumpReady = controller.getMethod("doubleJumpAttackReady");
            doubleJumpConsume = controller.getMethod("consumeDoubleJumpAttack");
            backflipStart = controller.getMethod("startBackflipFromCombat", double.class, double.class);
            try {
                bounceFlipStart = controller.getMethod("startBounceFlipFromCombat", double.class, double.class);
            } catch (ReflectiveOperationException e) {
                // (versión de Movements sin la pirueta que bloquea: se usa el mortal normal)
                bounceFlipStart = null;
            }
            try {
                swimDashReady = controller.getMethod("swimDashedRecently");
                swimDashConsume = controller.getMethod("consumeSwimDash");
            } catch (ReflectiveOperationException e) {
                // (versión de Movements sin el dash del agua: no hay enganche)
                swimDashReady = null;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            // Versión de Movements sin estos avisos: ni barrida deslizándose ni patada tras el doble salto
            slidingCheck = null;
            doubleJumpReady = null;
        }
    }

    // ¿Se está deslizando? (el clic entonces es la barrida de patada)
    static boolean isSliding() {
        resolveSlide();
        try {
            return slidingCheck != null && (boolean) slidingCheck.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            slidingCheck = null;
            return false;
        }
    }

    // Corta el deslizamiento (conservando la velocidad) para hacer la barrida
    static void endSlide() {
        resolveSlide();
        try {
            if (slideEnd != null) {
                slideEnd.invoke(null);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            slideEnd = null;
        }
    }

    // Un mortal hacia atrás con un pequeño impulso hacia atrás (Movements pone el salto y la animación)
    static boolean startBackflip(double back, double up) {
        resolveSlide();
        try {
            if (backflipStart != null) {
                backflipStart.invoke(null, back, up);
                return true;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            backflipStart = null;
        }
        return false;
    }

    // El mortal hacia atrás del rebote (pisada en diagonal y martillazos): el mismo, pero Movements no deja andar, saltar, hacer dash ni
    // esquivar hasta que acabe. Devuelve cuántos ticks dura la pirueta (0 = no se hizo: sin Movements o sin poder moverse)
    static int startBounceFlip(double back, double up) {
        resolveSlide();
        try {
            if (bounceFlipStart != null) {
                return (int) bounceFlipStart.invoke(null, back, up);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            bounceFlipStart = null;
        }
        // (Movements antiguo: el mortal de siempre, sin bloquear el movimiento; se cuenta lo que suele durar)
        return startBackflip(back, up) ? 12 : 0;
    }

    // ¿Acaba de hacer un dash nadando? (el golpe en el agua engancha al enemigo). Lo gasta: uno por dash
    static boolean takeSwimDash() {
        resolveSlide();
        return take(swimDashReady, swimDashConsume);
    }

    // ¿Acaba de hacer el doble salto? (el clic es la patada en picado). Lo gasta: una por doble salto
    static boolean takeDoubleJump() {
        resolveSlide();
        return take(doubleJumpReady, doubleJumpConsume);
    }

    private static Method airDashedRecently;
    private static Method consumeAirDash;
    private static Method isBackflipping;
    private static Method consumeBackflip;

    // ¿Acaba de hacer un dash en el aire? (con espada, el clic es el barrido horizontal). Lo gasta: uno por dash
    static boolean takeAirDash() {
        resolve();
        return take(airDashedRecently, consumeAirDash);
    }

    // Lo mismo sin gastarlo
    static boolean peekBackflip() {
        resolve();
        try {
            return isBackflipping != null && (boolean) isBackflipping.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            isBackflipping = null;
            return false;
        }
    }

    private static boolean take(Method check, Method consume) {
        if (check == null || consume == null) {
            return false;
        }
        try {
            if ((boolean) check.invoke(null)) {
                consume.invoke(null);
                return true;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Asking Comfy's Movements about air moves failed", e);
            // (todas: si no, la que falla volvería a avisar en cada clic)
            airDashedRecently = null;
            isBackflipping = null;
            doubleJumpReady = null;
            swimDashReady = null;
        }
        return false;
    }

    // ¿Le está dibujando Comfy's Movements a cuatro patas (gateando)? La voltereta del derribado empieza y acaba en esa pose
    static boolean isOnAllFours(AbstractClientPlayer player) {
        resolve();
        if (isOnAllFours == null) {
            return false;
        }
        try {
            return (boolean) isOnAllFours.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            isOnAllFours = null;
            return false;
        }
    }

    private static Method tridentJump;
    private static boolean tridentJumpResolved;

    // Saltando con el tridente: cómo queda girada el asta en la mano { x, y, z, w } y cuántos píxeles ha resbalado por ella; null si no está en ese salto
    static float[] tridentJump(AbstractClientPlayer player, boolean firstPerson) {
        if (!tridentJumpResolved) {
            tridentJumpResolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    tridentJump = Class.forName("com.comfyghoster.comfysmovements.client.MovementsClientApi").getMethod("tridentJump", AbstractClientPlayer.class, boolean.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    // (versión de Movements sin ella: a una mano, como antes)
                    tridentJump = null;
                }
            }
        }
        if (tridentJump == null) {
            return null;
        }
        try {
            return (float[]) tridentJump.invoke(null, player, firstPerson);
        } catch (ReflectiveOperationException | RuntimeException e) {
            tridentJump = null;
            return null;
        }
    }

    private static Method fastSprintCheck;
    private static boolean fastSprintResolved;

    // ¿Corre rápido (Comfy's Movements: la tecla de correr sostenida)? Sin Movements (o una versión sin correr rápido) vale correr normal:
    // así la embestida cargada sigue existiendo
    static boolean isFastSprinting(AbstractClientPlayer player) {
        if (!fastSprintResolved) {
            fastSprintResolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    fastSprintCheck = Class.forName("com.comfyghoster.comfysmovements.client.FastSprint")
                            .getMethod("isFast", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    fastSprintCheck = null;
                }
            }
        }
        if (fastSprintCheck == null) {
            return player.isSprinting();
        }
        try {
            return (boolean) fastSprintCheck.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fastSprintCheck = null;
            return player.isSprinting();
        }
    }

    // ¿Está pulsando esquivar o dash?
    // Se "come" las pulsaciones pendientes de la tecla de ESQUIVAR de Movements (E por defecto) y dice si hubo alguna. Lo usa la
    // recuperación al caer derribado (TumbleClient): así, derribado, la tecla no hace también la esquiva de Movements. Sin Movements, false
    static boolean consumeDodgeClick() {
        resolve();
        if (dodgeKey == null) {
            return false;
        }
        boolean pressed = false;
        while (dodgeKey.consumeClick()) {
            pressed = true;
        }
        return pressed;
    }

    static boolean isEvadePressed() {
        resolve();
        return (dodgeKey != null && dodgeKey.isDown()) || (dashKey != null && dashKey.isDown());
    }

    private static boolean hungrySprintResolved;
    private static Method hungrySprint;

    // ¿Deja Movements correr con hambre? (sin Movements, o una versión sin ello, no: como en Minecraft)
    static boolean canSprintHungry(net.minecraft.client.player.LocalPlayer player) {
        if (!hungrySprintResolved) {
            hungrySprintResolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    hungrySprint = Class.forName("com.comfyghoster.comfysmovements.client.MovementsClientApi").getMethod("canSprintHungry",
                            net.minecraft.client.player.LocalPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    hungrySprint = null;
                }
            }
        }
        if (hungrySprint == null) {
            return false;
        }
        try {
            return (boolean) hungrySprint.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hungrySprint = null;
            return false;
        }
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
            net.minecraft.client.player.LocalPlayer self = net.minecraft.client.Minecraft.getInstance().player;
            return diving != null && diving.getBoolean(null) || self != null && isBodySlamming(self);
        } catch (ReflectiveOperationException | RuntimeException e) {
            busyChecks = null;
            return false;
        }
    }

    // ¿Está esquivando o haciendo una acción de Movements? (sin contar las poses de caer y aterrizar)
    static boolean isEvading(AbstractClientPlayer player) {
        resolve();
        if (isActing == null) {
            return false;
        }
        try {
            return (boolean) isActing.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            isActing = null;
            return false;
        }
    }

    // ¿Lo que hace es solo SALTAR (normal, doble o desde la pared)? Para Movements también es una acción, pero no un esquive
    static boolean isJumping(AbstractClientPlayer player) {
        String move = moveName(player);
        return move.startsWith("JUMP_") || move.equals("DOUBLE_JUMP") || move.equals("WALL_JUMP");
    }

    // ¿Va hecho una bola? El clic la corta y sale el golpe (endBall)
    static boolean isBall(AbstractClientPlayer player) {
        return moveName(player).equals("DODGE_BALL");
    }

    private static Method holdStill;
    private static boolean holdResolved;

    // En un duelo: ni esquivar, ni dash, ni ningún otro movimiento (hay que llamarlo cada tick). Con una versión de Movements sin ello, al menos se
    // tragan las teclas
    static void holdStill() {
        if (!holdResolved) {
            holdResolved = true;
            try {
                holdStill = Class.forName("com.comfyghoster.comfysmovements.client.MovementController").getMethod("holdForDuel");
            } catch (ReflectiveOperationException | LinkageError e) {
                holdStill = null;
            }
        }
        if (holdStill != null) {
            try {
                holdStill.invoke(null);
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                holdStill = null;
            }
        }
        consumeDodgeClick();
        while (dashKey != null && dashKey.consumeClick()) {
            // (se tira)
        }
    }

    private static Method ballEnd;
    private static boolean ballResolved;

    // Corta la bola conservando el impulso. false = no se puede (versión de Movements sin ello)
    static boolean endBall() {
        if (!ballResolved) {
            ballResolved = true;
            try {
                ballEnd = Class.forName("com.comfyghoster.comfysmovements.client.MovementController").getMethod("endBallForAttack");
            } catch (ReflectiveOperationException | LinkageError e) {
                ballEnd = null;
            }
        }
        if (ballEnd == null) {
            return false;
        }
        try {
            ballEnd.invoke(null);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ballEnd = null;
            return false;
        }
    }

    // ¿Va hecho una bola o cayendo con el trasero al suelo? Esos movimientos ya golpean por su cuenta: mientras duran no se ataca encima
    static boolean isBodySlamming(AbstractClientPlayer player) {
        String move = moveName(player);
        return move.equals("GROUND_POUND") || move.equals("DODGE_BALL");
    }

    // El movimiento que anima ahora Movements (su nombre), o "" si ninguno
    private static String moveName(AbstractClientPlayer player) {
        resolve();
        if (currentMove == null) {
            return "";
        }
        try {
            return currentMove.invoke(null, player) instanceof Enum<?> move ? move.name() : "";
        } catch (ReflectiveOperationException | RuntimeException e) {
            currentMove = null;
            return "";
        }
    }

    // ¿Está en pleno dash, esquive, bola o trasero al suelo? (MovementsClientApi.isDashing: los saltos normales no cuentan)
    static boolean isDashing(AbstractClientPlayer player) {
        resolve();
        if (dashing == null) {
            return false;
        }
        try {
            return (boolean) dashing.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            dashing = null;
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
