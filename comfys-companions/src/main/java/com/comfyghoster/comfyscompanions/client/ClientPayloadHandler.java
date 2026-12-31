package com.comfyghoster.comfyscompanions.client;

import com.comfyghoster.comfyscompanions.AshaLine;
import com.comfyghoster.comfyscompanions.AshaLinePayload;
import com.comfyghoster.comfyscompanions.ModSounds;
import com.comfyghoster.comfyscompanions.NoticePayload;
import com.comfyghoster.comfyscompanions.Voice;
import com.comfyghoster.comfyscompanions.VoicePayload;

import net.minecraft.network.chat.Component;

// Recibe en el cliente los mensajes del servidor. Solo se carga en el cliente
public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    // Otro jugador ha hecho un gesto (G o B): se ve en su personaje
    public static void onGesture(com.comfyghoster.comfyscompanions.GesturePayload payload) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        net.minecraft.world.entity.Entity entity = mc.level.getEntity(payload.entityId());
        com.comfyghoster.comfyscompanions.Gesture[] all = com.comfyghoster.comfyscompanions.Gesture.values();
        if (entity instanceof net.minecraft.client.player.AbstractClientPlayer player && player != mc.player && payload.gesture() >= 0
                && payload.gesture() < all.length) {
            com.comfyghoster.comfyscompanions.GesturePlayer.play(player, all[payload.gesture()]);
        }
    }

    // Un aviso sin voz, solo subtítulo (por ejemplo "Parece que Asha no está cerca")
    public static void onNotice(NoticePayload payload) {
        if (payload.notice() == NoticePayload.NOT_NEARBY) {
            ThoughtsCompat.yieldTo((int) Math.ceil(SubtitleOverlay.NOTICE_SECONDS * 20.0f + 14));
            SubtitleOverlay.showNotice(Component.translatable("comfyscompanions.notice.not_nearby"), SubtitleOverlay.NOTICE_SECONDS);
        } else if (payload.notice() == NoticePayload.FEEL_NEAR) {
            // Es algo que "piensa" el jugador: va con el estilo de Comfy's Thoughts. Sin Thoughts, como aviso normal
            Component text = Component.translatable("comfyscompanions.notice.feel_near");
            if (!ThoughtsCompat.showText(text, 4 * 20)) {
                SubtitleOverlay.showNotice(text, SubtitleOverlay.NOTICE_SECONDS);
            }
        }
    }

    // Una frase de Asha: su subtítulo aparece arriba, centrado (y más adelante sonará su voz)
    public static void onAshaLine(AshaLinePayload payload) {
        AshaLine[] lines = AshaLine.values();
        if (payload.line() >= 0 && payload.line() < lines.length) {
            AshaLine line = lines[payload.line()];
            // Mientras Asha habla, no empiezan pensamientos normales de Comfy's Thoughts (si está instalado), pero lo que
            // tú estés diciendo, y sobre todo el "damn" de la herramienta rota, NUNCA se corta por lo que diga ella
            float audio = ModSounds.duration(line.durationKey(payload.variant()));
            ThoughtsCompat.yieldSoft((int) Math.ceil((audio > 0.0f ? audio : 2.5f) * 20.0f) + 14);
            AshaSubtitleOverlay.show(line, payload.variant());
        }
    }

    public static void onVoice(VoicePayload payload) {
        Voice[] voices = Voice.values();
        if (payload.voice() >= 0 && payload.voice() < voices.length) {
            Voice voice = voices[payload.voice()];
            // Lo que gritas tiene prioridad sobre los pensamientos de Comfy's Thoughts (si está instalado): se callan
            // lo que dure tu frase y su subtítulo
            ThoughtsCompat.yieldTo((int) Math.ceil(SubtitleOverlay.busySeconds(voice, payload.variant()) * 20.0f));
            SubtitleOverlay.show(voice, payload.variant());
        }
    }
}
