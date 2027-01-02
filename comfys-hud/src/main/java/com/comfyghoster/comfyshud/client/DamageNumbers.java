package com.comfyghoster.comfyshud.client;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfyshud.Config;
import com.comfyghoster.comfyshud.DamagePayload;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

// EL DAÑO QUE HACES: junto al enemigo sale flotando lo que le has quitado (en puntos de vida: 2 = un corazón), como el muslo de la comida pero sin dibujo.
// El color dice lo fuerte que ha sido: blanco, amarillo, naranja, rojo y morado; y los fuertes salen algo más grandes. El dibujo es de Comfy's Core
public final class DamageNumbers {
    // {daño, color}: entre uno y otro se mezclan
    private static final float[][] COLORS = { { 1, 0xF2, 0xF2, 0xEE }, { 4, 0xFF, 0xE2, 0x6B }, { 8, 0xFF, 0xA1, 0x3D }, { 14, 0xFF, 0x4B, 0x3A }, { 24, 0xC8, 0x3C, 0xFF } };
    // Cada número sale a un lado distinto del anterior: varios golpes seguidos no se pisan
    private static int side = 1;

    private DamageNumbers() {
    }

    public static void onPayload(DamagePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !Config.DAMAGE_NUMBERS.get() || !ModList.get().isLoaded("comfyscore")) {
            return;
        }
        if (payload.attackerId() != mc.player.getId() && !Config.DAMAGE_NUMBERS_OTHERS.get()) {
            return;
        }
        Entity target = mc.level.getEntity(payload.targetId());
        if (target != null) {
            Floating.show(mc, target, payload.amount());
        }
    }

    // 7 → "7"; 7,5 → "7.5"; lo muy flojo, al menos 0.1
    static String text(float amount) {
        float rounded = Math.max(0.1f, Math.round(amount * 10.0f) / 10.0f);
        return rounded == Math.round(rounded) ? Integer.toString(Math.round(rounded)) : String.format(Locale.ROOT, "%.1f", rounded);
    }

    static int color(float amount) {
        int i = 0;
        while (i < COLORS.length - 2 && amount > COLORS[i + 1][0]) {
            i++;
        }
        float[] a = COLORS[i];
        float[] b = COLORS[i + 1];
        float t = Mth.clamp((amount - a[0]) / (b[0] - a[0]), 0.0f, 1.0f);
        return (int) Mth.lerp(t, a[1], b[1]) << 16 | (int) Mth.lerp(t, a[2], b[2]) << 8 | (int) Mth.lerp(t, a[3], b[3]);
    }

    static float size(float amount) {
        return 1.0f + 0.5f * Mth.clamp((amount - 4.0f) / 16.0f, 0.0f, 1.0f);
    }

    // (aparte: esta clase usa Core, y solo se carga si está)
    private static final class Floating {
        static void show(Minecraft mc, Entity target, float amount) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            side = -side;
            // (al lado del enemigo, visto desde la cámara, a la altura del pecho o la cara)
            var left = mc.gameRenderer.getMainCamera().getLeftVector();
            double away = (target.getBbWidth() * 0.5 + 0.25 + random.nextDouble() * 0.25) * side;
            Vec3 at = target.position().add(left.x() * away, target.getBbHeight() * (0.6 + 0.3 * random.nextDouble()), left.z() * away);
            com.comfyghoster.comfyscore.api.client.FloatingText.pop(at, Component.literal(text(amount)), color(amount), size(amount));
        }
    }
}
