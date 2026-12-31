package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.fml.ModList;

// La VOZ de tus golpes (Comfy's Voice, si está instalado). Se pide cuando el golpe sale de verdad, a la vez que su animación y su estela, y
// no al hacer clic: así cada golpe suena y los clics que no dan ningún golpe no. Por reflexión, sin depender de Voice al compilar
public final class StrikeVoice {
    private static boolean resolved;
    private static Method strike;

    private StrikeVoice() {
    }

    static void play() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysvoice")) {
                try {
                    strike = Class.forName("com.comfyghoster.comfysvoice.ClientVoiceApi").getMethod("strike");
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysCombat.LOGGER.info("This Comfy's Voice version has no strike voice; it will keep using the clicks");
                }
            }
        }
        if (strike == null) {
            return;
        }
        try {
            strike.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Calling Comfy's Voice failed; disabling the strike voice", e);
            strike = null;
        }
    }

    // ¿Los clics de ahora son golpes de Combat? Entonces la voz la pide cada golpe (play) y Voice no debe sonar con el clic. No en los
    // forcejeos (machacar el botón no son golpes sueltos) ni con el golpe aplastante del mazo, que es el de Minecraft
    public static boolean ownsClicks() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && FistInput.canFight(player) && !TangleClient.active() && !BladeLockClient.eventActive() && !MaceThrowClient.vanillaSmash(player);
    }
}
