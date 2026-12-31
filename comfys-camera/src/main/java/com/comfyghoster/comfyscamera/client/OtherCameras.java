package com.comfyghoster.comfyscamera.client;

import com.comfyghoster.comfyscamera.ComfysCamera;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

// OTROS MODS DE CÁMARA EN TERCERA PERSONA: dos a la vez se pelearían por colocar la cámara, girar al personaje y elegir lo apuntado. Si hay uno
// instalado, manda él: las vistas de este mod se quedan quietas y se avisa una vez en el chat
final class OtherCameras {
    private static final String[] IDS = { "shouldersurfing", "betterthirdperson", "leawind_third_person" };
    // El nombre del otro mod (null = no hay ninguno)
    private static final String NAME = find();
    private static boolean told;

    private OtherCameras() {
    }

    private static String find() {
        for (String id : IDS) {
            var mod = ModList.get().getModContainerById(id);
            if (mod.isPresent()) {
                String name = mod.get().getModInfo().getDisplayName();
                ComfysCamera.LOGGER.info("{} is installed: it handles the third-person camera, so the views of Comfy's Camera stay off", name);
                return name;
            }
        }
        return null;
    }

    static boolean present() {
        return NAME != null;
    }

    // Cada tick con jugador
    static void tick(Minecraft mc) {
        // (la tecla de encender la cámara también lo dice: si no, parecería estropeada)
        while (CameraEvents.TOGGLE.consumeClick()) {
            told = false;
        }
        if (!told && mc.screen == null) {
            told = true;
            mc.player.displayClientMessage(Component.translatable("comfyscamera.message.other_camera", NAME), false);
        }
    }
}
