package com.comfyghoster.comfyscinematics;

import java.lang.reflect.Method;

import net.neoforged.fml.ModList;

// Compatibilidad con Comfy's Camera (por reflexión: si no está, no cambia nada). Camera recuerda si el jugador jugaba en primera o en
// tercera persona y sabe volar suave desde donde acaba una cinemática hasta esa vista (sus ojos o el hombro). Sin Camera, las
// cinemáticas terminan como siempre: lanzándose a la cabeza y devolviendo la vista que había antes
final class CameraCompat {
    private static boolean resolved;
    private static Method takeSavedView;
    private static Method begin;
    private static Method active;

    private CameraCompat() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfyscamera")) {
            return;
        }
        try {
            Class<?> c = Class.forName("com.comfyghoster.comfyscamera.client.CameraHandoff");
            takeSavedView = c.getMethod("takeSavedView");
            begin = c.getMethod("begin", double.class, double.class, double.class, float.class, float.class, float.class, double.class,
                    String.class, int.class);
            active = c.getMethod("active");
        } catch (ReflectiveOperationException | LinkageError e) {
            takeSavedView = null;
            begin = null;
        }
    }

    // ¿Está Comfy's Camera (con su vuelo de traspaso)?
    static boolean available() {
        resolve();
        return begin != null;
    }

    // La vista que tenía el jugador la última vez ("FIRST_PERSON" o "THIRD_PERSON_BACK"); null si no hay (o no hay que recordarla)
    static String takeSavedView() {
        resolve();
        if (takeSavedView == null) {
            return null;
        }
        try {
            Object view = takeSavedView.invoke(null);
            return view instanceof String s ? s : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            takeSavedView = null;
            return null;
        }
    }

    // ¿Sigue volando Camera hasta la vista del jugador?
    static boolean flying() {
        if (active == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(active.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            active = null;
            return false;
        }
    }

    // Empieza el vuelo de Camera desde la última toma hasta la vista "type". false si no se pudo
    static boolean begin(double x, double y, double z, float yaw, float pitch, float roll, double fov, String type, int ticks) {
        resolve();
        if (begin == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(begin.invoke(null, x, y, z, yaw, pitch, roll, fov, type, ticks));
        } catch (ReflectiveOperationException | RuntimeException e) {
            begin = null;
            return false;
        }
    }
}
