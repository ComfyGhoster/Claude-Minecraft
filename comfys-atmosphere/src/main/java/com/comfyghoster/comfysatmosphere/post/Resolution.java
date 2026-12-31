package com.comfyghoster.comfysatmosphere.post;

import org.lwjgl.opengl.GL11;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.mixin.GameRendererAccessor;
import com.comfyghoster.comfysatmosphere.mixin.LevelRendererAccessor;
import com.comfyghoster.comfysatmosphere.mixin.RenderTargetAccessor;
import com.comfyghoster.comfysatmosphere.mixin.WindowAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.fml.ModList;

// LA RESOLUCIÓN 3D (petición del usuario, 2026-12-30: "como en Fortnite"): el mundo se dibuja con menos píxeles (más FPS, menos nítido) o
// con más (más limpio, más caro) y luego se pasa al tamaño de la pantalla (post_upscale). Los TAMAÑOS de las cosas no cambian nunca.
//
// Minecraft dibuja todo en un "lienzo" (el RenderTarget principal). Hay dos modos:
// - Solo el mundo: el lienzo principal tiene DOS juegos de imágenes, el grande (de la pantalla) y otro a la resolución elegida. Mientras se
//   dibuja el mundo lleva puesto el otro; al acabar se pasa la imagen al grande y la interfaz se dibuja encima, nítida. El objeto es
//   siempre el mismo, así que los demás efectos y mods (que lo guardan) no notan nada: solo ven una pantalla más pequeña.
// - Con las interfaces: todo el lienzo es más pequeño durante el fotograma entero, y se amplía al llevarlo a la ventana.
// Al 100 % no se hace absolutamente nada (no cuesta nada)
public final class Resolution {
    // El shader (lo pone ComfysAtmosphere al cargar los recursos)
    public static ShaderInstance shader;

    // El juego de imágenes que NO lleva puesto el lienzo (mientras no se dibuja el mundo, el pequeño): framebuffer, color, profundidad,
    // ancho, alto, ancho y alto de la vista, y filtro
    private static final int[] spare = { -1, -1, -1, 0, 0, 0, 0, 0 };
    private static boolean spareStencil;
    private static boolean inWorld;
    private static boolean inFrame;
    // Hay que rehacer lo que depende del tamaño (la ventana ha cambiado)
    private static boolean dirty = true;
    private static boolean blurDirty;
    private static final Object[] chains = new Object[4];
    // El tamaño y la escala de interfaz de verdad, mientras la ventana "dice" otros
    private static int realWidth;
    private static int realHeight;
    private static double realGuiScale;
    private static Boolean otherMod;

    private Resolution() {
    }

    // El porcentaje que toca (100 = nada). RenderScale hace lo mismo: si está puesto, manda él
    private static int percent() {
        if (otherMod == null) {
            otherMod = ModList.get().isLoaded("renderscale");
            if (otherMod) {
                ComfysAtmosphere.LOGGER.info("Comfy's Atmosphere: RenderScale is installed, so the 3D resolution option stays off");
            }
        }
        // (con un paquete de shaders de Iris tampoco: Iris lleva la cuenta de las imágenes del lienzo por su lado)
        if (otherMod || shader == null || !Config.SPEC.isLoaded() || com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse()) {
            return 100;
        }
        return Config.RESOLUTION_SCALE.get();
    }

    private static int scaled(int full, int percent) {
        // (siempre par: varios efectos trabajan a la mitad)
        return Math.min(RenderSystem.maxSupportedTextureSize(), Math.max(32, (int) Math.round(full * percent / 200.0) * 2));
    }

    // ---- SOLO EL MUNDO

    // Justo antes de dibujar el mundo (GameRendererMixin)
    public static void beginWorld(Minecraft mc) {
        if (inWorld || inFrame) {
            return;
        }
        int percent = percent();
        RenderTarget main = mc.getMainRenderTarget();
        Window window = mc.getWindow();
        if (percent == 100 || Config.RESOLUTION_INTERFACE.get()) {
            release(mc, main, window);
            return;
        }
        realWidth = window.getWidth();
        realHeight = window.getHeight();
        int width = scaled(realWidth, percent);
        int height = scaled(realHeight, percent);
        swap(main);
        inWorld = true;
        window.setWidth(width);
        window.setHeight(height);
        if (main.frameBufferId < 0 || main.width != width || main.height != height || main.isStencilEnabled() != spareStencil || chainsChanged(mc)
                || dirty) {
            // (se cambia de tamaño el lienzo de verdad, con su propio método: los mods que se enganchan a él también se enteran)
            main.resize(width, height, Minecraft.ON_OSX);
            mc.gameRenderer.resize(width, height);
            spareStencil = main.isStencilEnabled();
            dirty = false;
            blurDirty = true;
        }
        main.setFilterMode(GL11.GL_NEAREST);
        main.bindWrite(true);
    }

    // El mundo, la mano y los contornos de entidades ya están: se pasan a la pantalla y se vuelve al lienzo grande
    public static void endWorld(Minecraft mc) {
        if (!inWorld) {
            return;
        }
        inWorld = false;
        RenderTarget main = mc.getMainRenderTarget();
        Window window = mc.getWindow();
        window.setWidth(realWidth);
        window.setHeight(realHeight);
        main.setFilterMode(GL11.GL_LINEAR);
        int texture = main.getColorTextureId();
        int width = main.width;
        int height = main.height;
        boolean stencil = main.isStencilEnabled();
        swap(main);
        if (main.width != realWidth || main.height != realHeight || stencil != spareStencil) {
            main.resize(realWidth, realHeight, Minecraft.ON_OSX);
            dirty = true;
        }
        if (blurDirty) {
            // (el desenfoque de detrás de los menús es de la interfaz: vuelve al tamaño de la pantalla)
            blurDirty = false;
            net.minecraft.client.renderer.PostChain blur = ((GameRendererAccessor) mc.gameRenderer).comfysatmosphere$blurEffect();
            if (blur != null) {
                blur.resize(realWidth, realHeight);
            }
        }
        main.bindWrite(true);
        upscale(texture, width, height, realWidth, realHeight);
        Post.restore(main);
    }

    // La opción se ha apagado: se devuelve la memoria y todo vuelve al tamaño de la pantalla
    private static void release(Minecraft mc, RenderTarget main, Window window) {
        if (spare[0] < 0) {
            return;
        }
        swap(main);
        main.destroyBuffers();
        swap(main);
        java.util.Arrays.fill(spare, 0, 3, -1);
        main.resize(window.getWidth(), window.getHeight(), Minecraft.ON_OSX);
        mc.gameRenderer.resize(window.getWidth(), window.getHeight());
        main.bindWrite(true);
        dirty = true;
    }

    // Cambia el juego de imágenes que lleva puesto el lienzo por el guardado
    private static void swap(RenderTarget main) {
        RenderTargetAccessor ids = (RenderTargetAccessor) main;
        int fbo = main.frameBufferId;
        int color = main.getColorTextureId();
        int depth = main.getDepthTextureId();
        int width = main.width;
        int height = main.height;
        int viewWidth = main.viewWidth;
        int viewHeight = main.viewHeight;
        int filter = main.filterMode;
        main.frameBufferId = spare[0];
        ids.comfysatmosphere$setColor(spare[1]);
        ids.comfysatmosphere$setDepth(spare[2]);
        main.width = spare[3];
        main.height = spare[4];
        main.viewWidth = spare[5];
        main.viewHeight = spare[6];
        main.filterMode = spare[7];
        spare[0] = fbo;
        spare[1] = color;
        spare[2] = depth;
        spare[3] = width;
        spare[4] = height;
        spare[5] = viewWidth;
        spare[6] = viewHeight;
        spare[7] = filter;
    }

    // Al recargar los recursos, Minecraft crea de nuevo sus efectos (contorno brillante, transparencias...) al tamaño de la pantalla
    private static boolean chainsChanged(Minecraft mc) {
        LevelRendererAccessor level = (LevelRendererAccessor) mc.levelRenderer;
        boolean changed = remember(0, level.comfysatmosphere$entityEffect());
        changed |= remember(1, level.comfysatmosphere$transparencyChain());
        changed |= remember(2, mc.gameRenderer.currentEffect());
        changed |= remember(3, ((GameRendererAccessor) mc.gameRenderer).comfysatmosphere$blurEffect());
        return changed;
    }

    private static boolean remember(int i, Object chain) {
        boolean changed = chains[i] != chain;
        chains[i] = chain;
        return changed;
    }

    // ---- CON LAS INTERFACES

    // Al empezar el fotograma (MinecraftMixin)
    public static void beginFrame(Minecraft mc) {
        if (inFrame) {
            leaveWindow(mc.getWindow());
        }
        int percent = mc.isGameLoadFinished() ? percent() : 100;
        boolean all = percent != 100 && Config.RESOLUTION_INTERFACE.get();
        RenderTarget main = mc.getMainRenderTarget();
        Window window = mc.getWindow();
        if (!all) {
            if (main.width != window.getWidth() || main.height != window.getHeight()) {
                main.resize(window.getWidth(), window.getHeight(), Minecraft.ON_OSX);
                mc.gameRenderer.resize(window.getWidth(), window.getHeight());
                dirty = true;
            }
            return;
        }
        release(mc, main, window);
        enterWindow(window, percent);
        if (main.width != window.getWidth() || main.height != window.getHeight() || chainsChanged(mc)) {
            main.resize(window.getWidth(), window.getHeight(), Minecraft.ON_OSX);
            mc.gameRenderer.resize(window.getWidth(), window.getHeight());
        }
    }

    // La ventana "dice" ser más pequeña y su escala de interfaz baja lo mismo: todo sale del mismo tamaño, con menos píxeles
    private static void enterWindow(Window window, int percent) {
        realWidth = window.getWidth();
        realHeight = window.getHeight();
        realGuiScale = window.getGuiScale();
        window.setWidth(scaled(realWidth, percent));
        window.setHeight(scaled(realHeight, percent));
        ((WindowAccessor) (Object) window).comfysatmosphere$setGuiScale(realGuiScale * window.getHeight() / realHeight);
        inFrame = true;
    }

    private static void leaveWindow(Window window) {
        window.setWidth(realWidth);
        window.setHeight(realHeight);
        ((WindowAccessor) (Object) window).comfysatmosphere$setGuiScale(realGuiScale);
        inFrame = false;
    }

    // Al llevar el lienzo a la ventana: true = ya lo ha hecho esto
    public static boolean endFrame(Minecraft mc) {
        if (!inFrame) {
            return false;
        }
        leaveWindow(mc.getWindow());
        RenderTarget main = mc.getMainRenderTarget();
        main.setFilterMode(GL11.GL_LINEAR);
        GlStateManager._glBindFramebuffer(36160, 0);
        GlStateManager._viewport(0, 0, realWidth, realHeight);
        upscale(main.getColorTextureId(), main.width, main.height, realWidth, realHeight);
        main.setFilterMode(GL11.GL_NEAREST);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        return true;
    }

    // ---- La ventana cambia de tamaño (o de escala de interfaz) en mitad de un fotograma: se calcula con los números de verdad
    private static boolean resumeFrame;

    public static void beforeResize(Minecraft mc) {
        resumeFrame = inFrame;
        if (inFrame) {
            leaveWindow(mc.getWindow());
        } else if (inWorld) {
            mc.getWindow().setWidth(realWidth);
            mc.getWindow().setHeight(realHeight);
        }
    }

    public static void afterResize(Minecraft mc) {
        dirty = true;
        if (resumeFrame) {
            resumeFrame = false;
            enterWindow(mc.getWindow(), percent());
        }
    }

    // Dibuja esa imagen en lo que haya puesto para dibujar, a su tamaño
    private static void upscale(int texture, int fromWidth, int fromHeight, int width, int height) {
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.setShaderTexture(0, texture);
        shader.safeGetUniform("Scale").set((float) fromWidth, (float) fromHeight, (float) width, (float) height);
        Post.drawQuad(shader);
    }

    public static String stats() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        Window window = Minecraft.getInstance().getWindow();
        return "ventana " + window.getWidth() + "x" + window.getHeight() + ", lienzo " + main.width + "x" + main.height + ", guardado " + spare[0]
                + " " + spare[3] + "x" + spare[4];
    }
}
