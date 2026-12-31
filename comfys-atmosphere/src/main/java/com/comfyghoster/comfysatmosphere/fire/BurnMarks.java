package com.comfyghoster.comfysatmosphere.fire;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// Las MARCAS DE QUEMADO y las BRASAS: "calcomanías" que se dibujan encima de las caras de los bloques, justo por fuera de ellas:
// - El chamuscado (negro, semitransparente) en las caras que tocan un fuego: mientras arde y unos minutos después de apagarse
// - Las brasas: grietas naranjas que laten (se dibujan SUMANDO luz, así brillan de noche y el bloom les pone un halo). En los troncos y
//   tablones que arden, por todas sus caras; en el suelo bajo el fuego, y un rato después de apagarse se van enfriando
// Las texturas se pintan aquí mismo, píxel a píxel (16 x 16, al estilo de Minecraft): 4 manchas y 4 grietas distintas
public final class BurnMarks {
    private static final ResourceLocation TEXTURE = ComfysAtmosphere.id("dynamic/burn_marks");
    private static final double RADIUS = 40.0;
    // Cuánto duran las marcas de un fuego apagado (los últimos FADE se van borrando) y cuánto tardan sus brasas en enfriarse
    private static final long LIFE = 240_000L;
    private static final long FADE = 60_000L;
    private static final float COOL_MS = 8_000.0f;
    private static final int MAX_FACES = 1500;
    private static final int MAX_MARKS = 4096;

    // Una cara que se dibuja: el bloque, qué cara (Direction.get3DDataValue), cuánto chamuscado y cuánta brasa, si es fuego de almas
    // (brasas azules), y un número que hace que cada cara tenga su mancha, su giro y su ritmo
    private record Face(int x, int y, int z, int face, float scorch, float glow, boolean soul, int seed) {
    }

    // Las caras marcadas por un fuego ya apagado: cuándo se apagó (0 = sin marca)
    private static final class Mark {
        final long[] born = new long[6];
        boolean soul;
    }

    private static final Long2ObjectOpenHashMap<Mark> MARKS = new Long2ObjectOpenHashMap<>();
    private static final List<Face> FACES = new ArrayList<>();
    private static final Long2IntOpenHashMap INDEX = new Long2IntOpenHashMap();
    private static DynamicTexture texture;

    private BurnMarks() {
    }

    private static boolean enabled() {
        return Config.BURN_MARKS.get() || Config.GLOWING_EMBERS.get();
    }

    // Un fuego se ha apagado: las caras de alrededor que lo tocaban quedan marcadas
    static void fireOut(BlockPos fire, boolean soul) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !enabled() || MARKS.size() >= MAX_MARKS) {
            return;
        }
        long now = Util.getMillis();
        for (Direction d : Direction.values()) {
            BlockPos n = fire.relative(d);
            Direction face = d.getOpposite();
            if (level.getBlockState(n).isFaceSturdy(level, n, face)) {
                Mark mark = MARKS.computeIfAbsent(n.asLong(), k -> new Mark());
                mark.born[face.get3DDataValue()] = now;
                mark.soul = soul;
            }
        }
    }

    public static void clear() {
        MARKS.clear();
        FACES.clear();
        INDEX.clear();
    }

    // Una vez por tick: la lista de caras que hay que dibujar (lo que arde ahora y lo que ardió)
    public static void tick() {
        FACES.clear();
        INDEX.clear();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !enabled()) {
            return;
        }
        Vec3 c = mc.gameRenderer.getMainCamera().getPosition();
        long now = Util.getMillis();
        // 1) Lo que está ardiendo ahora
        FireTracker.forEachNear(c.x, c.z, RADIUS, pos -> burning(level, BlockPos.of(pos), c));
        // 2) Las marcas de los fuegos ya apagados (las que han caducado se quitan)
        var it = MARKS.long2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Mark mark = entry.getValue();
            boolean alive = false;
            BlockPos pos = BlockPos.of(entry.getLongKey());
            boolean near = pos.distToCenterSqr(c) < RADIUS * RADIUS;
            for (int f = 0; f < 6; f++) {
                long born = mark.born[f];
                if (born == 0) {
                    continue;
                }
                long age = now - born;
                if (age > LIFE) {
                    mark.born[f] = 0;
                    continue;
                }
                alive = true;
                if (near) {
                    float scorch = 0.7f * (1.0f - Mth.clamp((age - (LIFE - FADE)) / (float) FADE, 0.0f, 1.0f));
                    float glow = (float) Math.exp(-age / COOL_MS) * 0.9f;
                    add(pos, f, scorch, glow < 0.02f ? 0.0f : glow, mark.soul);
                }
            }
            if (!alive) {
                it.remove();
            }
        }
    }

    // Un fuego que arde: chamusca las caras que toca y, si al lado hay madera (troncos, tablones...), la pone al rojo por todas sus caras
    private static void burning(ClientLevel level, BlockPos fire, Vec3 c) {
        if (Math.abs(fire.getY() + 0.5 - c.y) > RADIUS) {
            return;
        }
        boolean soul = level.getBlockState(fire).is(Blocks.SOUL_FIRE);
        for (Direction d : Direction.values()) {
            BlockPos n = fire.relative(d);
            BlockState state = level.getBlockState(n);
            Direction face = d.getOpposite();
            if (state.isFaceSturdy(level, n, face)) {
                add(n, face.get3DDataValue(), 0.65f, 0.8f, soul);
            }
            if (glowingWood(level, n, state, face)) {
                glowAround(level, n, 0.4f, 1.0f, soul);
                // Las llamas suben: la madera de encima también se pone al rojo (algo menos)
                BlockPos above = n.above();
                if (glowingWood(level, above, level.getBlockState(above), Direction.DOWN)) {
                    glowAround(level, above, 0.25f, 0.55f, soul);
                }
            }
        }
    }

    // Madera (o lo que arda) que se pone al rojo: un bloque entero que puede arder, salvo las hojas (en ellas las grietas quedarían raras)
    private static boolean glowingWood(ClientLevel level, BlockPos pos, BlockState state, Direction face) {
        return state.isFlammable(level, pos, face) && !state.is(BlockTags.LEAVES) && state.isCollisionShapeFullBlock(level, pos);
    }

    // Brasas en todas las caras que se ven de ese bloque
    private static void glowAround(ClientLevel level, BlockPos pos, float scorch, float glow, boolean soul) {
        for (Direction e : Direction.values()) {
            BlockPos m = pos.relative(e);
            if (!level.getBlockState(m).isSolidRender(level, m)) {
                add(pos, e.get3DDataValue(), scorch, glow, soul);
            }
        }
    }

    // Añade una cara (si ya estaba, se queda con lo más fuerte de las dos)
    private static void add(BlockPos pos, int face, float scorch, float glow, boolean soul) {
        long key = pos.asLong() * 8L + face;
        int at = INDEX.getOrDefault(key, -1);
        if (at >= 0) {
            Face old = FACES.get(at);
            FACES.set(at, new Face(old.x(), old.y(), old.z(), face, Math.max(old.scorch(), scorch), Math.max(old.glow(), glow),
                    old.soul() || soul, old.seed()));
            return;
        }
        if (FACES.size() >= MAX_FACES) {
            return;
        }
        int seed = (int) (pos.asLong() * 31L + face * 7L) * 0x9E3779B1;
        INDEX.put(key, FACES.size());
        FACES.add(new Face(pos.getX(), pos.getY(), pos.getZ(), face, scorch, glow, soul, seed));
    }

    // ---- Dibujo (cada fotograma, después de los bloques y antes de las entidades y el agua)

    public static void render(Matrix4f modelView, Camera camera) {
        if (FACES.isEmpty() || IrisCompat.shaderPackInUse()) {
            return;
        }
        boolean burn = Config.BURN_MARKS.get();
        boolean embers = Config.GLOWING_EMBERS.get();
        if (!burn && !embers) {
            return;
        }
        ensureTexture();
        Vec3 c = camera.getPosition();
        float t = (Util.getMillis() % 3_600_000L) / 1000.0f;
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(modelView);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        if (burn) {
            // El chamuscado: oscurece lo de debajo
            RenderSystem.defaultBlendFunc();
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Face f : FACES) {
                float a = f.scorch() * distanceFade(f, c);
                if (a > 0.01f) {
                    quad(buffer, f, c, 0, 0.07f, 0.055f, 0.045f, a);
                }
            }
            draw(buffer);
        }
        if (embers) {
            // Las brasas: suman luz. Laten despacio y titilan un poco, cada cara a su ritmo
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Face f : FACES) {
                float phase = (f.seed() & 1023) / 163.0f;
                float pulse = 0.68f + 0.22f * Mth.sin(t * 2.4f + phase) + 0.1f * Mth.sin(t * 9.0f + phase * 3.0f);
                float a = f.glow() * pulse * distanceFade(f, c);
                if (a > 0.01f) {
                    if (f.soul()) {
                        quad(buffer, f, c, 1, 0.35f, 0.85f, 1.0f, Math.min(1.0f, a));
                    } else {
                        quad(buffer, f, c, 1, 1.0f, 0.5f, 0.15f, Math.min(1.0f, a));
                    }
                }
            }
            draw(buffer);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void draw(BufferBuilder buffer) {
        MeshData mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static float distanceFade(Face f, Vec3 c) {
        double dx = f.x() + 0.5 - c.x;
        double dy = f.y() + 0.5 - c.y;
        double dz = f.z() + 0.5 - c.z;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return 1.0f - (float) Mth.clamp((d - RADIUS * 0.8) / (RADIUS * 0.2), 0.0, 1.0);
    }

    // Un cuadrado pegado a la cara (un pelín por fuera, para que no parpadee con ella). row 0: manchas; row 1: grietas
    private static void quad(BufferBuilder buffer, Face f, Vec3 c, int row, float r, float g, float b, float a) {
        Direction d = Direction.from3DDataValue(f.face());
        double nx = d.getStepX();
        double ny = d.getStepY();
        double nz = d.getStepZ();
        double cx = f.x() + 0.5 + nx * 0.503 - c.x;
        double cy = f.y() + 0.5 + ny * 0.503 - c.y;
        double cz = f.z() + 0.5 + nz * 0.503 - c.z;
        // Dos direcciones a lo largo de la cara
        double ux;
        double uy;
        double uz;
        double vx;
        double vy;
        double vz;
        if (d.getAxis() == Direction.Axis.Y) {
            ux = 0.5;
            uy = 0;
            uz = 0;
            vx = 0;
            vy = 0;
            vz = 0.5;
        } else if (d.getAxis() == Direction.Axis.Z) {
            ux = 0.5;
            uy = 0;
            uz = 0;
            vx = 0;
            vy = 0.5;
            vz = 0;
        } else {
            ux = 0;
            uy = 0;
            uz = 0.5;
            vx = 0;
            vy = 0.5;
            vz = 0;
        }
        int variant = (f.seed() >>> 3) & 3;
        int turn = (f.seed() >>> 7) & 3;
        float inset = 0.25f / 64.0f;
        float u0 = variant * 16 / 64.0f + inset;
        float u1 = (variant + 1) * 16 / 64.0f - inset;
        float v0 = row * 16 / 32.0f + inset / 2;
        float v1 = (row + 1) * 16 / 32.0f - inset / 2;
        float[] us = { u0, u1, u1, u0 };
        float[] vs = { v0, v0, v1, v1 };
        double[] su = { -1, 1, 1, -1 };
        double[] sv = { -1, -1, 1, 1 };
        for (int i = 0; i < 4; i++) {
            int k = (i + turn) & 3;
            buffer.addVertex((float) (cx + ux * su[i] + vx * sv[i]), (float) (cy + uy * su[i] + vy * sv[i]), (float) (cz + uz * su[i] + vz * sv[i]))
                    .setUv(us[k], vs[k]).setColor(r, g, b, a);
        }
    }

    // ---- Las texturas (64 x 32: arriba 4 manchas de chamuscado, abajo 4 grietas de brasa)

    private static void ensureTexture() {
        if (texture != null) {
            return;
        }
        NativeImage image = new NativeImage(64, 32, true);
        for (int v = 0; v < 4; v++) {
            paintScorch(image, v * 16, 0, new Random(9127L + v * 31L));
            paintCracks(image, v * 16, 16, new Random(4421L + v * 57L));
        }
        texture = new DynamicTexture(image);
        Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
    }

    // Una mancha de chamuscado: un borrón irregular, más oscuro en el centro, con el borde a trozos y alguna mota de ceniza
    private static void paintScorch(NativeImage image, int ox, int oy, Random random) {
        double cx = 7.5 + (random.nextDouble() - 0.5) * 2.0;
        double cy = 7.5 + (random.nextDouble() - 0.5) * 2.0;
        double[] wobble = new double[4];
        for (int i = 0; i < wobble.length; i++) {
            wobble[i] = random.nextDouble() * Math.PI * 2;
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dx = x - cx;
                double dy = y - cy;
                double angle = Math.atan2(dy, dx);
                double radius = 7.2 + 0.9 * Math.sin(angle * 2 + wobble[0]) + 0.6 * Math.sin(angle * 3 + wobble[1])
                        + 0.4 * Math.sin(angle * 5 + wobble[2]);
                double d = Math.sqrt(dx * dx + dy * dy) / radius + (random.nextDouble() - 0.5) * 0.12;
                int alpha;
                if (d < 0.45) {
                    alpha = 235;
                } else if (d < 0.72) {
                    alpha = 170;
                } else if (d < 0.95) {
                    alpha = random.nextDouble() < 0.6 ? 90 : 0;
                } else {
                    alpha = 0;
                }
                int grey = 255;
                if (alpha > 150 && random.nextDouble() < 0.12) {
                    // Motas de ceniza: algo menos oscuras
                    grey = 255;
                    alpha = 120;
                }
                image.setPixelRGBA(ox + x, oy + y, (alpha << 24) | (grey << 16) | (grey << 8) | grey);
            }
        }
    }

    // Unas grietas de brasa: 3 o 4 caminos que salen de cerca del centro y se tuercen; alrededor, un halo más tenue
    private static void paintCracks(NativeImage image, int ox, int oy, Random random) {
        int[][] value = new int[16][16];
        int walkers = 3 + random.nextInt(2);
        for (int w = 0; w < walkers; w++) {
            double x = 5 + random.nextInt(6);
            double y = 5 + random.nextInt(6);
            double angle = random.nextDouble() * Math.PI * 2;
            int steps = 6 + random.nextInt(7);
            for (int s = 0; s < steps; s++) {
                int px = (int) Math.round(x);
                int py = (int) Math.round(y);
                if (px < 0 || py < 0 || px > 15 || py > 15) {
                    break;
                }
                value[py][px] = 255;
                angle += (random.nextDouble() - 0.5) * 1.2;
                x += Math.cos(angle);
                y += Math.sin(angle);
            }
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int v = value[y][x];
                if (v == 0) {
                    // Halo: al lado de una grieta
                    for (int[] o : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                        int nx = x + o[0];
                        int ny = y + o[1];
                        if (nx >= 0 && ny >= 0 && nx < 16 && ny < 16 && value[ny][nx] == 255) {
                            v = 95;
                        }
                    }
                }
                image.setPixelRGBA(ox + x, oy + y, (v << 24) | 0x00FFFFFF);
            }
        }
    }
}
