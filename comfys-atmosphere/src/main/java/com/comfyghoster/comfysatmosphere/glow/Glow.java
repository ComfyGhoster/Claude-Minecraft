package com.comfyghoster.comfysatmosphere.glow;

import java.util.List;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

// EL BRILLO DE LAS FUENTES DE LUZ: las antorchas, los faroles, la piedra luminosa, el sculk... brillan con un halo suave. Solo brillan
// sus píxeles luminosos (la llama de la antorcha, no el palo; el cristal del farol, no el hierro).
//
// Cómo funciona (pensado para costar muy poco):
//  - GlowTracker sabe dónde están los bloques que brillan. Aquí se hace UNA malla pequeña con los más cercanos (sus modelos de verdad), y
//    solo se rehace si cambia algo, si te mueves unos bloques o cada pocos segundos.
//  - En cada fotograma se dibuja esa malla en una imagen aparte ("la imagen del brillo"), con la profundidad de la escena: así una pared
//    tapa la antorcha que tiene detrás. El shader deja solo los píxeles más claros de cada textura.
//  - Esa imagen se suma al bloom de la luz cinemática (CinematicLight), que la difumina en un halo: no hay un segundo bloom
public final class Glow {
    public static ShaderInstance shader;

    // Como mucho tantos bloques en la malla (los más cercanos)
    private static final int MAX_BLOCKS = 700;
    private static final Direction[] DIRECTIONS = Direction.values();
    // Cada vértice de un BakedQuad ocupa 8 enteros: x, y, z, color, u, v, luz, normal
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / 4;
    private static final BakedQuad[] NONE = new BakedQuad[0];
    private static final RandomSource RANDOM = RandomSource.create();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos NEXT = new BlockPos.MutableBlockPos();
    // Las caras de cada estado de bloque (se preguntan al modelo una vez)
    private static final Reference2ObjectOpenHashMap<BlockState, BakedQuad[][]> QUADS = new Reference2ObjectOpenHashMap<>();

    private static TextureTarget target;
    private static int attachedDepth = -1;
    private static VertexBuffer mesh;
    private static int meshQuads;
    private static ByteBufferBuilder bytes;
    private static double builtX;
    private static double builtY;
    private static double builtZ;
    private static long builtVersion = -1;
    private static long builtAt;
    private static boolean ready;

    // Para las pruebas: cuántos bloques y caras hay en la malla
    public static int blocks;

    private Glow() {
    }

    public static boolean active() {
        return Config.LIGHT_GLOW.get() && shader != null && !IrisCompat.shaderPackInUse();
    }

    // La imagen del brillo de este fotograma (o -1 si no hay)
    public static int texture() {
        return ready && target != null ? target.getColorTextureId() : -1;
    }

    // Después del agua y de las partículas: se dibuja el brillo en su imagen
    public static void render(Matrix4f modelView, Matrix4f projection, Camera camera) {
        ready = false;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!active() || level == null) {
            return;
        }
        Vec3 cam = camera.getPosition();
        long now = Util.getMillis();
        double dx = cam.x - builtX;
        double dy = cam.y - builtY;
        double dz = cam.z - builtZ;
        if (GlowTracker.version != builtVersion || dx * dx + dy * dy + dz * dz > 36.0 || now - builtAt > 3000L) {
            rebuild(level, cam);
            builtAt = now;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (!ensureTarget(main)) {
            return;
        }
        GpuCost.begin(GpuCost.GLOW);
        target.bindWrite(true);
        RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 0.0f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        if (mesh != null && meshQuads > 0) {
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            // (la malla del brillo está justo encima de los bloques de verdad: un poco hacia la cámara, para que no "pelee" con ellos)
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-1.0f, -4.0f);
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, mc.getWindow());
            Uniform offset = shader.getUniform("Offset");
            if (offset != null) {
                offset.set((float) (builtX - cam.x), (float) (builtY - cam.y), (float) (builtZ - cam.z));
            }
            shader.safeGetUniform("Glow").set(Config.LIGHT_GLOW_STRENGTH.get().floatValue(), 0.0f, 0.0f, 0.0f);
            shader.apply();
            mesh.bind();
            mesh.draw();
            VertexBuffer.unbind();
            shader.clear();
            RenderSystem.polygonOffset(0.0f, 0.0f);
            RenderSystem.disablePolygonOffset();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
        main.bindWrite(true);
        GpuCost.end(GpuCost.GLOW);
        ready = true;
    }

    // La imagen del brillo: del tamaño de la pantalla, y con la profundidad de la escena (la de Minecraft, prestada: no se copia)
    private static boolean ensureTarget(RenderTarget main) {
        boolean recreated = false;
        if (target == null) {
            target = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_LINEAR);
            recreated = true;
        } else if (target.width != main.width || target.height != main.height) {
            target.resize(main.width, main.height, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_LINEAR);
            recreated = true;
        }
        int depth = main.getDepthTextureId();
        if (depth <= 0) {
            return false;
        }
        if (recreated || depth != attachedDepth) {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.frameBufferId);
            int attachment = main.isStencilEnabled() ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT;
            GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, depth, 0);
            attachedDepth = depth;
            main.bindWrite(true);
        }
        return true;
    }

    // La malla con los bloques que brillan más cercanos (posiciones respecto a donde está la cámara ahora)
    private static void rebuild(ClientLevel level, Vec3 cam) {
        builtVersion = GlowTracker.version;
        builtX = Math.floor(cam.x);
        builtY = Math.floor(cam.y);
        builtZ = Math.floor(cam.z);
        LongArrayList near = new LongArrayList();
        GlowTracker.forEachNear(cam.x, cam.y, cam.z, Config.LIGHT_GLOW_DISTANCE.get(), near::add);
        if (near.size() > MAX_BLOCKS) {
            long[] sorted = near.toLongArray();
            it.unimi.dsi.fastutil.longs.LongArrays.quickSort(sorted, (a, b) -> Double.compare(distSq(a, cam), distSq(b, cam)));
            near = new LongArrayList(java.util.Arrays.copyOf(sorted, MAX_BLOCKS));
        }
        blocks = 0;
        meshQuads = 0;
        if (near.isEmpty()) {
            return;
        }
        if (bytes == null) {
            bytes = new ByteBufferBuilder(64 * 1024);
        }
        BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        var blockRenderer = Minecraft.getInstance().getBlockRenderer();
        for (int n = 0; n < near.size(); n++) {
            long p = near.getLong(n);
            POS.set(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
            BlockState state = level.getBlockState(POS);
            if (!GlowTracker.glows(state) || state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            BakedQuad[][] quads = QUADS.get(state);
            if (quads == null) {
                quads = quadsOf(state, blockRenderer.getBlockModel(state));
                QUADS.put(state, quads);
            }
            float strength = GlowTracker.strength(state);
            float threshold = GlowTracker.threshold(state);
            Vec3 shift = state.getOffset(level, POS);
            float ox = (float) (POS.getX() - builtX + shift.x);
            float oy = (float) (POS.getY() - builtY + shift.y);
            float oz = (float) (POS.getZ() - builtZ + shift.z);
            for (int f = 0; f < 7; f++) {
                if (quads[f].length == 0) {
                    continue;
                }
                if (f < 6) {
                    NEXT.setWithOffset(POS, DIRECTIONS[f]);
                    BlockState next = level.getBlockState(NEXT);
                    if (next.canOcclude() && next.isSolidRender(level, NEXT)) {
                        continue;
                    }
                }
                for (BakedQuad quad : quads[f]) {
                    emit(buffer, quad, ox, oy, oz, strength, threshold);
                    meshQuads++;
                }
            }
            blocks++;
        }
        MeshData data = buffer.build();
        if (data == null) {
            meshQuads = 0;
            return;
        }
        if (mesh == null) {
            mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        }
        mesh.bind();
        mesh.upload(data);
        VertexBuffer.unbind();
    }

    private static BakedQuad[][] quadsOf(BlockState state, BakedModel model) {
        BakedQuad[][] out = new BakedQuad[7][];
        for (int f = 0; f < 7; f++) {
            RANDOM.setSeed(42L);
            try {
                List<BakedQuad> list = model.getQuads(state, f < 6 ? DIRECTIONS[f] : null, RANDOM, ModelData.EMPTY, null);
                out[f] = list.isEmpty() ? NONE : list.toArray(NONE);
            } catch (RuntimeException | LinkageError e) {
                // (el modelo de otro mod no sabe responder sin sus datos: ese lado no brilla)
                ComfysAtmosphere.LOGGER.debug("Comfy's Atmosphere: no glow for {}, its model failed", state, e);
                out[f] = NONE;
            }
        }
        return out;
    }

    // (en el color de cada vértice: en el rojo, desde qué claridad brillan los píxeles; en el alfa, la fuerza)
    private static void emit(BufferBuilder buffer, BakedQuad quad, float x, float y, float z, float strength, float threshold) {
        int[] data = quad.getVertices();
        int r = (int) (threshold * 255.0f);
        int a = (int) (Math.min(1.0f, strength) * 255.0f);
        for (int i = 0; i < 4; i++) {
            int at = i * STRIDE;
            buffer.addVertex(x + Float.intBitsToFloat(data[at]), y + Float.intBitsToFloat(data[at + 1]), z + Float.intBitsToFloat(data[at + 2]))
                    .setUv(Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5])).setColor(r, 255, 255, a);
        }
    }

    private static double distSq(long pos, Vec3 cam) {
        double dx = BlockPos.getX(pos) + 0.5 - cam.x;
        double dy = BlockPos.getY(pos) + 0.5 - cam.y;
        double dz = BlockPos.getZ(pos) + 0.5 - cam.z;
        return dx * dx + dy * dy + dz * dz;
    }

    // Al cambiar de mundo o recargar los recursos (los modelos pueden cambiar)
    public static void clear() {
        QUADS.clear();
        builtVersion = -1;
        meshQuads = 0;
        blocks = 0;
    }
}
