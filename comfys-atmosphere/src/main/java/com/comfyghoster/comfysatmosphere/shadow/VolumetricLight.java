package com.comfyghoster.comfysatmosphere.shadow;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.post.Post;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;

// LA LUZ VOLUMÉTRICA: haces de luz en el aire (entre los árboles, por las ventanas, detrás de las montañas). Usa el MAPA DE SOMBRAS: para
// cada píxel se recorre el aire hasta lo que se ve y se cuenta cuánto de ese aire recibe sol (shader post_volumetric). Se dibuja a menor
// resolución (un cuarto en Alto, la mitad en Máximo) y la mezcla final (post_composite) lo suma con el color del sol
public final class VolumetricLight {
    public static ShaderInstance shader;

    private static TextureTarget target;
    private static TextureTarget smooth;
    private static final Matrix4f INV_VIEW = new Matrix4f();
    // El color y la fuerza de este fotograma (los lee la mezcla final)
    public static final Vector3f color = new Vector3f();

    private VolumetricLight() {
    }

    // Dibuja la luz en el aire y devuelve su textura (0 = nada este fotograma: apagada, sin sombras, de noche, bajo el agua...)
    public static int render(Matrix4f projection, Matrix4f view, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        color.zero();
        if (shader == null || level == null || !Config.VOLUMETRIC_LIGHT.get() || !ShadowMap.ready || Sun.strength <= 0.001f
                || mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE) {
            return 0;
        }
        // La fuerza: con el sol alto y despejado, la de la opción; con lluvia, menos; con la luna, mucho menos
        float elevation = Mth.clamp(Sun.dir.y / 0.15f, 0.0f, 1.0f);
        float weather = 1.0f - 0.6f * level.getRainLevel(partialTick);
        float strength = Config.VOLUMETRIC_LIGHT_STRENGTH.get().floatValue() * elevation * weather * (Sun.moon ? 0.25f : 1.0f);
        if (strength <= 0.001f) {
            return 0;
        }
        // El color: cálido y anaranjado con el sol bajo, casi blanco a mediodía; azulado con la luna
        if (Sun.moon) {
            color.set(0.55f, 0.65f, 0.9f);
        } else {
            float warm = 1.0f - Mth.clamp((Sun.dir.y - 0.05f) / 0.45f, 0.0f, 1.0f);
            color.set(1.0f, Mth.lerp(warm, 0.93f, 0.66f), Mth.lerp(warm, 0.8f, 0.4f));
        }
        color.mul(strength);

        RenderTarget main = mc.getMainRenderTarget();
        int steps = Config.VOLUMETRIC_STEPS.get();
        // Con muchos pasos (Máximo) también más resolución
        int divisor = steps >= 20 ? 2 : 4;
        GpuCost.begin(GpuCost.VOLUMETRIC);
        target = Post.target(target, main.width / divisor, main.height / divisor, true);
        RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0, main.getDepthTextureId());
        RenderSystem.setShaderTexture(1, ShadowMap.texture());
        shader.safeGetUniform("Proj").set(1.0f / projection.m00(), 1.0f / projection.m11(), projection.m22(), projection.m32());
        INV_VIEW.set(view).invert();
        shader.safeGetUniform("InvView").set(INV_VIEW);
        shader.safeGetUniform("ShadowMatrix").set(ShadowMap.matrix);
        shader.safeGetUniform("ShadowOffset").set((float) (ShadowMap.cameraX - ShadowMap.originX),
                (float) (ShadowMap.cameraY - ShadowMap.originY), (float) (ShadowMap.cameraZ - ShadowMap.originZ));
        shader.safeGetUniform("LightDir").set(ShadowMap.drawnDir.x, ShadowMap.drawnDir.y, ShadowMap.drawnDir.z);
        float reach = Math.min(ShadowMap.radius * 1.5f, 128.0f);
        shader.safeGetUniform("Vol").set((float) steps, reach, 0.06f / (2.0f * ShadowMap.DEPTH), ShadowMap.radius);
        shader.safeGetUniform("Pixels").set((float) divisor);
        Post.draw(shader, target);
        smooth = Post.target(smooth, target.width, target.height, true);
        TextureTarget read = Post.smooth(target, smooth, main, projection, divisor, true);
        Post.restore(main);
        GpuCost.end(GpuCost.VOLUMETRIC);
        return read.getColorTextureId();
    }
}
