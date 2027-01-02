package com.comfyghoster.comfysatmosphere.shadow;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.Culling;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// El MAPA DE SOMBRAS del terreno: una textura donde cada píxel guarda a qué distancia del sol está lo primero que encuentra la luz. Al
// dibujar el terreno, si un punto está más lejos del sol que lo guardado ahí, algo le tapa: está a la sombra.
// Es caro de dibujar, así que NO se dibuja en cada fotograma: solo cuando el sol se ha movido un poco, cuando te alejas del centro o cuando
// cambian los bloques. El resto del tiempo se reutiliza (por eso va bien en gráficas integradas). Lo que se mueve (tú, los mobs, los
// cofres...) va en otro mapa más pequeño que sí se dibuja en cada fotograma (EntityShadows)
public final class ShadowMap {
    // Qué parte de la profundidad cubre el mapa delante y detrás del centro (en bloques, a lo largo de la luz)
    static final float DEPTH = 192.0f;
    // Se vuelve a dibujar si el sol se movió más que esto (radianes; unos 6 ticks de juego)
    private static final float TURN = 0.0016f;
    // ... o si te alejaste del centro más que esto (bloques)
    private static final double MOVE = 8.0;
    // Si solo cambiaron mallas (se está cargando el mundo), como mucho una vez cada tantos fotogramas
    private static final int MESH_FRAMES = 4;
    // ... y con el recorte, como mucho 8 veces por segundo: son sombras de trozos lejanos que aparecen un suspiro después. Lo que pone o quita el
    // jugador no espera
    private static final long MESH_NANOS = 125_000_000L;
    private static long drawnAt;

    // El shader que dibuja el mapa (lo pone ComfysAtmosphere al cargar los recursos)
    public static ShaderInstance casterShader;

    private static final DepthTarget TARGET = new DepthTarget("terrain");

    // ¿Hay un mapa listo que se pueda usar?
    static boolean ready;
    // ¿Se está dibujando el mundo ahora? (fuera de él, por ejemplo la mano en primera persona o las entidades del inventario, no hay
    // sombras: ahí las posiciones no son del mundo)
    static boolean inLevel;
    // De "posición respecto al centro" a coordenadas del mapa
    static final Matrix4f matrix = new Matrix4f();
    // La vista desde la luz (la misma para el mapa de las entidades) y la posición absoluta del centro vista desde la luz
    static final Matrix4f view = new Matrix4f();
    static double anchorX;
    static double anchorY;
    // El centro (un bloque entero) y desde dónde se dibujó la luz
    static int originX;
    static int originY;
    static int originZ;
    static float radius;
    static final Vector3f drawnDir = new Vector3f();
    static boolean drawnMoon;
    // La cámara de este fotograma
    static double cameraX;
    static double cameraY;
    static double cameraZ;

    private static long drawnVersion = -1;
    private static int framesSinceDraw;
    private static int drawnRadius = -1;
    private static int drawnResolution = -1;
    // Para las pruebas: cuántas veces se dibujó y cuánto tardó la última (ms, en el procesador)
    static int draws;
    static double lastDrawMs;

    private ShadowMap() {
    }

    // ¿Se está dibujando el mundo ahora? (no la mano de Minecraft ni la interfaz)
    public static boolean inLevel() {
        return inLevel;
    }

    public static void setInLevel(boolean value) {
        inLevel = value;
    }

    // En cada fotograma, después del cielo y antes del terreno
    public static void frame(Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            ready = false;
            return;
        }
        boolean on = Config.SHADOWS.get() && casterShader != null && SodiumPatch.ready() && level.dimensionType().hasSkyLight()
                && !IrisCompat.shaderPackInUse();
        if (!on) {
            if (ready || ShadowCasters.count() > 0) {
                ready = false;
                EntityShadows.ready = false;
                ShadowCasters.clear();
                // (y la memoria de la tarjeta gráfica: los mapas se vuelven a crear al encender las sombras)
                TARGET.delete();
                EntityShadows.release();
            }
            return;
        }
        Vec3 cam = camera.getPosition();
        cameraX = cam.x;
        cameraY = cam.y;
        cameraZ = cam.z;
        Sun.update(level, partialTick);
        int wantRadius = Config.SHADOW_DISTANCE.get();
        // (redondeada a un múltiplo de 256: el deslizador puede dar cualquier número)
        int wantResolution = Math.max(512, Math.round(Config.SHADOW_RESOLUTION.get() / 256.0f) * 256);
        ShadowCasters.update(level, cam, wantRadius + 16);
        framesSinceDraw++;

        boolean draw = !ready || wantRadius != drawnRadius || wantResolution != drawnResolution || Sun.moon != drawnMoon
                || 1.0f - drawnDir.dot(Sun.dir) > TURN * TURN * 0.5f
                || Math.abs(cam.x - originX) > MOVE || Math.abs(cam.z - originZ) > MOVE || Math.abs(cam.y - originY) > MOVE * 2.0
                || (ShadowCasters.version != drawnVersion && framesSinceDraw >= MESH_FRAMES
                        && (ShadowCasters.urgent || !Culling.on() || System.nanoTime() - drawnAt >= MESH_NANOS));
        if (draw) {
            draw(cam, wantRadius, wantResolution);
        }
        if (ready) {
            EntityShadows.draw(level, camera, partialTick);
        }
    }

    private static void draw(Vec3 cam, int wantRadius, int wantResolution) {
        long start = System.nanoTime();
        if (!TARGET.ensure(wantResolution)) {
            ready = false;
            return;
        }
        originX = Mth.floor(cam.x);
        originY = Mth.floor(cam.y);
        originZ = Mth.floor(cam.z);
        radius = wantRadius;
        drawnDir.set(Sun.dir);
        drawnMoon = Sun.moon;
        drawnRadius = wantRadius;
        drawnResolution = wantResolution;
        drawnVersion = ShadowCasters.version;
        framesSinceDraw = 0;
        drawnAt = start;
        ShadowCasters.urgent = false;

        // La vista desde la luz: mirando hacia el centro desde DEPTH bloques en dirección al sol
        Vector3f d = drawnDir;
        view.setLookAt(d.x * DEPTH, d.y * DEPTH, d.z * DEPTH, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f);
        // Para que los píxeles del mapa caigan siempre en el mismo sitio del mundo (sin "bailar" al moverse el centro), se desplaza la
        // vista lo que sobra de un píxel entero en la posición absoluta del centro
        // (en double: lejos del centro del mundo, con float no hay decimales suficientes)
        double texel = 2.0 * radius / TARGET.size();
        anchorX = (double) view.m00() * originX + (double) view.m10() * originY + (double) view.m20() * originZ;
        anchorY = (double) view.m01() * originX + (double) view.m11() * originY + (double) view.m21() * originZ;
        float shiftX = (float) (anchorX - texel * Math.floor(anchorX / texel));
        float shiftY = (float) (anchorY - texel * Math.floor(anchorY / texel));
        Matrix4f projection = new Matrix4f().setOrtho(-radius, radius, -radius, radius, 0.0f, 2.0f * DEPTH).translate(shiftX, shiftY, 0.0f);
        matrix.set(projection).mul(view);

        GpuCost.begin(GpuCost.SHADOW_MAP);
        TARGET.begin();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(1.1f, 4.0f);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);

        Matrix4f modelView = new Matrix4f(view);
        float reach = radius + 24.0f;
        // El shader se prepara UNA vez (texturas y matrices) y para cada trozo solo se cambia su posición (ModelViewMat). Antes cada trozo
        // llamaba a drawWithShader, que lo preparaba todo de nuevo y de paso creaba textos ("Sampler" + número) en cada llamada: con cientos
        // de trozos en cada fotograma, mucha basura para el recolector de Java
        ShaderInstance shader = casterShader;
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, Minecraft.getInstance().getWindow());
        shader.apply();
        Uniform position = shader.MODEL_VIEW_MATRIX;
        ShadowCasters.forEach(mesh -> {
            float x = mesh.x() - originX;
            float z = mesh.z() - originZ;
            if (x > reach || x + 16.0f < -reach || z > reach || z + 16.0f < -reach) {
                return;
            }
            modelView.set(view).translate(x, mesh.y() - originY, z);
            if (position != null) {
                position.set(modelView);
                position.upload();
            }
            VertexBuffer buffer = mesh.buffer();
            buffer.bind();
            buffer.draw();
        });
        VertexBuffer.unbind();
        shader.clear();
        GpuCost.end(GpuCost.SHADOW_MAP);

        RenderSystem.polygonOffset(0.0f, 0.0f);
        RenderSystem.disablePolygonOffset();
        RenderSystem.enableCull();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        ready = true;
        draws++;
        lastDrawMs = (System.nanoTime() - start) / 1_000_000.0;
    }

    static int texture() {
        return TARGET.texture();
    }

    // Para las pruebas
    public static String stats() {
        return String.format("fps=%d, listo=%s, secciones=%d (faltan %d), caras=%d, mapa dibujado %d veces (la ultima %.2f ms), "
                + "entidades=%d (%.2f ms), fuerza=%.2f, luna=%s", Minecraft.getInstance().getFps(), ready, ShadowCasters.count(),
                ShadowCasters.pending(), ShadowCasters.quads, draws, lastDrawMs, EntityShadows.drawn, EntityShadows.lastMs, Sun.strength,
                Sun.moon);
    }
}
