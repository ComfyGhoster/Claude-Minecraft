package com.comfyghoster.comfysworkshop.client;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;

import net.neoforged.fml.ModList;

// Compatibilidad con First Person Model (firstperson, de tr7zw). Ese mod le quita la cabeza al jugador cuando juegas en primera
// persona; con la cámara sobre la mesa se ve al jugador y se vería sin cabeza. Su API deja que otros mods le digan "no actives la
// primera persona ahora" (ActivationHandler): mientras la cámara de la mesa está activa, se lo decimos. Así el mismo personaje recupera
// la cabeza (sin dibujar otro personaje aparte). Todo por reflexión: si el mod no está, no hace nada
public final class FirstPersonCompat {
    private FirstPersonCompat() {
    }

    public static void register() {
        if (!ModList.get().isLoaded("firstperson")) {
            return;
        }
        try {
            Class<?> handlerType = Class.forName("dev.tr7zw.firstperson.api.ActivationHandler");
            Object handler = Proxy.newProxyInstance(handlerType.getClassLoader(), new Class<?>[] { handlerType }, (proxy, method, args) -> {
                if (method.getName().equals("preventFirstperson")) {
                    return WorkshopCamera.active();
                }
                return method.getDeclaringClass() == Object.class ? method.invoke(proxy, args) : null;
            });
            Method register = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI").getMethod("registerPlayerHandler", Object.class);
            register.invoke(null, handler);
            ComfysWorkshop.LOGGER.info("First Person Model found: its first person view is paused while the workshop camera is active");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysWorkshop.LOGGER.warn("First Person Model is installed but its activation API could not be used", e);
        }
    }
}
