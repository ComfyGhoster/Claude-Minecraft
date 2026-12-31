package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

// EL CLIC DE 8 BITS DE LOS BOTONES (opción retroButtonClick): cuando va a sonar el clic de Minecraft, suena el nuestro, con el mismo volumen,
// tono y categoría. Se busca por su nombre en sounds.json, sin registrarlo (ver ComfysHud). Va el último (LOWEST): si otro mod ya ha
// cambiado o callado el clic, se respeta
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class RetroClick {
    private static final ResourceLocation VANILLA = SoundEvents.UI_BUTTON_CLICK.value().getLocation();
    private static final ResourceLocation RETRO = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "ui.click_8bit");

    private RetroClick() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onPlaySound(PlaySoundEvent event) {
        SoundInstance click = event.getSound();
        if (click == null || !click.getLocation().equals(VANILLA) || !Config.SPEC.isLoaded() || !Config.RETRO_BUTTON_CLICK.get()) {
            return;
        }
        // (el volumen y el tono no se pueden leer hasta que el sonido ha elegido su archivo: lo hace resolve)
        click.resolve(Minecraft.getInstance().getSoundManager());
        event.setSound(new SimpleSoundInstance(RETRO, click.getSource(), click.getVolume(), click.getPitch(), SoundInstance.createUnseededRandom(),
                click.isLooping(), click.getDelay(), click.getAttenuation(), click.getX(), click.getY(), click.getZ(), click.isRelative()));
    }
}
