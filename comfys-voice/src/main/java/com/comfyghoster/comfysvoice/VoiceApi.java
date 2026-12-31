package com.comfyghoster.comfysvoice;

import net.minecraft.server.level.ServerPlayer;

// Lo que pueden pedirle a Comfy's Voice los otros mods de la serie. La llaman por reflexión (buscando esta clase por su
// nombre), así que ninguno depende de Voice para funcionar: NO cambiar el nombre de la clase ni de los métodos.
public final class VoiceApi {
    private VoiceApi() {
    }

    // Comfy's Tales: pone la voz del jugador por su nombre ("male", "female", "elf", "none"). Devuelve false si no existe
    public static boolean setVoice(ServerPlayer player, String voiceId) {
        for (VoiceType voice : VoiceType.values()) {
            if (voice.getSerializedName().equals(voiceId)) {
                player.setData(ModAttachments.VOICE, voice);
                return true;
            }
        }
        return false;
    }

    // Comfy's Tales: el nombre de la voz actual del jugador
    public static String getVoice(ServerPlayer player) {
        return player.getData(ModAttachments.VOICE).getSerializedName();
    }

    // Comfy's Movements: el jugador acaba de aterrizar de una caída muy alta y se queda aturdido (servidor)
    public static void hardLanding(ServerPlayer player) {
        VoiceEvents.onHardLanding(player);
    }

    // Comfy's Cinematics: el jugador grita de miedo mientras cae del cielo en la cinemática de la primera vez (servidor)
    public static void fallScream(ServerPlayer player) {
        VoiceEvents.onFallScream(player);
    }

    // Comfy's Combat: el jugador acaba de soltar el giro de espada (great = el gran giro) (servidor)
    public static void spinAttack(ServerPlayer player, boolean great) {
        VoiceEvents.onSpinAttack(player, great);
    }

    // Comfy's Combat: el jugador acaba de dar un golpe (puñetazo o patada) a un bloque que está rompiendo (servidor). Suena el
    // gruñido de ataque normal, pero no en cada golpe: espera un rato entre uno y otro (ver VoiceEvents.onBlockStrike)
    public static void blockStrike(ServerPlayer player) {
        VoiceEvents.onBlockStrike(player);
    }
}
