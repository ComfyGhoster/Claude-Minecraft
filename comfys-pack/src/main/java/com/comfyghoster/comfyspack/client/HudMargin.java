package com.comfyghoster.comfyspack.client;

import java.lang.reflect.Field;

import com.comfyghoster.comfyspack.ComfysPack;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;

// El margen del HUD de arriba (el retrato con las barras y la brújula) para que no se pise con las franjas negras de Comfy's Panorama,
// que ocupan arriba y abajo un porcentaje del alto de la pantalla (barHeightPercent, 4 % por defecto, hasta 15 %). Si Comfy's Panorama
// está instalado y sus franjas activadas, el HUD de arriba baja lo que mide la franja más un respiro; si no, un margen pequeño de siempre
// (el mod se busca por su nombre, sin depender de él al compilar)
final class HudMargin {
    // Margen de siempre (píxeles de la interfaz) arriba y a la izquierda, con o sin Panorama
    private static final int BASE_TOP = 5;
    private static final int LEFT = 8;
    private static final int BASE_BOTTOM = 6;
    // Respiro que se deja por debajo de la franja de Panorama
    private static final int BELOW_BAR = 3;

    private static boolean resolved;
    private static Object barsEnabled;
    private static Object barHeightPercent;
    private static java.lang.reflect.Method get;

    private HudMargin() {
    }

    static int left() {
        return LEFT;
    }

    // Píxeles de la interfaz desde el borde de arriba de la pantalla
    static int top() {
        return Math.max(BASE_TOP, bandPixels() > 0 ? bandPixels() + BELOW_BAR : 0);
    }

    // Píxeles de la interfaz desde el borde de abajo de la pantalla (para la hotbar propia): lo que mide la franja de abajo de Panorama
    // más un respiro, o el margen pequeño de siempre
    static int bottom() {
        return Math.max(BASE_BOTTOM, bandPixels() > 0 ? bandPixels() + BELOW_BAR : 0);
    }

    // Alto de cada franja negra de Panorama en píxeles de la interfaz (0 si no está o está desactivada)
    private static int bandPixels() {
        resolve();
        if (barsEnabled != null && barHeightPercent != null && get != null) {
            try {
                boolean enabled = (boolean) get.invoke(barsEnabled);
                int percent = ((Number) get.invoke(barHeightPercent)).intValue();
                if (enabled && percent > 0) {
                    int guiHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
                    return Math.round(guiHeight * percent / 100.0f);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                barsEnabled = null;
            }
        }
        return 0;
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfyspanorama")) {
            return;
        }
        try {
            Class<?> config = Class.forName("com.comfyghoster.comfyspanorama.Config");
            Field bars = config.getField("BARS_ENABLED");
            Field height = config.getField("BAR_HEIGHT_PERCENT");
            barsEnabled = bars.get(null);
            barHeightPercent = height.get(null);
            get = barsEnabled.getClass().getMethod("get");
            ComfysPack.LOGGER.info("Comfy's Panorama found: the top HUD leaves room for its black bars");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysPack.LOGGER.warn("Comfy's Panorama is installed but its bar settings could not be read; using the normal HUD margin", e);
            barsEnabled = null;
            barHeightPercent = null;
        }
    }
}
