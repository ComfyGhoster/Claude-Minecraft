package com.comfyghoster.comfyszoom.client;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfyszoom.ComfysZoom;
import com.comfyghoster.comfyszoom.Config;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

// EL ZOOM. Mientras se mantiene la tecla (C por defecto):
//  1) en TERCERA persona, primero la cámara entra en la cabeza (enter: 0 -> 1, CameraZoomMixin); en primera persona ya está ahí
//  2) después se "entrecierran los ojos" (engage: 0 -> 1): el campo de visión se estrecha hasta el zoom elegido y aparece la almendra
//  3) la rueda del ratón cambia el zoom (de x1,5 al máximo) sin mover la barra de objetos
// Al soltar, al revés: primero se abren los ojos y luego la cámara sale de la cabeza a su sitio
public final class Zoom {
    public static final KeyMapping KEY = new KeyMapping("key.comfyszoom.zoom", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_C, "key.categories.comfyszoom");

    // Para las pruebas: hace zoom como si se mantuviera la tecla
    static boolean forced;
    static float forcedLevel = -1.0f;

    private static float enter;
    private static float engage;
    private static float level = 1.0f;
    private static float targetLevel = -1.0f;
    private static long lastNanos;
    // Cuándo empezó a entrecerrar los ojos (para el parpadeo), en milisegundos
    private static long engageStart = -1L;
    private static boolean wasEngaging;

    private Zoom() {
    }

    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, event -> frame());
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, Zoom::onFov);
        NeoForge.EVENT_BUS.addListener(InputEvent.MouseScrollingEvent.class, Zoom::onScroll);
        NeoForge.EVENT_BUS.addListener(CalculatePlayerTurnEvent.class, Zoom::onTurn);
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class, event -> EyeVignette.draw(event.getGuiGraphics()));
    }

    private static boolean held() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        return forced || (mc.screen == null && KEY.isDown());
    }

    private static boolean thirdPerson() {
        return !Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    // Cada fotograma: se acercan los valores a donde deben ir (con el tiempo real del fotograma, así va igual de suave a 30 que a 144 FPS)
    private static void frame() {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        boolean held = held();
        if (targetLevel < 0.0f) {
            targetLevel = Config.DEFAULT_ZOOM.get().floatValue();
        }
        if (forcedLevel > 0.0f) {
            targetLevel = forcedLevel;
        }
        targetLevel = Mth.clamp(targetLevel, 1.5f, Config.MAX_ZOOM.get().floatValue());
        boolean useHead = thirdPerson() && Config.ENTER_HEAD.get();
        // 1) Entrar en la cabeza (o salir): a velocidad fija (enterTime segundos). Al soltar no sale hasta que se abren los ojos
        float enterTarget = held || engage > 0.03f ? 1.0f : 0.0f;
        if (!useHead) {
            enter = enterTarget;
        } else {
            float step = dt / Config.ENTER_TIME.get().floatValue();
            enter = enterTarget > enter ? Math.min(enterTarget, enter + step) : Math.max(enterTarget, enter - step);
        }
        // 2) Entrecerrar los ojos: solo con la cámara ya dentro de la cabeza
        float engageTarget = held && enter >= 1.0f ? 1.0f : 0.0f;
        float smooth = Config.SMOOTHNESS.get().floatValue();
        float k = smooth <= 0.0f ? 1.0f : 1.0f - (float) Math.exp(-dt * Mth.lerp(smooth, 30.0f, 5.0f));
        engage += (engageTarget - engage) * k;
        if (Math.abs(engageTarget - engage) < 0.002f) {
            engage = engageTarget;
        }
        level += (targetLevel - level) * k;
        boolean engaging = engageTarget > 0.0f;
        if (engaging && !wasEngaging) {
            engageStart = System.currentTimeMillis();
        }
        wasEngaging = engaging;
    }

    // Lo dentro de la cabeza que está la cámara (0 a 1, ya suavizado: empieza y acaba despacio)
    public static float enterHead() {
        float t = Mth.clamp(enter, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    // Lo entrecerrados que están los ojos (0 = abiertos, 1 = del todo)
    static float engage() {
        return engage;
    }

    // Lo mismo, para otros mods (Comfy's First Person baja los brazos al hacer zoom para que no estorben)
    public static float engageAmount() {
        return engage;
    }

    // Cuánto zoom se ve ahora (1 = nada)
    static float currentZoom() {
        return 1.0f + (level - 1.0f) * engage;
    }

    // Lo "cerrada" que está la almendra según el zoom: x1,5 poco, el máximo mucho
    static float squint() {
        float max = Config.MAX_ZOOM.get().floatValue();
        return Mth.clamp((level - 1.0f) / Math.max(0.5f, max - 1.0f), 0.0f, 1.0f);
    }

    static long engageStart() {
        return engageStart;
    }

    private static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov() || engage <= 0.0f) {
            return;
        }
        event.setFOV(event.getFOV() / currentZoom());
    }

    // La rueda, mientras se hace zoom: más o menos zoom (y la barra de objetos no se mueve)
    private static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (!held() || engage <= 0.01f) {
            return;
        }
        double delta = event.getScrollDeltaY();
        if (delta == 0.0) {
            return;
        }
        targetLevel = Mth.clamp(targetLevel * (float) Math.pow(1.2, delta), 1.5f, Config.MAX_ZOOM.get().floatValue());
        event.setCanceled(true);
    }

    // El ratón más lento cuanto más zoom (para apuntar lejos sin pasarse)
    private static void onTurn(CalculatePlayerTurnEvent event) {
        if (!Config.REDUCE_SENSITIVITY.get() || engage <= 0.0f) {
            return;
        }
        float zoom = currentZoom();
        double scale = Mth.lerp(engage, 1.0, 1.0 / zoom);
        // (la sensibilidad de Minecraft se eleva al cubo por dentro: la raíz cúbica hace que el giro baje justo en esa proporción)
        double s = event.getMouseSensitivity();
        double turn = Math.pow(s * 0.6 + 0.2, 3.0) * scale;
        event.setMouseSensitivity(Math.max(0.0, (Math.cbrt(turn) - 0.2) / 0.6));
    }

    static void log(String text) {
        ComfysZoom.LOGGER.info("[Zoom] {}", text);
    }
}
