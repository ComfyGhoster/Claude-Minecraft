package com.comfyghoster.comfyscamera.client;

import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// LA TRANSICIÓN AL CAMBIAR DE VISTA (F5, el modo adaptativo...): en vez de un corte, la cámara va en unas décimas de segundo desde donde
// está hasta la vista nueva. Todo se mide alrededor de los ojos del jugador (hacia qué lado y a qué distancia), así:
//  - de detrás a la frontal da la vuelta ALREDEDOR del personaje, sin atravesarlo; y acompaña al jugador si se mueve
//  - hacia la primera persona se acerca hasta los ojos: mientras, para Minecraft sigue en tercera (si no, el cuerpo desaparecería de golpe),
//    y al llegar se pone la primera de verdad
//  - si se pulsa F5 a mitad, la siguiente sale desde donde va la cámara
// (CameraHandoff es otra cosa: el vuelo largo tras una cinemática o al entrar al mundo)
public final class ViewTransition {
    // Un giro de media vuelta tarda esto más que un cambio sin giro (fracción de la duración)
    private static final float TURN_EXTRA = 0.45f;
    // Más cerca de los ojos que esto, la cámara está "en" la cabeza (bloques)
    private static final double AT_EYE = 0.3;

    // Una colocación de la cámara: distancia a los ojos, hacia dónde está el jugador visto desde ella (orbit) y hacia dónde mira (look)
    private record Pose(double radius, float orbitYaw, float orbitPitch, float lookYaw, float lookPitch) {
    }

    // La última colocación dibujada (null = no vale: había otra cámara)
    private static Pose last;
    private static Pose from;
    private static boolean active;
    private static boolean toFirst;
    private static long startNanos;
    // Hacia qué lado da la vuelta (0 = aún sin decidir) y cuánto dura (segundos)
    private static float turn;
    private static float seconds;
    private static double radiusNow;

    private ViewTransition() {
    }

    // ¿Va hacia la primera persona? (mientras, el tipo de cámara de Minecraft es el de detrás)
    public static boolean holdingFirst() {
        return active && toFirst;
    }

    // Lo visible del cuerpo: se desvanece con la cámara muy cerca de la cabeza
    public static float bodyAlpha() {
        return active ? (float) Mth.clamp((radiusNow - AT_EYE) / 0.9, 0.0, 1.0) : 1.0f;
    }

    // Con la cámara ya en la cabeza no se dibuja el jugador (el casco y la armadura no saben ser transparentes)
    static boolean hidesBody() {
        return active && radiusNow < 0.55;
    }

    // Empieza a moverse desde donde está la cámara. Se llama con la vista nueva ya puesta
    static void begin(Minecraft mc, boolean first) {
        active = false;
        float time = Config.VIEW_TRANSITION.get().floatValue();
        if (last == null || time <= 0.0f || first && last.radius < AT_EYE) {
            return;
        }
        from = last;
        toFirst = first;
        turn = 0.0f;
        seconds = time;
        startNanos = 0L;
        radiusNow = from.radius;
        active = true;
        if (first) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    // Se acaba ya, dejando puesta la vista a la que iba
    static void finish(Minecraft mc) {
        if (holdingFirst() && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        active = false;
    }

    // Se olvida, sin tocar la vista (la va a poner otro)
    static void cancel() {
        active = false;
    }

    static void reset(Minecraft mc) {
        finish(mc);
        last = null;
    }

    // Cada fotograma, antes de colocar la cámara: si ya llegó, se acaba
    static void beforeFrame(Minecraft mc) {
        if (mc.player == null || mc.getCameraEntity() != mc.player || !mc.player.isAlive()) {
            reset(mc);
        } else if (active && startNanos != 0L && progress() >= 1.0f) {
            finish(mc);
        }
    }

    private static float progress() {
        return Mth.clamp((System.nanoTime() - startNanos) / 1.0e9f / seconds, 0.0f, 1.0f);
    }

    // ---- Al terminar Camera.setup (CameraMixin), con la cámara ya en la vista de destino: devuelve {x, y, z, yaw, pitch} o null
    public static double[] frame(Camera camera, Entity entity, Vec3 eye, float partialTick) {
        Pose target = holdingFirst() ? pose(Vec3.ZERO, entity.getViewYRot(partialTick), entity.getViewXRot(partialTick))
                : pose(camera.getPosition().subtract(eye), camera.getYRot(), camera.getXRot());
        if (!active || !(entity instanceof LocalPlayer)) {
            last = target;
            return null;
        }
        float orbit = Mth.wrapDegrees(target.orbitYaw - from.orbitYaw);
        float look = Mth.wrapDegrees(target.lookYaw - from.lookYaw);
        if (startNanos == 0L) {
            startNanos = System.nanoTime();
            turn = orbit < 0.0f ? -1.0f : 1.0f;
            seconds *= 1.0f + TURN_EXTRA * Math.max(Math.abs(orbit), Math.abs(look)) / 180.0f;
        }
        // (en las medias vueltas, la cámara y su mirada giran siempre hacia el mismo lado, y no cambian de lado a mitad)
        orbit = sameWay(orbit);
        look = sameWay(look);
        float s = progress();
        float e = s * s * (3.0f - 2.0f * s);
        double radius = Mth.lerp(e, from.radius, target.radius);
        float orbitYaw = from.orbitYaw + orbit * e;
        float orbitPitch = Mth.lerp(e, from.orbitPitch, target.orbitPitch);
        float lookYaw = from.lookYaw + look * e;
        float lookPitch = Mth.lerp(e, from.lookPitch, target.lookPitch);
        // Desde los ojos, hacia atrás; si hay un bloque por medio, hasta él
        Vec3 offset = Vec3.directionFromRotation(orbitPitch, orbitYaw).scale(-radius);
        if (radius > 0.05) {
            double allowed = ShoulderCamera.allowed(entity, eye, offset);
            if (allowed < radius) {
                offset = offset.scale(allowed / radius);
                radius = allowed;
            }
        }
        radiusNow = radius;
        last = new Pose(radius, orbitYaw, orbitPitch, lookYaw, lookPitch);
        Vec3 pos = eye.add(offset);
        return new double[] { pos.x, pos.y, pos.z, lookYaw, lookPitch };
    }

    private static float sameWay(float degrees) {
        return Math.abs(degrees) > 90.0f && Math.signum(degrees) != turn ? degrees + 360.0f * turn : degrees;
    }

    private static Pose pose(Vec3 offset, float yaw, float pitch) {
        double radius = offset.length();
        if (radius < AT_EYE) {
            // (en los ojos no hay lado: como si estuviera justo detrás)
            return new Pose(radius, yaw, pitch, yaw, pitch);
        }
        double flat = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        float orbitYaw = flat < 0.05 ? yaw : (float) (Mth.atan2(offset.x, -offset.z) * Mth.RAD_TO_DEG);
        return new Pose(radius, orbitYaw, (float) (Mth.atan2(offset.y, flat) * Mth.RAD_TO_DEG), yaw, pitch);
    }
}
