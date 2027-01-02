package com.comfyghoster.comfysatlas.client.map;

import java.util.ArrayDeque;

import com.comfyghoster.comfysatlas.Config;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

// EL DIBUJANTE DEL MAPA. Mira los trozos (chunks) que el cliente tiene cargados y los "dibuja" en las regiones, poco a poco: unos pocos
// trozos por tick (opción chunksPerTick), nunca todo de golpe. Cola: los trozos recién cargados; y además, uno por tick de los que
// rodean al jugador (así lo que construyes o rompes cerca aparece en el mapa en un par de segundos).
//
// Estilo MAQUETA (idea general de mapas con relieve, sin copiar a nadie):
//  - color de cada bloque (BlockColorCache) visto desde arriba
//  - SOMBREADO según la altura, con la luz desde el noroeste: las laderas que miran al noroeste se aclaran, las otras se oscurecen,
//    y lo que queda detrás de un escalón recibe sombra; lo alto un poco más claro
//  - AGUA con degradado de profundidad (clara en la orilla, oscura en lo hondo) y una línea de espuma en la costa
//  - HOJAS con volumen (copas con luz y sombra moteadas)
//  - todo pasado a "tinta sobre papel": colores algo más cálidos y suaves
//  - en dimensiones con techo (el Nether), un CORTE a la altura del jugador: se ve el suelo de tu cueva, no el techo de roca
public final class MapScanner {
    private static final ArrayDeque<Long> QUEUE = new ArrayDeque<>();
    private static final LongOpenHashSet QUEUED = new LongOpenHashSet();
    private static int ringIndex;
    private static int lastCutY = Integer.MIN_VALUE;

    // Tipos de columna
    private static final int LAND = 0, WATER = 1, LEAVES = 2, LAVA = 3, NONE = 4;

    // Resultados de la columna que se está mirando (todo en el hilo principal, así que pueden ser compartidos)
    private static int colHeight, colColor, colDepth, colKind;
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private MapScanner() {
    }

    public static void reset() {
        QUEUE.clear();
        QUEUED.clear();
        lastCutY = Integer.MIN_VALUE;
    }

    public static void enqueue(ChunkPos pos) {
        long key = pos.toLong();
        if (QUEUED.add(key)) {
            QUEUE.add(key);
        }
    }

    // (solo si se ve desde arriba: lo de dentro de la tierra no sale en el mapa)
    public static void blockChanged(ClientLevel level, BlockPos pos) {
        if (!level.dimensionType().hasCeiling() && pos.getY() + 1 < level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ())) {
            return;
        }
        long key = new ChunkPos(pos).toLong();
        if (QUEUED.add(key)) {
            QUEUE.addFirst(key);
        }
    }

    public static int pending() {
        return QUEUE.size();
    }

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || MapStore.dimension() == null) {
            return;
        }
        boolean ceiling = level.dimensionType().hasCeiling();
        int cutY = mc.player.getBlockY() + 2;
        // En el Nether, si subes o bajas bastante, se vuelve a dibujar lo de alrededor con el nuevo corte
        if (ceiling && Math.abs(cutY - lastCutY) > 4) {
            lastCutY = cutY;
            ChunkPos center = mc.player.chunkPosition();
            for (int dz = -6; dz <= 6; dz++) {
                for (int dx = -6; dx <= 6; dx++) {
                    enqueue(new ChunkPos(center.x + dx, center.z + dz));
                }
            }
        }
        int shading = Config.SHADING.get();
        int budget = Config.CHUNKS_PER_TICK.get();
        while (budget > 0 && !QUEUE.isEmpty()) {
            long key = QUEUE.poll();
            QUEUED.remove(key);
            LevelChunk chunk = level.getChunkSource().getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false);
            if (chunk != null && !chunk.isEmpty()) {
                scanChunk(level, chunk, shading, ceiling, ceiling ? lastCutY : 0);
                budget--;
            }
        }
        // Repaso continuo de los trozos de alrededor (7x7), uno por tick
        ChunkPos center = mc.player.chunkPosition();
        int side = 7;
        ringIndex = (ringIndex + 1) % (side * side);
        int dx = ringIndex % side - side / 2, dz = ringIndex / side - side / 2;
        LevelChunk chunk = level.getChunkSource().getChunk(center.x + dx, center.z + dz, ChunkStatus.FULL, false);
        if (chunk != null && !chunk.isEmpty()) {
            scanChunk(level, chunk, shading, ceiling, ceiling ? lastCutY : 0);
        }
    }

    // ---------- un trozo ----------

    private static final int[] HEIGHTS = new int[18 * 18];
    private static final int[] COLORS = new int[16 * 16];
    private static final int[] DEPTHS = new int[16 * 16];
    private static final int[] KINDS = new int[18 * 18];

    static void scanChunk(ClientLevel level, LevelChunk chunk, int shading, boolean ceiling, int cutY) {
        ChunkPos pos = chunk.getPos();
        int bx = pos.getMinBlockX(), bz = pos.getMinBlockZ();
        MapRegion region = MapStore.getOrCreate(bx >> MapRegion.SHIFT, bz >> MapRegion.SHIFT);
        if (region == null) {
            return;
        }
        // Las 16x16 columnas del trozo, y alrededor un borde de 1 (de los trozos vecinos, si están) para el sombreado
        for (int z = -1; z <= 16; z++) {
            for (int x = -1; x <= 16; x++) {
                int i = (z + 1) * 18 + (x + 1);
                boolean inside = x >= 0 && x < 16 && z >= 0 && z < 16;
                LevelChunk source = chunk;
                if (!inside) {
                    source = level.getChunkSource().getChunk((bx + x) >> 4, (bz + z) >> 4, ChunkStatus.FULL, false);
                    if (source == null || source.isEmpty()) {
                        HEIGHTS[i] = Integer.MIN_VALUE;
                        KINDS[i] = NONE;
                        continue;
                    }
                }
                column(level, source, bx + x, bz + z, ceiling, cutY, inside);
                HEIGHTS[i] = colHeight;
                KINDS[i] = colKind;
                if (inside) {
                    COLORS[z * 16 + x] = colColor;
                    DEPTHS[z * 16 + x] = colDepth;
                }
            }
        }
        int ox = bx & (MapRegion.SIZE - 1), oz = bz & (MapRegion.SIZE - 1);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = (z + 1) * 18 + (x + 1);
                int kind = KINDS[i];
                int argb;
                if (kind == NONE) {
                    argb = 0;
                } else {
                    argb = shade(level, bx + x, bz + z, i, kind, COLORS[z * 16 + x], DEPTHS[z * 16 + x], shading);
                }
                region.setArgb(ox + x, oz + z, argb);
            }
        }
    }

    // Mira una columna de bloques desde arriba: rellena colHeight, colKind y (si full) colColor y colDepth
    private static void column(ClientLevel level, LevelChunk chunk, int wx, int wz, boolean ceiling, int cutY, boolean full) {
        int minY = level.getMinBuildHeight();
        int y;
        if (ceiling) {
            // Corte: desde un poco por encima del jugador, se baja por la roca hasta el aire, y por el aire hasta el suelo
            y = Math.min(cutY, level.getMaxBuildHeight() - 1);
            int guard = 0;
            POS.set(wx, y, wz);
            while (y > minY && !chunk.getBlockState(POS.setY(y)).isAir() && guard++ < 64) {
                y--;
            }
        } else {
            y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, wx & 15, wz & 15);
        }
        colDepth = 0;
        colKind = NONE;
        colColor = 0;
        int guard = 0;
        while (y >= minY && guard++ < 320) {
            POS.set(wx, y, wz);
            BlockState state = chunk.getBlockState(POS);
            if (state.isAir()) {
                y--;
                continue;
            }
            if (state.getFluidState().is(FluidTags.WATER)) {
                colHeight = y;
                colKind = WATER;
                // Profundidad: cuántos bloques de agua hay debajo
                int depth = 0;
                while (depth < 32 && y > minY && chunk.getBlockState(POS.setY(y)).getFluidState().is(FluidTags.WATER)) {
                    y--;
                    depth++;
                }
                colDepth = depth;
                if (full) {
                    BlockState floor = chunk.getBlockState(POS.setY(y));
                    colColor = floor.isAir() ? 0xFF404850 : BlockColorCache.color(floor, level, POS);
                }
                return;
            }
            if (state.getFluidState().is(FluidTags.LAVA)) {
                colHeight = y;
                colKind = LAVA;
                colColor = 0xFFE0641C;
                return;
            }
            MapColor mapColor = state.getMapColor(level, POS);
            if (mapColor == MapColor.NONE) {
                y--;
                continue;
            }
            // Hierba alta, helechos...: se mira el suelo de debajo (las flores sí se ven, son motas de color)
            if (state.canBeReplaced() && !state.is(BlockTags.FLOWERS) && !state.is(net.minecraft.world.level.block.Blocks.SNOW)) {
                y--;
                continue;
            }
            colHeight = y;
            colKind = state.is(BlockTags.LEAVES) ? LEAVES : LAND;
            if (full) {
                colColor = BlockColorCache.color(state, level, POS);
            }
            return;
        }
        colHeight = minY;
    }

    // El color final de un punto (ARGB), con relieve, agua, hojas y el tono de papel
    private static int shade(ClientLevel level, int wx, int wz, int i, int kind, int color, int depth, int shading) {
        int h = HEIGHTS[i];
        int hn = neighbor(i - 18, h), hw = neighbor(i - 1, h), hnw = neighbor(i - 19, h);
        int hs = neighbor(i + 18, h), he = neighbor(i + 1, h);
        float r = (color >> 16) & 255, g = (color >> 8) & 255, b = color & 255;
        if (kind == WATER) {
            POS.set(wx, h, wz);
            int tint = BiomeColors.getAverageWaterColor(level, POS);
            float tr = (tint >> 16) & 255, tg = (tint >> 8) & 255, tb = tint & 255;
            // Poco hondo: se ve el fondo teñido; hondo: azul oscuro
            float t = Mth.sqrt(Math.min(depth, 20) / 20f);
            float sr = r * 0.45f + tr * 0.55f, sg = g * 0.45f + tg * 0.55f, sb = b * 0.45f + tb * 0.55f;
            float dr = tr * 0.42f, dg = tg * 0.5f, db = tb * 0.68f;
            r = sr + (dr - sr) * t;
            g = sg + (dg - sg) * t;
            b = sb + (db - sb) * t;
            // Espuma en la orilla (si al lado hay tierra)
            if (depth <= 3 && (isLand(i - 18) || isLand(i + 18) || isLand(i - 1) || isLand(i + 1))) {
                r = r * 0.7f + 235 * 0.3f;
                g = g * 0.7f + 238 * 0.3f;
                b = b * 0.7f + 230 * 0.3f;
            } else if (((wx * 7 + wz * 3) & 15) == 0 && depth > 3) {
                // Algún brillo suelto en el agua honda
                r *= 1.12f;
                g *= 1.12f;
                b *= 1.1f;
            }
        } else if (kind == LAVA) {
            float glow = 0.9f + 0.2f * hashNoise(wx, wz);
            r *= glow;
            g *= glow;
        } else if (shading > 0) {
            float f;
            if (shading == 1) {
                f = 1 + Mth.clamp((h - hn) + (h - hw), -6, 6) * 0.045f;
            } else {
                float slope = (h - hn) + (h - hw) + 0.5f * (h - hnw) - 0.35f * ((h - hs) + (h - he));
                f = 1 + Mth.clamp(slope, -8, 8) * 0.032f;
                // Sombra detrás de un escalón (lo que queda al sureste de algo más alto)
                if (hn > h + 1 || hw > h + 1 || hnw > h + 2) {
                    f *= 0.84f;
                }
                // Lo alto, un poco más claro (como las maquetas pintadas)
                f *= 0.94f + Mth.clamp((h - 50) / 160f, 0f, 1f) * 0.14f;
            }
            if (kind == LEAVES) {
                // Copas con volumen: motas de luz y sombra
                float n = hashNoise(wx, wz);
                f *= 0.92f + n * 0.24f;
                if (h > hs + 2 || h > he + 2) {
                    f *= 1.08f;
                }
            }
            r *= f;
            g *= f;
            b *= f;
            // Curvas de nivel (cada 16 bloques), finas, a tinta
            if (shading >= 3 && kind == LAND && ((h >> 4) != (hn >> 4) || (h >> 4) != (hw >> 4))) {
                r = r * 0.6f + 70 * 0.4f;
                g = g * 0.6f + 52 * 0.4f;
                b = b * 0.6f + 34 * 0.4f;
            }
        }
        // Tinta sobre papel: algo más cálido y menos saturado
        float gray = r * 0.3f + g * 0.59f + b * 0.11f;
        r = (r * 0.94f + gray * 0.06f) * 0.98f + 8;
        g = (g * 0.94f + gray * 0.06f) * 0.96f + 6;
        b = (b * 0.94f + gray * 0.06f) * 0.88f + 3;
        return 0xFF000000 | BlockColorCache.clamp(r) << 16 | BlockColorCache.clamp(g) << 8 | BlockColorCache.clamp(b);
    }

    private static int neighbor(int i, int fallback) {
        int h = HEIGHTS[i];
        return h == Integer.MIN_VALUE ? fallback : h;
    }

    private static boolean isLand(int i) {
        int k = KINDS[i];
        return k == LAND || k == LEAVES;
    }

    private static float hashNoise(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }
}
