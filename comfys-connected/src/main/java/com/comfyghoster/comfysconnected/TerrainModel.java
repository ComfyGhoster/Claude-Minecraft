package com.comfyghoster.comfysconnected;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

// EL MODELO DEL TERRENO: envuelve el modelo de un bloque del terreno y hace dos cosas (según el bloque):
//  - LADERAS (hierba, micelio, podzol): el lateral se cubre con la textura de arriba (con su tinte) cuando el bloque de abajo en diagonal, por
//    ese lado, es igual: la ladera sigue y la hierba "baja" por ella.
//  - BORDES (tierra, piedra, arena, grava...): si al lado hay un bloque que invade (hierba, arena), se le pinta encima a su cara de arriba
//    una franja irregular con la textura de ese vecino, pegada a ese lado; y una manchita en la esquina si solo lo hay en diagonal.
// En la mano y en el inventario no hay vecinos: se dibuja como siempre
public final class TerrainModel extends BakedModelWrapper<BakedModel> {
    // Laderas: un bit por lado horizontal (norte, sur, oeste, este). Bordes: qué vecino invade por cada lado y cada esquina (+1; 0 = nadie)
    private record Info(int slopes, int[] edges, int[] corners) {
        boolean anyEdge() {
            for (int e : edges) {
                if (e != 0) {
                    return true;
                }
            }
            for (int c : corners) {
                if (c != 0) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final ModelProperty<Info> INFO = new ModelProperty<>();
    private static final Direction[] SIDES = { Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST };
    // Las esquinas: noroeste, noreste, suroeste, sureste (dx, dz)
    private static final int[][] CORNERS = { { -1, -1 }, { 1, -1 }, { -1, 1 }, { 1, 1 } };
    private static final ChunkRenderTypeSet CUTOUT = ChunkRenderTypeSet.of(RenderType.cutoutMipped());

    private final boolean slopes;
    private final boolean receiver;
    // Las franjas y las manchitas de cada bloque que invade, ya en el atlas (null si no hay)
    private final TextureAtlasSprite[] edgeSprites;
    private final TextureAtlasSprite[] cornerSprites;

    public TerrainModel(BakedModel original, boolean slopes, boolean receiver, TextureAtlasSprite[] edgeSprites,
            TextureAtlasSprite[] cornerSprites) {
        super(original);
        this.slopes = slopes;
        this.receiver = receiver;
        this.edgeSprites = edgeSprites;
        this.cornerSprites = cornerSprites;
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        ModelData data = super.getModelData(level, pos, state, modelData);
        Block block = state.getBlock();
        int slopeBits = 0;
        int[] edges = new int[4];
        int[] corners = new int[4];
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        // (con nieve encima, la hierba ya no es hierba por fuera)
        boolean snowy = state.hasProperty(BlockStateProperties.SNOWY) && state.getValue(BlockStateProperties.SNOWY);
        if (slopes && !snowy && (!Config.SPEC.isLoaded() || Config.BETTER_GRASS.get())) {
            for (int i = 0; i < 4; i++) {
                Direction side = SIDES[i];
                at.setWithOffset(pos, side).move(Direction.DOWN);
                BlockState below = level.getBlockState(at);
                boolean belowSnowy = below.hasProperty(BlockStateProperties.SNOWY) && below.getValue(BlockStateProperties.SNOWY);
                if (below.getBlock() == block && !belowSnowy) {
                    slopeBits |= 1 << i;
                }
            }
        }
        if (receiver) {
            at.setWithOffset(pos, Direction.UP);
            boolean topVisible = !level.getBlockState(at).isSolidRender(level, at);
            if (topVisible) {
                for (int i = 0; i < 4; i++) {
                    at.setWithOffset(pos, SIDES[i]);
                    edges[i] = invader(level, at, block);
                }
                for (int i = 0; i < 4; i++) {
                    at.set(pos.getX() + CORNERS[i][0], pos.getY(), pos.getZ() + CORNERS[i][1]);
                    corners[i] = invader(level, at, block);
                }
            }
        }
        Info info = new Info(slopeBits, edges, corners);
        if (slopeBits == 0 && !info.anyEdge()) {
            return data;
        }
        return data.derive().with(INFO, info).build();
    }

    // Qué vecino en "at" invade a este bloque (+1), o 0. Tiene que tener su cara de arriba a la vista
    private int invader(BlockAndTintGetter level, BlockPos.MutableBlockPos at, Block receiverBlock) {
        BlockState neighbour = level.getBlockState(at);
        int index = Terrain.spreaderFor(neighbour.getBlock(), receiverBlock);
        if (index < 0 || edgeSprites[index] == null) {
            return 0;
        }
        if (neighbour.hasProperty(BlockStateProperties.SNOWY) && neighbour.getValue(BlockStateProperties.SNOWY)) {
            return 0;
        }
        at.move(Direction.UP);
        BlockState above = level.getBlockState(at);
        boolean visible = !above.isSolidRender(level, at);
        at.move(Direction.DOWN);
        return visible ? index + 1 : 0;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        Info info = data.get(INFO);
        // (las franjas tienen huecos transparentes: hace falta dibujar el bloque como "recortado")
        if (info != null && info.anyEdge()) {
            return CUTOUT;
        }
        return super.getRenderTypes(state, rand, data);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data,
            @Nullable RenderType renderType) {
        Info info = data.get(INFO);
        if (info == null || side == null || state == null) {
            return super.getQuads(state, side, rand, data, renderType);
        }
        // El modelo de siempre (sin tener en cuenta en qué capa lo pide: si lo pasamos a "recortado", todas sus caras van ahí)
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, null);
        int sideIndex = indexOf(side);
        if (sideIndex >= 0 && (info.slopes() & (1 << sideIndex)) != 0) {
            List<BakedQuad> top = super.getQuads(state, Direction.UP, rand, data, null);
            List<BakedQuad> grassy = grassySide(quads, top);
            if (grassy != null) {
                return grassy;
            }
        }
        if (side == Direction.UP && info.anyEdge() && !quads.isEmpty()) {
            List<BakedQuad> out = new ArrayList<>(quads);
            BakedQuad base = quads.get(0);
            for (int i = 0; i < 4; i++) {
                if (info.edges()[i] != 0) {
                    out.add(overlay(base, info.edges()[i] - 1, SIDES[i], null));
                }
            }
            for (int i = 0; i < 4; i++) {
                int who = info.corners()[i];
                // (la manchita de la esquina solo si no hay ya franja por ninguno de sus dos lados)
                if (who != 0 && !edgeOn(info, CORNERS[i][0], CORNERS[i][1])) {
                    out.add(overlay(base, who - 1, null, CORNERS[i]));
                }
            }
            return out;
        }
        return quads;
    }

    private static boolean edgeOn(Info info, int dx, int dz) {
        int x = dx < 0 ? 2 : 3;
        int z = dz < 0 ? 0 : 1;
        return info.edges()[x] != 0 || info.edges()[z] != 0;
    }

    private static int indexOf(Direction side) {
        for (int i = 0; i < 4; i++) {
            if (SIDES[i] == side) {
                return i;
            }
        }
        return -1;
    }

    // El lateral cubierto con la textura de arriba: la misma forma que el lateral de siempre, con cada cara de arriba (su textura y su tinte)
    private static List<BakedQuad> grassySide(List<BakedQuad> sideQuads, List<BakedQuad> topQuads) {
        if (sideQuads.isEmpty() || topQuads.isEmpty()) {
            return null;
        }
        BakedQuad shape = sideQuads.get(0);
        TextureAtlasSprite from = shape.getSprite();
        int[] data = shape.getVertices();
        List<BakedQuad> out = new ArrayList<>(topQuads.size());
        for (BakedQuad top : topQuads) {
            TextureAtlasSprite sprite = top.getSprite();
            int[] copy = data.clone();
            for (int i = 0; i < 4; i++) {
                int o = i * 8;
                float lu = (Float.intBitsToFloat(data[o + 4]) - from.getU0()) / (from.getU1() - from.getU0());
                float lv = (Float.intBitsToFloat(data[o + 5]) - from.getV0()) / (from.getV1() - from.getV0());
                copy[o + 4] = Float.floatToRawIntBits(sprite.getU(lu));
                copy[o + 5] = Float.floatToRawIntBits(sprite.getV(lv));
            }
            out.add(new BakedQuad(copy, top.getTintIndex(), shape.getDirection(), sprite, shape.isShade(), shape.hasAmbientOcclusion()));
        }
        return out;
    }

    // Una franja (side != null) o una manchita de esquina (corner != null) sobre la cara de arriba "base". Las coordenadas de la textura se
    // sacan de la posición de cada esquina: así el lado con dientes (v = 0) queda pegado al vecino que invade
    private BakedQuad overlay(BakedQuad base, int spreader, @Nullable Direction side, int @Nullable [] corner) {
        TextureAtlasSprite sprite = side != null ? edgeSprites[spreader] : cornerSprites[spreader];
        int[] copy = base.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int o = i * 8;
            float x = Float.intBitsToFloat(copy[o]);
            float z = Float.intBitsToFloat(copy[o + 2]);
            float u;
            float v;
            if (side != null) {
                switch (side) {
                    case NORTH -> {
                        u = x;
                        v = z;
                    }
                    case SOUTH -> {
                        u = 1.0f - x;
                        v = 1.0f - z;
                    }
                    case WEST -> {
                        u = 1.0f - z;
                        v = x;
                    }
                    default -> {
                        u = z;
                        v = 1.0f - x;
                    }
                }
            } else {
                u = corner[0] < 0 ? x : 1.0f - x;
                v = corner[1] < 0 ? z : 1.0f - z;
            }
            copy[o + 4] = Float.floatToRawIntBits(sprite.getU(u));
            copy[o + 5] = Float.floatToRawIntBits(sprite.getV(v));
            // (sin el color que trajera la cara de debajo: el tinte lo pone el color del bloque)
            copy[o + 3] = -1;
        }
        int tint = Terrain.SPREADERS.get(spreader).tinted() ? Terrain.GRASS_TINT : -1;
        return new BakedQuad(copy, tint, Direction.UP, sprite, base.isShade(), base.hasAmbientOcclusion());
    }
}
