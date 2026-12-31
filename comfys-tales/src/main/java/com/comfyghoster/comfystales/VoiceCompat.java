package com.comfyghoster.comfystales;

import java.lang.reflect.Method;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Voice (por reflexión: si no está instalado, no hace nada). Tales decide qué raza tiene qué
// VOZ y se lo dice a Voice; Voice pone los sonidos. Así ningún mod depende del otro:
// - al elegir Elfo -> voz "elf"
// - al elegir otra raza -> si tenía la voz del elfo, vuelve a la "male" (si había elegido a mano otra voz, se respeta)
// Solo se manda al ELEGIR la raza (no al entrar al mundo), para no pisar un /voice select hecho a mano
public final class VoiceCompat {
    private static final String VOICE_API = "com.comfyghoster.comfysvoice.VoiceApi";
    private static final String ELF_VOICE = "elf";
    private static final String DEFAULT_VOICE = "male";
    private static final String FEMALE_VOICE = "female";

    private static boolean resolved;
    private static Method setVoice;
    private static Method getVoice;

    private VoiceCompat() {
    }

    // female = personaje de mujer (creación de personaje): voz "female", que de momento no tiene audios y se queda callada
    static void onRaceChosen(ServerPlayer player, String raceId, boolean female) {
        resolve();
        if (setVoice == null || getVoice == null) {
            return;
        }
        try {
            Object current = getVoice.invoke(null, player);
            if (female) {
                setVoice.invoke(null, player, FEMALE_VOICE);
            } else if (Races.ELF.id().equals(raceId)) {
                setVoice.invoke(null, player, ELF_VOICE);
            } else if (ELF_VOICE.equals(current) || FEMALE_VOICE.equals(current)) {
                setVoice.invoke(null, player, DEFAULT_VOICE);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Comfy's Voice is installed but its voice could not be set", e);
            setVoice = null;
        }
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfysvoice")) {
            return;
        }
        try {
            Class<?> api = Class.forName(VOICE_API);
            setVoice = api.getMethod("setVoice", ServerPlayer.class, String.class);
            getVoice = api.getMethod("getVoice", ServerPlayer.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysTales.LOGGER.warn("Comfy's Voice is installed but its API could not be reached; elves will keep the default voice", e);
        }
    }
}
