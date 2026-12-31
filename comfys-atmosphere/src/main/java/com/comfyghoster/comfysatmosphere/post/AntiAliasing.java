package com.comfyghoster.comfysatmosphere.post;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

// SUAVIZADO DE BORDES (antialiasing). Los bordes de las cosas se dibujan "a escalones" (cada píxel es de un objeto o del otro): esta
// pasada los suaviza mezclando un poco los píxeles del borde con los de al lado. Es la ÚLTIMA pasada sobre la imagen del mundo (después
// de todo el post-proceso de Atmosphere: color final, desenfoques...) y va ANTES de la mano y de la interfaz, que no se tocan.
//
// Para no emborronar el pixel art de las texturas, solo se suaviza donde hay un borde GEOMÉTRICO de verdad, y eso se sabe por la
// profundidad: el interior de una textura es una superficie plana (su profundidad cambia de forma regular de un píxel al siguiente),
// mientras que una silueta (un árbol contra el cielo) o una arista (donde se juntan dos caras de un bloque) rompen esa regularidad.
// Dos modos, escritos desde cero a partir de las ideas públicas de cada técnica:
// - FXAA (una pasada, la idea de FXAA 3.11 de Timothy Lottes): busca hasta dónde llega el borde a cada lado y mezcla con el píxel vecino
//   según lo cerca que está el píxel del final del escalón.
// - SMAA (tres pasadas, la idea de SMAA/MLAA de Jimenez y Reshetov, versión simplificada SIN sus texturas precalculadas): 1) marca los
//   bordes, 2) para cada borde mide su largo y cómo giran sus extremos (forma de L, Z o U) y calcula con una recta cuánta área de cada
//   píxel le toca al otro lado, 3) mezcla cada píxel con su vecino según esas áreas.
// Después del suavizado, un ENFOQUE suave y adaptativo (aaSharpen) en el interior de las texturas, para que sigan nítidas.
// Con la opción apagada no se hace nada (no cuesta nada)
public final class AntiAliasing {
    // Los shaders (los pone ComfysAtmosphere al cargar los recursos)
    public static ShaderInstance fxaa;
    public static ShaderInstance smaaEdges;
    public static ShaderInstance smaaWeights;
    public static ShaderInstance smaaBlend;
    // (solo pruebas, DevTests "suavizado": pinta en rojo dónde se suaviza, para ver que no toca el interior de las texturas)
    public static boolean showMaskForTests;

    private static TextureTarget copy;
    private static TextureTarget edges;
    private static TextureTarget weights;
    private static int draws;

    private AntiAliasing() {
    }

    // Al terminar el mundo, después del desenfoque de movimiento (AtmosphereEvents)
    public static void apply(org.joml.Matrix4f projection) {
        Config.AntiAliasing mode = Config.ANTIALIASING.get();
        Minecraft mc = Minecraft.getInstance();
        if (mode == Config.AntiAliasing.OFF || mc.level == null || IrisCompat.shaderPackInUse()) {
            return;
        }
        if (mode == Config.AntiAliasing.FXAA && fxaa == null) {
            return;
        }
        if (mode == Config.AntiAliasing.SMAA && (smaaEdges == null || smaaWeights == null || smaaBlend == null)) {
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        GpuCost.begin(GpuCost.ANTIALIASING);
        // Para pasar la profundidad a distancia: el plano cercano de Minecraft (0,05) y el lejano
        float near = 0.05f;
        float far = Math.max(1.0f, mc.gameRenderer.getDepthFar());
        float sharpen = Config.SHARPEN.get().floatValue();
        float debug = showMaskForTests ? 1.0f : 0.0f;
        copy = Post.target(copy, main.width, main.height, false);
        RenderSystem.disableBlend();
        if (mode == Config.AntiAliasing.FXAA) {
            RenderSystem.setShaderTexture(0, main.getColorTextureId());
            RenderSystem.setShaderTexture(1, main.getDepthTextureId());
            fxaa.safeGetUniform("AaParams").set(near, far, sharpen, debug);
            com.comfyghoster.comfysatmosphere.fog.FogOnScreen.send(fxaa, projection);
            Post.draw(fxaa, copy);
        } else {
            edges = Post.target(edges, main.width, main.height, false);
            weights = Post.target(weights, main.width, main.height, false);
            // 1) Los bordes (izquierdo y de arriba de cada píxel), solo los geométricos
            RenderSystem.setShaderTexture(0, main.getColorTextureId());
            RenderSystem.setShaderTexture(1, main.getDepthTextureId());
            smaaEdges.safeGetUniform("AaParams").set(near, far, sharpen, debug);
            Post.draw(smaaEdges, edges);
            // 2) Cuánto de cada píxel le toca al vecino (largo del borde y forma de sus extremos)
            RenderSystem.setShaderTexture(0, edges.getColorTextureId());
            Post.draw(smaaWeights, weights);
            // 3) La mezcla con los vecinos (y el enfoque en lo que no es borde)
            RenderSystem.setShaderTexture(0, main.getColorTextureId());
            RenderSystem.setShaderTexture(1, weights.getColorTextureId());
            RenderSystem.setShaderTexture(2, edges.getColorTextureId());
            smaaBlend.safeGetUniform("AaParams").set(near, far, sharpen, debug);
            RenderSystem.setShaderTexture(3, main.getDepthTextureId());
            com.comfyghoster.comfysatmosphere.fog.FogOnScreen.send(smaaBlend, projection);
            Post.draw(smaaBlend, copy);
        }
        Post.copyToMain(copy, main);
        Post.restore(main);
        draws++;
        GpuCost.end(GpuCost.ANTIALIASING);
    }

    public static String stats() {
        return "suavizado: " + Config.ANTIALIASING.get() + " (" + draws + " veces), enfoque " + Config.SHARPEN.get();
    }
}
