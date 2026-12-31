package com.comfyghoster.comfystales.client;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.UUID;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

// CHAT DE VOZ: ¿este jugador está hablando por el micrófono ahora mismo? Para mover su boca. Todo por reflexión (sin depender de esos mods
// al compilar): si no están, o su versión cambia algo, simplemente devuelve false.
//  - Plasmo Voice (su API pública de cliente): tú hablas si alguna de tus "activaciones" (pulsar para hablar, detección de voz) se activó
//    hace menos de 0,3 s; los demás, si alguna de sus fuentes de sonido está activa
//  - Simple Voice Chat: su caché de "quién está hablando" (ClientManager.getTalkCache().isTalking(uuid))
final class VoiceChatCompat {
    private static boolean plasmoTried;
    private static Object plasmo;
    private static Method getActivationManager;
    private static Method getActivations;
    private static Method getLastActivation;
    private static Method getSourceManager;
    private static Method getPlayerSources;
    private static Method isActivated;

    private static boolean svcTried;
    private static Method svcInstance;
    private static Method svcTalkCache;
    private static Method svcIsTalking;

    private VoiceChatCompat() {
    }

    static boolean isTalking(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        return plasmo(player) || simpleVoiceChat(player.getUUID());
    }

    private static boolean plasmo(Player player) {
        if (!plasmoTried) {
            plasmoTried = true;
            if (ModList.get().isLoaded("plasmovoice")) {
                try {
                    plasmo = Class.forName("su.plo.voice.client.ModVoiceClient").getField("INSTANCE").get(null);
                    Class<?> client = Class.forName("su.plo.voice.api.client.PlasmoVoiceClient");
                    getActivationManager = client.getMethod("getActivationManager");
                    getActivations = Class.forName("su.plo.voice.api.audio.capture.ActivationManager").getMethod("getActivations");
                    getLastActivation = Class.forName("su.plo.voice.api.client.audio.capture.ClientActivation").getMethod("getLastActivation");
                    getSourceManager = client.getMethod("getSourceManager");
                    getPlayerSources = Class.forName("su.plo.voice.api.client.audio.source.ClientSourceManager").getMethod("getPlayerSources",
                            UUID.class);
                    isActivated = Class.forName("su.plo.voice.api.client.audio.source.ClientAudioSource").getMethod("isActivated");
                    ComfysTales.LOGGER.info("Comfy's Tales: Plasmo Voice detectado; las bocas se mueven al hablar por el micrófono");
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    plasmo = null;
                }
            }
        }
        if (plasmo == null) {
            return false;
        }
        try {
            if (player == Minecraft.getInstance().player) {
                long now = System.currentTimeMillis();
                Object manager = getActivationManager.invoke(plasmo);
                for (Object activation : (Collection<?>) getActivations.invoke(manager)) {
                    long last = (long) getLastActivation.invoke(activation);
                    if (last > 0L && now - last < 300L) {
                        return true;
                    }
                }
                return false;
            }
            Object sources = getPlayerSources.invoke(getSourceManager.invoke(plasmo), player.getUUID());
            for (Object source : (Collection<?>) sources) {
                if ((boolean) isActivated.invoke(source)) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            plasmo = null;
        }
        return false;
    }

    private static boolean simpleVoiceChat(UUID id) {
        if (!svcTried) {
            svcTried = true;
            if (ModList.get().isLoaded("voicechat")) {
                try {
                    Class<?> manager = Class.forName("de.maxhenkel.voicechat.voice.client.ClientManager");
                    svcInstance = manager.getMethod("instance");
                    svcTalkCache = manager.getMethod("getTalkCache");
                    svcIsTalking = svcTalkCache.getReturnType().getMethod("isTalking", UUID.class);
                    ComfysTales.LOGGER.info("Comfy's Tales: Simple Voice Chat detectado; las bocas se mueven al hablar por el micrófono");
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    svcInstance = null;
                }
            }
        }
        if (svcInstance == null) {
            return false;
        }
        try {
            Object cache = svcTalkCache.invoke(svcInstance.invoke(null));
            return cache != null && (boolean) svcIsTalking.invoke(cache, id);
        } catch (ReflectiveOperationException | RuntimeException e) {
            svcInstance = null;
            return false;
        }
    }
}
