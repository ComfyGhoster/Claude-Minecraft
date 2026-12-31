package com.comfyghoster.comfysspawn.client;

import com.comfyghoster.comfysspawn.Config;
import com.comfyghoster.comfysspawn.DoorShake;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

// LA SACUDIDA DE CÁMARA cuando la gran puerta se mueve: un temblor pequeño y lento (no mareante), más fuerte cuanto más cerca estés
// y que se apaga solo. Lee el "buzón" DoorShake, que llena la puerta en cada tick
public final class DoorCameraShake {
    private DoorCameraShake() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> DoorShake.strength *= 0.86f);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, DoorCameraShake::onCamera);
    }

    private static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float s = DoorShake.strength;
        if (s < 0.002f || !Config.CAMERA_SHAKE.get()) {
            return;
        }
        double dist = event.getCamera().getPosition().distanceTo(DoorShake.source);
        float falloff = (float) Mth.clamp(1.0 - dist / 28.0, 0.0, 1.0);
        float amp = s * falloff * 1.4f;
        if (amp <= 0.0f) {
            return;
        }
        var mc = Minecraft.getInstance();
        float t = (mc.level == null ? 0 : mc.level.getGameTime()) + (float) event.getPartialTick();
        // Varias ondas lentas mezcladas: parece un retumbar, no una vibración de móvil
        event.setPitch(event.getPitch() + amp * (Mth.sin(t * 1.9f) * 0.6f + Mth.sin(t * 3.3f + 1.0f) * 0.35f));
        event.setYaw(event.getYaw() + amp * (Mth.sin(t * 1.4f + 2.0f) * 0.4f));
        event.setRoll(event.getRoll() + amp * (Mth.sin(t * 2.6f + 0.5f) * 0.5f));
    }
}
