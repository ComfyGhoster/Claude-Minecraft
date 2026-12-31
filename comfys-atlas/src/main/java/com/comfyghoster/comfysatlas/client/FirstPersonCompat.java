package com.comfyghoster.comfysatlas.client;

import java.lang.reflect.Field;

import net.neoforged.fml.ModList;

// ¿Está encendida la primera persona de Comfy's First Person (cuerpo entero visto desde los ojos)? Se mira su campo
// FirstPersonLayer.active por reflexión, para no depender de ese mod al compilar. Cuando lo está, las manos "planas" de Minecraft no se
// dibujan y el libro se ve en las manos del cuerpo (con AtlasItemRenderer, como en tercera persona)
public final class FirstPersonCompat {
    private static Field field;
    private static boolean checked;

    private FirstPersonCompat() {
    }

    public static boolean active() {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("comfysfirstperson")) {
                try {
                    field = Class.forName("com.comfyghoster.comfysfirstperson.client.FirstPersonLayer").getField("active");
                } catch (ReflectiveOperationException | LinkageError e) {
                    field = null;
                }
            }
        }
        if (field == null) {
            return false;
        }
        try {
            return field.getBoolean(null);
        } catch (IllegalAccessException e) {
            return false;
        }
    }
}
