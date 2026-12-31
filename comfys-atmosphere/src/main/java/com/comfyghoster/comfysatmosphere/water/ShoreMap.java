package com.comfyghoster.comfysatmosphere.water;

import java.util.Arrays;
import java.util.List;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

// EL MAPA DE LA COSTA para la simulación de las olas (ver ShoreWaves). Cada dos segundos se mira la superficie alrededor del jugador,
// una columna por bloque, y se guarda lo que la física necesita para no preguntar al mundo miles de veces por tick:
// - qué es cada columna: mar (agua de océano/playa conectada a mar abierto), tierra u otra agua (ríos, lagos, la que pone el jugador);
// - la altura del agua y la del suelo, esta última en una rejilla de 4 x 4 por bloque leída de las FORMAS DE COLISIÓN reales (losas,
//   escaleras, rocas...), para que el agua choque y suba por los bloques tal y como son;
// - la distancia de cada columna de mar a la tierra y de cada columna de tierra al mar, y hacia dónde queda la orilla (la "normal");
// - la luz y el color del agua del bioma, para dibujar.
// Todo en coordenadas LOCALES: la columna (0, 0) es el bloque (ox, oz) del mundo. Así las partículas pueden usar float sin perder
// precisión aunque el jugador esté a millones de bloques del centro del mundo.
final class ShoreMap {
    // Subceldas por bloque de la altura del suelo (4 = cada 4 píxeles) y celdas por bloque del mapa de arena mojada (8 = cada 2 píxeles)
    static final int SUB = 4;
    static final int WET = 8;

    static final byte NONE = 0;
    static final byte SEA = 1;
    static final byte LAND = 2;
    static final byte OTHER_WATER = 3;
    // (solo durante la búsqueda: agua aún sin saber si es mar)
    private static final byte CANDIDATE = 4;

    private static final float INF = 1.0e6f;

    int ox;
    int oz;
    int n;
    boolean valid;

    byte[] type = new byte[0];
    // La altura de la superficie del agua (columnas de agua)
    float[] waterY = new float[0];
    // Mar: distancia (de centro a centro de bloque) a la tierra más cercana. Tierra: distancia al mar
    float[] dist = new float[0];
    // Mar: hacia la tierra. Tierra: hacia el mar
    float[] nx = new float[0];
    float[] nz = new float[0];
    float[] light = new float[0];
    float[] blockLight = new float[0];
    int[] color = new int[0];
    // La altura del suelo (lo alto de lo sólido) en la rejilla de SUB x SUB por bloque
    float[] ground = new float[0];
    // La arena mojada: cuánto le queda por secarse (0 = seca), y la lista de las celdas mojadas (para no recorrer el mapa entero)
    byte[] wet = new byte[0];
    int[] wetList = new int[256];
    int wetCount;
    // Las columnas de mar cerca de la orilla, donde nacen y rompen las olas
    int[] emitters = new int[64];
    int emitterCount;

    // La columna de un punto (local), o -1 si está fuera del mapa
    int column(float x, float z) {
        int cx = (int) Math.floor(x);
        int cz = (int) Math.floor(z);
        if (cx < 0 || cz < 0 || cx >= n || cz >= n) {
            return -1;
        }
        return cx + cz * n;
    }

    // La altura del suelo en un punto (local), o NaN fuera del mapa
    float groundAt(float x, float z) {
        int m = n * SUB;
        int gx = (int) Math.floor(x * SUB);
        int gz = (int) Math.floor(z * SUB);
        if (gx < 0 || gz < 0 || gx >= m || gz >= m) {
            return Float.NaN;
        }
        return ground[gx + gz * m];
    }

    // El agua moja la arena (2 x 2 píxeles) en un punto (local)
    void markWet(float x, float z) {
        int m = n * WET;
        int wx = (int) Math.floor(x * WET);
        int wz = (int) Math.floor(z * WET);
        if (wx < 0 || wz < 0 || wx >= m || wz >= m) {
            return;
        }
        int i = wx + wz * m;
        if (wet[i] == 0) {
            if (wetCount == wetList.length) {
                wetList = Arrays.copyOf(wetList, wetCount * 2);
            }
            wetList[wetCount++] = i;
        }
        wet[i] = (byte) 255;
    }

    // Se seca poco a poco: unos 6 segundos desde que pasó el agua
    void dryTick() {
        for (int k = wetCount - 1; k >= 0; k--) {
            int i = wetList[k];
            int v = (wet[i] & 255) - 2;
            if (v <= 0) {
                wet[i] = 0;
                wetList[k] = wetList[--wetCount];
            } else {
                wet[i] = (byte) v;
            }
        }
    }

    void clear() {
        valid = false;
        row = -1;
        emitterCount = 0;
        if (wet.length > 0) {
            Arrays.fill(wet, (byte) 0);
        }
        wetCount = 0;
    }

    private void allocate(int size) {
        if (size == n && type.length == size * size) {
            return;
        }
        n = size;
        int c = size * size;
        type = new byte[c];
        waterY = new float[c];
        dist = new float[c];
        nx = new float[c];
        nz = new float[c];
        light = new float[c];
        blockLight = new float[c];
        color = new int[c];
        ground = new float[c * SUB * SUB];
        wet = new byte[c * WET * WET];
        wetCount = 0;
    }

    private static boolean coastal(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) || biome.is(Biomes.STONY_SHORE);
    }

    // LA BÚSQUEDA VA REPARTIDA EN VARIOS TICKS (unas filas cada vez), en un mapa aparte del que está usando la física; al acabar se
    // cambian (ver ShoreWaves). Así nunca hay un tirón de varios milisegundos en un solo tick
    private int camY;
    private int row = -1;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos up = new BlockPos.MutableBlockPos();

    boolean building() {
        return row >= 0;
    }

    // Empieza a buscar la costa alrededor de (cx, cz) con ese radio
    void begin(int cx, int cz, int camY, int radius) {
        valid = false;
        allocate(2 * radius + 1);
        ox = cx - radius;
        oz = cz - radius;
        this.camY = camY;
        row = 0;
    }

    // Unas cuantas filas más; true cuando el mapa está terminado
    boolean step(ClientLevel level, int rows) {
        int gw = n * SUB;
        for (int k = 0; k < rows && row < n; k++, row++) {
            scanRow(level, row, gw);
        }
        if (row < n) {
            return false;
        }
        connectSea();
        distances();
        findFloors(level, gw);
        collectEmitters();
        row = -1;
        valid = true;
        return true;
    }

    // Se queda con la arena mojada del mapa anterior (si cubre el mismo sitio) o empieza seca
    void takeWet(ShoreMap old) {
        if (old.valid && old.ox == ox && old.oz == oz && old.n == n) {
            byte[] w = wet;
            wet = old.wet;
            old.wet = w;
            int[] l = wetList;
            wetList = old.wetList;
            old.wetList = l;
            wetCount = old.wetCount;
            old.wetCount = 0;
            Arrays.fill(old.wet, (byte) 0);
        } else {
            Arrays.fill(wet, (byte) 0);
            wetCount = 0;
        }
    }

    private void scanRow(ClientLevel level, int z, int gw) {
        {
            for (int x = 0; x < n; x++) {
                int i = x + z * n;
                int wx = ox + x;
                int wz = oz + z;
                // Lo más alto que frena el movimiento o es líquido; se bajan las hojas y lo que no tiene colisión (la hierba alta...)
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz) - 1;
                pos.set(wx, top, wz);
                BlockState state = level.getBlockState(pos);
                FluidState fluid = state.getFluidState();
                for (int guard = 0; guard < 24 && fluid.isEmpty()
                        && (state.is(BlockTags.LEAVES) || state.getCollisionShape(level, pos).isEmpty()); guard++) {
                    pos.move(Direction.DOWN);
                    state = level.getBlockState(pos);
                    fluid = state.getFluidState();
                }
                int y = pos.getY();
                up.set(wx, y + 1, wz);
                light[i] = level.getBrightness(LightLayer.SKY, up) / 15.0f;
                blockLight[i] = level.getBrightness(LightLayer.BLOCK, up) / 15.0f;
                color[i] = BiomeColors.getAverageWaterColor(level, pos);
                if (Math.abs(y - camY) > 40 || (!fluid.isEmpty() && !fluid.is(FluidTags.WATER))) {
                    type[i] = NONE;
                    fillGround(x, z, y + 1.0f, gw);
                    continue;
                }
                if (!fluid.isEmpty()) {
                    // Agua: de momento candidata a mar (hace falta ver si es de océano y si está conectada a mar abierto)
                    waterY[i] = y + fluid.getHeight(level, pos);
                    type[i] = coastal(level.getBiome(pos)) && fluid.isSource() ? CANDIDATE : OTHER_WATER;
                    // (el fondo se busca después, solo cerca de la orilla; mientras, a 8 bloques)
                    fillGround(x, z, waterY[i] - 8.0f, gw);
                    continue;
                }
                type[i] = LAND;
                VoxelShape shape = state.getCollisionShape(level, pos);
                List<AABB> boxes = shape.toAabbs();
                if (boxes.size() == 1 && boxes.get(0).minX <= 0.0 && boxes.get(0).maxX >= 1.0 && boxes.get(0).minZ <= 0.0
                        && boxes.get(0).maxZ >= 1.0) {
                    // Un bloque entero (o una losa entera): la misma altura en toda la columna
                    fillGround(x, z, (float) (y + boxes.get(0).maxY), gw);
                    continue;
                }
                // Formas parciales (escaleras, losas, vallas...): la altura de cada subcelda es lo más alto de las cajas que la cubren en su
                // centro; donde no hay caja, el suelo es la cara de arriba del bloque de debajo
                for (int sz = 0; sz < SUB; sz++) {
                    for (int sx = 0; sx < SUB; sx++) {
                        double px = (sx + 0.5) / SUB;
                        double pz = (sz + 0.5) / SUB;
                        float h = y;
                        for (AABB b : boxes) {
                            if (px >= b.minX && px <= b.maxX && pz >= b.minZ && pz <= b.maxZ) {
                                h = Math.max(h, (float) (y + b.maxY));
                            }
                        }
                        ground[(x * SUB + sx) + (z * SUB + sz) * gw] = h;
                    }
                }
            }
        }
    }

    private void fillGround(int x, int z, float h, int gw) {
        for (int sz = 0; sz < SUB; sz++) {
            int row = (z * SUB + sz) * gw + x * SUB;
            for (int sx = 0; sx < SUB; sx++) {
                ground[row + sx] = h;
            }
        }
    }

    // SOLO MAR ABIERTO: cada mancha de agua candidata (conectada por los lados) es mar si es grande o llega al borde del mapa (sigue más
    // allá). Así el agua de un charco, una piscina o un estanque dentro de un bioma de océano no tiene olas
    private int[] queue = new int[0];

    private void connectSea() {
        int c = n * n;
        if (queue.length < c) {
            queue = new int[c];
        }
        for (int s = 0; s < c; s++) {
            if (type[s] != CANDIDATE) {
                continue;
            }
            // Se marca la mancha entera como OTHER_WATER mientras se recorre; si resulta ser mar, se repinta
            int head = 0;
            int tail = 0;
            queue[tail++] = s;
            type[s] = OTHER_WATER;
            boolean border = false;
            while (head < tail) {
                int i = queue[head++];
                int x = i % n;
                int z = i / n;
                if (x == 0 || z == 0 || x == n - 1 || z == n - 1) {
                    border = true;
                }
                if (x > 0 && type[i - 1] == CANDIDATE) {
                    type[i - 1] = OTHER_WATER;
                    queue[tail++] = i - 1;
                }
                if (x < n - 1 && type[i + 1] == CANDIDATE) {
                    type[i + 1] = OTHER_WATER;
                    queue[tail++] = i + 1;
                }
                if (z > 0 && type[i - n] == CANDIDATE) {
                    type[i - n] = OTHER_WATER;
                    queue[tail++] = i - n;
                }
                if (z < n - 1 && type[i + n] == CANDIDATE) {
                    type[i + n] = OTHER_WATER;
                    queue[tail++] = i + n;
                }
            }
            if ((border && tail >= 40) || tail >= 300) {
                for (int k = 0; k < tail; k++) {
                    type[queue[k]] = SEA;
                }
            }
        }
    }

    // Las distancias (transformada de distancia "chamfer": dos pasadas, pasos rectos de 1 y diagonales de raíz de 2) y las normales
    private float[] tmp = new float[0];
    private float[] gx = new float[0];
    private float[] gz = new float[0];

    private void distances() {
        int c = n * n;
        if (tmp.length < c) {
            tmp = new float[c];
            gx = new float[c];
            gz = new float[c];
        }
        // El mar: distancia a la tierra
        for (int i = 0; i < c; i++) {
            dist[i] = type[i] == LAND ? 0.0f : INF;
        }
        chamfer(dist);
        // La tierra: distancia al mar
        for (int i = 0; i < c; i++) {
            tmp[i] = type[i] == SEA ? 0.0f : INF;
        }
        chamfer(tmp);
        // Las normales: el mar mira hacia donde baja su distancia a la tierra; la tierra, hacia donde baja la suya al mar
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                int i = x + z * n;
                if (type[i] != LAND && type[i] != SEA) {
                    gx[i] = 0.0f;
                    gz[i] = 0.0f;
                    continue;
                }
                float[] d = type[i] == LAND ? tmp : dist;
                float own = d[i];
                float l = x > 0 ? Math.min(d[i - 1], own + 1.0f) : own;
                float r = x < n - 1 ? Math.min(d[i + 1], own + 1.0f) : own;
                float b = z > 0 ? Math.min(d[i - n], own + 1.0f) : own;
                float f = z < n - 1 ? Math.min(d[i + n], own + 1.0f) : own;
                gx[i] = l - r;
                gz[i] = b - f;
            }
        }
        for (int i = 0; i < c; i++) {
            if (type[i] == LAND) {
                dist[i] = tmp[i];
            }
        }
        // Suavizadas con las vecinas del mismo tipo (5 x 5): así la orilla en escalera de bloques da una dirección redondeada
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                int i = x + z * n;
                byte t = type[i];
                float sx = 0.0f;
                float sz = 0.0f;
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        int xx = x + dx;
                        int zz = z + dz;
                        if (xx < 0 || zz < 0 || xx >= n || zz >= n) {
                            continue;
                        }
                        int j = xx + zz * n;
                        if (type[j] == t) {
                            float w = 3.0f - Math.max(Math.abs(dx), Math.abs(dz));
                            sx += gx[j] * w;
                            sz += gz[j] * w;
                        }
                    }
                }
                float len = (float) Math.sqrt(sx * sx + sz * sz);
                if (len > 1.0e-3f) {
                    nx[i] = sx / len;
                    nz[i] = sz / len;
                } else {
                    nx[i] = 0.0f;
                    nz[i] = 0.0f;
                }
            }
        }
    }

    private void chamfer(float[] d) {
        final float a = 1.0f;
        final float b = 1.41421356f;
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                int i = x + z * n;
                float v = d[i];
                if (x > 0) {
                    v = Math.min(v, d[i - 1] + a);
                }
                if (z > 0) {
                    v = Math.min(v, d[i - n] + a);
                    if (x > 0) {
                        v = Math.min(v, d[i - n - 1] + b);
                    }
                    if (x < n - 1) {
                        v = Math.min(v, d[i - n + 1] + b);
                    }
                }
                d[i] = v;
            }
        }
        for (int z = n - 1; z >= 0; z--) {
            for (int x = n - 1; x >= 0; x--) {
                int i = x + z * n;
                float v = d[i];
                if (x < n - 1) {
                    v = Math.min(v, d[i + 1] + a);
                }
                if (z < n - 1) {
                    v = Math.min(v, d[i + n] + a);
                    if (x < n - 1) {
                        v = Math.min(v, d[i + n + 1] + b);
                    }
                    if (x > 0) {
                        v = Math.min(v, d[i + n - 1] + b);
                    }
                }
                d[i] = v;
            }
        }
    }

    // El fondo del agua cerca de la orilla (donde las partículas pueden llegar a tocarlo): el primer bloque sólido bajando
    private void findFloors(ClientLevel level, int gw) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                int i = x + z * n;
                if ((type[i] != SEA && type[i] != OTHER_WATER) || (type[i] == SEA && dist[i] > 9.0f)) {
                    continue;
                }
                int y = (int) Math.floor(waterY[i]) - 1;
                float floor = waterY[i] - 8.0f;
                for (int k = 0; k < 12; k++, y--) {
                    pos.set(ox + x, y, oz + z);
                    BlockState s = level.getBlockState(pos);
                    if (s.getFluidState().isEmpty() && !s.getCollisionShape(level, pos).isEmpty()) {
                        floor = y + 1.0f;
                        break;
                    }
                }
                fillGround(x, z, floor, gw);
            }
        }
    }

    private void collectEmitters() {
        emitterCount = 0;
        for (int i = 0; i < n * n; i++) {
            if (type[i] == SEA && dist[i] <= 8.5f && (nx[i] != 0.0f || nz[i] != 0.0f)) {
                if (emitterCount == emitters.length) {
                    emitters = Arrays.copyOf(emitters, emitterCount * 2);
                }
                emitters[emitterCount++] = i;
            }
        }
    }
}
