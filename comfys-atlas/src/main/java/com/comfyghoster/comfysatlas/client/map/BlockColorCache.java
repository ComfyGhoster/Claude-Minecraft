package com.comfyghoster.comfysatlas.client.map;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.data.ModelData;

// EL COLOR DE CADA BLOQUE visto desde arriba. Base: el color MEDIO de la textura de su cara de arriba (así la arena es arena y el musgo
// es musgo, no el color plano de los mapas de Minecraft); si el bloque se tiñe según el bioma (hierba, hojas), se multiplica por ese
// tinte. Sin textura (raro), el MapColor de Minecraft. Se calcula una vez por estado de bloque y se guarda (las texturas de Minecraft
// no cambian salvo al recargar paquetes, y entonces se vacía la caché)
public final class BlockColorCache {
    // ARGB del color medio de la textura, y si se tiñe (y con qué índice). tint = -1: sin tinte
    private record Entry(int rgb, int tint) {
    }

    private static final Map<BlockState, Entry> CACHE = new IdentityHashMap<>();
    private static final Map<TextureAtlasSprite, Integer> SPRITES = new IdentityHashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private BlockColorCache() {
    }

    public static void clear() {
        CACHE.clear();
        SPRITES.clear();
    }

    // ARGB (alfa 255) del bloque en ese sitio, ya con el tinte del bioma
    public static int color(BlockState state, BlockGetter level, BlockPos pos) {
        Entry entry = CACHE.get(state);
        if (entry == null) {
            entry = compute(state, level, pos);
            CACHE.put(state, entry);
        }
        if (entry.tint < 0) {
            return entry.rgb;
        }
        int tint = Minecraft.getInstance().getBlockColors().getColor(state, level instanceof net.minecraft.world.level.BlockAndTintGetter t ? t : null,
                pos, entry.tint);
        if (tint == -1) {
            return entry.rgb;
        }
        return multiply(entry.rgb, tint);
    }

    private static Entry compute(BlockState state, BlockGetter level, BlockPos pos) {
        try {
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
            RANDOM.setSeed(42L);
            List<BakedQuad> quads = model.getQuads(state, Direction.UP, RANDOM, ModelData.EMPTY, null);
            if (quads.isEmpty()) {
                RANDOM.setSeed(42L);
                quads = model.getQuads(state, null, RANDOM, ModelData.EMPTY, null);
            }
            TextureAtlasSprite sprite;
            int tint = -1;
            if (!quads.isEmpty()) {
                BakedQuad quad = quads.get(0);
                sprite = quad.getSprite();
                if (quad.isTinted()) {
                    tint = quad.getTintIndex();
                }
            } else {
                sprite = model.getParticleIcon(ModelData.EMPTY);
            }
            Integer average = SPRITES.computeIfAbsent(sprite, BlockColorCache::average);
            if (average != null && average != 0) {
                return new Entry(saturate(average, 1.12f), tint);
            }
        } catch (RuntimeException e) {
            // (un modelo raro de otro mod: se usa el color del mapa)
        }
        MapColor mapColor = state.getMapColor(level, pos);
        return new Entry(0xFF000000 | mapColor.col, -1);
    }

    // El color medio de los píxeles visibles del primer fotograma
    private static Integer average(TextureAtlasSprite sprite) {
        SpriteContents contents = sprite.contents();
        NativeImage image = contents.getOriginalImage();
        long r = 0, g = 0, b = 0, n = 0;
        int w = Math.min(contents.width(), image.getWidth());
        int h = Math.min(contents.height(), image.getHeight());
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int abgr = image.getPixelRGBA(x, y);
                if ((abgr >>> 24) < 128) {
                    continue;
                }
                r += abgr & 255;
                g += (abgr >> 8) & 255;
                b += (abgr >> 16) & 255;
                n++;
            }
        }
        if (n == 0) {
            return 0;
        }
        return 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    static int multiply(int argb, int tint) {
        int r = ((argb >> 16) & 255) * ((tint >> 16) & 255) / 255;
        int g = ((argb >> 8) & 255) * ((tint >> 8) & 255) / 255;
        int b = (argb & 255) * (tint & 255) / 255;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static int saturate(int argb, float amount) {
        float r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        float gray = r * 0.3f + g * 0.59f + b * 0.11f;
        r = gray + (r - gray) * amount;
        g = gray + (g - gray) * amount;
        b = gray + (b - gray) * amount;
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
}
