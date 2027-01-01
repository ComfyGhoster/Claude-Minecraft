package com.comfyghoster.comfysatmosphere.post;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;

// La LUZ CINEMÁTICA: efectos de pantalla que se ponen al terminar de dibujar el mundo (antes de la mano):
// - RAYOS DE SOL: mirando hacia el sol, rayos de luz que se cuelan entre los árboles, las montañas y las nubes (shader post_rays, a un
//   cuarto de resolución: cuestan poco)
// - BLOOM: un resplandor suave alrededor de lo muy brillante (post_bloom_*: se saca lo brillante a media resolución y se va encogiendo y
//   agrandando, cada vez más borroso). Shine hace el de las fuentes de luz (antorchas, lava); este es el del cielo y lo que da el sol
// - COLOR DE CINE y VIÑETA (post_composite): un poco más de contraste y de color, luces cálidas, sombras algo frías y bordes algo oscuros
public final class CinematicLight {
    // Los shaders (los pone ComfysAtmosphere al cargar los recursos)
    public static ShaderInstance extract;
    public static ShaderInstance down;
    public static ShaderInstance up;
    public static ShaderInstance rays;
    public static ShaderInstance composite;
    public static ShaderInstance exposure;

    // La exposición automática: dos imágenes de 1 píxel (la anterior y la nueva)
    private static final TextureTarget[] EXPOSURE = new TextureTarget[2];
    private static int exposureIndex;
    private static boolean exposureFresh = true;

    // El bloom en 4 tamaños (1/2, 1/4, 1/8 y 1/16 de la pantalla), los rayos (1/4) y el resultado
    private static final TextureTarget[] BLOOM = new TextureTarget[4];
    private static TextureTarget raysTarget;
    // Los mismos, alisados (Post.smooth), y los que se leen al final
    private static TextureTarget raysSmooth;
    private static TextureTarget raysRead;
    private static TextureTarget result;
    private static TextureTarget black;

    // Para las pruebas: lo último que se calculó
    private static float lastRays;
    private static boolean lastBloom;

    // (el color de la neblina lejana, se rellena en cada fotograma)
    private static final float[] HAZE = new float[3];

    private CinematicLight() {
    }

    public static boolean ready() {
        return extract != null && down != null && up != null && rays != null && composite != null;
    }

    // Al terminar de dibujar el mundo. projection y view: las de la cámara de este fotograma
    // "Pizarras" para los valores de cada fotograma: se crean una vez y se borran y rellenan en cada uno (crearlas de nuevo en cada
    // fotograma es basura que Java tiene que limpiar)
    private static final Vector3f RAY_COLOR = new Vector3f();
    private static final float[] SUN_UV = new float[2];
    private static final float[] GRADE = new float[4];
    private static final float[] STYLE = new float[3];
    private static final Vector3f SHADOW_TINT = new Vector3f();
    private static final Vector3f LIGHT_TINT = new Vector3f();

    public static void apply(Matrix4f projection, Matrix4f view, Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        boolean bloom = Config.BLOOM.get() && Config.BLOOM_STRENGTH.get() > 0.0;
        // El brillo de las fuentes de luz (antorchas, faroles...) usa el mismo desenfoque que el bloom: si está, el bloom se hace aunque
        // el bloom de la escena esté apagado (entonces solo con el brillo)
        int glow = com.comfyghoster.comfysatmosphere.glow.Glow.texture();
        boolean chain = bloom || glow > 0;
        boolean cinematic = Config.CINEMATIC_COLOR.get() && Config.CINEMATIC_COLOR_STRENGTH.get() > 0.0;
        // (los colores se tocan con el color de cine o con un estilo visual que no sea el natural, o con los ajustes de color)
        boolean color = cinematic || ColorStyle.active();
        float vignette = Math.min(1.0f, Config.VIGNETTE.get().floatValue() + ColorStyle.extraVignette());
        float raysStrength = Config.SUN_RAYS.get() ? Config.SUN_RAYS_STRENGTH.get().floatValue() * ColorStyle.raysFactor() : 0.0f;
        // La luz de borde (en la mezcla final): su fuerza, o 0 si está apagada
        float rim = Config.RIM_LIGHT.get() ? Config.RIM_LIGHT_STRENGTH.get().floatValue() * Ambient.outline() : 0.0f;
        float autoExposure = Config.AUTO_EXPOSURE.get() && exposure != null ? Config.AUTO_EXPOSURE_STRENGTH.get().floatValue() : 0.0f;
        if (level == null || !ready() || IrisCompat.shaderPackInUse()
                || !chain && !color && vignette <= 0.0f && raysStrength <= 0.0f && rim <= 0.0f && autoExposure <= 0.0f
                        && !Config.VOLUMETRIC_LIGHT.get()) {
            exposureFresh = true;
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        int exposureTexture = autoExposure > 0.0f ? measureExposure(mc, main) : 0;
        // La luz en el aire (antes de la mezcla final, que la suma)
        int volumetricTexture = com.comfyghoster.comfysatmosphere.shadow.VolumetricLight.render(projection, view, partialTick);
        if (exposureTexture == 0) {
            exposureFresh = true;
            autoExposure = 0.0f;
        }
        int width = main.width;
        int height = main.height;
        RenderSystem.disableBlend();

        // ---- Bloom
        lastBloom = chain;
        if (chain) {
            GpuCost.begin(GpuCost.BLOOM);
            for (int i = 0; i < BLOOM.length; i++) {
                BLOOM[i] = Post.target(BLOOM[i], width >> (i + 1), height >> (i + 1), true);
            }
            RenderSystem.setShaderTexture(0, main.getColorTextureId());
            // (sin brillo, la segunda textura no se usa: se pone cualquiera válida)
            RenderSystem.setShaderTexture(1, glow > 0 ? glow : main.getColorTextureId());
            extract.safeGetUniform("TexelSize").set(1.0f / width, 1.0f / height);
            // Con el bloom de la escena apagado, de la escena no sale nada (umbral altísimo): solo el brillo
            extract.safeGetUniform("Bloom").set(bloom ? 0.9f : 1000.0f, 0.1f, 0.0f, 0.0f);
            // (el brillo de las fuentes de luz siempre con la misma fuerza en pantalla, sea cual sea la fuerza del bloom de la escena: al
            // final se multiplica por la mezcla del bloom, así que aquí se divide por ella)
            float glowMix = bloom ? Config.BLOOM_STRENGTH.get().floatValue() * ColorStyle.bloomFactor() * 0.5f : 0.5f;
            extract.safeGetUniform("Glow").set(glow > 0 ? 0.6f / Math.max(glowMix, 0.05f) : 0.0f, 0.0f, 0.0f, 0.0f);
            Post.draw(extract, BLOOM[0]);
            for (int i = 1; i < BLOOM.length; i++) {
                RenderSystem.setShaderTexture(0, BLOOM[i - 1].getColorTextureId());
                down.safeGetUniform("TexelSize").set(1.0f / BLOOM[i - 1].width, 1.0f / BLOOM[i - 1].height);
                Post.draw(down, BLOOM[i]);
            }
            // De vuelta hacia arriba, sumando cada nivel al de encima
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE);
            for (int i = BLOOM.length - 1; i > 0; i--) {
                RenderSystem.setShaderTexture(0, BLOOM[i].getColorTextureId());
                up.safeGetUniform("TexelSize").set(1.0f / BLOOM[i].width, 1.0f / BLOOM[i].height);
                Post.draw(up, BLOOM[i - 1]);
            }
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            GpuCost.end(GpuCost.BLOOM);
        }

        // ---- Rayos de sol
        Vector3f rayColor = RAY_COLOR.zero();
        float[] sunUv = SUN_UV;
        sunUv[0] = 0.0f;
        sunUv[1] = 0.0f;
        float rayAmount = raysStrength > 0.0f ? sun(level, camera, projection, view, partialTick, rayColor, sunUv) * raysStrength : 0.0f;
        lastRays = rayAmount;
        if (rayAmount > 0.001f) {
            GpuCost.begin(GpuCost.RAYS);
            raysTarget = Post.target(raysTarget, width / 4, height / 4, true);
            RenderSystem.setShaderTexture(1, main.getDepthTextureId());
            rays.safeGetUniform("SunPos").set(sunUv[0], sunUv[1]);
            rays.safeGetUniform("Rays").set(0.965f, 0.85f, 32.0f, (float) width / height);
            Post.draw(rays, raysTarget);
            raysSmooth = Post.target(raysSmooth, raysTarget.width, raysTarget.height, true);
            raysRead = Post.smooth(raysTarget, raysSmooth, main, projection, 4, false);
            GpuCost.end(GpuCost.RAYS);
        }

        // ---- Todo junto, con el color de cine y la viñeta
        GpuCost.begin(GpuCost.COMPOSITE);
        result = Post.target(result, width, height, false);
        black = Post.target(black, 1, 1, false);
        if (!chain || rayAmount <= 0.001f) {
            black.setClearColor(0.0f, 0.0f, 0.0f, 1.0f);
            black.clear(Minecraft.ON_OSX);
        }
        RenderSystem.setShaderTexture(0, main.getColorTextureId());
        RenderSystem.setShaderTexture(1, chain ? BLOOM[0].getColorTextureId() : black.getColorTextureId());
        RenderSystem.setShaderTexture(2, rayAmount > 0.001f ? raysRead.getColorTextureId() : black.getColorTextureId());
        // (la profundidad de la escena, para la luz de borde: cerca y lejos son los de la cámara de Minecraft; el radio, en píxeles, crece con la
        // resolución)
        RenderSystem.setShaderTexture(3, main.getDepthTextureId());
        // (sin exposición automática, la textura no se usa: se pone cualquiera válida)
        RenderSystem.setShaderTexture(4, exposureTexture != 0 ? exposureTexture : black.getColorTextureId());
        // (con el estilo ilustrado, el cielo claro casi no oscurece la imagen)
        boolean illustrated = ColorStyle.effective() == com.comfyghoster.comfysatmosphere.Config.VisualStyle.ILLUSTRATED;
        composite.safeGetUniform("AutoExposure").set(autoExposure, 0.3f, illustrated ? 0.92f : 0.75f, 1.5f);
        Vector3f volColor = com.comfyghoster.comfysatmosphere.shadow.VolumetricLight.color;
        RenderSystem.setShaderTexture(5, volumetricTexture != 0 ? volumetricTexture : black.getColorTextureId());
        composite.safeGetUniform("VolLight").set(volColor.x, volColor.y, volColor.z, volumetricTexture != 0 ? 1.0f : 0.0f);
        composite.safeGetUniform("Rim").set(rim, 0.05f, mc.gameRenderer.getDepthFar(), Math.max(1.5f, height / 1080.0f * 2.5f));
        composite.safeGetUniform("TexelSize").set(1.0f / width, 1.0f / height);
        float k = cinematic ? Config.CINEMATIC_COLOR_STRENGTH.get().floatValue() : 0.0f;
        float bloomStrength = Config.BLOOM_STRENGTH.get().floatValue() * ColorStyle.bloomFactor();
        // (con el bloom de la escena apagado pero con brillo de fuentes de luz: el halo con una fuerza fija)
        float bloomMix = bloom ? bloomStrength * 0.5f : chain ? 0.5f : 0.0f;
        composite.safeGetUniform("Mix").set(bloomMix, rayAmount, color ? 1.0f : 0.0f, vignette * 0.45f);
        composite.safeGetUniform("RaysColor").set(rayColor.x, rayColor.y, rayColor.z);
        // El color: el de cine de siempre (con su fuerza) + el estilo visual + los ajustes del jugador (ver ColorStyle)
        float[] grade = GRADE;
        float[] style = STYLE;
        java.util.Arrays.fill(grade, 0.0f);
        java.util.Arrays.fill(style, 0.0f);
        Vector3f shadowTint = SHADOW_TINT.zero();
        Vector3f lightTint = LIGHT_TINT.zero();
        ColorStyle.uniforms(k, grade, style, shadowTint, lightTint);
        composite.safeGetUniform("Grade").set(grade[0], grade[1], grade[2], grade[3]);
        composite.safeGetUniform("Style").set(style[0], style[1], style[2], 0.0f);
        composite.safeGetUniform("ShadowTint").set(shadowTint.x, shadowTint.y, shadowTint.z);
        composite.safeGetUniform("LightTint").set(lightTint.x, lightTint.y, lightTint.z);
        // Lo extra del estilo (turquesa): verdes, neblina lejana y curva de cine. La neblina llega casi entera a la distancia de dibujado
        float[] extra = new float[4];
        ColorStyle.extra(mc.getTimer().getGameTimeDeltaPartialTick(false), extra);
        composite.safeGetUniform("Extra").set(extra[0], extra[1], extra[2], extra[3]);
        float hazeFar = Math.max(48.0f, mc.options.getEffectiveRenderDistance() * 16.0f * 0.85f);
        ColorStyle.haze(HAZE);
        composite.safeGetUniform("Haze").set(HAZE[0], HAZE[1], HAZE[2], hazeFar);
        com.comfyghoster.comfysatmosphere.fog.FogOnScreen.send(composite, projection);
        Post.draw(composite, result);
        Post.copyToMain(result, main);
        Post.restore(main);
        GpuCost.end(GpuCost.COMPOSITE);
    }

    // Dónde está el sol (o la luna) en la pantalla (sunUv, de 0 a 1; puede caer fuera) y cuánto se le ve (0 a 1): de espaldas, bajo el
    // horizonte, con lluvia, bajo el agua o en dimensiones sin cielo, nada. color: el de sus rayos (cálido con el sol bajo)
    private static float sun(ClientLevel level, Camera camera, Matrix4f projection, Matrix4f view, float partialTick, Vector3f color,
            float[] sunUv) {
        if (!level.dimensionType().hasSkyLight() || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL
                || camera.getFluidInCamera() != FogType.NONE) {
            return 0.0f;
        }
        float angle = level.getSunAngle(partialTick);
        Vector3f dir = new Vector3f(-Mth.sin(angle), Mth.cos(angle), 0.0f);
        boolean moon = dir.y < 0.0f;
        if (moon) {
            dir.negate();
        }
        // Mirando hacia él: si queda a la espalda, nada
        Vector3f look = camera.getLookVector();
        float facing = smooth(-0.1f, 0.5f, look.dot(dir));
        float elevation = smooth(-0.02f, 0.08f, dir.y);
        float weather = 1.0f - level.getRainLevel(partialTick);
        float amount = facing * elevation * weather * (moon ? 0.3f : 1.0f);
        if (amount <= 0.0f) {
            return 0.0f;
        }
        Vector4f clip = new Matrix4f(projection).mul(view).transform(new Vector4f(dir, 0.0f));
        if (clip.w <= 1.0e-4f) {
            return 0.0f;
        }
        sunUv[0] = clip.x / clip.w * 0.5f + 0.5f;
        sunUv[1] = clip.y / clip.w * 0.5f + 0.5f;
        if (moon) {
            color.set(0.55f, 0.65f, 0.9f);
        } else {
            float warm = 1.0f - smooth(0.05f, 0.45f, dir.y);
            color.set(1.0f, Mth.lerp(warm, 0.92f, 0.62f), Mth.lerp(warm, 0.78f, 0.35f));
        }
        return amount;
    }

    // EXPOSICIÓN AUTOMÁTICA: mide el brillo medio de la imagen y lo mezcla con el anterior (en la gráfica, en una imagen de 1 píxel; dos,
    // para leer la anterior mientras se escribe la nueva). Devuelve la textura con la medida nueva
    private static int measureExposure(Minecraft mc, RenderTarget main) {
        GpuCost.begin(GpuCost.EXPOSURE);
        for (int i = 0; i < EXPOSURE.length; i++) {
            EXPOSURE[i] = Post.target(EXPOSURE[i], 1, 1, false);
        }
        TextureTarget previous = EXPOSURE[exposureIndex];
        TextureTarget next = EXPOSURE[1 - exposureIndex];
        exposureIndex = 1 - exposureIndex;
        RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0, previous.getColorTextureId());
        RenderSystem.setShaderTexture(1, main.getColorTextureId());
        // La rapidez, según lo que dura el fotograma: aclararse (salir al sol) ~1 s, oscurecerse... al revés: abrir el ojo en la
        // oscuridad cuesta más, ~3 s
        float frameSeconds = 1.0f / Math.max(20, mc.getFps());
        float toBright = 1.0f - (float) Math.exp(-3.0f * frameSeconds);
        float toDark = 1.0f - (float) Math.exp(-1.0f * frameSeconds);
        exposure.safeGetUniform("Exposure").set(toBright, exposureFresh ? 1.0f : 0.0f, toDark, 0.0f);
        Post.draw(exposure, next);
        exposureFresh = false;
        GpuCost.end(GpuCost.EXPOSURE);
        return next.getColorTextureId();
    }

    // Al salir del mundo: la exposición empieza de cero en el siguiente
    public static void resetExposure() {
        exposureFresh = true;
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    public static String stats() {
        return String.format("luz cinematica: rayos %.2f, bloom %s", lastRays, lastBloom);
    }
}
