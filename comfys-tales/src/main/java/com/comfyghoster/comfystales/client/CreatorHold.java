package com.comfyghoster.comfystales.client;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// EL MUNDO ESPERA MIENTRAS CREAS TU PERSONAJE (la primera vez en un mundo). Antes, mientras estaba abierto el creador, el mundo seguía
// funcionando detrás: el servidor generaba chunks, movía mobs... y la pantalla iba lenta. Ahora, mientras se crea el personaje:
//  - en UN JUGADOR, el servidor integrado se queda en pausa (IntegratedServerMixin), sin pausar el sonido (la música del creador sigue)
//  - el mundo no se dibuja detrás del salón (GameRendererMixin): solo se dibujan el salón, el maniquí y las letras
// Al terminar (las letras ya han salido), el mundo sigue: la pantalla de carga de Comfy's Cinematics espera a que el terreno esté listo
// y después viene la caída desde el cielo. En un servidor multijugador no se puede parar el servidor: solo se deja de dibujar el mundo
public final class CreatorHold {
    // Lo lee el hilo del servidor integrado
    private static volatile boolean holding;

    private CreatorHold() {
    }

    public static boolean holding() {
        return holding;
    }

    // ¿No dibujar el mundo? (solo en el hilo de dibujo)
    public static boolean skipWorldRender() {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen instanceof CharacterScreen cs && cs.isFirstTime();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        boolean creating = mc.screen instanceof CharacterScreen cs ? cs.isFirstTime() : ClientRaces.firstTimePending();
        boolean now = creating && mc.hasSingleplayerServer() && mc.level != null;
        if (now != holding) {
            // (en el log: los ticks del servidor al empezar y al acabar la espera deben ser casi iguales: el mundo no ha avanzado)
            var server = mc.getSingleplayerServer();
            com.comfyghoster.comfystales.ComfysTales.LOGGER.info("[CreatorHold] {} · tick del servidor {} · {} FPS", now ? "mundo en espera" : "el mundo sigue",
                    server != null ? server.getTickCount() : -1, mc.getFps());
        }
        holding = now;
        if (now && mc.level.getGameTime() % 100 == 0) {
            com.comfyghoster.comfystales.ComfysTales.LOGGER.debug("[CreatorHold] creador abierto · {} FPS", mc.getFps());
        }
    }
}
