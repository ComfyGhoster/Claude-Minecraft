package com.comfyghoster.comfysatmosphere.blur;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.comfyghoster.comfysatmosphere.post.Post;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;

// El DESENFOQUE DE MOVIMIENTO (motion blur): al girar o moverte, la imagen del mundo se emborrona en la dirección del movimiento, como
// una foto movida. Para cada píxel se calcula dónde estaba ese punto del mundo en el fotograma anterior (con su profundidad y cómo estaba
// la cámara) y se mezclan varias muestras a lo largo de ese camino (shader motion_blur).
// Se aplica al terminar de dibujar el mundo y ANTES de la mano: lo que llevas en la mano se ve nítido. Con la cámara quieta no se hace
// nada (no cuesta nada)
public final class MotionBlur {
    // Cuántas muestras por píxel COMO MUCHO: el shader usa una cada ~2,5 píxeles de camino (4 con poco movimiento). Antes eran 8 fijas y,
    // con el ruido de antes, salían franjas finas fijas en la pantalla al mover la cámara (2026-12-21, ver motion_blur.fsh)
    private static final int SAMPLES = 20;
    // Lo más largo que puede ser el emborronado (fracción de la pantalla)
    private static final float MAX_LENGTH = 0.05f;
    // Por debajo de esto (fracción de la pantalla) no se nota: no se hace
    private static final float MIN_LENGTH = 0.0012f;
    // (solo pruebas, DevTests "franjas": el desenfoque de antes, con las franjas, para comparar en la misma partida)
    public static boolean oldNoiseForTests;

    // El shader (lo pone ComfysAtmosphere al cargar los recursos)
    public static ShaderInstance shader;

    private static TextureTarget copy;
    // Cómo estaba la cámara en el fotograma anterior
    private static final Matrix4f previous = new Matrix4f();
    private static double previousX;
    private static double previousY;
    private static double previousZ;
    private static boolean hasPrevious;
    private static long previousNanos;
    // Para las pruebas: cuántas veces se emborronó, lo último que se movió la pantalla y por qué no se hizo la última vez
    private static int draws;
    private static float lastMove;
    private static String lastSkip = "-";

    private MotionBlur() {
    }

    // Al terminar de dibujar el mundo (antes de la mano). projection y view: las de la cámara de este fotograma
    public static void apply(Matrix4f projection, Matrix4f view, Vec3 camera) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        Matrix4f current = new Matrix4f(projection).mul(view);
        boolean on = Config.MOTION_BLUR.get() && shader != null && mc.level != null && !mc.isPaused() && !IrisCompat.shaderPackInUse();
        try {
            if (!on || !hasPrevious) {
                lastSkip = on ? "sin anterior" : "apagado";
                return;
            }
            double dx = camera.x - previousX;
            double dy = camera.y - previousY;
            double dz = camera.z - previousZ;
            float seconds = (now - previousNanos) / 1.0e9f;
            // Un salto (teletransporte, cambio de dimensión) o un fotograma muy lento: nada
            if (dx * dx + dy * dy + dz * dz > 4.0 || seconds <= 0.0f || seconds > 0.25f) {
                lastSkip = "salto";
                return;
            }
            // De la pantalla de ahora a la del fotograma anterior: deshacer la cámara actual, mover lo que se movió la cámara, y la de antes
            Matrix4f reproject = new Matrix4f(previous).translate((float) dx, (float) dy, (float) dz).mul(new Matrix4f(current).invert());
            // El emborronado es "lo que se movió en 1/60 de segundo" por la fuerza: así se ve igual a 60 que a 144 FPS
            float scale = Config.MOTION_BLUR_STRENGTH.get().floatValue() * (1.0f / 60.0f) / seconds;
            lastMove = largestMove(reproject) * scale;
            if (lastMove < MIN_LENGTH) {
                lastSkip = "quieto";
                return;
            }
            subject(mc, current, camera);
            draw(mc.getMainRenderTarget(), reproject, scale);
            draws++;
            lastSkip = "no";
        } finally {
            previous.set(current);
            previousX = camera.x;
            previousY = camera.y;
            previousZ = camera.z;
            previousNanos = now;
            hasPrevious = on;
        }
    }

    // EL PERSONAJE, en tercera persona: va a la vez que la cámara, así que en la pantalla casi no se mueve. Sin esto se trataba como si fuera
    // paisaje y, corriendo o volando, salía borroso. Se marca una esfera a su alrededor (en el suelo, solo por encima de los pies)
    private static void subject(Minecraft mc, Matrix4f current, Vec3 camera) {
        net.minecraft.client.player.LocalPlayer player = mc.player;
        if (player == null || mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() != player) {
            shader.safeGetUniform("Subject").set(0.0f, 0.0f, 0.0f, 0.0f);
            return;
        }
        Vec3 feet = player.getPosition(mc.getTimer().getGameTimeDeltaPartialTick(false)).subtract(camera);
        float radius = player.getBbHeight() * 0.5f + 0.75f;
        Vec3 center = feet.add(0.0, player.getBbHeight() * 0.5, 0.0);
        // (la profundidad de lo más lejano de la esfera: lo de detrás no debe mezclarse con el personaje)
        Vector4f far = new Vector4f();
        Vec3 back = center.add(center.normalize().scale(radius));
        current.transform(far.set((float) back.x, (float) back.y, (float) back.z, 1.0f));
        shader.safeGetUniform("Unproject").set(new Matrix4f(current).invert());
        shader.safeGetUniform("Subject").set((float) center.x, (float) center.y, (float) center.z, radius);
        shader.safeGetUniform("SubjectEdge").set(player.onGround() ? (float) feet.y : -10000.0f, far.w <= 0.0f ? 0.0f : far.z / far.w * 0.5f + 0.5f);
    }

    // Lo que más se mueve en la pantalla entre fotogramas (mirando las esquinas y el centro, a lo lejos)
    private static float largestMove(Matrix4f reproject) {
        float largest = 0.0f;
        Vector4f point = new Vector4f();
        for (float x = -1.0f; x <= 1.0f; x += 1.0f) {
            for (float y = -1.0f; y <= 1.0f; y += 1.0f) {
                point.set(x, y, 0.999f, 1.0f);
                reproject.transform(point);
                if (point.w <= 0.0f) {
                    return 1.0f;
                }
                float mx = (x - point.x / point.w) * 0.5f;
                float my = (y - point.y / point.w) * 0.5f;
                largest = Math.max(largest, (float) Math.sqrt(mx * mx + my * my));
            }
        }
        return largest;
    }

    private static void draw(RenderTarget main, Matrix4f reproject, float scale) {
        GpuCost.begin(GpuCost.MOTION_BLUR);
        copy = Post.target(copy, main.width, main.height, false);
        // 1) La imagen emborronada se dibuja en "copy" (leyendo la del mundo y su profundidad); 2) y se copia encima de la del mundo
        RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0, main.getColorTextureId());
        RenderSystem.setShaderTexture(1, main.getDepthTextureId());
        shader.safeGetUniform("Reproject").set(reproject);
        // (w: patada en primera persona: lo muy cercano, la pierna, casi no se emborrona)
        shader.safeGetUniform("Blur").set(scale, MAX_LENGTH, oldNoiseForTests ? -8.0f : (float) SAMPLES,
                com.comfyghoster.comfysatmosphere.post.FirstPersonKick.update());
        Post.draw(shader, copy);
        Post.copyToMain(copy, main);
        Post.restore(main);
        GpuCost.end(GpuCost.MOTION_BLUR);
    }

    public static String stats() {
        return String.format("desenfoque: %d veces, ultimo movimiento %.4f, ultimo salto: %s", draws, lastMove, lastSkip);
    }

    // Al salir del mundo o cambiar de dimensión: el fotograma anterior ya no vale
    public static void reset() {
        hasPrevious = false;
    }
}
