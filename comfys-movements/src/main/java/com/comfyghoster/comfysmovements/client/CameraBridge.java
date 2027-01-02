package com.comfyghoster.comfysmovements.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

// Lo que Movements pregunta a Comfy's Camera (por su nombre: no depende de ese mod; sin él, nada)
final class CameraBridge {
    private static boolean looked;
    private static MethodHandle top;

    private CameraBridge() {
    }

    // ¿Se juega con la vista desde arriba? (entonces la mirada apunta al suelo, no hacia donde se quiere ir)
    static boolean fromAbove() {
        if (!looked) {
            looked = true;
            try {
                top = MethodHandles.publicLookup().findStatic(Class.forName("com.comfyghoster.comfyscamera.client.ShoulderCamera"), "isTop",
                        MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                top = null;
            }
        }
        if (top == null) {
            return false;
        }
        try {
            return (boolean) top.invokeExact();
        } catch (Throwable e) {
            top = null;
            return false;
        }
    }
}
