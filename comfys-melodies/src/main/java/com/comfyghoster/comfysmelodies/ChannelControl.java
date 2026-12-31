package com.comfyghoster.comfysmelodies;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.function.Consumer;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.slf4j.Logger;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;

// PAUSAR Y REANUDAR UNA CANCIÓN CONCRETA. Minecraft no deja "saltar" a un punto de una canción, pero sí pausar el canal de sonido donde
// suena (es lo que hace con todos al abrir el menú de pausa). Aquí se busca el canal de NUESTRA canción (SoundManager -> SoundEngine ->
// mapa sonido -> canal, por reflexión: en NeoForge los nombres son los de Mojang también en el juego final) y se pausa o se reanuda solo
// ese. Un canal pausado no cuenta como "parado", así que Minecraft no lo libera; el streaming del .ogg sigue donde estaba al reanudar
final class ChannelControl {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static Field soundEngineField;
    private static Field instanceToChannelField;
    private static Field sourceField;
    private static boolean broken;

    private ChannelControl() {
    }

    @SuppressWarnings("unchecked")
    private static ChannelAccess.ChannelHandle handle(SoundInstance sound) {
        if (broken) {
            return null;
        }
        try {
            if (soundEngineField == null) {
                soundEngineField = SoundManager.class.getDeclaredField("soundEngine");
                soundEngineField.setAccessible(true);
                instanceToChannelField = SoundEngine.class.getDeclaredField("instanceToChannel");
                instanceToChannelField.setAccessible(true);
            }
            SoundEngine engine = (SoundEngine) soundEngineField.get(Minecraft.getInstance().getSoundManager());
            Map<SoundInstance, ChannelAccess.ChannelHandle> map = (Map<SoundInstance, ChannelAccess.ChannelHandle>) instanceToChannelField.get(engine);
            return map.get(sound);
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            LOGGER.warn("[Comfy's Melodies] Can't reach the sound channels; biome music will stop instead of pausing: {}", e.toString());
            return null;
        }
    }

    // ¿Se puede pausar? (si la reflexión falla, la música se detiene como antes)
    static boolean available() {
        return !broken;
    }

    static boolean pause(SoundInstance sound) {
        return run(sound, Channel::pause);
    }

    static boolean unpause(SoundInstance sound) {
        return run(sound, Channel::unpause);
    }

    private static boolean run(SoundInstance sound, Consumer<Channel> action) {
        ChannelAccess.ChannelHandle h = handle(sound);
        if (h == null || h.isStopped()) {
            return false;
        }
        h.execute(action);
        return true;
    }

    // Para el log: en qué segundo del búfer va el canal (en el hilo de sonido). Con el streaming de música es la posición dentro de lo
    // que está en cola, no del archivo entero, pero sirve para ver que no vuelve a 0 al reanudar
    static void logOffset(SoundInstance sound, String what) {
        if (!LOGGER.isDebugEnabled()) {
            return;
        }
        ChannelAccess.ChannelHandle h = handle(sound);
        if (h == null) {
            return;
        }
        h.execute(channel -> {
            try {
                if (sourceField == null) {
                    sourceField = Channel.class.getDeclaredField("source");
                    sourceField.setAccessible(true);
                }
                int source = sourceField.getInt(channel);
                float sec = AL10.alGetSourcef(source, AL11.AL_SEC_OFFSET);
                int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
                LOGGER.debug("[Comfy's Melodies] {} '{}': AL offset {} s, state {}", what, sound.getLocation(), String.format("%.2f", sec),
                        state == AL10.AL_PAUSED ? "paused" : state == AL10.AL_PLAYING ? "playing" : String.valueOf(state));
            } catch (ReflectiveOperationException | RuntimeException e) {
                // (solo es para el log)
            }
        });
    }
}
