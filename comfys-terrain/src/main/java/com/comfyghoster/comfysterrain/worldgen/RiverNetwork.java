package com.comfyghoster.comfysterrain.worldgen;

import java.util.Arrays;
import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfysterrain.worldgen.TerrainEngine.Column;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.comfyghoster.comfysterrain.worldgen.noise.Noise2;

// La RED DE RÍOS. Idea (escrita desde cero, inspirada en cómo corre el agua de verdad):
//   - El mundo se cubre con una rejilla de "nudos" (uno cada ~112 bloques, movidos un poco al azar para que no se vea la rejilla).
//   - En cada nudo se mira la altura aproximada del terreno (sin el detalle fino). El agua de cada nudo baja al vecino más bajo.
//   - Se cuenta cuántos nudos vierten su agua en cada uno (su "cuenca"). Donde la cuenca es bastante grande nace un río; al juntarse
//     afluentes crece y se ensancha hasta llegar al mar. Si el agua queda atrapada en un hoyo, se forma un LAGO.
//   - El nivel del agua baja siempre río abajo (depende de la altura del nudo), así nunca sube una cuesta.
// Como contar cuencas necesita mirar lejos, se calcula por "baldosas" de 20x20 nudos con un margen grande alrededor, una sola vez,
// y se guardan (son inmutables: varios hilos pueden leerlas a la vez).
public final class RiverNetwork {
    static final double G = 112.0;
    private static final int TS = 20;
    private static final int MARGIN = 36;
    private static final int RADIUS = 3;

    private final TerrainEngine engine;
    private final long seed;
    private final double amount;
    private final double widthK;
    private final double depthK;
    private final double slope;
    private final double valleyK;
    private final double meanders;
    private final double lakes;
    private final double threshold;
    private final Noise2 meanderX;
    private final Noise2 meanderZ;
    private final ConcurrentHashMap<Long, TileSlot> tiles = new ConcurrentHashMap<>();
    private final ThreadLocal<Tile[]> recent = ThreadLocal.withInitial(() -> new Tile[4]);

    RiverNetwork(TerrainEngine engine, TerrainSettings s, long seed) {
        this.engine = engine;
        this.seed = seed;
        this.amount = s.get(Param.RIVER_AMOUNT);
        this.widthK = s.get(Param.RIVER_WIDTH);
        this.depthK = s.get(Param.RIVER_DEPTH);
        this.slope = s.get(Param.RIVER_SLOPE);
        this.valleyK = s.get(Param.VALLEY_WIDTH);
        this.meanders = s.get(Param.MEANDERS);
        this.lakes = s.get(Param.LAKES);
        // Cuenca mínima (en nudos) para que nazca un río: menos = más ríos
        this.threshold = 6.0 * Math.pow(10.0, (1.0 - amount) * 1.05);
        this.meanderX = new Noise2(seed * 31L + 901L);
        this.meanderZ = new Noise2(seed * 31L + 902L);
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // Datos de una baldosa: para cada nudo, su tramo de río hasta el nudo de abajo (si lo tiene) y su lago (si lo tiene)
    static final class Tile {
        final int ti;
        final int tj;
        final float[] px = new float[TS * TS];
        final float[] pz = new float[TS * TS];
        final float[] dx = new float[TS * TS];
        final float[] dz = new float[TS * TS];
        final float[] wl = new float[TS * TS];
        final float[] dwl = new float[TS * TS];
        final float[] hw = new float[TS * TS];
        final float[] dhw = new float[TS * TS];
        final float[] lake = new float[TS * TS];
        final boolean[] river = new boolean[TS * TS];

        Tile(int ti, int tj) {
            this.ti = ti;
            this.tj = tj;
        }
    }

    private static final class TileSlot {
        private volatile Tile tile;

        Tile get(RiverNetwork net, int ti, int tj) {
            Tile t = tile;
            if (t == null) {
                synchronized (this) {
                    t = tile;
                    if (t == null) {
                        t = net.build(ti, tj);
                        tile = t;
                    }
                }
            }
            return t;
        }
    }

    private Tile tile(int ti, int tj) {
        Tile[] r = recent.get();
        for (Tile t : r) {
            if (t != null && t.ti == ti && t.tj == tj) {
                return t;
            }
        }
        long key = ((long) ti << 32) ^ (tj & 0xFFFFFFFFL);
        TileSlot slot = tiles.computeIfAbsent(key, k -> new TileSlot());
        if (tiles.size() > 96) {
            // (memoria acotada: se olvidan algunas baldosas viejas; si se vuelven a necesitar, se recalculan igual)
            Iterator<Long> it = tiles.keySet().iterator();
            for (int n = 0; n < 32 && it.hasNext(); n++) {
                Long k = it.next();
                if (k != key) {
                    it.remove();
                }
            }
        }
        Tile t = slot.get(this, ti, tj);
        System.arraycopy(r, 0, r, 1, r.length - 1);
        r[0] = t;
        return t;
    }

    // Posición del nudo (i, j): dentro de su casilla, movido al azar pero siempre igual
    private double[] nodePos(int i, int j, double[] out) {
        long h = mix(seed ^ (i * 0x9E3779B97F4A7C15L) ^ (j * 0xC2B2AE3D27D4EB4FL));
        double u = ((h >>> 11) & 0xFFFFF) / (double) 0xFFFFF;
        double v = ((h >>> 33) & 0xFFFFF) / (double) 0xFFFFF;
        out[0] = (i + 0.15 + 0.7 * u) * G;
        out[1] = (j + 0.15 + 0.7 * v) * G;
        return out;
    }

    private double nodeRandom(int i, int j) {
        long h = mix(seed * 7L ^ (i * 0xD6E8FEB86659FD93L) ^ (j * 0x9E3779B97F4A7C15L) ^ 0x1234L);
        return ((h >>> 11) & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    double waterLevelFor(double potential, boolean ocean) {
        if (ocean) {
            return TerrainEngine.SEA;
        }
        return TerrainEngine.SEA + slope * 0.55 * Math.max(0.0, potential - TerrainEngine.SEA);
    }

    private double halfWidth(double flow) {
        double w = (3.4 + 2.5 * (Math.sqrt(Math.max(1.0, flow / threshold)) - 1.0)) * widthK;
        return Math.max(3.2, Math.min(30.0, w));
    }

    // ¿Es el punto más bajo de su hondonada? (así sale UN lago por hondonada y no un rosario de charcas)
    private static boolean isPitBottom(double[] p, int n, int a, int b) {
        double v = p[a * n + b];
        for (int da = -1; da <= 1; da++) {
            for (int db = -1; db <= 1; db++) {
                if ((da != 0 || db != 0) && p[(a + da) * n + (b + db)] < v) {
                    return false;
                }
            }
        }
        return true;
    }

    // Calcula una baldosa: alturas de todos los nudos (con margen), hacia dónde baja cada uno, y la cuenca de cada uno
    private Tile build(int ti, int tj) {
        int n = TS + 2 * MARGIN;
        int i0 = ti * TS - MARGIN;
        int j0 = tj * TS - MARGIN;
        double[] p = new double[n * n];
        float[] posX = new float[n * n];
        float[] posZ = new float[n * n];
        boolean[] ocean = new boolean[n * n];
        double[] tmp = new double[2];
        Column scratch = new Column();
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                int k = a * n + b;
                nodePos(i0 + a, j0 + b, tmp);
                posX[k] = (float) tmp[0];
                posZ[k] = (float) tmp[1];
                p[k] = engine.potential(tmp[0], tmp[1], scratch);
                ocean[k] = scratch.cn < 0.0 || p[k] < TerrainEngine.SEA - 0.5;
            }
        }
        // "Inundación por prioridad": se empieza por el mar (y por el borde lejano del margen) y se va subiendo por los nudos del más
        // bajo al más alto; cada nudo vierte en el nudo desde el que se llegó. Así NO quedan hoyos sin salida: si hay una hondonada,
        // su nivel "lleno" sube hasta el borde por donde rebosa, y ahí queda un LAGO (nivel lleno por encima del suelo).
        double[] fill = new double[n * n];
        int[] down = new int[n * n];
        Arrays.fill(down, -1);
        boolean[] seen = new boolean[n * n];
        int[] popOrder = new int[n * n];
        int popped = 0;
        java.util.PriorityQueue<long[]> pq = new java.util.PriorityQueue<>((x, y) -> Double.compare(Double.longBitsToDouble(x[0]), Double.longBitsToDouble(y[0])));
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                int k = a * n + b;
                if (ocean[k] || a == 0 || b == 0 || a == n - 1 || b == n - 1) {
                    seen[k] = true;
                    fill[k] = ocean[k] ? Math.min(p[k], TerrainEngine.SEA) : p[k];
                    pq.add(new long[] { Double.doubleToLongBits(fill[k]), k });
                }
            }
        }
        while (!pq.isEmpty()) {
            long[] e = pq.poll();
            int k = (int) e[1];
            popOrder[popped++] = k;
            int a = k / n;
            int b = k % n;
            for (int da = -1; da <= 1; da++) {
                for (int db = -1; db <= 1; db++) {
                    int aa = a + da;
                    int bb = b + db;
                    if ((da == 0 && db == 0) || aa < 0 || bb < 0 || aa >= n || bb >= n) {
                        continue;
                    }
                    int kk = aa * n + bb;
                    if (seen[kk]) {
                        continue;
                    }
                    seen[kk] = true;
                    fill[kk] = Math.max(p[kk], fill[k] + 0.01);
                    down[kk] = k;
                    pq.add(new long[] { Double.doubleToLongBits(fill[kk]), kk });
                }
            }
        }
        // Cuencas: de arriba abajo (orden inverso al de la inundación), cada nudo pasa su agua al de abajo
        double[] flow = new double[n * n];
        Arrays.fill(flow, 1.0);
        boolean[] hasUp = new boolean[n * n];
        for (int q = popped - 1; q >= 0; q--) {
            int k = popOrder[q];
            int d = down[k];
            if (d >= 0 && !ocean[k]) {
                flow[d] += flow[k];
                if (flow[k] >= threshold) {
                    hasUp[d] = true;
                }
            }
        }
        double lakeDepthMin = 3.0 + 9.0 * (1.0 - lakes);
        Tile t = new Tile(ti, tj);
        for (int a = 0; a < TS; a++) {
            for (int b = 0; b < TS; b++) {
                int k = (a + MARGIN) * n + (b + MARGIN);
                int o = a * TS + b;
                t.px[o] = posX[k];
                t.pz[o] = posZ[k];
                t.wl[o] = (float) waterLevelFor(fill[k], ocean[k]);
                boolean isRiver = amount > 0.0 && !ocean[k] && flow[k] >= threshold;
                int d = down[k];
                if (isRiver && d >= 0) {
                    t.river[o] = true;
                    t.dx[o] = posX[d];
                    t.dz[o] = posZ[d];
                    t.dwl[o] = (float) Math.min(t.wl[o], waterLevelFor(fill[d], ocean[d]));
                    // Un río que nace empieza estrecho
                    t.hw[o] = (float) (hasUp[k] ? halfWidth(flow[k]) : halfWidth(flow[k]) * 0.45);
                    t.dhw[o] = (float) halfWidth(flow[d]);
                }
                // Lagos: en las hondonadas (el nivel lleno queda por encima del suelo) y algunos a lo largo de los ríos
                if (!ocean[k] && amount > 0.0 && lakes > 0.0) {
                    double rel = Math.sqrt(Math.max(1.0, flow[k] / threshold));
                    double depth = fill[k] - p[k];
                    if (depth > lakeDepthMin && flow[k] >= threshold * 0.9 && isPitBottom(p, n, a + MARGIN, b + MARGIN)) {
                        double r = (14.0 + 6.0 * rel + 2.5 * depth) * (0.45 + 1.1 * lakes);
                        t.lake[o] = (float) Math.min(130.0, Math.max(r, halfWidth(flow[k]) * 2.2));
                    } else if (isRiver && nodeRandom(i0 + a + MARGIN, j0 + b + MARGIN) < 0.05 * lakes) {
                        t.lake[o] = (float) Math.min(110.0, (11.0 + 5.0 * rel) * (0.5 + lakes));
                    }
                }
            }
        }
        return t;
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // Talla los ríos y lagos en una columna: mira los tramos cercanos y mezcla la altura del terreno con el perfil del valle.
    // minRiver: ancho mínimo (solo para la vista previa)
    void carve(int x, int z, Column col, double minRiver) {
        if (amount <= 0.0) {
            return;
        }
        if (col.volc != 0 && col.volcD < 1.2) {
            return;
        }
        double ht = col.baseHeight;
        if (col.cn < -0.6) {
            return;
        }
        double mAmp = 10.0 + 34.0 * meanders;
        double qx = x + mAmp * meanderX.fbm(x / 190.0, z / 190.0, 2);
        double qz = z + mAmp * meanderZ.fbm(x / 190.0, z / 190.0, 2);
        int ci = (int) Math.floor(qx / G);
        int cj = (int) Math.floor(qz / G);
        double sumW = 0.0;
        double sumP = 0.0;
        double maxA = 0.0;
        double bestRel = Double.MAX_VALUE;
        double water = Double.NaN;
        double riverness = 0.0;
        for (int di = -RADIUS; di <= RADIUS; di++) {
            for (int dj = -RADIUS; dj <= RADIUS; dj++) {
                int i = ci + di;
                int j = cj + dj;
                int ti = Math.floorDiv(i, TS);
                int tj = Math.floorDiv(j, TS);
                Tile t = tile(ti, tj);
                int o = (i - ti * TS) * TS + (j - tj * TS);
                if (t.river[o]) {
                    double ax = t.px[o];
                    double az = t.pz[o];
                    double bx = t.dx[o] - ax;
                    double bz = t.dz[o] - az;
                    double len2 = bx * bx + bz * bz;
                    double u = len2 > 0.0 ? ((qx - ax) * bx + (qz - az) * bz) / len2 : 0.0;
                    u = u < 0.0 ? 0.0 : (u > 1.0 ? 1.0 : u);
                    double ex = qx - (ax + bx * u);
                    double ez = qz - (az + bz * u);
                    double d = Math.sqrt(ex * ex + ez * ez);
                    double hw = t.hw[o] + (t.dhw[o] - t.hw[o]) * u;
                    double wl = t.wl[o] + (t.dwl[o] - t.wl[o]) * u;
                    double depth = (1.3 + 0.26 * hw) * depthK;
                    double[] r = influence(d, Math.max(hw, minRiver), wl, depth, ht);
                    if (r != null) {
                        sumW += r[1];
                        sumP += r[0] * r[1];
                        maxA = Math.max(maxA, r[1]);
                        riverness = Math.max(riverness, r[2]);
                        double rel = d / Math.max(hw, minRiver);
                        if (rel < 1.0 && rel < bestRel) {
                            bestRel = rel;
                            water = wl;
                        }
                    }
                }
                float lr = t.lake[o];
                if (lr > 0.0f) {
                    double ex = qx - t.px[o];
                    double ez = qz - t.pz[o];
                    double d = Math.sqrt(ex * ex + ez * ez);
                    double wl = t.wl[o];
                    double depth = (2.5 + 0.1 * lr) * depthK;
                    double[] r = influence(d, lr, wl, depth, ht);
                    if (r != null) {
                        sumW += r[1];
                        sumP += r[0] * r[1];
                        maxA = Math.max(maxA, r[1]);
                        riverness = Math.max(riverness, r[2]);
                        double rel = d / lr;
                        if (rel < 1.0 && rel < bestRel) {
                            bestRel = rel;
                            water = wl;
                        }
                    }
                }
            }
        }
        if (sumW > 0.0) {
            double target = sumP / sumW;
            col.height = ht + (target - ht) * maxA;
        }
        if (!Double.isNaN(water) || maxA > 0.5) {
            col.waterLevel = water;
        }
        col.riverness = riverness;
    }

    // Perfil de un río/lago a distancia d de su centro: [altura, peso 0..1, cuánto es río para el bioma]. null si queda lejos
    private double[] influence(double d, double hw, double wl, double depth, double ht) {
        double valley = Math.max(5.0 + hw * 0.7, Math.abs(ht - wl) * 1.55 * valleyK);
        valley = Math.min(valley, 300.0);
        if (d >= hw + valley) {
            return null;
        }
        double prof;
        if (d < hw) {
            double q = d / hw;
            prof = wl - depth * (1.0 - q * q);
        } else {
            // La orilla: justo por encima del agua
            prof = wl + Math.min(1.0, (d - hw) / 3.0) * 1.2;
        }
        double a = 1.0 - TerrainEngine.smooth(hw, hw + valley, d);
        double rv = 1.0 - TerrainEngine.smooth(hw, hw + 6.0, d);
        return new double[] { prof, a, rv };
    }
}
