package com.comfyghoster.comfysthoughts;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

// Un pensamiento: suena en el mundo (a la altura de la cabeza del jugador) y SIGUE al jugador cada tick. Al ser un sonido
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
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            Vec3 eyes = player.getEyePosition();
            this.x = eyes.x;
            this.y = eyes.y;
            this.z = eyes.z;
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
