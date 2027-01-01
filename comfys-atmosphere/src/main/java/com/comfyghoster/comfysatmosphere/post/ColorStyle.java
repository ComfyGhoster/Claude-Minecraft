package com.comfyghoster.comfysatmosphere.post;

import org.joml.Vector3f;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.Config.VisualStyle;
import com.comfyghoster.comfysatmosphere.water.Water;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LightLayer;

// ESTILOS VISUALES: el "look" de color de la imagen. Cada estilo es una receta de:
// - temperatura (frío azulado <-> cálido dorado), saturación, contraste, brillo y "lift" (negros levantados, aspecto desvaído)
// - un tinte para las sombras y otro para las luces (por ejemplo, sombras verdeazuladas y luces doradas)
// - cuánto bloom y rayos de sol pone, y cuánta viñeta añade
// Encima van los cuatro ajustes del jugador (temperatura, saturación, contraste, brillo), que valen para cualquier estilo.
// Lo usa CinematicLight para el shader post_composite
//
// TURQUESA VIVO (TURQUOISE): cielo turquesa intenso, la lejanía se funde en neblina turquesa (perspectiva aérea, con la profundidad),
// los verdes y amarillos de la vegetación más saturados y cálidos, sombras cian, luces doradas y curva tonal de cine (suave en los
// extremos). La neblina y el cielo turquesa solo se notan DE DÍA al aire libre: de noche, en cuevas, bajo el agua o con luna de sangre
// se apagan solos
public final class ColorStyle {
    private record Recipe(float temperature, float saturation, float contrast, float brightness, float lift,
            float shadowR, float shadowG, float shadowB, float lightR, float lightG, float lightB,
            float bloom, float rays, float vignette) {
    }

    // El color de la neblina lejana del estilo turquesa
    public static final float HAZE_R = 0.42f;
    public static final float HAZE_G = 0.82f;
    public static final float HAZE_B = 0.86f;
    // (solo pruebas: el turquesa fijo de antes, para comparar)
    public static boolean fixedHazeForTests;

    // EL COLOR DE LA NEBLINA LEJANA en este momento: el de la niebla que de verdad hay (la del bioma, ya con su toque turquesa), nunca más
    // claro que ella. Antes era siempre el mismo turquesa: en la sabana, con la niebla verdosa, las nubes del horizonte salían de un
    // turquesa chillón que no pegaba con nada. En una llanura la niebla ya es turquesa: allí se ve igual que siempre
    public static void haze(float[] out) {
        float[] fog = com.comfyghoster.comfysatmosphere.fog.AtmosphereFog.shownColor();
        float lum = fog[0] * 0.2126f + fog[1] * 0.7152f + fog[2] * 0.0722f;
        if (fixedHazeForTests || lum < 0.02f) {
            out[0] = HAZE_R;
            out[1] = HAZE_G;
            out[2] = HAZE_B;
            return;
        }
        float k = Math.min(HAZE_R * 0.2126f + HAZE_G * 0.7152f + HAZE_B * 0.0722f, lum * 1.05f) / lum;
        for (int i = 0; i < 3; i++) {
            out[i] = Math.min(1.0f, fog[i] * k);
        }
    }

    private static Recipe recipe(VisualStyle style) {
        return switch (style) {
            // Dorado de media tarde: luces cálidas, algo más de color, bloom y rayos generosos
            case WARM -> new Recipe(0.45f, 0.1f, 0.04f, 0.02f, 0.01f, 1.03f, 1.0f, 0.96f, 1.05f, 1.01f, 0.95f, 1.2f, 1.3f, 0.05f);
            // Mañana de invierno: azulado, nítido, algo menos de color
            case COLD -> new Recipe(-0.55f, -0.12f, 0.06f, 0.0f, 0.0f, 0.92f, 0.98f, 1.08f, 0.97f, 1.0f, 1.05f, 0.9f, 0.8f, 0.05f);
            // Colores intensos y buen contraste
            case VIVID -> new Recipe(0.05f, 0.45f, 0.15f, 0.02f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.1f, 1.0f, 0.0f);
            // Noche de miedo: apagado, oscuro, sombras verdosas y bordes cerrados
            case GLOOMY -> new Recipe(-0.2f, -0.35f, 0.15f, -0.08f, 0.0f, 0.9f, 1.0f, 0.97f, 1.0f, 0.98f, 0.94f, 0.7f, 0.6f, 0.3f);
            // Bosque encantado: brillo suave, sombras turquesa y luces doradas, negros algo levantados
            case FANTASY -> new Recipe(0.2f, 0.22f, -0.04f, 0.04f, 0.03f, 0.97f, 1.01f, 1.04f, 1.07f, 1.04f, 0.92f, 1.6f, 1.4f, 0.1f);
            // Foto antigua: desvaído, sepia y viñeta
            case RETRO -> new Recipe(0.3f, -0.3f, -0.08f, 0.0f, 0.06f, 1.0f, 0.97f, 0.9f, 1.05f, 1.0f, 0.88f, 0.8f, 0.9f, 0.25f);
            // Turquesa vivo: color intenso, contraste alto pero suave, sombras cian y luces doradas, bloom y rayos generosos
            case TURQUOISE -> new Recipe(0.12f, 0.32f, 0.12f, 0.05f, 0.0f, 0.86f, 1.0f, 1.1f, 1.08f, 1.04f, 0.86f, 1.5f, 1.3f, 0.14f);
            // Ilustrado (idea tomada del aspecto del shaderpack Trace): tonos armónicos y suaves. Desde 2026-12-14, comparado con Trace en
            // la misma escena: algo MENOS saturado (antes +0,22: los verdes salían chillones). Desde 2026-12-15 (salía MUY oscuro al lado de
            // Trace): más claro, sol algo cálido, sombras apenas frías y un poco más de color La curva neutra del shader (Extra.w) comprime las luces fuertes
            case ILLUSTRATED -> new Recipe(0.12f, 0.08f, 0.0f, 0.07f, 0.012f, 0.95f, 1.0f, 1.04f, 1.05f, 1.02f, 0.95f, 1.0f, 1.05f, 0.03f);
            default -> new Recipe(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 0.0f);
        };
    }

    private ColorStyle() {
    }

    // El estilo que se usa: el elegido en las opciones, y nada más (los presets de gráficos son solo de rendimiento: no cambian el color)
    public static VisualStyle effective() {
        return Config.VISUAL_STYLE.get();
    }

    private static Recipe current() {
        return recipe(effective());
    }

    // ¿Hay que tocar los colores? (con el estilo natural, sin ajustes y sin el color de cine, no)
    public static boolean active() {
        return effective() != VisualStyle.NATURAL || Config.COLOR_TEMPERATURE.get() != 0.0 || Config.SATURATION.get() != 0.0
                || Config.CONTRAST.get() != 0.0 || Config.BRIGHTNESS.get() != 0.0;
    }

    // Cuánto se ve el turquesa del cielo y de la lejanía ahora (0 a 1): de día, al aire libre, sin lluvia, fuera del agua y sin luna
    // de sangre
    public static float turquoise(float partial) {
        if (effective() != VisualStyle.TURQUOISE) {
            return 0.0f;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level.dimensionType().hasCeiling() || Water.underwater()) {
            return 0.0f;
        }
        float sun = (float) Math.cos(level.getTimeOfDay(partial) * Math.PI * 2.0);
        float day = Math.min(1.0f, Math.max(0.0f, (sun + 0.1f) * 2.5f));
        float sky = level.getBrightness(LightLayer.SKY, mc.gameRenderer.getMainCamera().getBlockPosition()) / 15.0f;
        float rain = 1.0f - 0.7f * level.getRainLevel(partial);
        float blood = 1.0f - com.comfyghoster.comfysatmosphere.sky.LunarEvents.eventAmount(level, partial);
        return day * sky * sky * rain * blood;
    }

    // Lo que multiplica el estilo a la fuerza del bloom y de los rayos, y lo que suma a la viñeta
    public static float bloomFactor() {
        return current().bloom();
    }

    public static float raysFactor() {
        return current().rays();
    }

    public static float extraVignette() {
        return current().vignette();
    }

    // Grade: x contraste, y saturación, z calidez de las luces, w frío de las sombras (el color de cine de siempre, con su fuerza k,
    // más el estilo y los ajustes). Style: x temperatura, y brillo, z lift
    public static void uniforms(float cinematic, float[] grade, float[] style, Vector3f shadowTint, Vector3f lightTint) {
        Recipe r = current();
        grade[0] = 0.22f * cinematic + r.contrast() + 0.3f * Config.CONTRAST.get().floatValue();
        grade[1] = 0.14f * cinematic + r.saturation() + 0.5f * Config.SATURATION.get().floatValue();
        grade[2] = 0.07f * cinematic;
        grade[3] = 0.07f * cinematic;
        style[0] = r.temperature() + 0.6f * Config.COLOR_TEMPERATURE.get().floatValue();
        style[1] = r.brightness() + 0.25f * Config.BRIGHTNESS.get().floatValue();
        style[2] = r.lift();
        shadowTint.set(r.shadowR(), r.shadowG(), r.shadowB());
        lightTint.set(r.lightR(), r.lightG(), r.lightB());
    }

    // Lo extra del shader: x refuerzo de verdes y amarillos (negativo = los verdes se CALMAN: menos saturados y hacia el oliva), y
    // neblina lejana turquesa, z curva de cine (0 = nada)
    public static void extra(float partial, float[] out) {
        boolean turquoise = effective() == VisualStyle.TURQUOISE;
        boolean illustrated = effective() == VisualStyle.ILLUSTRATED;
        out[0] = turquoise ? 0.3f : illustrated ? -0.2f : 0.0f;
        out[1] = 0.5f * turquoise(partial);
        out[2] = turquoise ? 0.55f : 0.0f;
        // w: la curva neutra (solo el estilo ilustrado)
        out[3] = illustrated ? 1.0f : 0.0f;
    }
}
