package com.comfyghoster.comfysatmosphere.water;

import org.joml.Matrix4f;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;

// EL OLEAJE EN ESTILO PIXEL va en bloques de agua: cada cuadro sube y baja entero (water_vertex.glsl), y aquí se dibujan las caras de los lados entre cuadro y
// cuadro. Un trozo de malla de 32x32 cuadros que se prepara una sola vez y se repite alrededor de la cámara, solo donde se mira: las alturas las calcula la tarjeta
// gráfica (swell_sides.vsh)
public final class SwellSides {
    // Hasta dónde llega el oleaje (a partir de ahí, mar plano)
    static final int REACH = 96;
    private static final int TILE = 32;
    // Lo que puede subir o bajar una ola, para saber si un trozo se ve
    private static final double TALL = 3.5;
    public static ShaderInstance shader;
    private static VertexBuffer mesh;

    private SwellSides() {
    }

    public static void render(Matrix4f modelView, Matrix4f projection, Camera camera, Frustum frustum, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (shader == null || mc.level == null || !Swell.blocks() || IrisCompat.shaderPackInUse()) {
            return;
        }
        if (mesh == null) {
            mesh = build();
        }
        var cam = camera.getPosition();
        TextureAtlasSprite water = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        float day = 0.22f + 0.78f * Mth.clamp((mc.level.getSkyDarken(partial) - 0.2f) / 0.8f, 0.0f, 1.0f);
        double sea = mc.level.getSeaLevel();
        shader.safeGetUniform("Sprite").set(water.getU0(), water.getV0(), water.getU1(), water.getV1());
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        mesh.bind();
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, mc.getWindow());
        shader.apply();
        Swell.send(shader.getId());
        for (int i = -REACH; i < REACH; i += TILE) {
            for (int j = -REACH; j < REACH; j += TILE) {
                double x = Mth.floor(cam.x) + i;
                double z = Mth.floor(cam.z) + j;
                // (las esquinas quedan más allá del oleaje)
                double nx = Math.max(0.0, Math.max(x - cam.x, cam.x - x - TILE));
                double nz = Math.max(0.0, Math.max(z - cam.z, cam.z - z - TILE));
                if (nx * nx + nz * nz > REACH * REACH || !frustum.isVisible(new AABB(x, sea - TALL, z, x + TILE + 1, sea + TALL, z + TILE + 1))) {
                    continue;
                }
                var grid = shader.safeGetUniform("Grid");
                grid.set((float) (x - cam.x), (float) (z - cam.z), day, 0.0f);
                if (grid instanceof com.mojang.blaze3d.shaders.Uniform uniform) {
                    uniform.upload();
                }
                mesh.draw();
            }
        }
        shader.clear();
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static VertexBuffer build() {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        int wide = TILE;
        for (int z = 0; z < wide; z++) {
            for (int x = 0; x < wide; x++) {
                for (int side = 0; side < 2; side++) {
                    buffer.addVertex(x, 1.0f, z).setUv(0.0f, side);
                    buffer.addVertex(x, 0.0f, z).setUv(0.0f, side);
                    buffer.addVertex(x, 0.0f, z).setUv(1.0f, side);
                    buffer.addVertex(x, 1.0f, z).setUv(1.0f, side);
                }
            }
        }
        VertexBuffer made = new VertexBuffer(VertexBuffer.Usage.STATIC);
        made.bind();
        made.upload(buffer.buildOrThrow());
        VertexBuffer.unbind();
        return made;
    }
}
