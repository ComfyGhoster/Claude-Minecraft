package com.comfyghoster.comfysatmosphere.water;

import org.joml.Matrix4f;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.comfyghoster.comfysatmosphere.post.OpaqueDepth;
import com.comfyghoster.comfysatmosphere.post.Post;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FluidState;

// Bajo el agua (shader post_underwater): la imagen ondula, la NIEBLA DEL AGUA tapa lo lejano (también lo de fuera del agua) y los RAYOS DE
// SOL bajan en columnas desde la superficie, en la dirección real del sol. Va después de la oclusión (para que la niebla tape sus sombras) y
// antes de la luz cinemática
public final class Underwater {
    public static ShaderInstance shader;
    private static TextureTarget result;
    // El color y la distancia de la niebla del agua de Minecraft en este fotograma (se leen mientras se dibuja el mundo)
    private static final float[] FOG = { 0.05f, 0.2f, 0.5f };
    private static float fogEnd = 96.0f;

    private Underwater() {
    }

    // Durante el dibujo del mundo (después de las partículas): la niebla que Minecraft está usando bajo el agua
    public static void captureFog() {
        if (!Water.underwater()) {
            return;
        }
        float[] c = RenderSystem.getShaderFogColor();
        FOG[0] = c[0];
        FOG[1] = c[1];
        FOG[2] = c[2];
        fogEnd = RenderSystem.getShaderFogEnd();
    }

    public static void apply(Matrix4f projection) {
        if (shader == null || (!Config.UNDERWATER_WAVES.get() && !Config.UNDERWATER_RAYS.get()) || IrisCompat.shaderPackInUse() || !Water.underwater()
                || Minecraft.getInstance().level == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        GpuCost.begin(GpuCost.UNDERWATER);
        result = Post.target(result, main.width, main.height, false);
        RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0, main.getColorTextureId());
        RenderSystem.setShaderTexture(1, main.getDepthTextureId());
        // La profundidad sin la superficie del agua (si no la hay en este fotograma, la de siempre)
        int opaque = OpaqueDepth.opaqueDepth();
        RenderSystem.setShaderTexture(2, opaque != 0 ? opaque : main.getDepthTextureId());
        boolean rays = Config.UNDERWATER_RAYS.get();
        shader.safeGetUniform("Wave").set(Water.time(), Config.UNDERWATER_WAVES.get() ? 1.0f : 0.0f, (float) main.width / main.height, rays ? 1.0f : 0.0f);
        shader.safeGetUniform("Proj").set(1.0f / projection.m00(), 1.0f / projection.m11(), projection.m22(), projection.m32());
        // La niebla: a "Fog.w" bloques ya tapa casi dos tercios; a 1,5 veces esa distancia, casi todo (entre 12 y 44 bloques, según la
        // niebla del agua de Minecraft, que se abre poco a poco al pasar tiempo bajo el agua)
        float fogDistance = Mth.clamp(fogEnd * 0.4f, 12.0f, 44.0f);
        shader.safeGetUniform("Fog").set(FOG[0], FOG[1], FOG[2], fogDistance);
        // La cámara (para saber hacia dónde mira cada píxel)
        Camera camera = mc.gameRenderer.getMainCamera();
        org.joml.Vector3f look = camera.getLookVector();
        org.joml.Vector3f left = camera.getLeftVector();
        org.joml.Vector3f up = camera.getUpVector();
        shader.safeGetUniform("CamFwd").set(look.x(), look.y(), look.z(), 0.0f);
        shader.safeGetUniform("CamRight").set(-left.x(), -left.y(), -left.z(), 0.0f);
        shader.safeGetUniform("CamUp").set(up.x(), up.y(), up.z(), 0.0f);
        var cam = camera.getPosition();
        shader.safeGetUniform("CamPos").set((float) Mth.positiveModulo(cam.x, 1024.0), (float) cam.y,
                (float) Mth.positiveModulo(cam.z, 1024.0), surfaceAbove(mc, camera));
        if (rays) {
            // La luz: el sol de día, la luna (más débil) de noche
            float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
            float angle = mc.level.getSunAngle(partial);
            float sx = -Mth.sin(angle);
            float sy = Mth.cos(angle);
            float power = 1.0f;
            if (sy < 0.0f) {
                sx = -sx;
                sy = -sy;
                power = 0.3f;
            }
            // (con la luz cerca del horizonte, los rayos se apagan)
            power *= Math.min(1.0f, sy * 3.0f);
            // Al entrar en el agua la luz se dobla hacia abajo (refracción, índice 1,33): bajo el agua el sol se ve más alto
            float bent = sx / 1.33f;
            float bentY = (float) Math.sqrt(Math.max(0.0f, 1.0f - bent * bent));
            // Su fuerza baja bajo techo (luz del cielo en la cámara; el agua ya quita 1 nivel por bloque, por eso se refuerza: la
            // pérdida con la profundidad la hace el shader) y con la lluvia
            float sky = mc.level.getBrightness(LightLayer.SKY, camera.getBlockPosition()) / 15.0f;
            power *= Mth.clamp(sky * 1.6f, 0.0f, 1.0f) * (1.0f - mc.level.getRainLevel(partial) * 0.6f);
            shader.safeGetUniform("Light").set(bent, bentY, 0.0f, power);
        }
        Post.draw(shader, result);
        Post.copyToMain(result, main);
        Post.restore(main);
        GpuCost.end(GpuCost.UNDERWATER);
    }

    // Cuántos bloques hay desde la cámara hasta la superficie del agua (se sube por la columna de agua, como mucho 64)
    private static float surfaceAbove(Minecraft mc, Camera camera) {
        var cam = camera.getPosition();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(cam.x), Mth.floor(cam.y), Mth.floor(cam.z));
        for (int i = 0; i < 64; i++) {
            FluidState fluid = mc.level.getFluidState(pos);
            if (!fluid.is(FluidTags.WATER)) {
                return (float) Math.max(0.0, pos.getY() - cam.y);
            }
            pos.move(0, 1, 0);
        }
        return 64.0f;
    }
}
