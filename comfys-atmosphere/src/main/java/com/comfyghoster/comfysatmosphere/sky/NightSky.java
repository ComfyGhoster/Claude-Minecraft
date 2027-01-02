package com.comfyghoster.comfysatmosphere.sky;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;

// EL CIELO NOCTURNO: la Vía Láctea, las nebulosas, miles de estrellas que titilan y alguna galaxia lejana, en lugar de las estrellas de
// Minecraft (LevelRendererSkyMixin cambia SOLO ese dibujo: el sol, la luna y el color del cielo siguen igual).
//
//  - Al entrar en un mundo, un hilo aparte calcula una vez la imagen del cielo (SkyField). Mientras tanto se ven las estrellas normales.
//  - Se dibuja con la rotación que Minecraft ya usa para las estrellas, así que sale y se pone con la noche. Se suma a la luz del cielo
//    (como las estrellas de Minecraft): de día no se ve; al anochecer aparece poco a poco; con lluvia o luna llena se ve menos.
//  - Cuesta muy poco: un cubo con la imagen y unos miles de puntitos, nada se calcula en cada fotograma
public final class NightSky {
    public static ShaderInstance skyShader;
    public static ShaderInstance starShader;

    private static final float RADIUS = 100.0f;
    private static final long SEED = 0xC0FF5L;

    private static boolean started;
    private static volatile NativeImage pending;
    private static volatile float[] pendingStars;
    private static int texture = -1;
    private static VertexBuffer cube;
    private static VertexBuffer stars;
    private static float[] starData;
    private static int builtStarCount = -1;
    private static final float[] starTint = { 1.0f, 1.0f, 1.0f };

    private NightSky() {
    }

    // Cada tick: con un mundo abierto, si aún no está, se empieza a calcular el cielo (en su hilo, con la prioridad más baja)
    public static void tick() {
        if (started || !Config.NIGHT_SKY.get() || Minecraft.getInstance().level == null) {
            return;
        }
        started = true;
        int count = Config.NIGHT_SKY_STARS.get();
        Thread thread = new Thread(() -> {
            long start = Util.getMillis();
            NativeImage image = new NativeImage(SkyField.WIDTH, SkyField.HEIGHT, false);
            SkyField.paint(image);
            pendingStars = SkyField.stars(count, SEED);
            pending = image;
            ComfysAtmosphere.LOGGER.debug("Comfy's Atmosphere: night sky computed in {} ms", Util.getMillis() - start);
        }, "Comfy's Atmosphere - night sky");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    public static boolean ready() {
        return texture > 0;
    }

    // Lo llama LevelRendererSkyMixin en lugar de dibujar las estrellas de Minecraft. true = dibujado (las de Minecraft no se dibujan)
    public static boolean render(Matrix4f modelView, Matrix4f projection) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !Config.NIGHT_SKY.get() || skyShader == null || starShader == null || IrisCompat.shaderPackInUse()) {
            return false;
        }
        uploadPending();
        if (texture <= 0) {
            return false;
        }
        ensureMeshes();
        // Minecraft ya ha puesto en el "color del shader" cuánto se ven las estrellas (0 de día, 0,5 de noche, menos con lluvia)
        float visible = Math.min(1.0f, RenderSystem.getShaderColor()[3] * 2.0f);
        if (visible <= 0.001f || !com.comfyghoster.comfysatmosphere.Culling.skyVisible()) {
            return true;
        }
        // Hacia dónde queda "arriba" en las coordenadas del cielo (que giran con la hora): para apagarlo por debajo del horizonte
        double angle = level.getTimeOfDay(mc.getTimer().getGameTimeDeltaPartialTick(false)) * Math.PI * 2.0;
        float upY = (float) Math.cos(angle);
        float upZ = (float) -Math.sin(angle);
        float brightness = Config.NIGHT_SKY_BRIGHTNESS.get().floatValue();
        // Con luna llena el cielo se ve algo más apagado (como en la realidad)
        float moon = 1.0f - 0.4f * level.getMoonBrightness();
        float time = (Util.getMillis() % 3_600_000L) / 1000.0f;
        // Luna de sangre: estrellas más tenues y rojizas
        float blood = LunarEvents.bloodMoonAmount(level, mc.getTimer().getGameTimeDeltaPartialTick(false));
        brightness *= 1.0f - 0.45f * blood;
        starTint[0] = 1.0f;
        starTint[1] = 1.0f - 0.5f * blood;
        starTint[2] = 1.0f - 0.55f * blood;
        // Luna zombie: estrellas tenues y algo verdosas
        float zombie = LunarEvents.zombieMoonAmount(level, mc.getTimer().getGameTimeDeltaPartialTick(false));
        if (zombie > 0.001f) {
            brightness *= 1.0f - 0.5f * zombie;
            starTint[0] = 1.0f - 0.3f * zombie;
            starTint[1] = 1.0f;
            starTint[2] = 1.0f - 0.4f * zombie;
        }

        GpuCost.begin(GpuCost.NIGHT_SKY);
        // Se suma a lo que ya hay (la luz se añade)
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderTexture(0, texture);
        draw(skyShader, cube, modelView, projection, upY, upZ, visible, brightness, moon, time);
        draw(starShader, stars, modelView, projection, upY, upZ, visible, brightness, moon, time);
        // Como lo dejaba Minecraft para las estrellas
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GpuCost.end(GpuCost.NIGHT_SKY);
        return true;
    }

    private static void draw(ShaderInstance shader, VertexBuffer mesh, Matrix4f modelView, Matrix4f projection, float upY, float upZ,
            float visible, float brightness, float moon, float time) {
        if (mesh == null) {
            return;
        }
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, Minecraft.getInstance().getWindow());
        shader.safeGetUniform("Up").set(0.0f, upY, upZ);
        shader.safeGetUniform("Sky").set(visible, brightness, moon, time);
        shader.safeGetUniform("StarTint").set(starTint[0], starTint[1], starTint[2]);
        shader.apply();
        mesh.bind();
        mesh.draw();
        VertexBuffer.unbind();
        shader.clear();
    }

    // El cubo del cielo con otro shader (las auroras, en el espacio del mundo). El shader ya tiene sus uniforms puestos
    static void drawCube(ShaderInstance shader) {
        if (cube == null) {
            cube = buildCube();
        }
        shader.apply();
        cube.bind();
        cube.draw();
        VertexBuffer.unbind();
        shader.clear();
    }

    // La imagen calculada pasa a la gráfica (una vez); la memoria de la imagen se libera nada más subirla
    private static void uploadPending() {
        NativeImage image = pending;
        if (image == null) {
            return;
        }
        pending = null;
        starData = pendingStars;
        if (texture <= 0) {
            texture = TextureUtil.generateTextureId();
        }
        TextureUtil.prepareImage(texture, 0, SkyField.WIDTH, SkyField.HEIGHT);
        // (suave, que da la vuelta de lado a lado y sin mipmaps; luego, de arriba abajo no da la vuelta)
        image.upload(0, 0, 0, 0, 0, SkyField.WIDTH, SkyField.HEIGHT, true, false, false, true);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
    }

    private static void ensureMeshes() {
        if (cube == null) {
            cube = buildCube();
        }
        int count = Config.NIGHT_SKY_STARS.get();
        if (stars == null || builtStarCount != count) {
            if (starData == null || starData.length / SkyField.FIELDS < count) {
                starData = SkyField.stars(count, SEED);
            }
            if (stars != null) {
                stars.close();
            }
            stars = buildStars(starData, count);
            builtStarCount = count;
        }
    }

    // Un cubo alrededor de la cámara: cada punto mira su dirección en la imagen del cielo. Las caras miran hacia dentro (hacia la cámara)
    private static VertexBuffer buildCube() {
        ByteBufferBuilder bytes = new ByteBufferBuilder(512);
        BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        float[][] faces = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
        float[] t1 = new float[3];
        float[] t2 = new float[3];
        for (float[] d : faces) {
            tangents(d[0], d[1], d[2], 0.0, 1.0, t1, t2);
            quad(buffer, d[0] * RADIUS, d[1] * RADIUS, d[2] * RADIUS, t1, t2, RADIUS, RADIUS, -1, 0, 0, 0, 0, false);
        }
        return upload(buffer, bytes);
    }

    // Las estrellas: un cuadradito por estrella, mirando a la cámara. En la textura van la esquina (-1 a 1) y el tipo (sumado a la u de 4
    // en 4); en el color, el color con su brillo y, en el alfa, la fase del parpadeo
    private static VertexBuffer buildStars(float[] data, int count) {
        int total = data.length / SkyField.FIELDS;
        int galaxies = total - countStars(data);
        ByteBufferBuilder bytes = new ByteBufferBuilder((count + galaxies) * 4 * 28);
        BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float[] t1 = new float[3];
        float[] t2 = new float[3];
        int starsDrawn = 0;
        for (int i = 0; i < total; i++) {
            int at = i * SkyField.FIELDS;
            int kind = (int) data[at + 8];
            if (kind != 2) {
                if (starsDrawn >= count) {
                    continue;
                }
                starsDrawn++;
            }
            float x = data[at];
            float y = data[at + 1];
            float z = data[at + 2];
            float size = data[at + 3];
            tangents(x, y, z, Math.cos(data[at + 9]), Math.sin(data[at + 9]), t1, t2);
            float stretch = data[at + 10];
            // (las normales, algo más grandes: cuadraditos que se distinguen)
            float grow = kind == 0 ? 1.7f : 1.0f;
            // (desde 2026-12-12 las estrellas van con TAMAÑO FIJO EN PÍXELES: sus 4 esquinas van en el centro y el shader las abre en la
            // pantalla; solo las galaxias conservan su tamaño en el cielo)
            float open = kind == 2 ? 1.0f : 0.0f;
            quad(buffer, x * RADIUS, y * RADIUS, z * RADIUS, t1, t2, size * stretch * grow * open, size * grow * open, kind, color(data[at + 4]),
                    color(data[at + 5]), color(data[at + 6]), color(data[at + 7]), true);
        }
        return upload(buffer, bytes);
    }

    private static int countStars(float[] data) {
        int n = 0;
        for (int at = 0; at < data.length; at += SkyField.FIELDS) {
            if (data[at + 8] != 2.0f) {
                n++;
            }
        }
        return n;
    }

    // Dos direcciones en el plano perpendicular a d, giradas "spin" (con su coseno y seno), tales que t1 × t2 = -d: así las esquinas en
    // orden (-t1-t2, +t1-t2, +t1+t2, -t1+t2) se ven en sentido antihorario desde la cámara, la cara que se dibuja
    static void tangents(double x, double y, double z, double cos, double sin, float[] t1, float[] t2) {
        double rx = Math.abs(y) < 0.9 ? 0.0 : 1.0;
        double ry = Math.abs(y) < 0.9 ? 1.0 : 0.0;
        // a = d × ref
        double ax = y * 0.0 - z * ry;
        double ay = z * rx - x * 0.0;
        double az = x * ry - y * rx;
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= len;
        ay /= len;
        az /= len;
        // b = a × d
        double bx = ay * z - az * y;
        double by = az * x - ax * z;
        double bz = ax * y - ay * x;
        t1[0] = (float) (ax * cos + bx * sin);
        t1[1] = (float) (ay * cos + by * sin);
        t1[2] = (float) (az * cos + bz * sin);
        t2[0] = (float) (-ax * sin + bx * cos);
        t2[1] = (float) (-ay * sin + by * cos);
        t2[2] = (float) (-az * sin + bz * cos);
    }

    private static void quad(BufferBuilder buffer, float cx, float cy, float cz, float[] t1, float[] t2, float s1, float s2, int kind,
            int r, int g, int b, int a, boolean textured) {
        float[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
        for (float[] c : corners) {
            float px = cx + t1[0] * c[0] * s1 + t2[0] * c[1] * s2;
            float py = cy + t1[1] * c[0] * s1 + t2[1] * c[1] * s2;
            float pz = cz + t1[2] * c[0] * s1 + t2[2] * c[1] * s2;
            if (textured) {
                buffer.addVertex(px, py, pz).setUv(c[0] + kind * 4.0f, c[1]).setColor(r, g, b, a);
            } else {
                buffer.addVertex(px, py, pz);
            }
        }
    }

    private static int color(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255.0f)));
    }

    // La malla pasa a la gráfica y se libera la memoria donde se construyó
    private static VertexBuffer upload(BufferBuilder buffer, ByteBufferBuilder bytes) {
        MeshData data = buffer.build();
        if (data == null) {
            bytes.close();
            return null;
        }
        VertexBuffer mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        mesh.upload(data);
        VertexBuffer.unbind();
        bytes.close();
        return mesh;
    }
}
