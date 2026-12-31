package com.comfyghoster.comfyscamera.client;

import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// EL TRASPASO: la cámara vuela, suave como un dron, desde donde la deja otro mod (la última toma de una cinemática de Comfy's
// Cinematics) hasta la vista del jugador:
//  - hacia la PRIMERA persona: la cámara (todavía separada del cuerpo, para que se le vea) va hasta sus ojos mirando hacia donde él
//    mira, el cuerpo se desvanece al llegar y en ese momento se pasa a primera persona (ya está justo ahí: no se nota el cambio)
//  - hacia la TERCERA persona: va hasta el sitio de la cámara al hombro (o la de detrás de Minecraft) y se queda ahí
// La curva arranca y frena despacio (sin tirones). Si pulsas F5 se acaba en seco con tu elección; si te mueves, termina enseguida.
// Otros mods lo usan por reflexión (begin, takeSavedView, active): así ninguno depende del otro
public final class CameraHandoff {
    private static boolean active;
    private static boolean toFirst;
    private static CameraType heldType = CameraType.THIRD_PERSON_BACK;
    private static Vec3 fromPos = Vec3.ZERO;
    private static float fromYaw;
    private static float fromPitch;
    private static float fromRoll;
    private static double fromFov = 1.0;
    private static int ticks;
    private static int length = 1;
    // El campo de visión y lo visible del cuerpo en este fotograma
    private static double fovNow = 1.0;
    private static float bodyAlpha = 1.0f;
    // Si te mueves, lo que queda del vuelo se acorta a esto (ticks)
    private static final int HURRY_TICKS = 6;

    private CameraHandoff() {
    }

    public static boolean active() {
        return active;
    }

    // ¿Está volando hacia la primera persona? (mientras, la cámara al hombro no manda)
    static boolean holdingFirst() {
        return active && toFirst;
    }

    static double fovScale() {
        return active ? fovNow : 1.0;
    }

    public static float bodyAlpha() {
        return active && toFirst ? bodyAlpha : 1.0f;
    }

    // ---- API para otros mods (por reflexión)

    // La vista que tenía el jugador la última vez ("FIRST_PERSON" o "THIRD_PERSON_BACK"), y deja de esperar para ponerla: quien la
    // pide se encarga (Comfy's Cinematics, al acabar la cinemática de entrada). null si no hay que recordarla
    public static String takeSavedView() {
        return ViewMemory.take();
    }

    // Empieza el vuelo desde (x, y, z) mirando con (yaw, pitch, roll) y con el campo de visión fov (1 = el normal) hasta la vista
    // "type" (nombre de CameraType) en "lengthTicks" ticks. false si no se pudo (entonces quien llama pone la vista él mismo)
    public static boolean begin(double x, double y, double z, float yaw, float pitch, float roll, double fov, String type, int lengthTicks) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        CameraType target;
        try {
            target = CameraType.valueOf(type);
        } catch (IllegalArgumentException | NullPointerException e) {
            return false;
        }
        // (con otro mod de cámara puesto, que ponga la vista quien llama)
        if (player == null || mc.getCameraEntity() != player || !player.isAlive() || !Config.SPEC.isLoaded() || OtherCameras.present()) {
            return false;
        }
        ViewTransition.cancel();
        Vec3 from = new Vec3(x, y, z);
        // La vista frontal o un salto enorme (otro sitio): sin vuelo
        if (target == CameraType.THIRD_PERSON_FRONT || from.distanceToSqr(player.getEyePosition()) > 64.0 * 64.0) {
            mc.options.setCameraType(target);
            return true;
        }
        // Ya en los ojos (la cinemática acababa ahí): primera persona directamente
        if (target == CameraType.FIRST_PERSON && from.distanceToSqr(player.getEyePosition()) < 0.05 * 0.05) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            return true;
        }
        toFirst = target == CameraType.FIRST_PERSON;
        heldType = CameraType.THIRD_PERSON_BACK;
        fromPos = from;
        fromYaw = yaw;
        fromPitch = pitch;
        fromRoll = roll;
        fromFov = fov;
        fovNow = fov;
        bodyAlpha = 1.0f;
        ticks = 0;
        length = Math.max(1, lengthTicks);
        // (separada del cuerpo durante el vuelo, también hacia la primera persona: así se ve al personaje mientras se acerca)
        mc.options.setCameraType(heldType);
        ShoulderCamera.reset();
        ShoulderCamera.setView(player.getYRot(), player.getXRot());
        active = true;
        if (ShoulderCamera.isTop()) {
            ShoulderCamera.startTop(player.getYRot());
        }
        return true;
    }

    // ---- Cada tick (CameraEvents)
    static void tick(Minecraft mc) {
        if (!active) {
            return;
        }
        LocalPlayer player = mc.player;
        // Pulsaste F5 (u otro mod cambió la cámara), o la cámara ya no es tu personaje: se acaba aquí, con lo que haya ahora
        if (player == null || !player.isAlive() || mc.getCameraEntity() != player || mc.options.getCameraType() != heldType) {
            cancel();
            return;
        }
        ticks++;
        // Te mueves: el vuelo se acaba enseguida (sin cortes)
        boolean moving = mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown()
                || mc.options.keyRight.isDown() || mc.options.keyJump.isDown();
        if (moving && length - ticks > HURRY_TICKS) {
            // (se reajusta para que el punto actual del camino no salte: se sigue desde donde va)
            double done = progress(ticks);
            length = ticks + HURRY_TICKS;
            ticks = (int) Math.round(done * length);
            length = Math.max(length, ticks + 1);
        }
        if (ticks >= length) {
            complete(mc);
        }
    }

    private static double progress(double t) {
        return Mth.clamp(t / length, 0.0, 1.0);
    }

    // Llegó: hacia la primera persona se cambia ahora (la cámara ya está en los ojos)
    private static void complete(Minecraft mc) {
        active = false;
        if (toFirst) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        reset();
    }

    // Se acaba sin terminar el vuelo: la vista se queda como esté
    static void cancel() {
        active = false;
        reset();
    }

    // Al cambiar de mundo o de dimensión: si iba hacia la primera persona, se pone ya
    static void onLevelUnload() {
        if (active && toFirst && Minecraft.getInstance().options.getCameraType() == heldType) {
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        }
        active = false;
        reset();
    }

    private static void reset() {
        fovNow = 1.0;
        bodyAlpha = 1.0f;
        ShoulderCamera.reset();
    }

    // ---- Cada fotograma (CameraMixin, al terminar Camera.setup con la cámara separada): la posición y la rotación del vuelo.
    // eye = los ojos del jugador en este fotograma. Devuelve {x, y, z, yaw, pitch, roll} o null si no hay vuelo
    public static double[] frame(Camera camera, Entity entity, Vec3 eye, float partialTick) {
        if (!active || entity != Minecraft.getInstance().player) {
            return null;
        }
        double s = progress(ticks + partialTick);
        // Arranca y frena despacio (smootherstep)
        double e = s * s * s * (s * (s * 6.0 - 15.0) + 10.0);
        // La mirada va un poco por delante del cuerpo de la cámara, como un dron que gira antes de llegar
        double sl = Mth.clamp(s * 1.2, 0.0, 1.0);
        double er = sl * sl * sl * (sl * (sl * 6.0 - 15.0) + 10.0);
        Vec3 targetPos;
        float targetYaw;
        float targetPitch;
        if (toFirst) {
            targetPos = eye;
            targetYaw = entity.getViewYRot(partialTick);
            targetPitch = entity.getViewXRot(partialTick);
        } else {
            // El sitio que acaba de calcular la cámara (al hombro, o la de Minecraft)
            targetPos = camera.getPosition();
            targetYaw = camera.getYRot();
            targetPitch = camera.getXRot();
        }
        // Un arco suave hacia arriba a mitad de camino (como un dron que se eleva un poco), menor si el camino es corto
        double distance = fromPos.distanceTo(targetPos);
        double lift = Math.sin(Math.PI * e) * Math.min(0.8, distance * 0.12);
        Vec3 pos = fromPos.lerp(targetPos, e).add(0.0, lift, 0.0);
        float yaw = fromYaw + Mth.wrapDegrees(targetYaw - fromYaw) * (float) er;
        float pitch = Mth.lerp((float) er, fromPitch, targetPitch);
        float roll = Mth.lerp((float) e, fromRoll, 0.0f);
        fovNow = Mth.lerp(e, fromFov, 1.0);
        if (toFirst) {
            // El cuerpo se desvanece cuando la cámara ya casi está dentro de la cabeza
            bodyAlpha = (float) Mth.clamp((pos.distanceTo(eye) - 0.3) / 0.9, 0.0, 1.0);
        }
        return new double[] { pos.x, pos.y, pos.z, yaw, pitch, roll };
    }
}
