package com.comfyghoster.comfysatmosphere.water;

import java.nio.FloatBuffer;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GlHelp;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.comfyghoster.comfysatmosphere.shadow.SodiumPatch;
import com.comfyghoster.comfysatmosphere.wind.Wind;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;

import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

// Los efectos del AGUA en el shader del terreno de Sodium (el código está en shaders/sodium/water.glsl):
// - En la superficie, vista desde fuera: espuma en las orillas, agua más clara donde cubre poco y las cáusticas del fondo
// - Con la cámara bajo el agua: cáusticas sobre todo lo que se ve
// Para saber cuánta agua hay entre la superficie y el fondo hace falta la "profundidad" de lo que hay detrás (a qué distancia de la
// cámara está cada píxel). Minecraft dibuja el agua DESPUÉS de los bloques sólidos y las entidades: justo antes se copia esa
// profundidad a una imagen propia (copySceneDepth), y el shader del agua la compara con la suya. Donde casi coinciden, es la orilla
public final class Water {
    // La unidad de textura de la copia de la profundidad (las sombras usan la 5 y la 6)
    private static final int UNIT = 7;
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");
    private static final Matrix4f INVERSE_PROJECTION = new Matrix4f();
    // De un punto respecto a la cámara a la pantalla (con el giro de la cámara): para buscar la orilla alrededor de cada punto del agua
    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();

    private static TextureTarget depthCopy;
    // ¿Se ha copiado la profundidad en ESTE fotograma? (si no, la espuma queda apagada: compararía con lo de otro momento)
    private static boolean depthReady;

    private Water() {
    }

    // ¿Hace falta la copia de la profundidad?
    private static boolean surfaceEffects() {
        return Config.SHORE_FOAM.get() && Config.SHORE_FOAM_STRENGTH.get() > 0.0 || Config.SHALLOW_WATER.get()
                || Config.CAUSTICS.get() && Config.CAUSTICS_STRENGTH.get() > 0.0 || wavesOn() || reflectionsOn();
    }

    private static boolean wavesOn() {
        return Config.SURFACE_WAVES.get() && Config.SURFACE_WAVES_STRENGTH.get() > 0.0;
    }

    // Al empezar cada fotograma
    public static void beginFrame() {
        depthReady = false;
        colorReady = false;
    }

    // ¿Se ha copiado también el color en ESTE fotograma? (para los reflejos)
    private static boolean colorReady;
    // La unidad de textura de la copia del color (la 8 la usa Shine)
    private static final int COLOR_UNIT = 10;

    private static boolean reflectionsOn() {
        return Config.WATER_REFLECTIONS.get() && Config.WATER_REFLECTIONS_STRENGTH.get() > 0.0;
    }

    // Justo antes de dibujar el agua (después de los bloques sólidos, las entidades y los cofres)
    public static void copySceneDepth(Matrix4f projection, Matrix4f modelView) {
        if (!SodiumPatch.ready() || IrisCompat.shaderPackInUse() || !surfaceEffects() || underwater()) {
            return;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (depthCopy == null) {
            depthCopy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (depthCopy.width != main.width || depthCopy.height != main.height) {
            depthCopy.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        // Para copiar la profundidad, las dos imágenes tienen que guardarla igual (con o sin "stencil", que algunos mods activan)
        if (main.isStencilEnabled() && !depthCopy.isStencilEnabled()) {
            depthCopy.enableStencil();
        }
        // Se deja todo como estaba (otros mods pueden estar dibujando en otra imagen)
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        depthCopy.copyDepthFrom(main);
        // Para los reflejos, también el COLOR de lo que hay dibujado (el mundo sin el agua): de ahí sale lo que se refleja
        if (reflectionsOn()) {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, depthCopy.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, depthCopy.width, depthCopy.height, GL11.GL_COLOR_BUFFER_BIT,
                    GL11.GL_NEAREST);
            colorReady = true;
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        INVERSE_PROJECTION.set(projection).invert();
        VIEW_PROJECTION.set(projection).mul(modelView);
        depthReady = true;
    }

    // Se pregunta varias veces por fotograma (una por cada shader del terreno), y preguntárselo a Minecraft crea posiciones nuevas cada
    // vez: se responde una vez por fotograma. (La cámara recibe una posición nueva, un objeto Vec3 nuevo, en cada fotograma: si es la
    // misma de la última vez, la respuesta también)
    private static Vec3 askedAt;
    private static boolean wasUnderwater;

    public static boolean underwater() {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized()) {
            return false;
        }
        Vec3 at = camera.getPosition();
        if (at != askedAt) {
            askedAt = at;
            wasUnderwater = camera.getFluidInCamera() == FogType.WATER;
        }
        return wasUnderwater;
    }

    // Segundos (da la vuelta cada hora, para que no pierda precisión)
    public static float time() {
        return com.comfyghoster.comfysatmosphere.GameClock.millis() % 3_600_000L / 1000.0f;
    }

    // Con el programa del terreno ya en uso (lo llama SodiumPatch para cada uno de sus shaders)
    public static void upload(int program) {
        int water = GlHelp.location(program, "ca_Water");
        if (program == 0 || water < 0) {
            return;
        }
        // El sampler, siempre en su propia unidad (ver ShadowUniforms)
        GL20.glUniform1i(GlHelp.location(program, "ca_SceneDepth"), UNIT);
        Minecraft mc = Minecraft.getInstance();
        boolean under = underwater();
        boolean surface = depthReady && !under && !IrisCompat.shaderPackInUse();
        float foam = surface && Config.SHORE_FOAM.get() ? Config.SHORE_FOAM_STRENGTH.get().floatValue() : 0.0f;
        float shallow = surface && Config.SHALLOW_WATER.get() ? 1.0f : 0.0f;
        // (Las cáusticas del fondo necesitan la profundidad; las de bajo el agua, no)
        float caustics = (surface || under) && Config.CAUSTICS.get() ? Config.CAUSTICS_STRENGTH.get().floatValue() : 0.0f;
        GL20.glUniform4f(water, foam, time(), shallow, caustics);
        uploadWaves(program, under);

        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        GL20.glUniform4f(GlHelp.location(program, "ca_WaterCam"), (float) Mth.positiveModulo(camera.x, 1024.0), (float) camera.y,
                (float) Mth.positiveModulo(camera.z, 1024.0), under ? 1.0f : 0.0f);
        // Dónde están las texturas del agua en el atlas de los bloques: así el shader sabe qué píxeles son agua
        sprite(GlHelp.location(program, "ca_WaterStill"), STILL);
        sprite(GlHelp.location(program, "ca_WaterFlow"), FLOW);

        if (surface) {
            int active = GlStateManager._getActiveTexture();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
            GlStateManager._bindTexture(depthCopy.getDepthTextureId());
            GlStateManager._activeTexture(active);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                FloatBuffer matrix = stack.mallocFloat(16);
                INVERSE_PROJECTION.get(matrix);
                GL20.glUniformMatrix4fv(GlHelp.location(program, "ca_InvProj"), false, matrix);
                VIEW_PROJECTION.get(matrix);
                GL20.glUniformMatrix4fv(GlHelp.location(program, "ca_ViewProj"), false, matrix);
            }
            GL20.glUniform2f(GlHelp.location(program, "ca_ScreenSize"), 1.0f / depthCopy.width, 1.0f / depthCopy.height);
        }
    }

    // ---- Las olas: siguen al viento de Comfy's Atmosphere (dirección y fuerza: más con lluvia, tormenta y vendaval) ----
    private static Vec3 rainAskedAt;
    private static float rainHere;

    private static void uploadWaves(int program, boolean under) {
        int waves = GlHelp.location(program, "ca_Waves");
        int info = GlHelp.location(program, "ca_WavesInfo");
        if (waves < 0 && info < 0) {
            return;
        }
        WaterWaves.sampler(program);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || IrisCompat.shaderPackInUse()) {
            GL20.glUniform4f(waves, 0.0f, 0.0f, 1.0f, 0.0f);
            GL20.glUniform4f(info, 0.0f, 0.0f, 0.0f, time());
            GL20.glUniform4f(GlHelp.location(program, "ca_SwellInfo"), 0.0f, 0.0f, 0.0f, 0.0f);
            GL20.glUniform4f(GlHelp.location(program, "ca_ShoreAt"), 0.0f, 0.0f, 0.0f, 0.0f);
            Swell.off();
            return;
        }
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 dir = Wind.direction(mc.level, partial);
        float wind = Wind.baseStrength(mc.level, partial);
        float strength = !under && wavesOn() ? Config.SURFACE_WAVES_STRENGTH.get().floatValue() : 0.0f;
        // (lo que han avanzado, hacia dónde van y qué agua es cada una)
        WaterWaves.upload(program, mc, dir, wind, strength, mc.gameRenderer.getMainCamera().getPosition());
        // Los dos estilos se PINTAN igual, en la rejilla de 16 píxeles por bloque: es como el usuario vio el agua lisa y la quiso para el Realista (2027-01-02).
        // Lo que cambia es la forma: en Pixel, bloques (blocks); en Realista, una superficie lisa
        float pixel = 1.0f;
        float blocks = Swell.pixel() ? 1.0f : 0.0f;
        // La marejada: con calma el agua está lisa; con tormenta sube hasta ~9 centésimos de bloque (el agua quieta llega a 0,89 del bloque: así
        // nunca sobresale por encima de la orilla)
        float rough = Mth.clamp((wind - 0.25f) / 1.0f, 0.0f, 1.0f);
        float swell = Config.WATER_SWELL.get() ? 0.004f + 0.086f * rough : 0.0f;
        GL20.glUniform4f(info, rain(mc, partial), swell, depthReady && !under ? 1.0f : 0.0f, time());

        // Los reflejos
        int refl = GlHelp.location(program, "ca_Refl");
        // (el sampler, siempre en su unidad: ver ShadowUniforms)
        GL20.glUniform1i(GlHelp.location(program, "ca_SceneColor"), COLOR_UNIT);
        boolean reflect = colorReady && depthReady && !under && reflectionsOn();
        GL20.glUniform4f(refl, reflect ? Config.WATER_REFLECTIONS_STRENGTH.get().floatValue() : 0.0f,
                Config.WATER_REFLECTION_STEPS.get(), pixel, com.comfyghoster.comfysatmosphere.Culling.on() ? 1.0f : 0.0f);
        if (reflect) {
            int active = GlStateManager._getActiveTexture();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + COLOR_UNIT);
            GlStateManager._bindTexture(depthCopy.getColorTextureId());
            GlStateManager._activeTexture(active);
            // El cielo hacia arriba y el horizonte (el color de la niebla del cielo), para lo que no choca con nada
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            Vec3 sky = mc.level.getSkyColor(cam, partial);
            float[] fog = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
            GL20.glUniform4f(GlHelp.location(program, "ca_ReflSky"), (float) sky.x, (float) sky.y, (float) sky.z, 1.0f);
            GL20.glUniform4f(GlHelp.location(program, "ca_ReflFog"), fog[0], fog[1], fog[2], 1.0f);
        }
        // El tamaño del atlas de los bloques (para reconocer los vértices del agua en el vertex shader)
        TextureAtlasSprite still = mc.getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(STILL);
        float atlasW = still.contents().width() / Math.max(still.getU1() - still.getU0(), 1.0e-6f);
        float atlasH = still.contents().height() / Math.max(still.getV1() - still.getV0(), 1.0e-6f);
        GL20.glUniform4f(GlHelp.location(program, "ca_WavesAtlas"), 1.0f / atlasW, 1.0f / atlasH, blocks, 0.0f);
    }

    // ¿Llueve donde está la cámara? (en el desierto o en la nieve no salen anillos de lluvia). Una vez por fotograma
    private static float rain(Minecraft mc, float partial) {
        Vec3 at = mc.gameRenderer.getMainCamera().getPosition();
        if (at != rainAskedAt) {
            rainAskedAt = at;
            float level = mc.level.getRainLevel(partial);
            rainHere = 0.0f;
            if (level > 0.0f) {
                BlockPos pos = BlockPos.containing(at);
                if (mc.level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN) {
                    rainHere = level;
                }
            }
        }
        return rainHere;
    }

    private static void sprite(int location, ResourceLocation name) {
        if (location < 0) {
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(name);
        GL20.glUniform4f(location, sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
    }
}
