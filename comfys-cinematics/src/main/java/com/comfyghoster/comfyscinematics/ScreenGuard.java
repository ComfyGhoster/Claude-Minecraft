package com.comfyghoster.comfyscinematics;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// La prioridad de las cinemáticas sobre las ventanas de otros mods (Fantasy Mounts, Explosion Overhaul...): mientras hay
// pantalla de carga o cinemática, cualquier ventana nueva se CANCELA antes de que llegue a abrirse (así no se dibuja ni congela el
// mundo) y se guarda; al acabar se abren una a una, en el mismo orden. Se dejan pasar las pantallas del propio Minecraft que
// cargan el mundo, y las de pausa o chat no se guardan (el Esc omite la cinemática)
public final class ScreenGuard {
    private static final Deque<Screen> QUEUE = new ArrayDeque<>();

    private ScreenGuard() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onOpening(ScreenEvent.Opening event) {
        Screen screen = event.getNewScreen();
        // La ventana de morir ("Reaparecer / salir al menú"): la cinemática de la muerte la sustituye y no llega a abrirse
        if (screen instanceof net.minecraft.client.gui.screens.DeathScreen && CinematicDirector.handleDeath()) {
            event.setCanceled(true);
            return;
        }
        // (la creación de personaje de Comfy's Tales pasa siempre: va antes que la cinemática de entrada, que la espera)
        if (!CinematicDirector.blocking() || screen == null || screen instanceof ReceivingLevelScreen
                || screen instanceof ProgressScreen || TalesCompat.isCreatorScreen(screen) || TalesCompat.isEntryScreen(screen)) {
            return;
        }
        event.setCanceled(true);
        // (una sola de cada tipo: hay ventanas que Minecraft intenta abrir en cada tick, como la de morir, y se acumulaban a cientos)
        if (!(screen instanceof PauseScreen) && !(screen instanceof ChatScreen)
                && QUEUE.stream().noneMatch(s -> s.getClass() == screen.getClass())) {
            QUEUE.add(screen);
            ComfysCinematics.LOGGER.info("Held back a window until the cinematic ends: {}", screen.getClass().getName());
        }
    }

    static void clear() {
        QUEUE.clear();
    }

    // Al acabar: la primera ventana guardada se abre ya; las demás, cuando se cierre la anterior (onTick)
    static void release() {
        Screen next = QUEUE.poll();
        if (next != null) {
            Minecraft.getInstance().setScreen(next);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!CinematicDirector.blocking() && mc.screen == null && !QUEUE.isEmpty() && mc.player != null) {
            mc.setScreen(QUEUE.poll());
        }
    }
}