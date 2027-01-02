package com.comfyghoster.comfysatmosphere;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// EL RECORTE ("culling"): no gastar en dibujar lo que no se va a ver. Todo lo de aquí es EXACTO: quita trabajo, no imagen.
//  1) Lo que queda FUERA DE LA PANTALLA (EntityShadows, WindParticles, las nubes)
//  2) Las SOMBRAS que no pueden caer en la pantalla: se mira todo el camino que recorre la sombra desde el ser, en la dirección de la luz
//  3) EL CIELO TAPADO: si no se ve ni un píxel de cielo (en una cueva, dentro de casa), no se pintan las estrellas, auroras ni planetas. Se lo
//     pregunta a la gráfica, que lo cuenta mientras dibuja; la respuesta llega uno o dos fotogramas después
public final class Culling {
    // Los tramos del camino de una sombra (bloques desde el ser)
    private static final float[] SWEEP = { 0.0f, 2.0f, 5.0f, 10.0f, 20.0f, 40.0f, 80.0f, 160.0f };
    private static final int SKY_QUERIES = 4;

    private static final FrustumIntersection VIEW = new FrustumIntersection();
    private static final Matrix4f MATRIX = new Matrix4f();
    private static double camX;
    private static double camY;
    private static double camZ;
    private static boolean known;

    private static int[] skyQueries;
    private static final boolean[] asked = new boolean[SKY_QUERIES];
    private static int nextSky;
    private static boolean skyVisible = true;
    private static boolean failed;
    private static boolean checked;

    private Culling() {
    }

    public static boolean on() {
        return Config.SMART_CULLING.get();
    }

    // Al empezar a dibujar el mundo: lo que abarca la pantalla
    static void beginFrame(Matrix4f modelView, Matrix4f projection, Vec3 camera) {
        VIEW.set(projection.mul(modelView, MATRIX), false);
        camX = camera.x;
        camY = camera.y;
        camZ = camera.z;
        known = true;
        readSky();
    }

    // ¿Se ve (puede verse) esta caja del mundo?
    public static boolean inView(double x0, double y0, double z0, double x1, double y1, double z1) {
        return !known || VIEW.testAab((float) (x0 - camX), (float) (y0 - camY), (float) (z0 - camZ), (float) (x1 - camX), (float) (y1 - camY),
                (float) (z1 - camZ));
    }

    // ¿Puede verse la sombra de algo que ocupa esta caja? light: hacia la luz (el camino de la sombra va al revés)
    public static boolean shadowInView(AABB box, Vector3f light) {
        for (int i = 1; i < SWEEP.length; i++) {
            float a = SWEEP[i - 1];
            float b = SWEEP[i];
            double ax = -light.x * a;
            double ay = -light.y * a;
            double az = -light.z * a;
            double bx = -light.x * b;
            double by = -light.y * b;
            double bz = -light.z * b;
            if (inView(box.minX + Math.min(ax, bx), box.minY + Math.min(ay, by), box.minZ + Math.min(az, bz), box.maxX + Math.max(ax, bx),
                    box.maxY + Math.max(ay, by), box.maxZ + Math.max(az, bz))) {
                return true;
            }
        }
        return false;
    }

    // ¿Se ve algo de cielo? (ante la duda, sí)
    public static boolean skyVisible() {
        return skyVisible || !on();
    }

    // Con los bloques sólidos ya dibujados: se le pide a la gráfica que cuente los píxeles donde no hay nada (profundidad 1). No pinta nada
    static void askSky() {
        if (failed || !on()) {
            return;
        }
        if (skyQueries == null) {
            skyQueries = new int[SKY_QUERIES];
            GL15.glGenQueries(skyQueries);
        }
        if (asked[nextSky]) {
            // (la gráfica va muy retrasada: se deja para el siguiente fotograma, sin esperarla)
            return;
        }
        while (!checked && GL11.glGetError() != GL11.GL_NO_ERROR) {
            // (los errores viejos de otros mods no cuentan)
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.disableCull();
        // (todo lo que se dibuje cae justo en el fondo, a profundidad 1)
        GL11.glDepthRange(1.0, 1.0);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), sorting);
        RenderSystem.setShader(GameRenderer::getPositionShader);
        GL15.glBeginQuery(GL33.GL_ANY_SAMPLES_PASSED, skyQueries[nextSky]);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1.0f, -1.0f, 0.0f);
        buffer.addVertex(1.0f, -1.0f, 0.0f);
        buffer.addVertex(1.0f, 1.0f, 0.0f);
        buffer.addVertex(-1.0f, 1.0f, 0.0f);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        GL15.glEndQuery(GL33.GL_ANY_SAMPLES_PASSED);
        asked[nextSky] = true;
        nextSky = (nextSky + 1) % SKY_QUERIES;
        GL11.glDepthRange(0.0, 1.0);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, sorting);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        // (solo se comprueba la primera vez: preguntar por errores obliga a la gráfica a ponerse al día)
        if (!checked && GL11.glGetError() != GL11.GL_NO_ERROR) {
            failed = true;
            skyVisible = true;
            ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: the sky check failed: the sky will always be drawn");
        }
        checked = true;
    }

    // Recoge las respuestas que ya hayan llegado, de la más vieja a la más nueva (sin esperar nunca)
    private static void readSky() {
        if (skyQueries == null || failed) {
            return;
        }
        for (int i = 0; i < SKY_QUERIES; i++) {
            int k = (nextSky + i) % SKY_QUERIES;
            if (asked[k] && GL15.glGetQueryObjecti(skyQueries[k], GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
                skyVisible = GL15.glGetQueryObjecti(skyQueries[k], GL15.GL_QUERY_RESULT) != 0;
                asked[k] = false;
            }
        }
    }

    // Al salir del mundo
    static void reset() {
        known = false;
        skyVisible = true;
    }

    public static String stats() {
        return "cielo a la vista: " + skyVisible + ", fps " + Minecraft.getInstance().getFps();
    }
}
