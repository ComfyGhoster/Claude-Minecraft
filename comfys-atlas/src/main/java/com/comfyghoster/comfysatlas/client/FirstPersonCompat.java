package com.comfyghoster.comfysatlas.client;

import java.lang.reflect.Field;

import net.neoforged.fml.ModList;

// ¿Está encendida la primera persona de Comfy's First Person (cuerpo entero visto desde los ojos)? Se mira su campo
// FirstPersonLayer.active por reflexión, para no depender de ese mod al compilar. Cuando lo está, las manos "planas" de Minecraft no se
// dibujan y el libro se ve en las manos del cuerpo (con AtlasItemRenderer, como en tercera persona)
public final class FirstPersonCompat {
    private static Field field;
    // Desde cuánto agachado el libro pasa de la vista al pecho del cuerpo (el mismo en AtlasBridge, de Comfy's First Person)
    static final float ON_CHEST = 0.5f;
    private static boolean checked;

    private FirstPersonCompat() {
    }

    // ¿Está Comfy's First Person?
    static boolean hasBody() {
        active();
        return field != null;
    }

    public static boolean active() {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("comfysfirstperson")) {
                try {
                    Class<?> layer = Class.forName("com.comfyghoster.comfysfirstperson.client.FirstPersonLayer");
                    try {
                        // (el cuerpo puede verse sin que lleve el libro: entonces las manos las pone HandBook)
                        field = layer.getField("bodyHands");
                    } catch (NoSuchFieldException e) {
                        // (un First Person de antes)
                        field = layer.getField("active");
                    }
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
