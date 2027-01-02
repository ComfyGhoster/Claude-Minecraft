package com.comfyghoster.comfysatmosphere.shadow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL13;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.Culling;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

// Las sombras de lo que SE MUEVE: tú, los mobs, los objetos tirados, los cofres, los carteles... Como cambian en cada fotograma, van en
// un mapa de sombras aparte, pequeño (1024 x 1024, 24 bloques alrededor de la cámara) que sí se dibuja en cada fotograma. Se dibujan con
// sus propios renderers de Minecraft (el mismo modelo y la misma animación que ves), pero vistos desde el sol y guardando solo la distancia
public final class EntityShadows {
    private static final int SIZE = 1024;
    static final float RADIUS = 24.0f;
    // Profundidad que cubre delante y detrás de la cámara (bloques, a lo largo de la luz)
    private static final float RANGE = 64.0f;
    // Como mucho tantos bloques con entidad (los más cercanos). Las entidades, las que diga el jugador (Config.ENTITY_SHADOW_COUNT)
    private static final int MAX_BLOCK_ENTITIES = 64;
    // La unidad de textura del mapa de las entidades
    static final int UNIT = 6;

    private static final DepthTarget TARGET = new DepthTarget("entity");
    // De "posición respecto al centro de las sombras del terreno" a coordenadas de este mapa
    static final Matrix4f matrix = new Matrix4f();
    static boolean ready;
    private static boolean rendering;
    private static MultiBufferSource.BufferSource buffers;
    // Qué tipos de dibujo hacen sombra (se decide una vez por tipo)
    // (con llaves débiles: hay mods que crean tipos de dibujo nuevos sin parar, y así se pueden olvidar)
    private static final Map<RenderType, Boolean> CASTS = new WeakHashMap<>();
    // Los que fallaron al dibujarse en el mapa de sombras (un mod que no espera que se le dibuje aquí): se quedan sin sombra, los demás no
    private static final Set<Object> FAILED = new HashSet<>();
    private static ByteBufferBuilder bytes;
    // Las listas de lo cercano: las mismas en cada fotograma (se vacían y se rellenan), en vez de crear dos listas nuevas cada vez
    private static final List<Entity> NEAR_ENTITIES = new ArrayList<>();
    private static final List<BlockEntity> NEAR_BLOCK_ENTITIES = new ArrayList<>();
    private static PoseStack POSE = new PoseStack();
    // Para las pruebas: cuántas cosas se dibujaron en el último fotograma y cuánto tardó (ms, en el procesador)
    static int drawn;
    static double lastMs;

    private EntityShadows() {
    }

    // ¿Se están dibujando ahora las sombras de las entidades? Otros mods pueden mirarlo (por reflexión) para no hacer cosas de más
    public static boolean isRendering() {
        return rendering;
    }

    // Al apagar las sombras: se libera su mapa
    static void release() {
        TARGET.delete();
    }

    static int texture() {
        return TARGET.texture();
    }

    // ¿Hay sombras de entidades de verdad en este momento? (entonces sobra la sombra redonda de siempre)
    public static boolean active() {
        return ready && ShadowMap.ready && ShadowMap.inLevel;
    }

    static void draw(ClientLevel level, Camera camera, float partialTick) {
        if (!Config.ENTITY_SHADOWS.get() || !TARGET.ensure(SIZE)) {
            ready = false;
            return;
        }
        long start = System.nanoTime();
        GpuCost.begin(GpuCost.ENTITY_SHADOWS);
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = camera.getPosition();

        // La caja del mapa: centrada en la cámara vista desde la luz, ajustada a píxeles enteros del mundo (para que no "bailen")
        Vector3f center = ShadowMap.view.transformPosition((float) (cam.x - ShadowMap.originX), (float) (cam.y - ShadowMap.originY),
                (float) (cam.z - ShadowMap.originZ), new Vector3f());
        double texel = 2.0 * RADIUS / SIZE;
        float cx = (float) (texel * Math.floor((center.x + ShadowMap.anchorX) / texel) - ShadowMap.anchorX);
        float cy = (float) (texel * Math.floor((center.y + ShadowMap.anchorY) / texel) - ShadowMap.anchorY);
        float distance = -center.z;
        Matrix4f projection = new Matrix4f().setOrtho(cx - RADIUS, cx + RADIUS, cy - RADIUS, cy + RADIUS, distance - RANGE, distance + RANGE);
        matrix.set(projection).mul(ShadowMap.view);

        // Que nada lea este mapa mientras se dibuja en él
        int active = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GlStateManager._bindTexture(0);
        GlStateManager._activeTexture(active);

        TARGET.begin();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.set(ShadowMap.view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(1.1f, 4.0f);

        rendering = true;
        EntityRenderDispatcher entities = mc.getEntityRenderDispatcher();
        entities.setRenderShadow(false);
        drawn = 0;
        try {
            MultiBufferSource source = type -> casts(type) ? buffers().getBuffer(type) : Nothing.INSTANCE;
            drawEntities(mc, level, cam, partialTick, entities, source);
            drawBlockEntities(mc, level, cam, partialTick, source);
            buffers().endBatch();
        } catch (RuntimeException e) {
            failed("batch", e);
        } finally {
            rendering = false;
            entities.setRenderShadow(mc.options.entityShadows().get());
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.polygonOffset(0.0f, 0.0f);
            RenderSystem.disablePolygonOffset();
            mc.getMainRenderTarget().bindWrite(true);
        }
        GpuCost.end(GpuCost.ENTITY_SHADOWS);
        ready = true;
        lastMs = (System.nanoTime() - start) / 1_000_000.0;
    }

    // La misma pila de posiciones en cada fotograma. Si un mod la dejó descuadrada (más "push" que "pop"), se crea otra limpia
    private static PoseStack pose() {
        if (!POSE.clear()) {
            POSE = new PoseStack();
        }
        POSE.setIdentity();
        return POSE;
    }

    // Algo falló a medias: se avisa una vez por tipo, y se tira lo que estaba sin dibujar (un vértice a medio poner haría fallar también a
    // todos los siguientes, en este fotograma y en los demás)
    private static void failed(Object type, RuntimeException e) {
        if (FAILED.add(type)) {
            ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: the shadow of {} failed (it will have no shadow)", type, e);
        }
        POSE = new PoseStack();
        buffers = null;
        if (bytes != null) {
            bytes.close();
            bytes = null;
        }
    }

    private static void drawEntities(Minecraft mc, ClientLevel level, Vec3 cam, float partialTick, EntityRenderDispatcher dispatcher,
            MultiBufferSource source) {
        List<Entity> near = NEAR_ENTITIES;
        near.clear();
        double reach = (RADIUS - 2.0) * (RADIUS - 2.0);
        for (Entity entity : level.entitiesForRendering()) {
            if (entity.isInvisible() || entity.isSpectator() || !FAILED.isEmpty() && FAILED.contains(entity.getType())) {
                continue;
            }
            double dx = entity.getX() - cam.x;
            double dz = entity.getZ() - cam.z;
            if (dx * dx + dz * dz < reach && Math.abs(entity.getY() - cam.y) < RANGE * 0.5 && (!Culling.on() || canShade(level, entity))) {
                near.add(entity);
            }
        }
        int most = Config.ENTITY_SHADOW_COUNT.get();
        if (near.size() > most) {
            near.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(cam)));
            near = near.subList(0, most);
        }
        for (Entity entity : near) {
            double x = Mth.lerp(partialTick, entity.xOld, entity.getX()) - ShadowMap.originX;
            double y = Mth.lerp(partialTick, entity.yOld, entity.getY()) - ShadowMap.originY;
            double z = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - ShadowMap.originZ;
            float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
            try {
                dispatcher.render(entity, x, y, z, yaw, partialTick, pose(), source, dispatcher.getPackedLightCoords(entity, partialTick));
                drawn++;
            } catch (RuntimeException e) {
                failed(entity.getType(), e);
            }
        }
        // (que la lista no se quede con las entidades: así el juego puede olvidarlas cuando se descargan)
        NEAR_ENTITIES.clear();
    }

    // ¿Puede verse su sombra? No, si ni su cuerpo ni el camino de la sombra pasan por la pantalla, o si está donde no llega la luz del cielo (una
    // cueva): ahí no hay sol que tape
    private static boolean canShade(ClientLevel level, Entity entity) {
        // (con margen: brazos, armas y capas sobresalen de la caja)
        net.minecraft.world.phys.AABB box = entity.getBoundingBoxForCulling().inflate(1.0);
        if (!Culling.shadowInView(box, ShadowMap.drawnDir)) {
            return false;
        }
        int x = Mth.floor(entity.getX());
        int z = Mth.floor(entity.getZ());
        return level.getBrightness(net.minecraft.world.level.LightLayer.SKY, BlockPos.containing(x, box.maxY, z)) > 0
                || level.getBrightness(net.minecraft.world.level.LightLayer.SKY, entity.blockPosition()) > 0;
    }

    private static void drawBlockEntities(Minecraft mc, ClientLevel level, Vec3 cam, float partialTick, MultiBufferSource source) {
        BlockEntityRenderDispatcher dispatcher = mc.getBlockEntityRenderDispatcher();
        List<BlockEntity> near = NEAR_BLOCK_ENTITIES;
        near.clear();
        int chunks = Mth.ceil(RADIUS / 16.0f);
        int ccx = Mth.floor(cam.x) >> 4;
        int ccz = Mth.floor(cam.z) >> 4;
        double reach = (RADIUS - 2.0) * (RADIUS - 2.0);
        for (int x = ccx - chunks; x <= ccx + chunks; x++) {
            for (int z = ccz - chunks; z <= ccz + chunks; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    BlockPos pos = entity.getBlockPos();
                    double dx = pos.getX() + 0.5 - cam.x;
                    double dz = pos.getZ() + 0.5 - cam.z;
                    if (!FAILED.isEmpty() && FAILED.contains(entity.getType())) {
                        continue;
                    }
                    if (dx * dx + dz * dz < reach && Math.abs(pos.getY() - cam.y) < RANGE * 0.5 && dispatcher.getRenderer(entity) != null
                            && (!Culling.on() || Culling.shadowInView(new net.minecraft.world.phys.AABB(pos).inflate(2.0), ShadowMap.drawnDir))) {
                        near.add(entity);
                    }
                }
            }
        }
        if (near.size() > MAX_BLOCK_ENTITIES) {
            near.sort(Comparator.comparingDouble(entity -> entity.getBlockPos().distToCenterSqr(cam)));
            near = near.subList(0, MAX_BLOCK_ENTITIES);
        }
        for (BlockEntity entity : near) {
            BlockPos pos = entity.getBlockPos();
            PoseStack pose = pose();
            pose.translate(pos.getX() - ShadowMap.originX, pos.getY() - ShadowMap.originY, pos.getZ() - ShadowMap.originZ);
            try {
                dispatcher.render(entity, partialTick, pose, source);
                drawn++;
            } catch (RuntimeException e) {
                failed(entity.getType(), e);
            }
        }
        NEAR_BLOCK_ENTITIES.clear();
    }

    private static MultiBufferSource.BufferSource buffers() {
        if (buffers == null) {
            bytes = new ByteBufferBuilder(1 << 20);
            buffers = MultiBufferSource.immediate(bytes);
        }
        return buffers;
    }

    // ¿Este tipo de dibujo hace sombra? Sí lo sólido y lo recortado (cuerpos, armaduras, objetos, bloques). No: la sombra redonda de
    // siempre, los nombres flotantes, los ojos que brillan, el brillo de los encantamientos, las líneas, las cuerdas, los rayos...
    private static boolean casts(RenderType type) {
        Boolean known = CASTS.get(type);
        if (known == null) {
            known = decide(type.toString());
            CASTS.put(type, known);
        }
        // Con gráficos "Fabulosos", los objetos tirados se dibujan en otro framebuffer: esos no
        return known && !(Minecraft.useShaderTransparency() && type.toString().contains("item_entity"));
    }

    private static boolean decide(String text) {
        String name = text.startsWith("RenderType[") ? text.substring(11, Math.max(11, text.indexOf(':'))) : text;
        for (String skip : new String[] { "shadow", "eyes", "glint", "text", "line", "leash", "lightning", "energy_swirl", "beacon",
                "crumbling", "outline", "water_mask", "portal", "gateway", "dragon", "breeze_wind", "debug", "gui", "emissive" }) {
            if (name.contains(skip)) {
                return false;
            }
        }
        return true;
    }

    // Un "pincel" que no pinta nada: para lo que no hace sombra
    private static final class Nothing implements VertexConsumer {
        static final Nothing INSTANCE = new Nothing();

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
