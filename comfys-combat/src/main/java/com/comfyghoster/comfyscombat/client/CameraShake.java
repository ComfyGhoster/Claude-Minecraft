package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

// Sacudida de cámara cuando TUS golpes aciertan: un temblor corto y rápido que se apaga solo (unas décimas de segundo). Muy
// suave en los golpes rápidos y algo más en los fuertes. La configuración (cameraShake) la escala; 0 = nunca
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class CameraShake {
    // Grados de temblor según la fuerza del golpe (0 suave ... 3 muy fuerte) y ticks en los que se reduce a un tercio
    private static final float[] DEGREES = { 0.6f, 1.0f, 1.7f, 2.6f };
    private static final double DECAY_TICKS = 2.2;

    private static double start = -1000.0;
    private static float amplitude;
    private static float seed;

    private CameraShake() {
    }

    static void kick(int strength) {
        float scale = Config.CAMERA_SHAKE.get().floatValue();
        if (scale <= 0.0f) {
            return;
        }
        float wanted = DEGREES[Mth.clamp(strength, 0, 3)] * scale;
        // Si ya estaba temblando más fuerte, se deja ese
        if (wanted >= current()) {
            amplitude = wanted;
            start = FxClock.now();
            seed = (float) (Math.random() * 100.0);
        }
    }

    private static float current() {
        double age = FxClock.now() - start;
        return age < 0.0 ? 0.0f : amplitude * (float) Math.exp(-age / DECAY_TICKS);
    }

    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float a = current();
        if (a < 0.02f) {
            return;
        }
        double age = FxClock.now() - start;
        event.setPitch(event.getPitch() + a * 0.8f * (float) Math.sin(age * 2.9 + seed));
        event.setYaw(event.getYaw() + a * 0.6f * (float) Math.sin(age * 2.3 + seed * 1.7));
        event.setRoll(event.getRoll() + a * (float) Math.sin(age * 3.7 + seed * 2.3));
    }
}
