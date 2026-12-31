package com.comfyghoster.comfysatmosphere.clouds;

import java.nio.IntBuffer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import com.comfyghoster.comfysatmosphere.Config.CloudStyle;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.post.Post;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LOS OTROS DOS ESTILOS DE NUBES (además de los cubitos), dibujados con un rectángulo que tapa la pantalla. Para cada píxel se sigue el
// rayo que sale de la cámara y se mira el MAPA DE LAS NUBES (CloudMap):
//  - PIXEL ART (clouds_pixel): el rayo choca con el plano de las nubes (dos capas: las bajas y las altas) y el punto se redondea a su
//    píxel de 8 bloques: pocos tonos planos, borde brillante del lado del sol y lo grueso más oscuro por debajo. Barato, a resolución
//    completa
//  - REALISTA (clouds_volume): el rayo atraviesa la capa de nubes a pasos, sumando la densidad (el mapa + ruido 3D que deshilacha los
//    bordes) y la luz del sol que llega a cada punto. Caro: se dibuja a media resolución en una imagen aparte y luego se mezcla
//    (clouds_composite)
// En los dos, el píxel escribe la PROFUNDIDAD de donde empieza la nube: así el terreno y lo demás las tapan donde toca
public final class CloudStyles {
    public static ShaderInstance pixel;
    public static ShaderInstance volume;
    public static ShaderInstance composite;

    private static TextureTarget half;
    private static TextureTarget small;
    private static final Matrix4f INV_VIEW = new Matrix4f();
    private static final long START = System.currentTimeMillis();

    private CloudStyles() {
    }

    static boolean shadersReady(CloudStyle style) {
        if (style == CloudStyle.PIXEL_ART) {
            // (las dos imágenes se mezclan con el mundo con el mismo programa)
            return pixel != null && composite != null;
        }
        return volume != null && composite != null;
    }

    static void render(CloudStyle style, Matrix4f modelView, Matrix4f projection, Vec3 cam, double wind, double radius, double windSpeed,
            Vector3f sun, Vector3f lit, Vector3f shade, float glow, float inside) {
        if (!CloudMap.ready() || !shadersReady(style)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        float[] fog = RenderSystem.getShaderFogColor();
        INV_VIEW.set(modelView).invert();
        float base = Config.CLOUD_HEIGHT.get();
        float time = (System.currentTimeMillis() - START) % 3_600_000L / 1000.0f;
        GpuCost.begin(GpuCost.CLOUDS);

        if (style == CloudStyle.PIXEL_ART) {
            // 1) En una imagen pequeña (cada píxel suyo = unos 5 de la pantalla a 1080p), sin suavizar al agrandarla: pixeladas en pantalla
            int px = Math.max(2, Math.round(main.height / 216.0f));
            small = Post.target(small, Math.max(1, main.width / px), Math.max(1, main.height / px), false);
            setCommon(pixel, projection, cam, wind, radius, base, sun, lit, shade, fog, glow, inside, time);
            RenderSystem.disableBlend();
            RenderSystem.setShaderTexture(0, CloudMap.texture());
            Post.draw(pixel, small);
            // 2) Encima del mundo, con su profundidad (sin desenfoque: los píxeles quedan nítidos)
            setComposite(projection, cam, base, time);
            composite.safeGetUniform("HalfSize").set(0.0f, 0.0f);
            drawIntoMain(composite, main, small.getColorTextureId(), 0);
        } else {
            // 1) Las nubes de volumen, a media resolución
            half = Post.target(half, Math.max(1, main.width / 2), Math.max(1, main.height / 2), true);
            setCommon(volume, projection, cam, wind, radius, base, sun, lit, shade, fog, glow, inside, time);
            volume.safeGetUniform("Steps").set((float) Config.CLOUD_REALISTIC_STEPS.get(), (float) (windSpeed * 0.06 * 20.0), 0.0f, 0.0f);
            RenderSystem.disableBlend();
            RenderSystem.setShaderTexture(0, CloudMap.texture());
            // (la profundidad del mundo: el rayo se para en lo que haya delante, una montaña o un árbol)
            RenderSystem.setShaderTexture(1, main.getDepthTextureId());
            Post.draw(volume, half);
            // 2) Encima del mundo, con su profundidad
            setComposite(projection, cam, base, time);
            composite.safeGetUniform("HalfSize").set(1.0f / half.width, 1.0f / half.height);
            drawIntoMain(composite, main, half.getColorTextureId(), 0);
        }
        Post.restore(main);
        GpuCost.end(GpuCost.CLOUDS);
    }

    private static void setCommon(ShaderInstance shader, Matrix4f projection, Vec3 cam, double wind, double radius, float base, Vector3f sun,
            Vector3f lit, Vector3f shade, float[] fog, float glow, float inside, float time) {
        shader.safeGetUniform("Proj").set(1.0f / projection.m00(), 1.0f / projection.m11(), projection.m22(), projection.m32());
        shader.safeGetUniform("InvView").set(INV_VIEW);
        // x, z: la esquina del mapa respecto a la cámara; y: lo que mide el mapa (bloques); w: bloques por píxel
        shader.safeGetUniform("MapInfo").set(CloudMap.cornerX(cam, wind), CloudMap.cornerZ(cam), CloudMap.resolution() * CloudMap.CELL,
                CloudMap.CELL);
        // x: la altura de la cámara respecto a la base de las nubes; y, z: el rango de alturas del mapa; w: el tiempo (s)
        shader.safeGetUniform("Heights").set((float) (cam.y - base), CloudMap.HEIGHT_BELOW, CloudMap.HEIGHT_RANGE, time);
        // La cámara en el campo de nubes (para el ruido 3D; da la vuelta cada 4096 bloques)
        shader.safeGetUniform("CamField").set((float) Mth.positiveModulo(cam.x + wind, 4096.0), (float) cam.y,
                (float) Mth.positiveModulo(cam.z, 4096.0));
        shader.safeGetUniform("SunDir").set(sun.x, sun.y, sun.z);
        shader.safeGetUniform("LitColor").set(lit.x, lit.y, lit.z);
        shader.safeGetUniform("ShadeColor").set(shade.x, shade.y, shade.z);
        shader.safeGetUniform("SkyColor").set(fog[0], fog[1], fog[2]);
        shader.safeGetUniform("Fade").set((float) (radius * 0.72), (float) radius, glow, inside);
        CloudEvents.upload(shader, cam);
    }

    // La mezcla final solo necesita la proyección, la vista y la altura de la cámara (el resto de setCommon no lo usa su shader)
    private static void setComposite(Matrix4f projection, Vec3 cam, float base, float time) {
        composite.safeGetUniform("Proj").set(1.0f / projection.m00(), 1.0f / projection.m11(), projection.m22(), projection.m32());
        composite.safeGetUniform("InvView").set(INV_VIEW);
        composite.safeGetUniform("Heights").set((float) (cam.y - base), CloudMap.HEIGHT_BELOW, CloudMap.HEIGHT_RANGE, time);
    }

    // Dibuja el rectángulo de pantalla encima de la imagen del mundo, con mezcla y comparando con su profundidad (sin escribirla). Solo
    // en su primera capa de color (otros mods, como Shine, pueden tener más capas en ella)
    private static void drawIntoMain(ShaderInstance shader, RenderTarget main, int texture, int unit) {
        main.bindWrite(true);
        RenderSystem.setShaderTexture(unit, texture);
        RenderSystem.enableBlend();
        // (los colores ya vienen multiplicados por su opacidad)
        RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer saved = stack.mallocInt(4);
            int count = 0;
            for (int i = 0; i < 4; i++) {
                int buffer = GL11.glGetInteger(GL20.GL_DRAW_BUFFER0 + i);
                if (buffer == GL11.GL_NONE) {
                    break;
                }
                saved.put(buffer);
                count++;
            }
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            Post.drawQuad(shader);
            if (count > 0) {
                saved.flip();
                GL20.glDrawBuffers(saved);
            }
        }
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    static void clear() {
        if (half != null) {
            half.destroyBuffers();
            half = null;
        }
        if (small != null) {
            small.destroyBuffers();
            small = null;
        }
    }
}
