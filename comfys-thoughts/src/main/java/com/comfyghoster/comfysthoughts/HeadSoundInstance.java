package com.comfyghoster.comfysthoughts;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

// Un pensamiento: suena en el mundo, pegado a la CÁMARA (el oído del jugador), y la SIGUE cada tick. Al ser un sonido
// posicional normal, mods como Sound Physics Remastered le aplican reverb y oclusión según el entorno (una cueva...).
// Como la fuente está pegada al oído, el volumen no baja por distancia
public class HeadSoundInstance extends AbstractTickableSoundInstance {
    public HeadSoundInstance(SoundEvent event, float volume) {
        super(event, SoundSource.VOICE, RandomSource.create());
        this.volume = volume;
        this.pitch = 1.0f;
        this.looping = false;
        this.delay = 0;
        moveToHead();
    }

    private void moveToHead() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player != null) {
            // El oído del juego es la CÁMARA: en una cinemática o en tercera persona está lejos de la cabeza. La voz va siempre pegada a la
            // cámara y suena a su volumen. Antes solo si estaba a más de 6 bloques: en las tomas medias se oía baja y subía al acercarse la
            // cámara (2026-12-31)
            net.minecraft.client.Camera camera = mc.gameRenderer.getMainCamera();
            Vec3 at = camera.isInitialized() ? camera.getPosition() : player.getEyePosition();
            this.x = at.x;
            this.y = at.y;
            this.z = at.z;
        }
    }

    @Override
    public void tick() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isRemoved()) {
            stop();
            return;
        }
        moveToHead();
    }
}
