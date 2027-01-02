package com.comfyghoster.comfysmelodies;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

// CANCIONES QUE SE QUEDABAN SONANDO DE FONDO. Minecraft carga las canciones en otro hilo: si se manda parar una que aún se está cargando, la orden se
// pierde y la canción empieza después, sin que nadie pueda ya pararla (se oían dos a la vez; con una en bucle, para siempre). Pasaba al cerrar enseguida
// una pantalla con música (crear el personaje en Comfy's Tales) o al cambiar la música nada más empezar.
// Aquí se recuerda lo que se mandó parar (SoundEngineMixin) y, si aun así empieza, se para en ese mismo momento
@EventBusSubscriber(modid = ComfysMelodies.MODID, value = Dist.CLIENT)
public final class LateSongs {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    // (lo usan el hilo del juego y el del sonido. SoundInstance no redefine equals: cada canción es ella misma)
    private static final Set<SoundInstance> STOPPED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private LateSongs() {
    }

    public static void stopped(SoundInstance sound) {
        if (sound != null && sound.getSource() == SoundSource.MUSIC) {
            STOPPED.add(sound);
        }
    }

    public static void playing(SoundInstance sound) {
        STOPPED.remove(sound);
    }

    @SubscribeEvent
    static void onStreamStarts(PlayStreamingSourceEvent event) {
        if (STOPPED.remove(event.getSound())) {
            event.getChannel().stop();
            LOGGER.info("[Comfy's Melodies] Stopped a song that started after being stopped: {}", event.getSound().getLocation());
        }
    }
}
