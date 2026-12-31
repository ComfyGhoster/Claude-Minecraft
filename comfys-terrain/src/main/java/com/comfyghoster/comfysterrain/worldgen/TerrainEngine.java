package com.comfyghoster.comfysterrain.worldgen;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.comfyghoster.comfysterrain.worldgen.noise.Noise2;

// El MOTOR del terreno: para cada columna (x, z) del mundo calcula la altura del suelo y los "parámetros de clima" que Minecraft usa
// para elegir el bioma. Funciona por CAPAS, como un geógrafo pintando un mapa:
//   1. Continentes: un ruido muy grande y deformado decide qué es tierra y qué es mar (con el % de océano que elijas), con
//      plataforma continental, fosas profundas, islas y archipiélagos.
//   2. Relieve: el interior sube poco a poco; colinas onduladas; mesetas con escalones suaves; acantilados en algunas costas.
//   3. Cordilleras: líneas largas y curvas (donde un ruido grande pasa por cero) con picos de "ruido de crestas" erosionado: las
//      laderas empinadas pierden detalle (como talladas por el agua), y quedan valles y crestas.
//   4. Ríos y lagos: una red de ríos de verdad (RiverNetwork) que baja hacia el mar; cerca del río el terreno se tumba en un valle.
// Todo es determinista: la misma semilla y los mismos ajustes dan SIEMPRE el mismo mundo. No hay estado compartido que cambie: cada
// hilo tiene su propia caché de columnas (ThreadLocal), así C2ME y compañía pueden generar en paralelo.
public final class TerrainEngine {
    public static final int SEA = 63;

    // (los motores ya creados se reutilizan: el mundo, la vista previa y cada función de densidad comparten uno por semilla+ajustes)
    private static final Map<Key, TerrainEngine> ENGINES = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, TerrainEngine> e) {
            return size() > 6;
        }
    };

    private record Key(TerrainSettings settings, long seed) {
    }

    public static TerrainEngine get(TerrainSettings settings, long seed) {
        synchronized (ENGINES) {
            return ENGINES.computeIfAbsent(new Key(settings, seed), k -> new TerrainEngine(k.settings(), k.seed()));
        }
    }

    // Busca el motor dentro de un router ya preparado con la semilla (RandomState.router()): está en "continents", envuelto en
    // marcadores de caché. null si el mundo no es Comfy's Terrain
    @javax.annotation.Nullable
    public static TerrainEngine fromRouter(net.minecraft.world.level.levelgen.NoiseRouter router) {
        net.minecraft.world.level.levelgen.DensityFunction f = router.continents();
        for (int i = 0; i < 8 && f != null; i++) {
            if (f instanceof TerrainDensity t) {
                return t.engine();
            }
            if (f instanceof net.minecraft.world.level.levelgen.DensityFunctions.MarkerOrMarked m) {
                f = m.wrapped();
            } else if (f instanceof net.minecraft.world.level.levelgen.DensityFunctions.HolderHolder h) {
                f = h.function().value();
            } else {
                return null;
            }
        }
        return null;
    }

    public final TerrainSettings settings;
    public final long seed;

    // Ajustes ya convertidos a números listos para usar
    final double contScale;
    final double oceanDepth;
    final double islands;
    final double coastRough;
    final double shelfW;
    final double beachW;
    final double cliffs;
    final double mountainHeight;
    final double rangeFreq;
    final double rangeSize;
    final double rugged;
    final double erosion;
    final double plateaus;
    final double terraces;
    final double hills;
    final double inlandHeight;
    final double roughness;
    final double swamps;

    // Los ruidos (cada uno con su semilla)
    private final Noise2 contN;
    private final Noise2 contWarpX;
    private final Noise2 contWarpZ;
    private final Noise2 contDetail;
    private final Noise2 islandN;
    private final Noise2 seabedN;
    private final Noise2 cliffN;
    private final Noise2 hillMaskN;
    private final Noise2 hillsN;
    private final Noise2 undulN;
    private final Noise2 spineN;
    private final Noise2 spine2N;
    private final Noise2 spineWarpX;
    private final Noise2 spineWarpZ;
    private final Noise2 regionN;
    private final Noise2 ridgeN;
    private final Noise2 ridgeWarpX;
    private final Noise2 ridgeWarpZ;
    private final Noise2 plateauN;
    private final Noise2 erosionVarN;
    private final Noise2 swampN;
    private final Noise2 variantN;
    private final double craterChance;
    private final double craterSize;
    private static final double CRATER_CELL = 1150.0;

    // Umbral del continente (para el % de océano) y su "anchura" típica (desviación), medidos al crear el motor
    private final double threshold;
    private final double sigma;

    public final RiverNetwork rivers;
    final Volcanics volcanics;

    private final ThreadLocal<Column[]> cache = ThreadLocal.withInitial(() -> new Column[2048]);

    private TerrainEngine(TerrainSettings s, long seed) {
        this.settings = s;
        this.seed = seed;
        this.contScale = 11000.0 * s.get(Param.CONTINENT_SIZE);
        this.oceanDepth = s.get(Param.OCEAN_DEPTH);
        this.islands = s.get(Param.ISLANDS);
        this.coastRough = s.get(Param.COAST_ROUGHNESS);
        this.shelfW = 0.10 + 0.45 * s.get(Param.SHELF_WIDTH);
        this.beachW = 0.02 + 0.07 * s.get(Param.BEACH_WIDTH);
        this.cliffs = s.get(Param.CLIFFS);
        this.mountainHeight = s.get(Param.MOUNTAIN_HEIGHT);
        this.rangeFreq = s.get(Param.RANGE_FREQUENCY);
        this.rangeSize = s.get(Param.RANGE_SIZE);
        this.rugged = s.get(Param.RUGGEDNESS);
        this.erosion = s.get(Param.EROSION);
        this.plateaus = s.get(Param.PLATEAUS);
        this.terraces = s.get(Param.TERRACES);
        this.hills = s.get(Param.HILLS);
        this.inlandHeight = s.get(Param.INLAND_HEIGHT);
        this.roughness = s.get(Param.ROUGHNESS);
        this.swamps = s.get(Param.SWAMPS);
        this.craterChance = Math.min(1.0, 0.30 * s.get(Param.CRATERS));
        this.craterSize = s.get(Param.CRATER_SIZE);

        long n = seed * 0x5DEECE66DL + 11L;
        contN = new Noise2(n + 1);
        contWarpX = new Noise2(n + 2);
        contWarpZ = new Noise2(n + 3);
        contDetail = new Noise2(n + 4);
        islandN = new Noise2(n + 5);
        seabedN = new Noise2(n + 6);
        cliffN = new Noise2(n + 7);
        hillMaskN = new Noise2(n + 8);
        hillsN = new Noise2(n + 9);
        undulN = new Noise2(n + 10);
        spineN = new Noise2(n + 11);
        spine2N = new Noise2(n + 12);
        spineWarpX = new Noise2(n + 13);
        spineWarpZ = new Noise2(n + 14);
        regionN = new Noise2(n + 15);
        ridgeN = new Noise2(n + 16);
        ridgeWarpX = new Noise2(n + 17);
        ridgeWarpZ = new Noise2(n + 18);
        plateauN = new Noise2(n + 19);
        erosionVarN = new Noise2(n + 20);
        swampN = new Noise2(n + 21);
        variantN = new Noise2(n + 22);

        // Se mide el ruido de continentes en muchos puntos para saber dónde cortar y que salga justo el % de océano pedido
        int count = 4096;
        double[] samples = new double[count];
        double sum = 0.0;
        double span = contScale * 24.0;
        for (int i = 0; i < count; i++) {
            double fx = ((i % 64) + 0.5) / 64.0 - 0.5;
            double fz = ((i / 64) + 0.5) / 64.0 - 0.5;
            double v = rawContinent(fx * span, fz * span);
            samples[i] = v;
            sum += v;
        }
        double mean = sum / count;
        double var = 0.0;
        for (double v : samples) {
            var += (v - mean) * (v - mean);
        }
        this.sigma = Math.max(1.0e-3, Math.sqrt(var / count));
        Arrays.sort(samples);
        int q = (int) Math.round(s.get(Param.OCEAN_PERCENT) * (count - 1));
        this.threshold = samples[Math.max(0, Math.min(count - 1, q))];

        this.rivers = new RiverNetwork(this, s, seed);
        this.volcanics = new Volcanics(this, s, seed);
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // Una columna ya calculada
    public static final class Column {
        public int x;
        public int z;
        public double height;       // altura final del suelo (con ríos)
        public double baseHeight;   // altura antes de tallar los ríos
        public double cn;           // "continentalidad" propia: <0 mar, >0 tierra (en desviaciones)
        public double mountain;     // 0..1 cuánto es cordillera
        public double plateau;      // 0..1 cuánto es meseta
        public double hill;         // 0..1 cuánto es zona de colinas
        public double continentalness; // los 3 parámetros de clima para Minecraft
        public double erosionValue;
        public double weirdness;
        public double waterLevel = Double.NaN; // superficie del agua de río/lago (si es cauce), o NaN
        public double riverness;    // 0..1 cuánto es río (para el bioma)
        public double roughFactor;  // cuánta rugosidad 3D lleva esta columna
        public double crater = Double.NaN; // distancia al centro de un cráter en radios (0 centro, 1 borde), o NaN si no hay
        public int craterType;      // 0 viejo con hierba, 1 de grava, 2 con lago, 3 reciente (tierra quemada y núcleo)
        public double lavaLevel = Double.NaN; // superficie de la lava (formaciones volcánicas), o NaN
        public int volc;            // formación volcánica: 0 ninguna, 1 volcán, 2 isla volcánica, 3 valle de lava, 4 hundimiento
        public double volcD;        // distancia al centro de la formación en radios
        public double volcFlow;     // 1 colada con lava viva, 0.5 colada enfriada, 0 nada
        public double volcCrater;   // radio del cráter (en radios)
        public double volcTop;      // altura de referencia (cima del volcán o borde del valle/hundimiento)
        public double volcH;        // alto del volcán o hondura del valle/hundimiento
        public int forcedBiome;     // bioma propio: 0 ninguno, 1 valle de lava, 2 isla volcánica, 3 cima volcánica
    }

    // La columna (x, z), sacada de la caché del hilo si ya estaba
    public Column column(int x, int z) {
        Column[] c = cache.get();
        int idx = ((x * 0x1F1F1F1F) ^ (z * 0x5BD1E995)) >>> 21 & (c.length - 1);
        Column col = c[idx];
        if (col != null && col.x == x && col.z == z) {
            return col;
        }
        col = compute(x, z, 0.0);
        c[idx] = col;
        return col;
    }

    // Igual que column() pero sin caché y con un ancho mínimo de río (para la vista previa: un río de 8 bloques no se vería a 30
    // bloques por píxel)
    public Column columnForMap(int x, int z, double minRiverHalfWidth) {
        return compute(x, z, minRiverHalfWidth);
    }

    private Column compute(int x, int z, double minRiver) {
        Column col = new Column();
        col.x = x;
        col.z = z;
        shape(x, z, false, col);
        if (craterChance > 0.0) {
            crater(x, z, col);
        }
        if (volcanics.any()) {
            volcanics.apply(x, z, col);
        }
        double base = col.baseHeight;
        rivers.carve(x, z, col, minRiver);
        climate(col, base);
        return col;
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // 1. Continentes

    private double rawContinent(double x, double z) {
        double cx = x / contScale;
        double cz = z / contScale;
        double wAmp = 0.22 + 0.35 * coastRough;
        double wx = cx + wAmp * contWarpX.fbm(cx * 1.7, cz * 1.7, 3);
        double wz = cz + wAmp * contWarpZ.fbm(cx * 1.7, cz * 1.7, 3);
        return contN.fbm(wx, wz, 4, 0.42);
    }

    // Continentalidad en "desviaciones": 0 justo en la costa, positiva tierra adentro
    double continental(double x, double z) {
        double raw = rawContinent(x, z);
        // Detalle de costa: bahías, cabos y penínsulas pequeñas
        raw += (0.04 + 0.10 * coastRough) * sigma * contDetail.fbm(x / 480.0, z / 480.0, 3);
        double cn = (raw - threshold) / sigma;
        if (islands > 0.0) {
            // Islas: "manchas" que suben el fondo del mar. Más ajuste = más y más grandes (archipiélagos)
            double isz = 520.0 * Math.sqrt(contScale / 3000.0);
            double in = islandN.fbm(x / isz, z / isz, 4) * 0.5 + 0.5;
            double lo = 0.80 - 0.32 * islands;
            double bump = smooth(lo, lo + 0.22, in);
            if (bump > 0.0) {
                double gate = 1.0 - smooth(-0.15, 0.35, cn);
                cn += bump * gate * (0.9 + 1.6 * islands) * Math.min(1.0, 0.6 + 0.6 * islands);
            }
        }
        return cn;
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // 2 y 3. La forma del terreno antes de los ríos. coarse = versión barata (sin el detalle de los picos) que usa la red de ríos
    // para saber hacia dónde baja el agua
    void shape(double x, double z, boolean coarse, Column out) {
        double cn = continental(x, z);
        // Perfil de costa: suave alrededor del nivel del mar (playas)
        double h = SEA + 2.6 * Math.tanh(cn / beachW);
        if (cn < 0.0) {
            double t1 = smooth(0.0, shelfW, -cn);
            double t2 = smooth(shelfW, shelfW + 0.8, -cn);
            h -= 9.0 * t1 + 34.0 * oceanDepth * t2;
            if (!coarse) {
                h += seabedN.fbm(x / 170.0, z / 170.0, 3) * (1.5 + 6.0 * t2);
            }
        }
        double ramp = smooth(0.0, 0.32, cn);
        double inland = smooth(0.15, 1.9, cn);
        h += inlandHeight * inland;

        // Acantilados en algunas costas
        if (cliffs > 0.0 && cn > -0.05) {
            double cm = smooth(0.62 - 0.25 * cliffs, 0.74 - 0.25 * cliffs, cliffN.fbm(x / 1100.0, z / 1100.0, 2) * 0.5 + 0.5);
            if (cm > 0.0) {
                h += cm * (10.0 + 18.0 * cliffs) * smooth(0.0, 0.07, cn);
            }
        }

        // Colinas
        double hm = smooth(-0.25, 0.35, hillMaskN.fbm(x / 1000.0, z / 1000.0, 2)) * ramp;
        double hillsH = 0.0;
        if (hills > 0.0 && hm > 0.0) {
            double hn = coarse ? 0.45 : hillsN.fbm(x / 240.0, z / 240.0, 4) * 0.5 + 0.5;
            hillsH = hills * 42.0 * hm * Math.pow(Math.max(0.0, hn), 1.5);
        }
        h += coarse ? 0.0 : hillsH;
        if (!coarse) {
            h += 3.2 * undulN.fbm(x / 95.0, z / 95.0, 3) * ramp;
        }

        // Cordilleras: líneas largas donde el ruido "espina" pasa por cero, deformadas para que serpenteen
        double mountain = 0.0;
        double landM = smooth(0.06, 0.75, cn);
        if (landM > 0.0 && mountainHeight > 0.0) {
            double ss = 1500.0 * rangeSize;
            double sx = x / ss;
            double sz = z / ss;
            double wx = sx + 0.55 * spineWarpX.fbm(sx * 1.6, sz * 1.6, 3);
            double wz = sz + 0.55 * spineWarpZ.fbm(sx * 1.6, sz * 1.6, 3);
            double line1 = 1.0 - smooth(0.0, 0.5, Math.abs(spineN.fbm(wx, wz, 3)));
            // Ramales: otra red de líneas más pequeña y algo más baja
            double line2 = 1.0 - smooth(0.0, 0.22, Math.abs(spine2N.fbm(wx * 2.1 + 3.7, wz * 2.1 - 1.3, 3)));
            double line = Math.max(smooth(0.0, 1.0, line1), 0.62 * smooth(0.0, 1.0, line2) * smooth(0.0, 0.6, line1 + 0.25));
            double reg = regionN.fbm(x / (3400.0 * rangeSize), z / (3400.0 * rangeSize), 2);
            double lo = 0.18 - 0.8 * rangeFreq;
            double presence = smooth(lo, lo + 0.35, reg);
            mountain = line * presence * landM;
        }
        double mtnH = 0.0;
        if (mountain > 0.0) {
            double ridge;
            if (coarse) {
                ridge = 0.35;
            } else {
                ridge = ridges(x, z);
            }
            double sharp = 1.0 + 0.5 * rugged;
            double shapeV = 0.18 + 0.82 * Math.pow(smooth(0.04, 0.55, ridge), sharp);
            mtnH = mountainHeight * Math.pow(mountain, 0.85) * shapeV;
            if (!coarse && terraces > 0.0) {
                mtnH += (terrace(mtnH, 13.0, terraces) - mtnH) * 0.35 * terraces;
            }
        }
        h += mtnH;

        // Mesetas con escalones suaves
        double pm = 0.0;
        if (plateaus > 0.0) {
            double pth = 0.52 - 0.32 * plateaus;
            pm = smooth(pth, pth + 0.09, plateauN.fbm(x / 1300.0, z / 1300.0, 3)) * smooth(0.25, 0.8, cn) * (1.0 - Math.min(1.0, 1.7 * mountain));
            if (pm > 0.0) {
                double ph = (28.0 + 38.0 * plateaus) * pm;
                if (!coarse && terraces > 0.0) {
                    ph = terrace(ph, 8.0, terraces);
                }
                h += coarse ? ph * 0.3 : ph;
            }
        }

        out.cn = cn;
        out.mountain = mountain;
        out.plateau = pm;
        out.hill = hm;
        out.baseHeight = Math.min(h, 304.0);
        out.height = out.baseHeight;
        out.roughFactor = roughness * (0.25 + 0.45 * Math.max(mountain, 0.5 * pm) + 0.25 * hm) * ramp;
    }

    // Crestas erosionadas: varias capas de "1 - |ruido|" (que hace crestas afiladas). La pendiente acumulada frena las capas finas
    // en laderas empinadas (erosión), y quedan valles en V, crestas limpias y picos
    private double ridges(double x, double z) {
        double rs = 640.0 * Math.sqrt(rangeSize);
        double rx = x / rs;
        double rz = z / rs;
        rx += 0.35 * ridgeWarpX.fbm(rx * 0.55, rz * 0.55, 2);
        rz += 0.35 * ridgeWarpZ.fbm(rx * 0.55, rz * 0.55, 2);
        double[] d = new double[2];
        double sum = 0.0;
        double amp = 1.0;
        double norm = 0.0;
        double ddx = 0.0;
        double ddz = 0.0;
        double f = 1.0;
        double gain = 0.44 + 0.14 * rugged;
        double ek = 0.04 + 0.34 * erosion;
        for (int o = 0; o < 6; o++) {
            double v = ridgeN.sample(rx * f + o * 31.7, rz * f - o * 17.3, d);
            double a = 1.0 - Math.abs(v);
            double r = a * a;
            ddx += amp * d[0] * 0.27;
            ddz += amp * d[1] * 0.27;
            sum += amp * r / (1.0 + ek * (ddx * ddx + ddz * ddz));
            norm += amp;
            amp *= gain;
            f *= 2.0;
        }
        return sum / norm;
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // CRÁTERES: el mundo se divide en casillas grandes; en algunas hay un cráter (centro y radio al azar pero siempre iguales para la
    // misma semilla). Hunde el terreno en forma de cuenco, levanta un borde irregular y sigue la altura del lugar
    private static long craterHash(long seed, long i, long j) {
        long z = seed ^ (i * 0x632BE59BD9B4E019L) ^ (j * 0x9E3779B97F4A7C15L) ^ 0x7C3A1L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static double unit(long h, int shift) {
        return ((h >>> shift) & 0xFFFF) / 65535.0;
    }

    // Centros de formaciones volcánicas (1 volcán, 2 isla, 3 valle, 4 hundimiento): {x, z, radio, alto}
    public java.util.List<int[]> volcanicCenters(int kind, int x0, int z0, int x1, int z1) {
        return volcanics.centers(kind, x0, z0, x1, z1);
    }

    // Centros de los cráteres que hay en un rectángulo: {x, z, tipo, radio} (para las pruebas y, en el futuro, el mapa del Atlas)
    public java.util.List<int[]> craterCenters(int x0, int z0, int x1, int z1) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        if (craterChance <= 0.0) {
            return out;
        }
        for (long ci = Math.floorDiv(x0, (long) CRATER_CELL); ci <= Math.floorDiv(x1, (long) CRATER_CELL); ci++) {
            for (long cj = Math.floorDiv(z0, (long) CRATER_CELL); cj <= Math.floorDiv(z1, (long) CRATER_CELL); cj++) {
                long h = craterHash(seed, ci, cj);
                if (unit(h, 0) >= craterChance) {
                    continue;
                }
                int cx = (int) Math.floor((ci + 0.2 + 0.6 * unit(h, 16)) * CRATER_CELL);
                int cz = (int) Math.floor((cj + 0.2 + 0.6 * unit(h, 32)) * CRATER_CELL);
                Column c = compute(cx, cz, 0.0);
                if (!Double.isNaN(c.crater)) {
                    double r = (6.0 + 14.0 * Math.pow(unit(h, 48), 1.6)) * craterSize;
                    out.add(new int[] { cx, cz, c.craterType, (int) Math.round(r) });
                }
            }
        }
        return out;
    }

    private void crater(int x, int z, Column col) {
        long ci = Math.floorDiv(x, (long) CRATER_CELL);
        long cj = Math.floorDiv(z, (long) CRATER_CELL);
        long h = craterHash(seed, ci, cj);
        if (unit(h, 0) >= craterChance) {
            return;
        }
        double cx = (ci + 0.2 + 0.6 * unit(h, 16)) * CRATER_CELL;
        double cz = (cj + 0.2 + 0.6 * unit(h, 32)) * CRATER_CELL;
        // Radio: de 6 a 20 bloques (diámetro 12-40) con más pequeños que grandes, escalado por el ajuste de tamaño
        double r = (6.0 + 14.0 * Math.pow(unit(h, 48), 1.6)) * craterSize;
        double dx = x - cx;
        double dz = z - cz;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > r * 2.0) {
            return;
        }
        // El centro debe caer en tierra firme y no en plena cordillera
        Column c = new Column();
        shape(cx, cz, false, c);
        if (c.cn < 0.15 || c.mountain > 0.25 || c.plateau > 0.5 || c.baseHeight < SEA + 3.0) {
            return;
        }
        long h2 = craterHash(seed + 99L, ci, cj);
        double t = unit(h2, 0);
        int type = t < 0.32 ? 0 : t < 0.52 ? 1 : t < 0.76 ? 2 : 3;
        // Borde irregular: el radio cambia con el ángulo
        double ang = Math.atan2(dz, dx);
        double ph = unit(h2, 16) * 6.283;
        double wob = 1.0 + 0.10 * Math.sin(ang * 3.0 + ph) + 0.06 * Math.sin(ang * 7.0 + ph * 2.0) + 0.04 * Math.sin(ang * 13.0 - ph);
        double d = dist / (r * wob);
        double depth = r * (type == 3 ? 0.5 : 0.42);
        double rim = r * (0.16 + 0.08 * Math.sin(ang * 5.0 + ph * 3.0)) * (type == 0 ? 0.7 : 1.0);
        double hc = c.baseHeight;
        double off;
        if (d < 1.0) {
            off = -depth * (1.0 - d * d) + rim * d * d * d * d;
        } else {
            double e = (d - 1.0) / 0.38;
            off = rim * Math.exp(-e * e);
        }
        // Dentro, el suelo se acerca a la altura del centro (el cuenco queda bien formado aunque el terreno tenga cuesta)
        double toward = 1.0 - smooth(0.7, 1.5, d);
        col.baseHeight = col.baseHeight + (hc - col.baseHeight) * toward + off;
        col.height = col.baseHeight;
        col.roughFactor *= 1.0 - 0.8 * (1.0 - smooth(0.9, 1.6, d));
        if (d < 1.25) {
            col.crater = d;
            col.craterType = type;
            if (type == 2 && d < 1.0) {
                col.waterLevel = hc - depth * 0.3;
            }
        }
    }

    // Escalones suaves (terrazas): cada "step" bloques un rellano; strength 0..1 cuánto se marcan
    static double terrace(double v, double step, double strength) {
        double t = v / step;
        double b = Math.floor(t);
        double f = t - b;
        double w = 1.0 - 0.8 * strength;
        double g = smooth(0.5 - 0.5 * w, 0.5 + 0.5 * w, f);
        return (b + g) * step;
    }

    // Altura aproximada (barata) que usa la red de ríos para saber hacia dónde corre el agua
    double potential(double x, double z, Column scratch) {
        shape(x, z, true, scratch);
        return scratch.baseHeight;
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // Parámetros de clima para que Minecraft (y TerraBlender, Terralith...) pongan biomas que encajen: montañas → picos, río → río,
    // costa → playa, llano bajo y húmedo → pantano
    private void climate(Column c, double base) {
        double h = c.height;
        double cn = c.cn;
        // Continentalidad al estilo vanilla (océano profundo < -0.455 < océano < -0.19 < costa < -0.11 < interior)
        c.continentalness = piecewise(cn,
                -(shelfW + 1.3), -1.0,
                -(shelfW + 0.35), -0.455,
                -0.06, -0.19,
                beachW + 0.05, -0.11,
                0.5, 0.03,
                1.15, 0.3,
                2.3, 0.9);
        double flatLow = 1.0 - smooth(SEA + 1.5, SEA + 8.0, h);
        double swamp = swamps > 0.0 ? swamps * 1.4 * smooth(0.15, 0.5, swampN.fbm(c.x / 700.0, c.z / 700.0, 2)) * flatLow * smooth(0.15, 0.4, cn) : 0.0;
        double e = 0.30 + 0.32 * Math.min(1.0, swamp) - 0.5 * c.hill * hills - 1.38 * c.mountain - 0.68 * c.plateau
                + 0.08 * erosionVarN.sample(c.x / 600.0, c.z / 600.0);
        // (también en lo alto aunque no sea cordillera, para que una colina muy alta no salga como llanura)
        e -= 0.9 * smooth(SEA + 70.0, SEA + 160.0, h) * (1.0 - c.mountain);
        double w = 0.08 + 0.2 * smooth(SEA + 3.0, SEA + 60.0, h) + 0.42 * smooth(SEA + 60.0, SEA + 170.0, h);
        // Río/lago: weirdness ~0 ("valle") y erosión media → bioma río en vanilla
        double r = c.riverness;
        if (r > 0.0) {
            w = w + (0.012 - w) * r;
            e = e + (0.0 - e) * r;
        }
        c.erosionValue = clamp(e, -1.0, 1.0);
        double sign = variantN.sample(c.x / 900.0, c.z / 900.0) >= 0.0 ? 1.0 : -1.0;
        c.weirdness = clamp(w, 0.0, 0.95) * sign;
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // Utilidades

    static double smooth(double a, double b, double x) {
        if (x <= a) {
            return 0.0;
        }
        if (x >= b) {
            return 1.0;
        }
        double t = (x - a) / (b - a);
        return t * t * (3.0 - 2.0 * t);
    }

    static double clamp(double v, double a, double b) {
        return v < a ? a : (v > b ? b : v);
    }

    // Interpolación lineal por tramos: piecewise(x, x0, y0, x1, y1, ...)
    static double piecewise(double x, double... k) {
        if (x <= k[0]) {
            return k[1];
        }
        for (int i = 2; i < k.length; i += 2) {
            if (x <= k[i]) {
                double t = (x - k[i - 2]) / (k[i] - k[i - 2]);
                return k[i - 1] + (k[i + 1] - k[i - 1]) * t;
            }
        }
        return k[k.length - 1];
    }

    @Override
    public boolean equals(Object o) {
        return this == o;
    }

    @Override
    public int hashCode() {
        return Objects.hash(settings, seed);
    }
}
