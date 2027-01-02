package com.comfyghoster.comfysatmosphere;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;

import com.mojang.blaze3d.platform.GlStateManager;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

// Ayudas comunes para hablar directamente con OpenGL (solo en el hilo de dibujo)
public final class GlHelp {
    // Dónde está cada uniform en los programas del terreno de Sodium (preguntárselo a la tarjeta en cada pasada la frena)
    private static final Int2ObjectOpenHashMap<Object2IntOpenHashMap<String>> LOCATIONS = new Int2ObjectOpenHashMap<>();

    // Las unidades de textura que apunta la caché de Minecraft (de la 0 a la 11). Con una más alta, decírselo a la caché cierra el juego: esas van solo
    // por OpenGL (que asegura 16)
    private static final int CACHED_UNITS = 12;

    private GlHelp() {
    }

    // SOLO para los programas del terreno de Sodium: SodiumPatch olvida lo apuntado cada vez que Sodium vuelve a cargar sus shaders (un
    // programa nuevo puede recibir el número de uno viejo)
    public static int location(int program, String name) {
        Object2IntOpenHashMap<String> names = LOCATIONS.get(program);
        if (names == null) {
            names = new Object2IntOpenHashMap<>();
            LOCATIONS.put(program, names);
        }
        if (names.containsKey(name)) {
            return names.getInt(name);
        }
        int at = GL20.glGetUniformLocation(program, name);
        names.put(name, at);
        return at;
    }

    public static void forgetLocations() {
        LOCATIONS.clear();
    }

    // Enlaza una textura normal en su unidad y deja activa la que estaba. Se avisa a la caché de Minecraft Y a OpenGL: algunos mods
    // enlazan texturas sin pasar por la caché, y entonces ella sola se saltaría el cambio
    public static void bind2D(int unit, int texture) {
        with2D(unit, texture, () -> {
        });
    }

    // Lo mismo, y con esa unidad aún activa hace algo (subir la textura, sus ajustes...)
    public static void with2D(int unit, int texture, Runnable action) {
        int active = select(unit);
        if (unit < CACHED_UNITS) {
            GlStateManager._bindTexture(texture);
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        try {
            action.run();
        } finally {
            activate(active);
        }
    }

    // Lo mismo con una textura 3D (la caché de Minecraft no las conoce)
    public static void bind3D(int unit, int texture) {
        int active = select(unit);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        activate(active);
    }

    private static int select(int unit) {
        int active = GlStateManager._getActiveTexture();
        if (unit < CACHED_UNITS) {
            activate(GL13.GL_TEXTURE0 + unit);
        } else {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        }
        return active;
    }

    private static void activate(int which) {
        GlStateManager._activeTexture(which);
        GL13.glActiveTexture(which);
    }

    // SUBIR UNA TEXTURA con el estado de lectura de píxeles limpio, y dejarlo como estaba. OJO (cierre del driver de AMD, atio6axx.dll):
    // otros mods (Sodium, Distant Horizons...) suben texturas con un "pixel unpack buffer" enlazado o dejan cambiados ROW_LENGTH o los
    // SKIP. Si al subir la nuestra siguen así, el driver lee fuera de nuestra memoria y tumba el juego
    public static void cleanUpload(Runnable upload) {
        int buffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        int rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int imageHeight = GL11.glGetInteger(GL12.GL_UNPACK_IMAGE_HEIGHT);
        int skipImages = GL11.glGetInteger(GL12.GL_UNPACK_SKIP_IMAGES);
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        store(0, 0, 0, 4, 0, 0);
        try {
            upload.run();
        } finally {
            store(rowLength, skipPixels, skipRows, alignment, imageHeight, skipImages);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, buffer);
        }
    }

    private static void store(int rowLength, int skipPixels, int skipRows, int alignment, int imageHeight, int skipImages) {
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, rowLength);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
        GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, imageHeight);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, skipImages);
    }
}
