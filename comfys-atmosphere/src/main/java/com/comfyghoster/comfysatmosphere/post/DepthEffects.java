package com.comfyghoster.comfysatmosphere.post;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;

// Los efectos que usan la PROFUNDIDAD de la escena (lo lejos que está cada píxel):
// - scene(): oclusión ambiental, rebote de color y sombras de contacto (post_depth_ao y post_depth). Va ANTES de la luz
//   cinemática, para que el bloom y el color de cine se apliquen encima
// - focus(): el desenfoque de profundidad (post_focus mide la distancia al centro, post_dof difumina). Va DESPUÉS de la luz cinemática
public final class DepthEffects {
    public static ShaderInstance depth;
    // La oclusión, el rebote de color y las sombras de contacto, a MEDIA RESOLUCIÓN (post_depth_ao): antes iban dentro de "depth" a
    // resolución completa y costaban 11-16 ms de gráfica en la 780M; así, la cuarta parte. "depth" luego las amplía
    public static ShaderInstance depthAo;
    private static TextureTarget aoHalf;
    // La misma, alisada (Post.smooth), y la que se lee al final (una de las dos)
    private static TextureTarget aoSmooth;
    private static TextureTarget aoRead;
    public static ShaderInstance focusShader;
    public static ShaderInstance dof;

    private static TextureTarget result;
    // El enfoque se guarda en una imagen de 1 píxel; dos, para leer la anterior mientras se escribe la nueva
    private static final TextureTarget[] FOCUS = new TextureTarget[2];
    private static int focusIndex;
    private static boolean focusFresh = true;
    private static final Vector3f SUN = new Vector3f();

    private DepthEffects() {
    }

    // Al salir del mundo: el enfoque empieza de cero en el siguiente
    public static void reset() {
        focusFresh = true;
        AutoFocus.reset();
        CinematicLight.resetExposure();
    }

    private static boolean allowed() {
        return Minecraft.getInstance().level != null && !IrisCompat.shaderPackInUse();
    }

    // Los valores que necesitan todos, sacados de la propia matriz de la cámara: 1/P00, 1/P11, P22 y P32 (con P22 y P32 la profundidad se
    // convierte en distancia real, aunque otro mod cambie los planos cercano y lejano)
    private static void setProj(ShaderInstance shader, Matrix4f projection) {
        shader.safeGetUniform("Proj").set(1.0f / projection.m00(), 1.0f / projection.m11(), projection.m22(), projection.m32());
    }

    // En tercera persona, el centro de la pantalla apunta POR DETRÁS del personaje: se enfoca al propio jugador (su distancia a la cámara).
    // 0 = primera persona (se enfoca lo que hay en el centro)
    private static float playerFocus(Minecraft mc) {
        if (mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() == null) {
            return 0.0f;
        }
        net.minecraft.world.phys.Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        net.minecraft.world.entity.Entity e = mc.getCameraEntity();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        net.minecraft.world.phys.Vec3 body = e.getPosition(partial).add(0.0, e.getBbHeight() * 0.6, 0.0);
        return (float) Math.max(0.3, cam.distanceTo(body));
    }

    public static void scene(Matrix4f projection, Matrix4f view, float partialTick) {
        float ao = Config.AMBIENT_OCCLUSION.get() ? Config.AMBIENT_OCCLUSION_STRENGTH.get().floatValue() : 0.0f;
        float bounce = Config.AMBIENT_OCCLUSION.get() ? Config.COLOR_BOUNCE.get().floatValue() : 0.0f;
        float contact = Config.CONTACT_SHADOWS.get() ? Config.CONTACT_SHADOWS_STRENGTH.get().floatValue() : 0.0f;
        if (depth == null || depthAo == null || !allowed() || ao <= 0.0f && bounce <= 0.0f && contact <= 0.0f) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        // (bajo el agua, sin contar las burbujas ni las gotas: cada una ponía a su alrededor una sombra de rincón, y se veían recuadros negros)
        int opaque = com.comfyghoster.comfysatmosphere.water.Water.underwater() ? com.comfyghoster.comfysatmosphere.post.OpaqueDepth.opaqueDepth() : 0;
        int seen = opaque != 0 ? opaque : main.getDepthTextureId();
        GpuCost.begin(GpuCost.DEPTH);
        RenderSystem.disableBlend();
        float sunlight = sunInView(mc.level, view, partialTick, SUN);
        // 1) La parte cara, a media resolución
        aoHalf = Post.target(aoHalf, (main.width + 1) / 2, (main.height + 1) / 2, false);
        RenderSystem.setShaderTexture(0, main.getColorTextureId());
        RenderSystem.setShaderTexture(1, seen);
        depthAo.safeGetUniform("TexelSize").set(1.0f / main.width, 1.0f / main.height);
        setProj(depthAo, projection);
        depthAo.safeGetUniform("Fx").set(ao, contact, bounce, com.comfyghoster.comfysatmosphere.Culling.on() ? 1.0f : 0.0f);
        depthAo.safeGetUniform("SunView").set(SUN.x, SUN.y, SUN.z, sunlight);
        com.comfyghoster.comfysatmosphere.fog.FogOnScreen.send(depthAo, projection);
        Post.draw(depthAo, aoHalf);
        aoSmooth = Post.target(aoSmooth, aoHalf.width, aoHalf.height, false);
        aoRead = Post.smooth(aoHalf, aoSmooth, main, projection, 2, true);
        // 2) A resolución completa: se amplía lo de arriba, respetando los bordes
        result = Post.target(result, main.width, main.height, false);
        RenderSystem.setShaderTexture(0, main.getColorTextureId());
        RenderSystem.setShaderTexture(1, seen);
        RenderSystem.setShaderTexture(2, aoRead.getColorTextureId());
        depth.safeGetUniform("TexelSize").set(1.0f / main.width, 1.0f / main.height);
        setProj(depth, projection);
        depth.safeGetUniform("Fx").set(ao, contact, bounce, 1.0f);
        Post.draw(depth, result);
        Post.copyToMain(result, main);
        Post.restore(main);
        GpuCost.end(GpuCost.DEPTH);
    }

    public static void focus(Matrix4f projection) {
        if (!Config.DEPTH_OF_FIELD.get() || focusShader == null || dof == null || !allowed()) {
            focusFresh = true;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        GpuCost.begin(GpuCost.DOF);
        RenderSystem.disableBlend();
        for (int i = 0; i < FOCUS.length; i++) {
            FOCUS[i] = Post.target(FOCUS[i], 1, 1, false);
        }
        TextureTarget previous = FOCUS[focusIndex];
        TextureTarget next = FOCUS[1 - focusIndex];
        focusIndex = 1 - focusIndex;
        // 1) El enfoque: se acerca poco a poco a la distancia del centro (más rápido con más FPS no: se ajusta al tiempo del fotograma)
        RenderSystem.setShaderTexture(0, previous.getColorTextureId());
        RenderSystem.setShaderTexture(1, main.getDepthTextureId());
        setProj(focusShader, projection);
        float frameSeconds = 1.0f / Math.max(20, mc.getFps());
        float rate = 1.0f - (float) Math.exp(-5.0f * frameSeconds);
        focusShader.safeGetUniform("Focus").set(rate, focusFresh ? 1.0f : 0.0f, playerFocus(mc), 0.0f);
        Post.draw(focusShader, next);
        focusFresh = false;
        // 2) El desenfoque
        result = Post.target(result, main.width, main.height, false);
        RenderSystem.setShaderTexture(0, main.getColorTextureId());
        RenderSystem.setShaderTexture(1, main.getDepthTextureId());
        RenderSystem.setShaderTexture(2, next.getColorTextureId());
        dof.safeGetUniform("TexelSize").set(1.0f / main.width, 1.0f / main.height);
        setProj(dof, projection);
        float blur = Config.DEPTH_OF_FIELD_BLUR.get() * Math.max(1.0f, main.height / 1080.0f);
        // Enfoque automático (rayos en el CPU, en dioptrías: 1 / distancia, 0 = infinito) o el clásico (la imagen de 1 píxel)
        boolean auto = Config.DEPTH_OF_FIELD_AUTO.get();
        float diopters = auto ? AutoFocus.update(mc) : 0.0f;
        dof.safeGetUniform("Dof").set(Config.DEPTH_OF_FIELD_STRENGTH.get().floatValue(), blur, auto ? 1.0f : 0.0f, diopters);
        // (tercera persona: la distancia al jugador, para que siga nítido; 0 en primera persona) y el ancho / alto de la pantalla
        // (z: patada en primera persona (Comfy's First Person): la pierna cercana se queda nítida)
        dof.safeGetUniform("Extra").set(playerFocus(mc), (float) main.width / main.height, FirstPersonKick.update(), 0.0f);
        Post.draw(dof, result);
        Post.copyToMain(result, main);
        Post.restore(main);
        GpuCost.end(GpuCost.DOF);
    }

    // Hacia dónde está el sol, visto desde la cámara (out), y cuánta luz de sol hay: 0 de noche, con lluvia o sin cielo
    private static float sunInView(ClientLevel level, Matrix4f view, float partialTick, Vector3f out) {
        out.set(0.0f, 1.0f, 0.0f);
        if (!level.dimensionType().hasSkyLight() || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL) {
            return 0.0f;
        }
        float angle = level.getSunAngle(partialTick);
        out.set(-Mth.sin(angle), Mth.cos(angle), 0.0f);
        float elevation = Mth.clamp((out.y - 0.02f) / 0.15f, 0.0f, 1.0f);
        view.transformDirection(out).normalize();
        return elevation * (1.0f - level.getRainLevel(partialTick));
    }
}
