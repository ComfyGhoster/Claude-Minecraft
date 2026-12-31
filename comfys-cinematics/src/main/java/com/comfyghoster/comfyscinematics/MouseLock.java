package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;

// Mientras hay una cinemática, el ratón NO gira a tu personaje (se le veía mover la cabeza en plena toma, y al acabar la vista aparecía donde
// lo hubieras llevado). Minecraft pregunta la sensibilidad justo antes de aplicar cada movimiento: aquí se le contesta "ninguna", así que
// ese movimiento se gasta sin acumularse. Tampoco gira durante el vuelo final de Comfy's Camera hasta tu vista, que para quien mira es parte de
// la misma escena: ahí vuelve poco a poco, sin tirón (si te mueves, Camera acaba el vuelo enseguida y el ratón vuelve con él).
// La cabeza no se queda tiesa: lo que la mueve por su cuenta (respiración, gestos) sigue igual
final class MouseLock {
    // En qué parte del vuelo final empieza a volver el ratón
    private static final double FREE_FROM = 0.6;
    private static long flightStart;
    private static double flightMillis;

    private MouseLock() {
    }

    // Empieza el vuelo de Camera hasta tu vista
    static void onFlight(int ticks) {
        flightStart = net.minecraft.Util.getMillis();
        flightMillis = ticks * 50.0;
    }

    // Cuánto manda el ratón ahora (0 = nada, 1 = como siempre)
    private static double freedom() {
        if (CinematicDirector.blocking()) {
            return 0.0;
        }
        if (flightMillis <= 0.0) {
            return 1.0;
        }
        double s = (net.minecraft.Util.getMillis() - flightStart) / flightMillis;
        if (s >= 1.0 || !CameraCompat.flying()) {
            flightMillis = 0.0;
            return 1.0;
        }
        return HordeShot.smooth((s - FREE_FROM) / (1.0 - FREE_FROM));
    }

    // El último en hablar: el zoom y otros mods también cambian la sensibilidad
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onTurn(CalculatePlayerTurnEvent event) {
        if (Minecraft.getInstance().player == null) {
            return;
        }
        double free = freedom();
        if (free >= 1.0) {
            return;
        }
        // (Minecraft gira según el cubo de "sensibilidad * 0,6 + 0,2")
        double speed = (event.getMouseSensitivity() * 0.6F + 0.2F) * Math.cbrt(free);
        event.setMouseSensitivity((speed - 0.2F) / 0.6F);
        // (la cámara suave de Minecraft guarda movimiento para después)
        event.setCinematicCameraEnabled(false);
    }
}
