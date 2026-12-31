package com.comfyghoster.comfyscamera.client;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfyscamera.ComfysCamera;
import com.comfyghoster.comfyscamera.Config;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

// Las teclas de la cámara y los momentos del juego en los que entra
public final class CameraEvents {
    private static final String CATEGORY = "key.categories." + ComfysCamera.MODID;
    // O = cambiar de hombro
    public static final KeyMapping SWITCH_SHOULDER = new KeyMapping("key." + ComfysCamera.MODID + ".switch_shoulder",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, CATEGORY);
    // (sin tecla por defecto) encender o apagar la cámara al hombro
    public static final KeyMapping TOGGLE = new KeyMapping("key." + ComfysCamera.MODID + ".toggle", InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(), CATEGORY);

    // Las flechas mueven la cámara: izquierda/derecha = a un lado, arriba/abajo = altura; Re Pág/Av Pág = distancia
    public static final KeyMapping MOVE_LEFT = key("move_left", GLFW.GLFW_KEY_LEFT);
    public static final KeyMapping MOVE_RIGHT = key("move_right", GLFW.GLFW_KEY_RIGHT);
    public static final KeyMapping MOVE_UP = key("move_up", GLFW.GLFW_KEY_UP);
    public static final KeyMapping MOVE_DOWN = key("move_down", GLFW.GLFW_KEY_DOWN);
    public static final KeyMapping ZOOM_IN = key("zoom_in", GLFW.GLFW_KEY_PAGE_UP);
    public static final KeyMapping ZOOM_OUT = key("zoom_out", GLFW.GLFW_KEY_PAGE_DOWN);
    // Cuánto se mueve por tick con la tecla pulsada (bloques)
    private static final double STEP = 0.04;
    private static boolean adjusting;

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key." + ComfysCamera.MODID + "." + name, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    private static CameraType lastType;
    private static ShoulderCamera.View lastView = ShoulderCamera.View.NONE;
    // La vista del tick anterior, para la transición (null = había otra cámara)
    private static String lastSpot;
    // Lo que la cámara frontal puede ponerse por debajo y por encima de la cara (grados)
    private static final float FRONT_MAX_BELOW = 20.0f;
    private static final float FRONT_MAX_ABOVE = 60.0f;

    private CameraEvents() {
    }

    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(SWITCH_SHOULDER);
        event.register(TOGGLE);
        for (KeyMapping k : new KeyMapping[] { MOVE_LEFT, MOVE_RIGHT, MOVE_UP, MOVE_DOWN, ZOOM_IN, ZOOM_OUT }) {
            event.register(k);
        }
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class,
                event -> {
                    ViewTransition.beforeFrame(Minecraft.getInstance());
                    ShoulderCamera.frame(event.getPartialTick().getGameTimeDeltaPartialTick(false));
                });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre.class, event -> {
            if (event.getEntity() == Minecraft.getInstance().player && ShoulderCamera.inLevel()
                    && (ViewTransition.hidesBody() || ShoulderCamera.hidesBody())) {
                event.setCanceled(true);
            }
        });
        // El mundo ya está dibujado: lo que venga ahora (el muñeco del inventario...) no es el personaje del mundo
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, event -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                ShoulderCamera.setInLevel(false);
            }
        });
        // El movimiento libre: las teclas pasan a ser relativas a la cámara
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, event -> {
            if (event.getEntity() == Minecraft.getInstance().player) {
                ShoulderCamera.movement(Minecraft.getInstance().player, event.getInput());
            }
        });
        // Al atacar, usar algo o coger un bloque: el personaje mira hacia la mira un momento
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, event -> {
            if (ShoulderCamera.isDecoupled()) {
                ShoulderCamera.aimTicks = Math.max(ShoulderCamera.aimTicks, Math.max(1, Config.AIM_HOLD_TICKS.get()));
                ShoulderCamera.frame(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
            }
        });
        // La rotación de la cámara: con movimiento libre, la suya (no la del personaje)
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, event -> {
            if (ShoulderCamera.isDecoupled() && event.getCamera().getEntity() == Minecraft.getInstance().player) {
                event.setYaw(ShoulderCamera.yaw());
                event.setPitch(ShoulderCamera.pitch());
            }
            // Frontal: mirándote a los pies (o al cielo), la cámara no te sigue del todo, porque acabaría dentro de las piernas o en lo alto
            if (ShoulderCamera.view() == ShoulderCamera.View.FRONT) {
                event.setPitch(Math.max(-FRONT_MAX_ABOVE, Math.min(FRONT_MAX_BELOW, event.getPitch())));
            }
            // Con élitros, la cámara se inclina con los giros (Framing)
            if (ShoulderCamera.isActive() && event.getCamera().getEntity() == Minecraft.getInstance().player && Framing.roll() != 0.0f) {
                event.setRoll(event.getRoll() + Framing.roll());
            }
        });
        // Con élitros y a velocidad, el campo de visión se abre un poco (Framing)
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, event -> {
            if (event.usedConfiguredFov() && ShoulderCamera.isActive() && Framing.fovScale() != 1.0f) {
                event.setFOV(event.getFOV() * Framing.fovScale());
            }
            // Durante el vuelo del traspaso, el campo de visión pasa poco a poco del de la cinemática al normal
            if (event.usedConfiguredFov() && CameraHandoff.active() && CameraHandoff.fovScale() != 1.0) {
                event.setFOV(event.getFOV() * CameraHandoff.fovScale());
            }
        });
        // Entrar a un mundo (no al morir ni al cambiar de dimensión): se pondrá la vista recordada
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> ViewMemory.onLogin());
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
            ViewMemory.onLogout();
            saveAdjusted();
            CameraHandoff.onLevelUnload();
            ViewTransition.reset(Minecraft.getInstance());
            AdaptiveCamera.onLogout(Minecraft.getInstance());
            ShoulderCamera.onLogout();
            CameraGestures.reset();
        });
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> {
            if (event.getLevel().isClientSide()) {
                CameraHandoff.onLevelUnload();
                ViewTransition.reset(Minecraft.getInstance());
                ShoulderCamera.reset();
                FirstPersonStability.reset();
                AdaptiveCamera.onLevelUnload();
            }
        });
    }

    // Lo llama la vista recordada al poner la cámara de detrás: así el modo "uno más en F5" no lo toma por una pulsación de F5
    static void markType(CameraType type) {
        lastType = type;
    }

    // El cambio de vista de este tick no se ve (hay algo tapando la pantalla): sin transición
    static void skipTransition() {
        lastSpot = null;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Config.SPEC.isLoaded()) {
            return;
        }
        CameraGestures.tick();
        FirstPersonStability.tick(mc);
        // Con otro mod de cámara en tercera persona, manda él: aquí solo queda la estabilidad en primera persona
        if (OtherCameras.present()) {
            OtherCameras.tick(mc);
            return;
        }
        // El orden de F5: primera persona → hombro → (detrás, en el modo "uno más en F5") → cenital → frontal → primera persona. Minecraft solo
        // tiene tres vistas; los pasos de más son la de detrás con otra colocación: al llegar a la frontal, si queda alguno, se vuelve a detrás
        CameraType type = mc.options.getCameraType();
        if (ViewTransition.holdingFirst() && type != CameraType.THIRD_PERSON_BACK) {
            // F5 a mitad de camino hacia la primera persona: cuenta como si ya hubiera llegado (la siguiente es la de detrás)
            ViewTransition.cancel();
            if (type == CameraType.THIRD_PERSON_FRONT) {
                type = CameraType.THIRD_PERSON_BACK;
                mc.options.setCameraType(type);
            }
        }
        // (con otra cámara puesta, como una cinemática, o volando hacia la primera persona, los cambios no son de F5: no se tocan)
        boolean ownView = mc.getCameraEntity() == mc.player && !CameraHandoff.holdingFirst() && !ViewTransition.holdingFirst();
        // Se apagó la cenital en los ajustes mientras estaba puesta: vuelve a la de detrás
        if (!Config.TOP_VIEW.get()) {
            ShoulderCamera.topOn = false;
        }
        if (ownView) {
            if (lastType == CameraType.THIRD_PERSON_BACK && type == CameraType.THIRD_PERSON_FRONT) {
                if (Config.EXTRA_F5_MODE.get() && ShoulderCamera.shoulderOn && !ShoulderCamera.topOn) {
                    ShoulderCamera.shoulderOn = false;
                    type = CameraType.THIRD_PERSON_BACK;
                    mc.options.setCameraType(type);
                } else if (Config.TOP_VIEW.get() && !ShoulderCamera.topOn) {
                    type = CameraType.THIRD_PERSON_BACK;
                    mc.options.setCameraType(type);
                    enterTop(mc);
                } else {
                    ShoulderCamera.topOn = false;
                }
            } else if (lastType == CameraType.FIRST_PERSON && type == CameraType.THIRD_PERSON_BACK) {
                ShoulderCamera.shoulderOn = Config.EXTRA_F5_MODE.get();
                ShoulderCamera.topOn = false;
            } else if (type == CameraType.FIRST_PERSON && !AdaptiveCamera.auto) {
                // (si la primera persona la puso el modo adaptativo, se recuerda cuál de las de detrás había, para volver a ella)
                ShoulderCamera.shoulderOn = false;
                ShoulderCamera.topOn = false;
            }
        }
        // Sin vista frontal: si F5 llega a ella, se salta a la primera persona (las teclas se leen antes que esto: no llega a verse)
        if (type == CameraType.THIRD_PERSON_FRONT && !Config.FRONT_VIEW.get()) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            ShoulderCamera.shoulderOn = false;
            ShoulderCamera.topOn = false;
            type = CameraType.FIRST_PERSON;
        }
        if (ownView) {
            lastType = type;
        }
        CameraHandoff.tick(mc);
        ViewMemory.tick(mc);
        AdaptiveCamera.tick(mc);
        transition(mc);
        while (SWITCH_SHOULDER.consumeClick()) {
            ShoulderCamera.switchShoulder();
        }
        while (TOGGLE.consumeClick()) {
            boolean on = !Config.ENABLED.get();
            Config.ENABLED.set(on);
            Config.SPEC.save();
            mc.gui.setOverlayMessage(Component.translatable(on ? "comfyscamera.message.on" : "comfyscamera.message.off"), false);
        }
        adjust(mc);
        if (ShoulderCamera.aimTicks > 0) {
            ShoulderCamera.aimTicks--;
        }
        ShoulderCamera.View view = ShoulderCamera.view();
        if (view != lastView) {
            ShoulderCamera.reset();
            lastView = view;
        }
    }

    // Si la vista cambió en este tick (por F5 o por lo que sea), la cámara va hasta la nueva sin corte. El vuelo largo del traspaso ya
    // se mueve solo
    private static void transition(Minecraft mc) {
        if (ViewTransition.holdingFirst()) {
            return;
        }
        String spot = mc.getCameraEntity() != mc.player || CameraHandoff.active() || mc.player.isSleeping() ? null
                : mc.options.getCameraType() + " " + ShoulderCamera.view();
        if (spot != null && lastSpot != null && !spot.equals(lastSpot)) {
            ViewTransition.begin(mc, mc.options.getCameraType() == CameraType.FIRST_PERSON);
        }
        lastSpot = spot;
    }

    // A la vista cenital, mirando hacia el mismo lado que ahora (sube sin corte: transition)
    private static void enterTop(Minecraft mc) {
        ShoulderCamera.topOn = true;
        ShoulderCamera.startTop(mc.gameRenderer.getMainCamera().getYRot());
    }

    // Guarda en el archivo lo que se movió con las flechas
    private static void saveAdjusted() {
        if (adjusting) {
            adjusting = false;
            Config.SPEC.save();
        }
    }

    // En cualquiera de las tres vistas y sin pantallas abiertas (cada una guarda lo suyo): mantener una flecha la mueve poco a poco; al soltarla se guarda
    private static void adjust(Minecraft mc) {
        ShoulderCamera.View view = ShoulderCamera.view();
        if (view == ShoulderCamera.View.NONE || mc.screen != null) {
            saveAdjusted();
            return;
        }
        double side = 0.0;
        double up = 0.0;
        double zoom = 0.0;
        // (derecha = la cámara va a la derecha: en el hombro derecho se aparta, en el izquierdo se acerca al centro)
        double toRight = view == ShoulderCamera.View.FRONT || ShoulderCamera.rightShoulder() ? 1.0 : -1.0;
        if (MOVE_RIGHT.isDown()) {
            side += STEP * toRight;
        }
        if (MOVE_LEFT.isDown()) {
            side -= STEP * toRight;
        }
        if (MOVE_UP.isDown()) {
            up += STEP;
        }
        if (MOVE_DOWN.isDown()) {
            up -= STEP;
        }
        if (ZOOM_IN.isDown()) {
            zoom -= STEP * 2.0;
        }
        if (ZOOM_OUT.isDown()) {
            zoom += STEP * 2.0;
        }
        if (side == 0.0 && up == 0.0 && zoom == 0.0) {
            saveAdjusted();
            return;
        }
        adjusting = true;
        if (view == ShoulderCamera.View.TOP) {
            // (acercar o alejar sube o baja y a la vez junta o separa: se mantiene el encuadre)
            double before = Config.TOP_HEIGHT.get();
            double height = Math.max(2.0, Math.min(20.0, before + (up + zoom) * 2.0));
            Config.TOP_HEIGHT.set(height);
            if (zoom != 0.0) {
                Config.TOP_BACK.set(Math.max(0.0, Math.min(12.0, Config.TOP_BACK.get() * height / before)));
            }
            return;
        }
        if (view == ShoulderCamera.View.FRONT) {
            Config.FRONT_SIDE.set(Math.max(-2.0, Math.min(2.0, Config.FRONT_SIDE.get() + side)));
            Config.FRONT_HEIGHT.set(Math.max(-1.0, Math.min(2.0, Config.FRONT_HEIGHT.get() + up)));
            Config.FRONT_DISTANCE.set(Math.max(1.0, Math.min(8.0, Config.FRONT_DISTANCE.get() + zoom)));
            return;
        }
        Config.SIDE.set(Math.max(0.0, Math.min(2.0, Config.SIDE.get() + side)));
        Config.HEIGHT.set(Math.max(-1.0, Math.min(2.0, Config.HEIGHT.get() + up)));
        Config.DISTANCE.set(Math.max(1.0, Math.min(8.0, Config.DISTANCE.get() + zoom)));
    }
}
