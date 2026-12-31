package com.comfyghoster.comfysatmosphere.shadow;

import java.util.Arrays;
import java.util.List;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

// Hace la malla de SOMBRA de una sección (16 x 16 x 16 bloques): las caras de los bloques que pueden tapar el sol, con la forma de su
// modelo (losas, vallas, flores...) y las coordenadas de su textura (para que los huecos de las hojas dejen pasar la luz). Solo las caras
// que se verían (no las que tocan otro bloque), y sin las caras de dentro de las copas de los árboles (hojas contra hojas)
final class SectionMesher {
    private static final Direction[] DIRECTIONS = Direction.values();
    // Cada vértice de un BakedQuad ocupa 8 enteros: x, y, z, color, u, v, luz, normal
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / 4;
    // Las secciones que quedan del todo por debajo del suelo (más de esto bajo el punto más bajo de la superficie de su trozo) no hacen
    // sombra a nada que se vea: se saltan
    private static final int UNDERGROUND = 8;

    private static final BakedQuad[] NONE = new BakedQuad[0];
    // Semilla fija para las variantes al azar de los modelos (piedra o hierba giradas...): para la sombra todas tienen la misma forma
    private static final long SEED = 42L;

    private static final RandomSource RANDOM = RandomSource.create();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos NEXT = new BlockPos.MutableBlockPos();
    // Lo que hace falta de cada estado de bloque para su sombra. Preguntárselo al modelo cuesta (y con mods que cambian los modelos, como
    // los de texturas conectadas, además crea listas nuevas en cada pregunta: basura), así que se pregunta UNA vez por estado y se recuerda.
    // Se olvida al cambiar de mundo y al recargar los recursos (F3+T), que pueden cambiar los modelos
    private static final Reference2ObjectOpenHashMap<BlockState, Shape> SHAPES = new Reference2ObjectOpenHashMap<>();

    private static final class Shape {
        // Transparente de colores (cristal tintado, hielo, miel...): no hace sombra
        final boolean translucent;
        final boolean leaves;
        // Las caras del modelo: una lista por lado (0 a 5, en el orden de Direction) y la 6 para las que no van pegadas a ningún lado.
        // En arrays (no en listas): recorrerlos no crea ningún objeto
        final BakedQuad[][] quads = new BakedQuad[7][];

        Shape(boolean translucent, boolean leaves) {
            this.translucent = translucent;
            this.leaves = leaves;
        }
    }

    private SectionMesher() {
    }

    // null = no hay nada que haga sombra en esa sección
    static MeshData build(ClientLevel level, int sx, int sy, int sz, ByteBufferBuilder bytes) {
        LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, false);
        int index = sy - level.getMinSection();
        if (chunk == null || index < 0 || index >= chunk.getSections().length) {
            return null;
        }
        LevelChunkSection section = chunk.getSection(index);
        if (section.hasOnlyAir() || buried(chunk, sy)) {
            return null;
        }
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        int bx = sx << 4;
        int by = sy << 4;
        int bz = sz << 4;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = section.getBlockState(x, y, z);
                    if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) {
                        continue;
                    }
                    Shape shape = shape(state, blocks);
                    if (shape.translucent) {
                        continue;
                    }
                    BlockPos pos = POS.set(bx + x, by + y, bz + z);
                    Vec3 offset = state.getOffset(level, pos);
                    float ox = x + (float) offset.x;
                    float oy = y + (float) offset.y;
                    float oz = z + (float) offset.z;
                    for (int f = 0; f < 6; f++) {
                        BakedQuad[] quads = shape.quads[f];
                        if (quads.length == 0) {
                            continue;
                        }
                        Direction face = DIRECTIONS[f];
                        NEXT.setWithOffset(pos, face);
                        BlockState next = level.getBlockState(NEXT);
                        if (hidden(state, next, face, level)) {
                            continue;
                        }
                        // Dentro de la copa de un árbol (hoja contra hoja) no hace falta: la luz ya la corta la hoja de fuera
                        if (shape.leaves && next.getBlock() instanceof LeavesBlock) {
                            continue;
                        }
                        emit(buffer, quads, ox, oy, oz);
                    }
                    emit(buffer, shape.quads[6], ox, oy, oz);
                }
            }
        }
        return buffer.build();
    }

    // ¿El vecino tapa esa cara? Antes se usaba Block.shouldRenderFace de Minecraft, que compara las formas exactas de las dos caras pero
    // crea un objeto nuevo por cada cara de cada bloque (una "llave" para su caché): era la mayor fuente de basura del mod. Aquí solo se
    // mira lo que el juego ya tiene apuntado para cada estado: si se funden (cristal con cristal, agua con agua) o si el vecino es un cubo
    // entero y opaco. Si el vecino tapa solo una parte (una losa, una escalera), la cara se queda: una cara escondida de más no cambia la
    // sombra, porque desde el sol solo cuenta lo que está más cerca
    private static boolean hidden(BlockState state, BlockState next, Direction face, ClientLevel level) {
        if (state.skipRendering(next, face)) {
            return true;
        }
        return next.canOcclude() && next.isSolidRender(level, NEXT);
    }

    private static Shape shape(BlockState state, BlockRenderDispatcher blocks) {
        Shape shape = SHAPES.get(state);
        if (shape == null) {
            try {
                shape = ask(state, blocks);
            } catch (RuntimeException | LinkageError e) {
                // (el modelo de otro mod no sabe responder sin sus datos: ese bloque se queda sin sombra, y no se le vuelve a preguntar)
                ComfysAtmosphere.LOGGER.debug("Comfy's Atmosphere: no shadow for {}, its model failed", state, e);
                shape = new Shape(true, false);
                Arrays.fill(shape.quads, NONE);
            }
            SHAPES.put(state, shape);
        }
        return shape;
    }

    private static Shape ask(BlockState state, BlockRenderDispatcher blocks) {
        BakedModel model = blocks.getBlockModel(state);
        RANDOM.setSeed(SEED);
        boolean translucent = model.getRenderTypes(state, RANDOM, ModelData.EMPTY).contains(RenderType.translucent());
        Shape shape = new Shape(translucent, state.getBlock() instanceof LeavesBlock);
        for (int i = 0; i < 7; i++) {
            if (translucent) {
                shape.quads[i] = NONE;
                continue;
            }
            RANDOM.setSeed(SEED);
            List<BakedQuad> list = model.getQuads(state, i < 6 ? DIRECTIONS[i] : null, RANDOM, ModelData.EMPTY, null);
            // (se copia: algunos modelos reutilizan su lista y la cambian en la siguiente pregunta)
            shape.quads[i] = list.isEmpty() ? NONE : list.toArray(NONE);
        }
        return shape;
    }

    static void forgetTypes() {
        SHAPES.clear();
    }

    private static void emit(BufferBuilder buffer, BakedQuad[] quads, float x, float y, float z) {
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertices();
            for (int i = 0; i < 4; i++) {
                int at = i * STRIDE;
                buffer.addVertex(x + Float.intBitsToFloat(data[at]), y + Float.intBitsToFloat(data[at + 1]), z + Float.intBitsToFloat(data[at + 2]))
                        .setUv(Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5]));
            }
        }
    }

    // ¿La sección queda entera muy por debajo del punto más bajo de la superficie de su trozo de mundo?
    private static boolean buried(LevelChunk chunk, int sy) {
        int lowest = Integer.MAX_VALUE;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                lowest = Math.min(lowest, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
            }
        }
        return (sy << 4) + 15 < lowest - UNDERGROUND;
    }
}
