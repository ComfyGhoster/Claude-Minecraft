package com.comfyghoster.comfyscamera.client;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.comfyghoster.comfyscamera.ComfysCamera;
import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

// LA VISTA RECORDADA: Minecraft no guarda si estabas en primera o en tercera persona (al abrir el juego siempre empieza en primera).
// Aquí se guarda tu última elección en config/comfyscamera-view.txt (una palabra: FIRST_PERSON, SHOULDER, BEHIND o TOP) y, al volver a
// entrar a un mundo, se pone otra vez:
//  - si está Comfy's Cinematics, ella la pide al acabar su cinemática de entrada (CameraHandoff.takeSavedView) y vuela hasta ella
//  - si no, se pone aquí bajo el destello del portal de Comfy's Tales (sin que se vea el cambio) o, sin Tales, en cuanto no hay ninguna
//    pantalla delante; hacia la tercera persona, con un vuelo corto desde los ojos
// Solo cuenta lo que eliges tú (F5): no lo que pone el modo adaptativo, ni una cinemática, ni el vuelo del traspaso
public final class ViewMemory {
    private static final String FIRST = "FIRST_PERSON";
    private static final String SHOULDER = "SHOULDER";
    private static final String BEHIND = "BEHIND";
    private static final String TOP = "TOP";
    private static String saved;
    // Se acaba de entrar a un mundo y aún no se ha puesto la vista recordada
    private static boolean pending;
    private static int waitTicks;
    // Ticks que se espera tras entrar, como mínimo, antes de ponerla (que el jugador y su mundo estén listos)
    private static final int MIN_WAIT = 5;

    private ViewMemory() {
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("comfyscamera-view.txt");
    }

    private static String saved() {
        if (saved == null) {
            saved = FIRST;
            try {
                Path f = file();
                if (Files.exists(f)) {
                    String s = Files.readString(f, StandardCharsets.UTF_8).trim();
                    if (s.equals(SHOULDER) || s.equals(BEHIND) || s.equals(TOP) || s.equals(FIRST)) {
                        saved = s;
                    }
                }
            } catch (IOException | RuntimeException e) {
                ComfysCamera.LOGGER.warn("Could not read the saved camera view", e);
            }
        }
        return saved;
    }

    private static void save(String view) {
        saved = view;
        try {
            // Primero en un archivo aparte y luego se cambia por el bueno: si el juego se cierra a mitad, no queda a medio escribir
            Path f = file();
            Path temp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(temp, view, StandardCharsets.UTF_8);
            Files.move(temp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            ComfysCamera.LOGGER.warn("Could not save the camera view", e);
        }
    }

    // Al entrar a un mundo (ClientPlayerNetworkEvent.LoggingIn): NO al morir ni al cambiar de dimensión
    static void onLogin() {
        pending = Config.SPEC.isLoaded() && Config.REMEMBER_VIEW.get() && !OtherCameras.present();
        waitTicks = 0;
    }

    static void onLogout() {
        pending = false;
    }

    // La pide otro mod (Comfy's Cinematics) para ponerla él: deja de esperar y devuelve el tipo de cámara (y deja listo el hombro)
    static String take() {
        if (!Config.SPEC.isLoaded() || !Config.REMEMBER_VIEW.get() || OtherCameras.present()) {
            pending = false;
            return null;
        }
        pending = false;
        return prepare();
    }

    // Deja el hombro como estaba y devuelve el nombre del tipo de cámara que toca
    private static String prepare() {
        String view = saved();
        if (view.equals(FIRST)) {
            return CameraType.FIRST_PERSON.name();
        }
        // (en el modo "uno más en F5" se distingue el hombro de la cámara de detrás)
        ShoulderCamera.shoulderOn = view.equals(SHOULDER);
        ShoulderCamera.topOn = view.equals(TOP) && Config.TOP_VIEW.get();
        CameraEvents.markType(CameraType.THIRD_PERSON_BACK);
        return CameraType.THIRD_PERSON_BACK.name();
    }

    // Cada tick (CameraEvents)
    static void tick(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        if (pending) {
            waitTicks++;
            if (waitTicks >= MIN_WAIT && (mc.screen == null || behindFlash(mc)) && mc.getOverlay() == null && mc.getCameraEntity() == mc.player
                    && !talesEntryActive() && !cinematicsBusy()) {
                pending = false;
                String type = prepare();
                if (behindFlash(mc)) {
                    // Bajo el destello del portal de Tales: se pone sin vuelo, y al abrirse ya se ve la tuya
                    mc.options.setCameraType(CameraType.valueOf(type));
                    CameraEvents.skipTransition();
                    return;
                }
                if (type.equals(CameraType.THIRD_PERSON_BACK.name())) {
                    // Un vuelo corto desde los ojos hasta el hombro
                    Vec3 eye = mc.player.getEyePosition();
                    if (!CameraHandoff.begin(eye.x, eye.y, eye.z, mc.player.getYRot(), mc.player.getXRot(), 0.0f, 1.0, type, 18)) {
                        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    }
                } else {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
            // (mientras se espera, no se guarda nada: la primera persona del principio la pone Minecraft, no tú)
            return;
        }
        record(mc);
    }

    // ¿Está puesta la pantalla del portal de Comfy's Tales? (se mira cuando ya no está "activa": el destello lo tapa todo)
    private static boolean behindFlash(Minecraft mc) {
        return mc.screen != null && mc.screen.getClass().getName().equals("com.comfyghoster.comfystales.client.loading.WorldEntryScreen");
    }

    // Guarda la vista si la cambiaste tú
    private static void record(Minecraft mc) {
        if (!Config.REMEMBER_VIEW.get() || CameraHandoff.active() || ViewTransition.holdingFirst() || AdaptiveCamera.auto || mc.getCameraEntity() != mc.player
                || mc.player.isSleeping() || cinematicsBusy()) {
            return;
        }
        String now = switch (mc.options.getCameraType()) {
            case FIRST_PERSON -> FIRST;
            case THIRD_PERSON_BACK -> ShoulderCamera.topOn ? TOP : Config.EXTRA_F5_MODE.get() && !ShoulderCamera.shoulderOn ? BEHIND : SHOULDER;
            // (la frontal es solo un paso de F5: no se recuerda)
            default -> null;
        };
        if (now != null && !now.equals(saved())) {
            save(now);
        }
    }

    // ---- Los otros mods, por reflexión (si no están, no cambia nada)

    private static boolean talesResolved;
    private static Method talesEntry;
    private static boolean cinematicsResolved;
    private static Method cinematicsBlocking;

    // ¿Está Comfy's Tales haciendo su entrada al mundo (la pantalla de carga con el portal)?
    private static boolean talesEntryActive() {
        if (!talesResolved) {
            talesResolved = true;
            if (ModList.get().isLoaded("comfystales")) {
                try {
                    talesEntry = Class.forName("com.comfyghoster.comfystales.client.TalesLoadingScreens").getMethod("entryActive");
                } catch (ReflectiveOperationException | LinkageError e) {
                    talesEntry = null;
                }
            }
        }
        return call(talesEntry, true);
    }

    // ¿Está Comfy's Cinematics con algo en marcha (esperando el terreno, una cinemática...)?
    private static boolean cinematicsBusy() {
        if (!cinematicsResolved) {
            cinematicsResolved = true;
            if (ModList.get().isLoaded("comfyscinematics")) {
                try {
                    cinematicsBlocking = Class.forName("com.comfyghoster.comfyscinematics.CinematicDirector").getMethod("blocking");
                } catch (ReflectiveOperationException | LinkageError e) {
                    cinematicsBlocking = null;
                }
            }
        }
        return call(cinematicsBlocking, false);
    }

    private static boolean call(Method method, boolean tales) {
        if (method == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(method.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (tales) {
                talesEntry = null;
            } else {
                cinematicsBlocking = null;
            }
            return false;
        }
    }
}
