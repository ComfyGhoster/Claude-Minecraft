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
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player != null) {
            Vec3 eyes = player.getEyePosition();
            // El oído del juego es la CÁMARA: en una cinemática (Absolute AFK Cinema, Comfy's Cinematics...) está lejos del jugador y la voz,
            // pegada a su cabeza, sonaba lejana y baja. Si la cámara está apartada, la voz se pega a la cámara y suena clara y a su volumen
            Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
            Vec3 at = mc.gameRenderer.getMainCamera().isInitialized() && camera.distanceToSqr(eyes) > 6.0 * 6.0 ? camera : eyes;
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
