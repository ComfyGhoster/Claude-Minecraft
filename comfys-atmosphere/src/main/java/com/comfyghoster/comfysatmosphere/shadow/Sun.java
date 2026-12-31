package com.comfyghoster.comfysatmosphere.shadow;

import org.joml.Vector3f;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

// De dónde viene la luz ahora mismo (el sol de día, la luna de noche), cuánto oscurece la sombra y de qué color son la luz y la sombra
public final class Sun {
    // Lo más que la sombra quita de la luz del cielo (con la fuerza de las opciones al máximo)
    private static final float MAX_DARKEN = 0.62f;
    // De noche las sombras de la luna son más suaves
    private static final float MOON_STRENGTH = 0.7f;

    // Hacia el sol (o la luna): un vector de largo 1
    public static final Vector3f dir = new Vector3f(0.0f, 1.0f, 0.0f);
    public static boolean moon;
    // Cuánto oscurece la sombra ahora (0 = nada: de noche sin sombras de luna, o con el sol en el horizonte)
    public static float strength;
    public static final Vector3f litTint = new Vector3f(1.0f);
    public static final Vector3f shadeTint = new Vector3f(1.0f);

    private Sun() {
    }

    static void update(ClientLevel level, float partialTick) {
        // El ángulo del sol de Minecraft (0 a mediodía). El sol sale por el este (+X) y se pone por el oeste (-X), como en el cielo
        float angle = level.getSunAngle(partialTick);
        float sx = -Mth.sin(angle);
        float sy = Mth.cos(angle);
        moon = sy < 0.0f;
        if (moon) {
            sx = -sx;
            sy = -sy;
        }
        dir.set(sx, sy, 0.0f).normalize();

        // Cerca del horizonte las sombras se alargan muchísimo: se desvanecen suavemente al salir y al ponerse
        float up = smooth(0.0f, 0.12f, sy);
        float rain = level.getRainLevel(partialTick);
        float thunder = level.getThunderLevel(partialTick);
        float weather = (1.0f - 0.85f * rain) * (1.0f - 0.5f * thunder);
        float s = Config.SHADOW_STRENGTH.get().floatValue() * MAX_DARKEN * up * weather;
        // (estilo ilustrado, desde 2026-12-15: sombras más suaves y llenas de luz del cielo, como en Trace)
        if (com.comfyghoster.comfysatmosphere.post.ColorStyle.effective() == com.comfyghoster.comfysatmosphere.Config.VisualStyle.ILLUSTRATED) {
            s *= 0.68f;
        }
        if (moon) {
            s *= Config.MOON_SHADOWS.get() ? MOON_STRENGTH : 0.0f;
        }
        strength = s;

        // Los colores: de día, la luz algo cálida (naranja con el sol bajo) y la sombra algo azul (la luz del cielo); de noche, la luz
        // de la luna algo azulada. Con lluvia, casi sin color
        float k = Config.LIGHT_COLOR.get().floatValue() * (1.0f - 0.7f * rain);
        if (moon) {
            tint(litTint, 0.94f, 0.98f, 1.07f, k);
            tint(shadeTint, 0.92f, 0.96f, 1.05f, k);
        } else {
            float warm = 1.0f - smooth(0.08f, 0.5f, sy);
            tint(litTint, Mth.lerp(warm, 1.05f, 1.17f), Mth.lerp(warm, 1.0f, 0.93f), Mth.lerp(warm, 0.94f, 0.76f), k);
            tint(shadeTint, 0.87f, 0.94f, 1.08f, k);
        }
    }

    private static void tint(Vector3f out, float r, float g, float b, float amount) {
        out.set(Mth.lerp(amount, 1.0f, r), Mth.lerp(amount, 1.0f, g), Mth.lerp(amount, 1.0f, b));
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}
