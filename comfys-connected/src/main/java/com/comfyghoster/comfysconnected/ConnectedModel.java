package com.comfyghoster.comfysconnected;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

// EL MODELO QUE CONECTA: envuelve el modelo normal de un bloque. Antes de dibujar cada bloque del mundo, Minecraft (o Sodium) le pide sus
// "datos" (getModelData): aquí se mira qué vecinos alrededor de cada cara son del mismo bloque. Después pide sus caras (getQuads): cada cara
// con una textura con marco se parte en 4 cuartos, y cada cuarto usa la versión de la textura que le toca según sus vecinos:
//  - sin vecinos a ese lado ni encima: la esquina normal (con marco)
//  - solo el de arriba (o abajo): sin el marco de arriba/abajo
//  - solo el del lado: sin el marco de los lados
//  - los dos y también el de la diagonal: sin marco
//  - los dos pero NO el de la diagonal: sin marco salvo la esquinita (la esquina interior de un hueco)
// Fuera del mundo (en la mano, en el inventario) no hay vecinos: se dibuja como siempre
public final class ConnectedModel extends BakedModelWrapper<BakedModel> {
    // Para cada una de las 6 caras, qué vecinos están conectados: un bit por cada vecino de alrededor (ver bit())
    private static final ModelProperty<int[]> CONNECTIONS = new ModelProperty<>();

    // Las 4 versiones de cada textura con marco (en el orden de FrameAnalyzer.SUFFIXES)
    private final Map<ResourceLocation, TextureAtlasSprite[]> variants;

    public ConnectedModel(BakedModel original, Map<ResourceLocation, TextureAtlasSprite[]> variants) {
        super(original);
        this.variants = variants;
    }

    // El bit de un vecino a (dx, dy, dz) bloques
    private static int bit(int dx, int dy, int dz) {
        return 1 << ((dx + 1) * 9 + (dy + 1) * 3 + (dz + 1));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        ModelData data = super.getModelData(level, pos, state, modelData);
        Block block = state.getBlock();
        int[] masks = new int[6];
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (Direction face : Direction.values()) {
            int mask = 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        // (solo los vecinos en el plano de la cara)
                        int along = dx * face.getStepX() + dy * face.getStepY() + dz * face.getStepZ();
                        if (along != 0 || (dx == 0 && dy == 0 && dz == 0)) {
                            continue;
                        }
                        at.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                        if (level.getBlockState(at).getBlock() != block) {
                            continue;
                        }
                        // Si delante del vecino hay otro igual, su cara no se ve: no se conecta con ella
                        at.move(face);
                        if (level.getBlockState(at).getBlock() == block) {
                            continue;
                        }
                        mask |= bit(dx, dy, dz);
                    }
                }
            }
            masks[face.get3DDataValue()] = mask;
        }
        return data.derive().with(CONNECTIONS, masks).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data,
            @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
        int[] masks = data.get(CONNECTIONS);
        if (masks == null || quads.isEmpty()) {
            return quads;
        }
        List<BakedQuad> out = null;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            TextureAtlasSprite[] versions = variants.get(quad.getSprite().contents().name());
            List<BakedQuad> parts = versions == null ? null : QuadSplitter.split(quad, versions, masks[quad.getDirection().get3DDataValue()]);
            if (parts != null && out == null) {
                // (la primera cara que cambia: se copia la lista hasta aquí)
                out = new ArrayList<>(quads.size() + 8);
                out.addAll(quads.subList(0, i));
            }
            if (out != null) {
                if (parts != null) {
                    out.addAll(parts);
                } else {
                    out.add(quad);
                }
            }
        }
        return out != null ? out : quads;
    }

    // ¿Está conectado el vecino a (dx, dy, dz)? (lo usa QuadSplitter)
    static boolean connected(int mask, int dx, int dy, int dz) {
        if (Math.abs(dx) > 1 || Math.abs(dy) > 1 || Math.abs(dz) > 1) {
            return false;
        }
        return (mask & bit(dx, dy, dz)) != 0;
    }
}
