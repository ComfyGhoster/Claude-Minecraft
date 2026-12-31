package com.comfyghoster.comfysgore.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.comfyghoster.comfysgore.ComfysGore;
import com.comfyghoster.comfysgore.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

// Manchas de sangre pegadas al suelo y a las paredes (en inglés se llaman "decals": calcomanías).
// Para que no floten en el aire ni atraviesen paredes, cada mancha se RECORTA por los bloques que pisa: solo se dibuja la parte que
// cae sobre la cara de arriba de un bloque sólido a la misma altura. Si una mancha cae en el borde de un escalón, el trozo que
// sobresale se corta. Se desvanecen solas al cabo de un rato y hay un tope de cuántas puede haber a la vez
public final class Stains {
    // Texturas: 4 manchas de suelo y 4 salpicaduras con regueros (para las paredes: la sangre escurre hacia abajo)
    private static final ResourceLocation[] GROUND = new ResourceLocation[4];
    private static final ResourceLocation[] WALL = new ResourceLocation[4];
    static {
        for (int i = 0; i < 4; i++) {
            GROUND[i] = ResourceLocation.fromNamespaceAndPath(ComfysGore.MODID, "textures/fx/mancha_" + i + ".png");
            WALL[i] = ResourceLocation.fromNamespaceAndPath(ComfysGore.MODID, "textures/fx/pantalla_" + i + ".png");
        }
    }

    // Un trozo rectangular de mancha, en las coordenadas del plano de la cara (a, b) y su parte de la textura (u, v)
    private record Piece(float a0, float a1, float b0, float b1) {
    }

    private static final class Stain {
        Direction face;
        // Centro de la mancha sobre el plano y el plano mismo (la altura del suelo o la x/z de la pared)
        double ca;
        double cb;
        double plane;
        float size;
        int rotation;
        int variant;
        float r;
        float g;
        float b;
        int born;
        int life;
        int light;
        int lightAt = -100;
        BlockPos lightPos;
        List<Piece> pieces;
        int order;
    }

    private static final List<Stain> STAINS = new ArrayList<>();
    private static int counter;

    private Stains() {
    }

    public static int count() {
        return STAINS.size();
    }

    public static void clear() {
        STAINS.clear();
    }

    // Una mancha en el suelo, sobre el bloque 'pos' (que ya se sabe que es sólido). Si ya hay una mancha reciente muy cerca,
    // esa crece un poco en vez de crear otra (así un charco se va haciendo grande y no se acumulan cientos de manchas)
    public static void addGround(ClientLevel level, BlockPos pos, double x, double z, float size, float r, float g, float b) {
        if (!Config.GROUND_STAINS.get() || size <= 0.0f) {
            return;
        }
        float top = topOf(level, pos);
        if (Float.isNaN(top)) {
            return;
        }
        double y = pos.getY() + top;
        int now = (int) level.getGameTime();
        for (int i = STAINS.size() - 1; i >= Math.max(0, STAINS.size() - 160); i--) {
            Stain s = STAINS.get(i);
            if (s.face == Direction.UP && Math.abs(s.plane - y) < 0.01 && now - s.born < 200) {
                double d = Math.hypot(s.ca - x, s.cb - z);
                if (d < s.size * 0.32) {
                    if (s.size < 2.2f) {
                        s.size = Math.min(2.2f, s.size + size * 0.18f);
                        s.pieces = groundPieces(level, pos.getY(), top, s.ca, s.cb, s.size);
                    }
                    s.born = Math.max(s.born, now - 10);
                    return;
                }
            }
        }
        Stain s = new Stain();
        s.face = Direction.UP;
        s.ca = x;
        s.cb = z;
        s.plane = y;
        s.size = size;
        s.pieces = groundPieces(level, pos.getY(), top, x, z, size);
        if (s.pieces.isEmpty()) {
            return;
        }
        s.lightPos = BlockPos.containing(x, y + 0.05, z);
        finish(level, s, r, g, b);
    }

    // Una mancha en la pared: la cara 'face' del bloque 'pos', en el punto (x, y, z) donde chocó la gota
    public static void addWall(ClientLevel level, BlockPos pos, Direction face, double x, double y, double z, float size, float r, float g,
            float b) {
        if (!Config.WALL_STAINS.get() || size <= 0.0f || face.getAxis() == Direction.Axis.Y) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        // Solo caras sólidas y completas, que den a un hueco (no a otro bloque)
        if (!state.isFaceSturdy(level, pos, face) || level.getBlockState(pos.relative(face)).isSolidRender(level, pos.relative(face))) {
            return;
        }
        Stain s = new Stain();
        s.face = face;
        boolean alongX = face.getAxis() == Direction.Axis.Z;
        s.ca = alongX ? x : z;
        s.cb = y;
        s.plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? (alongX ? pos.getZ() + 1 : pos.getX() + 1)
                : (alongX ? pos.getZ() : pos.getX());
        s.size = size;
        double a0 = alongX ? pos.getX() : pos.getZ();
        float half = size * 0.5f;
        // En la pared un solo trozo, recortado al bloque (la textura tiene regueros que bajan)
        float pa0 = (float) Math.max(a0, s.ca - half);
        float pa1 = (float) Math.min(a0 + 1, s.ca + half);
        float pb0 = (float) Math.max(pos.getY(), s.cb - half);
        float pb1 = (float) Math.min(pos.getY() + 1, s.cb + half);
        if (pa1 - pa0 < 0.02f || pb1 - pb0 < 0.02f) {
            return;
        }
        s.pieces = List.of(new Piece(pa0, pa1, pb0, pb1));
        s.lightPos = pos.relative(face);
        finish(level, s, r, g, b);
    }

    private static void finish(ClientLevel level, Stain s, float r, float g, float b) {
        // La sangre en el suelo se ve algo más oscura (empapada) que en el aire
        s.r = r * 0.8f;
        s.g = g * 0.8f;
        s.b = b * 0.8f;
        s.variant = level.random.nextInt(4);
        s.rotation = s.face == Direction.UP ? level.random.nextInt(4) : 0;
        s.born = (int) level.getGameTime();
        s.life = Config.STAIN_SECONDS.get() * 20 + level.random.nextInt(100);
        s.order = counter++;
        STAINS.add(s);
        // Demasiadas: las más viejas que aún no se están borrando empiezan a desvanecerse ya (en 1,5 s)
        int max = Config.MAX_STAINS.get();
        int alive = 0;
        for (Stain old : STAINS) {
            if (old.born + old.life - 30 > s.born) {
                alive++;
            }
        }
        for (int i = 0; i < STAINS.size() && alive > max; i++) {
            Stain old = STAINS.get(i);
            if (old.born + old.life - 30 > s.born) {
                old.life = s.born - old.born + 30;
                alive--;
            }
        }
        // Tope duro por si acaso (el doble del máximo): se quitan las más viejas del todo
        while (STAINS.size() > max * 2) {
            STAINS.remove(0);
        }
    }

    // La altura de la cara de arriba del bloque (0..1), o NaN si no vale para manchar: tiene que ser sólido, cubrir todo el
    // cuadrado del bloque (nada de vallas ni antorchas) y no tener otro bloque sólido justo encima
    static float topOf(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        VoxelShape shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty() || !level.getFluidState(pos).isEmpty()) {
            return Float.NaN;
        }
        AABB box = shape.bounds();
        if (box.minX > 0.02 || box.minZ > 0.02 || box.maxX < 0.98 || box.maxZ < 0.98) {
            return Float.NaN;
        }
        float top = (float) box.maxY;
        if (top > 1.001f) {
            return Float.NaN;
        }
        if (top >= 0.999f) {
            BlockPos above = pos.above();
            BlockState up = level.getBlockState(above);
            if (up.isSolidRender(level, above) || !level.getFluidState(above).isEmpty()) {
                return Float.NaN;
            }
        }
        return top;
    }

    // Parte el cuadrado de la mancha en los bloques que toca y se queda solo con los que tienen suelo a la misma altura
    private static List<Piece> groundPieces(ClientLevel level, int y, float top, double cx, double cz, float size) {
        List<Piece> out = new ArrayList<>(4);
        double half = size * 0.5;
        int x0 = Mth.floor(cx - half);
        int x1 = Mth.floor(cx + half);
        int z0 = Mth.floor(cz - half);
        int z1 = Mth.floor(cz + half);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int bx = x0; bx <= x1; bx++) {
            for (int bz = z0; bz <= z1; bz++) {
                at.set(bx, y, bz);
                float t = topOf(level, at);
                if (Float.isNaN(t) || Math.abs(t - top) > 0.01f) {
                    continue;
                }
                float a0 = (float) Math.max(bx, cx - half);
                float a1 = (float) Math.min(bx + 1, cx + half);
                float b0 = (float) Math.max(bz, cz - half);
                float b1 = (float) Math.min(bz + 1, cz + half);
                if (a1 - a0 > 0.01f && b1 - b0 > 0.01f) {
                    out.add(new Piece(a0, a1, b0, b1));
                }
            }
        }
        return out;
    }

    // Cada segundo se quitan las que ya se han desvanecido
    static void tick(ClientLevel level) {
        int now = (int) level.getGameTime();
        if (now % 20 != 0) {
            return;
        }
        STAINS.removeIf(s -> now - s.born > s.life || now < s.born - 40);
    }

    static void render(ClientLevel level, PoseStack poseStack, MultiBufferSource.BufferSource buffers, double camX, double camY, double camZ,
            float partial) {
        if (STAINS.isEmpty()) {
            return;
        }
        int now = (int) level.getGameTime();
        float time = now + partial;
        double far = 96.0 * 96.0;
        poseStack.pushPose();
        poseStack.translate(-camX, -camY, -camZ);
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        // Se dibujan agrupadas por textura (8 pasadas como mucho)
        for (int wall = 0; wall < 2; wall++) {
            for (int variant = 0; variant < 4; variant++) {
                RenderType type = RenderType.entityTranslucent(wall == 0 ? GROUND[variant] : WALL[variant]);
                VertexConsumer buffer = null;
                for (Stain s : STAINS) {
                    if (s.variant != variant || (s.face == Direction.UP) != (wall == 0)) {
                        continue;
                    }
                    double dx = (s.face.getAxis() == Direction.Axis.X ? s.plane : s.ca) - camX;
                    double dz = (s.face.getAxis() == Direction.Axis.Z ? s.plane : s.face == Direction.UP ? s.cb : s.ca) - camZ;
                    if (dx * dx + dz * dz > far) {
                        continue;
                    }
                    float age = time - s.born;
                    // Se extiende al caer (crece) y al final se desvanece
                    float grow = Mth.clamp(age / 6.0f, 0.0f, 1.0f);
                    float spread = 0.55f + 0.45f * (1.0f - (1.0f - grow) * (1.0f - grow));
                    float left = s.life - age;
                    float alpha = Mth.clamp(left / (s.life * 0.3f), 0.0f, 1.0f);
                    if (alpha <= 0.0f) {
                        continue;
                    }
                    if (now - s.lightAt > 20) {
                        s.light = LevelRenderer.getLightColor(level, s.lightPos);
                        s.lightAt = now;
                    }
                    if (buffer == null) {
                        buffer = buffers.getBuffer(type);
                    }
                    draw(buffer, pose, matrix, s, spread, alpha);
                }
                if (buffer != null) {
                    buffers.endBatch(type);
                }
            }
        }
        poseStack.popPose();
    }

    private static void draw(VertexConsumer buffer, PoseStack.Pose pose, Matrix4f matrix, Stain s, float spread, float alpha) {
        // Separada un pelín de la cara (cada mancha a una distancia distinta, para que dos encima no parpadeen)
        float lift = 0.0025f + (s.order % 24) * 0.0006f;
        float size = s.size * spread;
        float half = size * 0.5f;
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        int r = (int) (s.r * 255);
        int g = (int) (s.g * 255);
        int b = (int) (s.b * 255);
        Direction f = s.face;
        for (Piece p : s.pieces) {
            // Al crecer, el trozo se recorta también por el tamaño actual
            float a0 = (float) Math.max(p.a0, s.ca - half);
            float a1 = (float) Math.min(p.a1, s.ca + half);
            float b0 = (float) Math.max(p.b0, s.cb - half);
            float b1 = (float) Math.min(p.b1, s.cb + half);
            if (a1 <= a0 || b1 <= b0) {
                continue;
            }
            float[][] corners = { { a0, b0 }, { a0, b1 }, { a1, b1 }, { a1, b0 } };
            if (f == Direction.UP) {
                float y = (float) s.plane + lift;
                for (float[] c : corners) {
                    float[] uv = uv(c[0], c[1], s, size, false);
                    buffer.addVertex(matrix, c[0], y, c[1]).setColor(r, g, b, a).setUv(uv[0], uv[1]).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(s.light).setNormal(pose, 0, 1, 0);
                }
            } else {
                float sign = f.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : -1;
                float plane = (float) s.plane + sign * lift;
                for (float[] c : corners) {
                    float[] uv = uv(c[0], c[1], s, size, true);
                    if (f.getAxis() == Direction.Axis.Z) {
                        buffer.addVertex(matrix, c[0], c[1], plane);
                    } else {
                        buffer.addVertex(matrix, plane, c[1], c[0]);
                    }
                    buffer.setColor(r, g, b, a).setUv(uv[0], uv[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(s.light)
                            .setNormal(pose, f.getStepX(), f.getStepY(), f.getStepZ());
                }
            }
        }
    }

    // Coordenadas de textura de un punto del plano. En el suelo la textura gira de 90 en 90 grados (4 orientaciones);
    // en la pared el "abajo" de la textura (donde acaban los regueros) siempre mira al suelo
    private static float[] uv(float pa, float pb, Stain s, float size, boolean wall) {
        float u = (float) ((pa - s.ca) / size + 0.5);
        float v = (float) ((pb - s.cb) / size + 0.5);
        if (wall) {
            return new float[] { u, 1.0f - v };
        }
        return switch (s.rotation) {
            case 1 -> new float[] { 1.0f - v, u };
            case 2 -> new float[] { 1.0f - u, 1.0f - v };
            case 3 -> new float[] { v, 1.0f - u };
            default -> new float[] { u, v };
        };
    }
}
