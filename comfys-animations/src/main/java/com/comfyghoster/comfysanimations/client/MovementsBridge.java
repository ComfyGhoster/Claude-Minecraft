package com.comfyghoster.comfysanimations.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

// LO QUE ANIMATIONS LE PREGUNTA A COMFY'S MOVEMENTS, si está instalado (por reflexión, a su fachada pública
// com.comfyghoster.comfysmovements.client.MovementsClientApi). Sin Movements, Animations funciona igual y solo pierde estos detalles:
//  - fastSprint: los brazos de dibujo animado al "correr rápido" (una habilidad de Movements)
//  - isHungry: el hambre de OTROS jugadores (Minecraft solo manda a cada cliente el hambre propia; la de los demás la avisa el servidor de
//    Movements). Sin Movements, la cojera por hambre solo se ve en tu propio personaje
//  - animatesLandings: Movements tiene sus propias animaciones de caer y aterrizar; si están encendidas, la sacudida de Reactions tras una
//    caída fuerte no se hace (antes salían las dos a la vez)
public final class MovementsBridge {
    private static final String API = "com.comfyghoster.comfysmovements.client.MovementsClientApi";

    private static boolean resolved;
    private static MethodHandle fastSprint;
    private static MethodHandle hungry;
    private static MethodHandle landings;

    private MovementsBridge() {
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
            Class<?> api = Class.forName(API);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            fastSprint = lookup.findStatic(api, "isFastSprinting", MethodType.methodType(boolean.class, AbstractClientPlayer.class));
            hungry = lookup.findStatic(api, "isHungry", MethodType.methodType(boolean.class, Player.class));
            landings = lookup.findStatic(api, "animatesLandings", MethodType.methodType(boolean.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysAnimations.LOGGER.warn("Comfy's Movements is installed but its client API could not be reached; fast sprint arms, "
                    + "other players' hunger limp and the landing hand-off will not be used", e);
            fastSprint = null;
            hungry = null;
            landings = null;
        }
    }

    public static boolean fastSprint(AbstractClientPlayer player) {
        resolve();
        if (fastSprint == null) {
            return false;
        }
        try {
            return (boolean) fastSprint.invokeExact(player);
        } catch (Throwable t) {
            fastSprint = null;
            return false;
        }
    }

    public static boolean isHungry(Player player) {
        resolve();
        if (hungry == null) {
            return false;
        }
        try {
            return (boolean) hungry.invokeExact(player);
        } catch (Throwable t) {
            hungry = null;
            return false;
        }
    }

    // ¿Tiene puesta ahora una animación de movimiento de Movements (dash, doble salto, caída, aterrizaje...)? Mientras, la pose de caída
    // de FlightPose se aparta. Y cuándo fue el último dash en el agua del jugador propio (el nado de tortuga deja ver su planeo)
    private static MethodHandle animating;
    private static MethodHandle dashing;
    private static MethodHandle swimDash;
    private static boolean resolvedMore;

    private static void resolveMore() {
        if (resolvedMore) {
            return;
        }
        resolvedMore = true;
        if (!ModList.get().isLoaded("comfysmovements")) {
            return;
        }
        try {
            Class<?> api = Class.forName(API);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            animating = lookup.findStatic(api, "isAnimating", MethodType.methodType(boolean.class, AbstractClientPlayer.class));
            swimDash = lookup.findStatic(api, "lastSwimDashMillis", MethodType.methodType(long.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            animating = null;
            swimDash = null;
        }
        try {
            dashing = MethodHandles.publicLookup().findStatic(Class.forName(API), "isDashing", MethodType.methodType(boolean.class, AbstractClientPlayer.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            // (un Movements de antes de 2027)
            dashing = null;
        }
    }

    // ¿Está en pleno dash, esquive, bola o trasero al suelo? Mientras, la postura del arco tensado (BowDraw) se aparta
    public static boolean isDashing(AbstractClientPlayer player) {
        resolveMore();
        if (dashing == null) {
            return false;
        }
        try {
            return (boolean) dashing.invokeExact(player);
        } catch (Throwable t) {
            dashing = null;
            return false;
        }
    }

    private static boolean effortLooked;
    private static MethodHandle effort;

    // Cuánto le cuesta nadar (0 a 1): contra la corriente o subiendo desde lo hondo. 0 sin Movements (o con uno de antes)
    public static float swimEffort(AbstractClientPlayer player) {
        if (!effortLooked) {
            effortLooked = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    effort = MethodHandles.publicLookup().findStatic(Class.forName(API), "swimEffort", MethodType.methodType(float.class, AbstractClientPlayer.class));
                } catch (ReflectiveOperationException | LinkageError e) {
                    effort = null;
                }
            }
        }
        if (effort == null) {
            return 0.0f;
        }
        try {
            return (float) effort.invokeExact(player);
        } catch (Throwable t) {
            effort = null;
            return 0.0f;
        }
    }

    public static boolean isAnimating(AbstractClientPlayer player) {
        resolveMore();
        if (animating == null) {
            return false;
        }
        try {
            return (boolean) animating.invokeExact(player);
        } catch (Throwable t) {
            animating = null;
            return false;
        }
    }

    public static long lastSwimDashMillis() {
        resolveMore();
        if (swimDash == null) {
            return Long.MIN_VALUE / 2;
        }
        try {
            return (long) swimDash.invokeExact();
        } catch (Throwable t) {
            swimDash = null;
            return Long.MIN_VALUE / 2;
        }
    }

    public static boolean animatesLandings() {
        resolve();
        if (landings == null) {
            return false;
        }
        try {
            return (boolean) landings.invokeExact();
        } catch (Throwable t) {
            landings = null;
            return false;
        }
    }
}
