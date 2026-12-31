package com.comfyghoster.comfyscompanions.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfyscompanions.ComfysCompanions;

import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Melodies (la música del modpack, solo cliente).
// Melodies dice si ahora suena una "canción para descansar" (invitesRest en su tracks.json, como "Tales Beneath the Stars"):
// mientras suena, Asha puede sentarse a tu lado si te quedas quieto escuchándola. Se lee por reflexión: no dependemos de
// Melodies al compilar, y si no está instalado no se hace nada (igual que con Take a Seat, ver TakeASeatCompat)
public final class MelodiesCompat {
    private static boolean checked;
    private static Method restInviteActive;

    private MelodiesCompat() {
    }

    public static boolean restSongPlaying() {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("comfysmelodies")) {
                try {
                    restInviteActive = Class.forName("com.comfyghoster.comfysmelodies.MusicDirector").getMethod("restInviteActive");
                    ComfysCompanions.LOGGER.info("Comfy's Melodies detected: Asha may sit with you during resting songs");
                } catch (ReflectiveOperationException | LinkageError error) {
                    ComfysCompanions.LOGGER.warn("Comfy's Melodies is installed but has no resting-song support; Asha will not sit to its songs");
                }
            }
        }
        if (restInviteActive == null) {
            return false;
        }
        try {
            return (boolean) restInviteActive.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException error) {
            ComfysCompanions.LOGGER.warn("Reading Comfy's Melodies failed; Asha will no longer sit to its songs", error);
            restInviteActive = null;
            return false;
        }
    }
}
