package com.comfyghoster.comfysterrain.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfysterrain.worldgen.TerrainEngine.Column;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.comfyghoster.comfysterrain.worldgen.noise.Noise2;

// FORMACIONES VOLCÁNICAS que forman parte del propio terreno (como los cráteres): así siguen la altura del lugar, se ven en el
// mapa del editor y las estructuras se adaptan a ellas.
//   - VOLCÁN pequeño (en tierra): cono de 15-40 bloques con cráter de lava, coladas enfriadas y un río de lava activo.
//   - ISLA VOLCÁNICA (bioma propio, en océano profundo): isla de 250-600 bloques con un volcán de 60-120 bloques, caldera de
//     lava y coladas que llegan al mar. La cima es otro bioma (cima volcánica) para la ceniza.
//   - VALLE DE LAVA (bioma propio, en tierra): hondonada de 60-150 bloques con ríos y lagos de lava serpenteantes.
//   - HUNDIMIENTO: colapso de 10-30 bloques con paredes casi verticales y fondo de lava.
// Cada tipo usa una rejilla de casillas grandes con un centro al azar (siempre igual para la misma semilla). Los datos de cada
// centro se guardan en una caché (son inmutables), así cada columna solo hace cuentas sencillas
final class Volcanics {
    static final int VOLCANO = 1;
    static final int ISLAND = 2;
    static final int VALLEY = 3;
    static final int SINKHOLE = 4;
    static final int PEAK = 5;

    private static final double[] CELL = { 0, 2600.0, 9000.0, 4600.0, 1900.0, 5200.0 };

    private final TerrainEngine engine;
    private final long seed;
    private final double[] chance = new double[6];
    private final Noise2 noiseA;
    private final Noise2 noiseB;
    private final Noise2 noiseC;
    private final ConcurrentHashMap<Long, double[]> centers = new ConcurrentHashMap<>();
    private static final double[] NONE = new double[0];

    Volcanics(TerrainEngine engine, TerrainSettings s, long seed) {
        this.engine = engine;
        this.seed = seed;
        chance[VOLCANO] = Math.min(1.0, 0.22 * s.get(Param.VOLCANOES));
        chance[ISLAND] = Math.min(1.0, 0.16 * s.get(Param.VOLCANIC_ISLANDS));
        chance[VALLEY] = Math.min(1.0, 0.18 * s.get(Param.LAVA_VALLEYS));
        chance[SINKHOLE] = Math.min(1.0, 0.20 * s.get(Param.SINKHOLES));
        chance[PEAK] = Math.min(1.0, 0.30 * s.get(Param.LONE_PEAKS));
        noiseA = new Noise2(seed * 13L + 501L);
        noiseB = new Noise2(seed * 13L + 502L);
        noiseC = new Noise2(seed * 13L + 503L);
    }

    boolean any() {
        return chance[1] + chance[2] + chance[3] + chance[4] + chance[5] > 0.0;
    }

    private static long hash(long seed, long kind, long i, long j) {
        long z = seed ^ (kind * 0x2545F4914F6CDD1DL) ^ (i * 0x632BE59BD9B4E019L) ^ (j * 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static double unit(long h, int shift) {
        return ((h >>> shift) & 0xFFFF) / 65535.0;
    }

    // Datos del centro de la casilla (i, j) de un tipo: {cx, cz, radio, alto, altura base, fase, ...} o NONE si no hay formación
    private double[] center(int kind, long i, long j) {
        long key = (kind * 0x1F1F1F1FL) ^ (i * 0x9E3779B1L) ^ (j << 21) ^ (j >>> 11);
        double[] c = centers.get(key);
        if (c != null && c.length > 0 && (long) c[7] == i && (long) c[8] == j) {
            return c;
        }
        c = computeCenter(kind, i, j);
        if (centers.size() > 4096) {
            centers.clear();
        }
        centers.put(key, c.length == 0 ? new double[] { 0, 0, 0, 0, 0, 0, 0, i, j, -1 } : c);
        return c;
    }

    private double[] computeCenter(int kind, long i, long j) {
        long h = hash(seed, kind, i, j);
        if (unit(h, 0) >= chance[kind]) {
            return NONE;
        }
        double cell = CELL[kind];
        double cx = (i + 0.25 + 0.5 * unit(h, 16)) * cell;
        double cz = (j + 0.25 + 0.5 * unit(h, 32)) * cell;
        double u = unit(h, 48);
        long h2 = hash(seed + 7L, kind, i, j);
        Column c = new Column();
        engine.shape(cx, cz, false, c);
        double radius;
        double height;
        switch (kind) {
            case VOLCANO -> {
                if (c.cn < 0.35 || c.mountain > 0.35 || c.plateau > 0.5 || c.baseHeight > TerrainEngine.SEA + 60) {
                    return NONE;
                }
                height = 15.0 + 25.0 * u;
                radius = height * (2.4 + 0.8 * unit(h2, 0));
            }
            case ISLAND -> {
                if (c.cn > -0.95) {
                    return NONE;
                }
                // Radio de la costa 125-300 bloques; el cono baja hasta el fondo del mar un poco más lejos
                double coast = 150.0 + 150.0 * u;
                height = 60.0 + 60.0 * unit(h2, 0);
                double k = Math.pow(28.0 / (height + 28.0), 1.0 / 1.7);
                radius = coast / (1.0 - k);
            }
            case VALLEY -> {
                if (c.cn < 0.5 || c.mountain > 0.2 || c.plateau > 0.3 || c.baseHeight > TerrainEngine.SEA + 50) {
                    return NONE;
                }
                radius = 30.0 + 45.0 * u;
                height = 11.0 + 7.0 * unit(h2, 0);
                if (c.baseHeight - height < TerrainEngine.SEA + 3) {
                    return NONE; // (por debajo del mar el terreno se llenaría de agua)
                }
            }
            case PEAK -> {
                if (c.cn < 0.45 || c.mountain > 0.3 || c.plateau > 0.6 || c.baseHeight < TerrainEngine.SEA + 8 || c.baseHeight > TerrainEngine.SEA + 70) {
                    return NONE;
                }
                height = 80.0 + 70.0 * u;
                radius = height * (2.3 + 0.7 * unit(h2, 0));
            }
            default -> {
                if (c.cn < 0.3 || c.mountain > 0.4 || c.baseHeight < TerrainEngine.SEA + 4) {
                    return NONE;
                }
                radius = 5.0 + 10.0 * u;
                height = 14.0 + 12.0 * unit(h2, 0);
                if (c.baseHeight - height < TerrainEngine.SEA + 2) {
                    return NONE;
                }
            }
        }
        return new double[] { cx, cz, radius, height, c.baseHeight, unit(h2, 16) * 6.2832, unit(h2, 32), i, j, 1 };
    }

    private static double smooth(double a, double b, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }

    private static double wobble(double ang, double ph) {
        return 1.0 + 0.11 * Math.sin(ang * 3.0 + ph) + 0.07 * Math.sin(ang * 5.0 - ph * 1.7) + 0.04 * Math.sin(ang * 11.0 + ph * 2.3);
    }

    // ------------------------------------------------------------------------------------------------------------------------
    void apply(int x, int z, Column col) {
        for (int kind = 1; kind <= 5; kind++) {
            if (chance[kind] <= 0.0) {
                continue;
            }
            double cell = CELL[kind];
            long i = Math.floorDiv(x, (long) cell);
            long j = Math.floorDiv(z, (long) cell);
            double[] c = center(kind, i, j);
            if (c.length == 0 || c[9] < 0) {
                continue;
            }
            double dx = x - c[0];
            double dz = z - c[1];
            double dist = Math.sqrt(dx * dx + dz * dz);
            double reach = kind == VALLEY ? 1.6 : kind == SINKHOLE ? 1.4 : kind == PEAK ? 1.5 : 1.3;
            if (dist > c[2] * reach * 1.2) {
                continue;
            }
            double ang = Math.atan2(dz, dx);
            double d = dist / (c[2] * wobble(ang, c[5]));
            switch (kind) {
                case VOLCANO -> cone(x, z, col, c, d, ang, dist, false);
                case ISLAND -> cone(x, z, col, c, d, ang, dist, true);
                case VALLEY -> valley(x, z, col, c, d);
                case PEAK -> peak(x, z, col, c, d, ang, dist);
                default -> sinkhole(x, z, col, c, d);
            }
        }
    }

    // Cono volcánico con barrancos, cráter/caldera de lava y coladas (una activa con lava, las demás enfriadas)
    private void cone(int x, int z, Column col, double[] c, double d, double ang, double dist, boolean island) {
        double H = c[3];
        double R = c[2];
        if (d > 1.25) {
            return;
        }
        double t = Math.max(0.0, 1.0 - d);
        double f = Math.pow(t, island ? 1.7 : 1.45);
        // Barrancos radiales y bultos para que no sea un cono perfecto
        double gully = Math.abs(noiseA.fbm(Math.cos(ang) * 2.6 + dist / 90.0, Math.sin(ang) * 2.6 - dist / 110.0, 2));
        double bumps = noiseB.fbm(x / 47.0, z / 47.0, 3);
        f *= 1.0 - 0.09 * (1.0 - smooth(0.0, 0.7, gully)) * smooth(0.12, 0.45, d) * (1.0 - smooth(0.85, 1.0, d));
        f += 0.035 * bumps * t;
        double cr = island ? 0.10 : 0.17;
        double craterDepth = island ? 22.0 : Math.max(6.0, H * 0.33);
        double top;
        double target;
        if (island) {
            top = TerrainEngine.SEA + H;
            target = TerrainEngine.SEA - 28.0 + (H + 28.0) * f;
        } else {
            top = c[4] + H;
            target = c[4] + H * f;
        }
        double rimF = Math.pow(1.0 - cr, island ? 1.7 : 1.45);
        double rimH = island ? TerrainEngine.SEA - 28.0 + (H + 28.0) * rimF : c[4] + H * rimF;
        boolean inCrater = d < cr;
        if (inCrater) {
            double q = d / cr;
            target = rimH - craterDepth * (1.0 - q * q * q);
        }
        double h;
        if (island) {
            h = Math.max(col.baseHeight, target);
        } else {
            // En tierra: se suma al terreno (sigue la cuesta) y se funde suave en la base
            double fade = 1.0 - smooth(0.9, 1.25, d);
            h = col.baseHeight + (target - c[4]) * fade + (c[4] - col.baseHeight) * 0.6 * (1.0 - smooth(0.4, 1.0, d));
        }
        // Coladas: 3-5 direcciones; la primera lleva lava viva, las demás son de roca enfriada en relieve
        int flows = 3 + (int) (c[6] * 3.0);
        double flowMark = 0.0;
        double lava = Double.NaN;
        for (int k = 0; k < flows; k++) {
            double fa = c[5] * 1.7 + k * 6.2832 / flows + 0.5 * Math.sin(k * 7.1 + c[6] * 10.0);
            fa += (0.18 * Math.sin(dist / 17.0 + k * 3.0) + 0.1 * Math.sin(dist / 7.0 + k)) * Math.min(1.0, 30.0 / Math.max(dist, 1.0));
            double da = Math.atan2(Math.sin(ang - fa), Math.cos(ang - fa));
            double lateral = Math.abs(da) * dist;
            double end = island ? 1.05 : 0.65 + 0.3 * ((k * 0.37 + c[6]) % 1.0);
            if (d < cr * 0.9 || d > end) {
                continue;
            }
            double w = (k == 0 ? 1.3 : 2.6) + (k == 0 ? 1.5 : 2.5) * d;
            if (lateral < w) {
                double q = 1.0 - lateral / w;
                if (k == 0) {
                    h -= 1.6 * q;
                    if (q > 0.35 && h > TerrainEngine.SEA + 1.0) {
                        lava = h + 0.9;
                    }
                    flowMark = Math.max(flowMark, 1.0);
                } else {
                    h += 1.4 * q;
                    flowMark = Math.max(flowMark, 0.5);
                }
            }
        }
        if (inCrater) {
            double lavaTop = rimH - craterDepth * 0.72;
            if (h < lavaTop) {
                lava = lavaTop;
            }
        }
        col.baseHeight = h;
        col.height = h;
        col.roughFactor *= smooth(0.5, 1.2, d);
        if (d < (island ? 1.15 : 1.25)) {
            col.volc = island ? ISLAND : VOLCANO;
            col.volcD = d;
            col.volcFlow = flowMark;
            col.volcCrater = cr;
            col.volcTop = top;
            col.volcH = H;
            if (!Double.isNaN(lava)) {
                col.lavaLevel = lava;
            }
        }
        if (island && h > TerrainEngine.SEA - 6.0) {
            // Clima de tierra (no de océano) y bioma propio: isla y, cerca de la cima, cima volcánica
            col.cn = Math.max(col.cn, 0.3);
            col.forcedBiome = (h > TerrainEngine.SEA + H * 0.55 || d < cr * 1.8) ? 3 : 2;
        }
    }

    // Valle de lava: hondonada amplia de fondo irregular con ríos y lagos de lava serpenteantes (bioma propio)
    private void valley(int x, int z, Column col, double[] c, double d) {
        if (d > 1.6) {
            return;
        }
        double depth = c[3];
        double floor = c[4] - depth + 2.0 * noiseB.fbm(x / 33.0, z / 33.0, 3);
        double bowl = 1.0 - smooth(0.72, 1.12, d);
        double h = col.baseHeight + (floor - col.baseHeight) * bowl;
        double lava = Double.NaN;
        if (d < 0.9) {
            // Ríos: donde un ruido pasa cerca de cero (líneas que serpentean); lagos: manchas del otro ruido
            double n1 = Math.abs(noiseA.fbm(x / 70.0, z / 70.0, 3));
            double n2 = noiseC.fbm(x / 36.0, z / 36.0, 2);
            double inner = 1.0 - smooth(0.6, 0.9, d);
            double river = (1.0 - smooth(0.035, 0.075, n1)) * inner;
            double lake = smooth(0.38, 0.5, n2) * (1.0 - smooth(0.45, 0.75, d));
            double w = Math.max(river, lake);
            if (w > 0.0) {
                double carve = 1.0 + 2.2 * w;
                lava = h - 0.4;
                h -= carve;
                if (w < 0.3) {
                    lava = Double.NaN;
                }
            }
        }
        col.baseHeight = h;
        col.height = h;
        col.roughFactor *= 1.0 - bowl * 0.85;
        if (d < 1.35) {
            col.volc = VALLEY;
            col.volcD = d;
            col.volcFlow = 0.0;
            col.volcTop = c[4];
            col.volcH = depth;
            if (!Double.isNaN(lava)) {
                col.lavaLevel = lava;
            }
        }
        if (d < 1.05) {
            col.forcedBiome = 1;
        }
    }

    // PICO SOLITARIO: una montaña aislada y puntiaguda que sale de una meseta suave (en zonas frías sale nevada, como en la
    // referencia), con aristas y barrancos radiales, una peana ancha y un lago de montaña al pie
    private void peak(int x, int z, Column col, double[] c, double d, double ang, double dist) {
        double H = c[3];
        if (d > 1.5) {
            return;
        }
        double t = Math.max(0.0, 1.0 - d);
        // perfil cóncavo (punta afilada) + peana ancha y suave
        double f = 0.78 * Math.pow(t, 2.1) + 0.22 * Gen.smooth(0.0, 1.0, Math.max(0.0, 1.0 - d / 1.4));
        // aristas: 4-6 crestas que bajan del pico (la montaña no es un cono)
        double ridges = Math.abs(Math.sin(ang * (2.0 + Math.floor(c[6] * 3.0)) + c[5] + 0.6 * noiseB.fbm(dist / 50.0, c[5], 2)));
        f *= 0.82 + 0.18 * ridges + 0.08 * noiseA.fbm(x / 41.0, z / 41.0, 3);
        double add = H * f;
        // El terreno de alrededor se aplana un poco (meseta) para que el pico destaque
        double flat = 1.0 - Gen.smooth(1.0, 1.5, d);
        double h = col.baseHeight + (c[4] - col.baseHeight) * 0.55 * flat + add;
        // Lago al pie: una cubeta en la peana, del lado de la "fase"
        double la = c[5] * 1.3;
        double lx = c[0] + Math.cos(la) * c[2] * 1.02;
        double lz = c[1] + Math.sin(la) * c[2] * 1.02;
        double lr = c[2] * (0.14 + 0.08 * c[6]);
        double ld = Math.sqrt((x - lx) * (x - lx) + (z - lz) * (z - lz)) / (lr * (1.0 + 0.15 * Math.sin(Math.atan2(z - lz, x - lx) * 3 + c[5])));
        double water = Double.NaN;
        if (ld < 1.4) {
            double lakeTop = c[4] - 1.0;
            double bowl = lakeTop - 1.0 - 6.0 * (1.0 - ld * ld);
            double blend = 1.0 - Gen.smooth(0.85, 1.4, ld);
            if (ld < 1.0) {
                h = Math.min(h, bowl);
                water = lakeTop;
            } else {
                h = h + (Math.max(lakeTop + 1.0, Math.min(h, lakeTop + 2.0)) - h) * blend;
            }
        }
        col.baseHeight = h;
        col.height = h;
        col.roughFactor *= 0.6 + 0.4 * Gen.smooth(0.0, 0.6, d);
        if (d < 1.2 || ld < 1.3) {
            col.volc = PEAK;
            col.volcD = d;
            col.volcFlow = 0.0;
            col.volcTop = c[4] + H;
            col.volcH = H;
            if (!Double.isNaN(water) && water > TerrainEngine.SEA) {
                col.waterLevel = water;
            }
        }
    }

    // Hundimiento: paredes casi verticales, fondo plano con lava y borde agrietado
    private void sinkhole(int x, int z, Column col, double[] c, double d) {
        if (d > 1.4) {
            return;
        }
        double floor = c[4] - c[3];
        double wall = smooth(0.78, 1.0, d);
        double h = floor + (col.baseHeight - floor) * wall;
        // El borde se hunde un poco (grietas)
        h -= 1.5 * (1.0 - smooth(1.0, 1.35, d)) * smooth(0.95, 1.05, d);
        col.baseHeight = h;
        col.height = h;
        col.roughFactor *= wall;
        col.volc = SINKHOLE;
        col.volcD = d;
        col.volcFlow = 0.0;
        col.volcTop = c[4];
        col.volcH = c[3];
        if (d < 0.8) {
            col.lavaLevel = floor + 3.0;
        }
    }

    // Centros de un tipo de formación en un rectángulo (para pruebas y el editor): {x, z, radio, alto}
    List<int[]> centers(int kind, int x0, int z0, int x1, int z1) {
        List<int[]> out = new ArrayList<>();
        if (chance[kind] <= 0.0) {
            return out;
        }
        double cell = CELL[kind];
        for (long i = Math.floorDiv(x0, (long) cell); i <= Math.floorDiv(x1, (long) cell); i++) {
            for (long j = Math.floorDiv(z0, (long) cell); j <= Math.floorDiv(z1, (long) cell); j++) {
                double[] c = computeCenter(kind, i, j);
                if (c.length > 0) {
                    out.add(new int[] { (int) c[0], (int) c[1], (int) c[2], (int) c[3], c.length > 4 ? (int) c[4] : 0 });
                }
            }
        }
        return out;
    }
}
