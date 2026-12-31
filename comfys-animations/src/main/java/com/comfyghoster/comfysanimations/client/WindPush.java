package com.comfyghoster.comfysanimations.client;

import java.lang.reflect.Method;

// Puente (por reflexión, para que Animations funcione sin Atmosphere) con las FÍSICAS DE LAS PLANTAS de Comfy's Atmosphere
// (wind.WindShader.addPusher): un punto que empuja la vegetación desde donde está (la mano que aparta la hierba de la cara).
// Hay que llamarlo cada tick mientras empuje; al dejar de llamarlo, la planta vuelve a su sitio con su rebote
final class WindPush {
    private static boolean looked;
    private static Method addPusher;

    private WindPush() {
    }

    static void push(long key, double x, double y, double z, float radius, float strength) {
        if (!looked) {
            looked = true;
            try {
                addPusher = Class.forName("com.comfyghoster.comfysatmosphere.wind.WindShader").getMethod("addPusher", long.class,
                        double.class, double.class, double.class, float.class, float.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                addPusher = null;
            }
        }
        if (addPusher == null) {
            return;
        }
        try {
            addPusher.invoke(null, key, x, y, z, radius, strength);
        } catch (ReflectiveOperationException | RuntimeException e) {
            addPusher = null;
        }
    }
}
