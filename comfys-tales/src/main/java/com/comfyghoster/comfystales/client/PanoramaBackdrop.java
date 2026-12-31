package com.comfyghoster.comfystales.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Un fondo REAL de Minecraft en 3D: un panorama (las 6 caras de un cubo sacadas con el propio juego, como el del menú de
// Minecraft) que se ve desde dentro con perspectiva y se mece despacio. Encima se ponen las partículas del viento (hojas,
// pétalos, esporas, mariposas).
// De dónde salen las 6 imágenes, en este orden:
// 1) la carpeta del juego: comfystales/panoramas/<nombre>/panorama_0..5.png (las que saca el comando /comfystales panorama
//    <nombre> desde tu propio mundo, con tus shaders y tus construcciones)
// 2) las que trae el mod: assets/comfystales/textures/gui/panorama/<nombre>_0..5.png
// 3) si no hay ninguna, el bosque de fantasía dibujado a mano (ForestBackdrop)
// Se dibuja en UNA pasada (la del menú de Minecraft hace 4 un poco movidas, que suavizan la imagen).
public final class PanoramaBackdrop {
    private static final String NAMESPACE = ComfysTales.MODID;
    // Campo de visión (radianes): 85° como el del menú de Minecraft
    private static final float FOV = 1.4835298f;

    private final ForestBackdrop fx = new ForestBackdrop();
    private final ResourceLocation[] faces = new ResourceLocation[6];
    // El panorama del menú lo comparten el menú principal, los ajustes y la intro (se carga una sola vez)
    private static PanoramaBackdrop menu;

    public static PanoramaBackdrop menu() {
        if (menu == null) {
            menu = new PanoramaBackdrop("menu", -78.0f);
        }
        return menu;
    }

    // Tras grabar un panorama nuevo: se vuelve a cargar la próxima vez que se dibuje
    public static void reloadMenu() {
        menu = null;
    }

    private float baseYaw;
    private final String name;
    private boolean ready;
    // Cuánto se mece de lado a lado (grados) y de arriba abajo
    private float swayYaw = 14.0f;
    private float swayPitch = 1.5f;
    private float pitch = 0.0f;

    // name: "menu" o "race"; baseYaw: hacia dónde mira (grados) la cámara en el centro del vaivén
    PanoramaBackdrop(String name, float baseYaw) {
        this.name = name;
        this.baseYaw = baseYaw;
        ready = loadExternal() || loadBuiltIn();
        readView();
    }

    // Si junto al panorama hay un view.txt con "yaw=<grados>" (lo escribe la grabación de la intro), la cámara mira hacia ahí en vez
    // de hacia el lado de siempre: así el menú empieza justo donde acaba la intro
    private void readView() {
        Path file = Minecraft.getInstance().gameDirectory.toPath().resolve("comfystales").resolve("panoramas").resolve(name).resolve("view.txt");
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("yaw=")) {
                    baseYaw = Float.parseFloat(trimmed.substring(4).trim());
                }
            }
        } catch (IOException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Could not read {}", file, e);
        }
    }

    // La vista exacta del panorama (para la intro de serie): yaw y pitch en grados, sumados a la dirección de siempre, y el campo
    // de visión en radianes. Con yaw = pitch = 0 y el campo de 85° queda igual que el menú al abrirse
    public void renderView(GuiGraphics g, int w, int h, float yaw, float pitch, float fovRadians, float time, float dt) {
        if (!ready) {
            fx.render(g, w, h, time, dt);
            return;
        }
        g.flush();
        drawCube(Minecraft.getInstance(), this.pitch + pitch, baseYaw + yaw, fovRadians);
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        fx.renderFx(g, w, h, time, dt);
    }

    boolean isReal() {
        return ready;
    }

    private boolean loadExternal() {
        Minecraft minecraft = Minecraft.getInstance();
        Path dir = minecraft.gameDirectory.toPath().resolve("comfystales").resolve("panoramas").resolve(name);
        for (int i = 0; i < 6; i++) {
            if (!Files.isRegularFile(dir.resolve("panorama_" + i + ".png"))) {
                return false;
            }
        }
        try {
            for (int i = 0; i < 6; i++) {
                ResourceLocation location = ResourceLocation.fromNamespaceAndPath(NAMESPACE, "dynamic/panorama/" + name + "_" + i);
                try (InputStream in = Files.newInputStream(dir.resolve("panorama_" + i + ".png"))) {
                    // Reemplaza (y cierra) la textura anterior de ese nombre, si la había
                    minecraft.getTextureManager().register(location, new DynamicTexture(NativeImage.read(in)));
                }
                faces[i] = location;
            }
            ComfysTales.LOGGER.info("Panorama '{}' loaded from {}", name, dir);
            return true;
        } catch (IOException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Panorama '{}' in {} could not be read; using the mod's own", name, dir, e);
            return false;
        }
    }

    private boolean loadBuiltIn() {
        Minecraft minecraft = Minecraft.getInstance();
        for (int i = 0; i < 6; i++) {
            faces[i] = ResourceLocation.fromNamespaceAndPath(NAMESPACE, "textures/gui/panorama/" + name + "_" + i + ".png");
        }
        return minecraft.getResourceManager().getResource(faces[0]).isPresent();
    }

    public void render(GuiGraphics g, int w, int h, float time, float dt) {
        if (!ready) {
            // Sin panorama: el bosque de fantasía dibujado a mano
            fx.render(g, w, h, time, dt);
            return;
        }
        g.flush();
        float yaw = baseYaw + Mth.sin(time * 0.07f) * swayYaw;
        float pit = pitch + Mth.sin(time * 0.13f) * swayPitch;
        drawCube(Minecraft.getInstance(), pit, yaw, FOV);
        // Como hace Minecraft tras dibujar el panorama: sin prueba de profundidad para lo que se dibuje encima
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        fx.renderFx(g, w, h, time, dt);
    }

    // El cubo visto desde dentro, copiado de CubeMap.render de Minecraft pero con una sola pasada
    private void drawCube(Minecraft mc, float pitchDegrees, float yawDegrees, float fov) {
        Tesselator tesselator = Tesselator.getInstance();
        Matrix4f projection = new Matrix4f().setPerspective(fov, (float) mc.getWindow().getWidth() / (float) mc.getWindow().getHeight(), 0.05f, 10.0f);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.rotationX((float) Math.PI);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        stack.pushMatrix();
        stack.rotateX(pitchDegrees * (float) (Math.PI / 180.0));
        stack.rotateY(yawDegrees * (float) (Math.PI / 180.0));
        RenderSystem.applyModelViewMatrix();
        for (int k = 0; k < 6; k++) {
            RenderSystem.setShaderTexture(0, faces[k]);
            BufferBuilder b = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            switch (k) {
                case 0 -> {
                    b.addVertex(-1.0f, -1.0f, 1.0f).setUv(0.0f, 0.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, 1.0f, 1.0f).setUv(0.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, 1.0f, 1.0f).setUv(1.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, -1.0f, 1.0f).setUv(1.0f, 0.0f).setWhiteAlpha(255);
                }
                case 1 -> {
                    b.addVertex(1.0f, -1.0f, 1.0f).setUv(0.0f, 0.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, 1.0f, 1.0f).setUv(0.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, 1.0f, -1.0f).setUv(1.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, -1.0f, -1.0f).setUv(1.0f, 0.0f).setWhiteAlpha(255);
                }
                case 2 -> {
                    b.addVertex(1.0f, -1.0f, -1.0f).setUv(0.0f, 0.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, 1.0f, -1.0f).setUv(0.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, 1.0f, -1.0f).setUv(1.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, -1.0f, -1.0f).setUv(1.0f, 0.0f).setWhiteAlpha(255);
                }
                case 3 -> {
                    b.addVertex(-1.0f, -1.0f, -1.0f).setUv(0.0f, 0.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, 1.0f, -1.0f).setUv(0.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, 1.0f, 1.0f).setUv(1.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, -1.0f, 1.0f).setUv(1.0f, 0.0f).setWhiteAlpha(255);
                }
                case 4 -> {
                    b.addVertex(-1.0f, -1.0f, -1.0f).setUv(0.0f, 0.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, -1.0f, 1.0f).setUv(0.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, -1.0f, 1.0f).setUv(1.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, -1.0f, -1.0f).setUv(1.0f, 0.0f).setWhiteAlpha(255);
                }
                default -> {
                    b.addVertex(-1.0f, 1.0f, 1.0f).setUv(0.0f, 0.0f).setWhiteAlpha(255);
                    b.addVertex(-1.0f, 1.0f, -1.0f).setUv(0.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, 1.0f, -1.0f).setUv(1.0f, 1.0f).setWhiteAlpha(255);
                    b.addVertex(1.0f, 1.0f, 1.0f).setUv(1.0f, 0.0f).setWhiteAlpha(255);
                }
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        stack.popMatrix();
        RenderSystem.restoreProjectionMatrix();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }
}
