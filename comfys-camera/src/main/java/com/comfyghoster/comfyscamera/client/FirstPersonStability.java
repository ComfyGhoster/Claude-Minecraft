package com.comfyghoster.comfyscamera.client;

import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

// Estabilidad en primera persona:
//  1) Al subir un escalón (escaleras, losas, bloques pequeños) el juego te sube de golpe 0,5 bloques en un tick
//     y la cámara (y los brazos, que van pegados a ella) dan un salto. Aquí la altura de la cámara "persigue"
//     la altura real con suavidad, así el salto se convierte en una subida corta y blanda.
//  2) Al girar el ratón de golpe, los brazos se quedan atrás y se balancean mucho. Aquí ese retraso se limita.
public final class FirstPersonStability {
    private FirstPersonStability() {
    }

    // Diferencia (en bloques) entre la altura que se ve y la real; 0 = sin suavizado ahora mismo
    private static double offset;
    private static double lastRealY = Double.NaN;
    private static long lastNanos;

    // Llamado cada fotograma al colocar la cámara en primera persona: devuelve la altura de ojos suavizada
    public static double smoothEyeY(LocalPlayer player, double realY) {
        long now = System.nanoTime();
        double dt = lastNanos == 0L ? 0.0 : Math.min((now - lastNanos) / 1.0e9, 0.1);
        lastNanos = now;
        if (!Config.STEP_SMOOTHING.get() || player.isPassenger() || player.getAbilities().flying || player.isSwimming()
                || player.isFallFlying() || Double.isNaN(lastRealY)) {
            offset = 0.0;
            lastRealY = realY;
            return realY;
        }
        double delta = realY - lastRealY;
        lastRealY = realY;
        // Un salto grande (teletransporte, reaparecer) no se suaviza
        if (Math.abs(delta) > 1.5) {
            offset = 0.0;
            return realY;
        }
        // Solo los cambios de altura "a escalón" (estando en el suelo) se guardan en el desfase;
        // en el aire (saltar, caer) la cámara sigue al cuerpo tal cual, como siempre
        if (player.onGround()) {
            offset -= delta;
        }
        // El desfase se va soltando poco a poco (cuanta más suavidad, más despacio)
        double speed = Mth.lerp(Config.STEP_SMOOTHING_STRENGTH.get(), 30.0, 6.0);
        offset *= Math.exp(-dt * speed);
        // Nunca más de medio bloque y pico por detrás, para no meter la cámara en los bloques
        offset = Mth.clamp(offset, -0.6, 0.6);
        if (Math.abs(offset) < 1.0e-4) {
            offset = 0.0;
        }
        return realY + offset;
    }

    // Llamado cada tick: limita cuánto se retrasan los brazos respecto a la mirada (el balanceo al girar)
    public static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || !Config.ARM_STABILITY.get()) {
            return;
        }
        float max = Config.ARM_MAX_SWAY.get().floatValue();
        player.xBob = player.getXRot() + Mth.clamp(player.xBob - player.getXRot(), -max, max);
        player.yBob = player.getYRot() + Mth.clamp(Mth.wrapDegrees(player.yBob - player.getYRot()), -max, max);
    }

    // El desfase de ahora (bloques; negativo = la cámara va por debajo de la altura real). Lo lee Comfy's First Person para mover las
    // manos con la cámara (si no, el cuerpo sube de golpe y las manos dan un tirón hacia arriba al pisar losas y escalones)
    public static float stepOffset() {
        return (float) offset;
    }

    public static void reset() {
        offset = 0.0;
        lastRealY = Double.NaN;
        lastNanos = 0L;
    }
}
