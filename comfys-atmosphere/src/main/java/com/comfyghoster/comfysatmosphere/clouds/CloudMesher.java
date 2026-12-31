package com.comfyghoster.comfysatmosphere.clouds;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;

// LA MALLA DE UN TROZO DE NUBES (CHUNK x CHUNK bloques). Cada columna del mapa de nubes (CloudField) se convierte en una pila de
// vóxeles (cubitos) del tamaño que toque: más grandes cuanto más lejos. Solo se dibujan las caras que tocan el aire.
//
// SOMBRA EN CADA CUBITO, BLOQUE A BLOQUE (2026-12-21): cada cara lleva UN solo tono (sin degradados), según hacia dónde mira (lo hace
// el shader: arriba la más clara, los lados en tono medio, abajo la más oscura) y lo tapado que está ESE cubito: los cubitos que tiene
// encima en su columna (la parte baja de una nube gruesa, más oscura) y los de al lado (rincones, escalones, grietas), más la luz del
// sol que le llega a través de la nube (ver signature). Las caras seguidas se juntan en una sola SOLO si tienen el mismo tono: así el
// número de caras no se dispara.
//
// En los bordes del trozo, los lados se dibujan enteros (el trozo de al lado puede tener otro tamaño de cubito y no encajar justo: así no
// quedan rendijas), pero la sombra sí mira las columnas de al lado (se calcula una columna de más alrededor). Se hace en un hilo aparte:
// aquí no se toca la gráfica, solo se preparan los datos
final class CloudMesher {
    static final int CHUNK = 256;

    // La altura de la capa de nubes (la base) mientras se construye un trozo: para saber a qué altura de la capa está cada esquina. Solo
    // la usa el hilo de las nubes (uno solo), así que pueden ser campos
    private static float layerBase;
    // El tamaño del cubito (bloques) del trozo que se construye
    private static int voxelSize;
    private static int[] bot;
    private static int[] top;
    private static int m;
    private static int maxTop;
    // Hacia dónde está la luz (el sol, o la luna de noche) mientras se construye: para las sombras que unas partes de la nube dan a otras
    private static float lx;
    private static float ly;
    private static float lz;

    private CloudMesher() {
    }

    // BLOQUES DE TAMAÑOS Y FORMAS VARIADOS: el cielo se reparte en zonas de 4x4 cubitos (fijas en el mundo, así los trozos vecinos
    // coinciden). Cada zona elige al azar (siempre lo mismo para el mismo sitio) cómo se agrupan sus cubitos:
    //   cubitos sueltos, cuadrados de 2x2, un bloque de 4x4, o barras alargadas (4x2 tumbadas o 2x4 de pie).
    // Cada grupo se vuelve UN bloque: si la mayor parte tiene nube, todo el grupo la tiene, con la base más baja y la cima media, y su
    // altura redondeada al tamaño del bloque. Así una nube mezcla piezas pequeñas y grandes
    static final int ZONE = 4;
    // Los patrones: anchura y profundidad de los bloques de cada uno
    static final int[][] PATTERNS = { { 1, 1 }, { 2, 2 }, { 4, 4 }, { 4, 2 }, { 2, 4 }, { 2, 2 }, { 1, 1 }, { 4, 2 } };

    private static void varyBlocks(double originX, double originZ, int voxel, int n) {
        // A lo lejos (cubitos ya enormes) no hace falta
        if (voxel >= 32) {
            return;
        }
        int gx0 = (int) Math.floor(originX / voxel);
        int gz0 = (int) Math.floor(originZ / voxel);
        // Las zonas que tocan este trozo (con su columna de más alrededor)
        int zx0 = Math.floorDiv(gx0 - 1, ZONE);
        int zx1 = Math.floorDiv(gx0 + n, ZONE);
        int zz0 = Math.floorDiv(gz0 - 1, ZONE);
        int zz1 = Math.floorDiv(gz0 + n, ZONE);
        for (int zz = zz0; zz <= zz1; zz++) {
            for (int zx = zx0; zx <= zx1; zx++) {
                int h = hash(zx, zz, voxel);
                int[] pattern = PATTERNS[h & 7];
                int w = pattern[0];
                int d = pattern[1];
                // (con los cubitos finos de 2 bloques, como mucho grupos de 2x2: si no, los bloques grandes se comen el detalle de la cima)
                if (voxel <= 2) {
                    w = Math.min(w, 2);
                    d = Math.min(d, 2);
                }
                if (w == 1 && d == 1) {
                    continue;
                }
                for (int bz = 0; bz < ZONE; bz += d) {
                    for (int bx = 0; bx < ZONE; bx += w) {
                        // El bloque en el mundo, pasado a índices de este trozo (i, j de -1 a n)
                        int i0 = zx * ZONE + bx - gx0;
                        int j0 = zz * ZONE + bz - gz0;
                        merge(i0, j0, w, d, n);
                    }
                }
            }
        }
    }

    // Une las columnas de un bloque (desde i0, j0; w x d) en una sola pieza (o lo vacía si casi no tiene nube)
    private static void merge(int i0, int j0, int w, int d, int n) {
        int filled = 0;
        int area = 0;
        int lo = Integer.MAX_VALUE;
        int sumTop = 0;
        for (int j = j0; j < j0 + d; j++) {
            for (int i = i0; i < i0 + w; i++) {
                if (i < -1 || j < -1 || i > n || j > n) {
                    continue;
                }
                area++;
                int k = (j + 1) * m + (i + 1);
                if (top[k] > bot[k]) {
                    filled++;
                    lo = Math.min(lo, bot[k]);
                    sumTop += top[k];
                }
            }
        }
        if (area == 0) {
            return;
        }
        boolean keep = filled * 2 > area;
        int blockHeight = 0;
        if (keep) {
            // La cima: la media de sus columnas (con la más alta salían torres); la altura, redondeada al lado más corto del bloque
            int step = Math.min(w, d);
            int avgTop = Math.round((float) sumTop / filled);
            blockHeight = Math.max(step, Math.round((avgTop - lo) / (float) step) * step);
            maxTop = Math.max(maxTop, lo + blockHeight);
        }
        for (int j = j0; j < j0 + d; j++) {
            for (int i = i0; i < i0 + w; i++) {
                if (i < -1 || j < -1 || i > n || j > n) {
                    continue;
                }
                int k = (j + 1) * m + (i + 1);
                bot[k] = keep ? lo : 0;
                top[k] = keep ? lo + blockHeight : 0;
            }
        }
    }

    static int hash(int x, int z, int salt) {
        int h = x * 0x27D4EB2D ^ z * 0x165667B1 ^ salt * 0x9E3779B9;
        h ^= h >>> 15;
        h *= 0x85EBCA77;
        h ^= h >>> 13;
        return h;
    }

    // null = en ese trozo no hay nubes. quads[0] = cuántas caras salieron. (lightX, lightY, lightZ): hacia la luz, de largo 1
    static MeshData build(double originX, double originZ, int voxel, float amount, float baseY, float lightX, float lightY, float lightZ,
            ByteBufferBuilder bytes, int[] quads) {
        layerBase = baseY;
        voxelSize = voxel;
        lx = lightX;
        ly = lightY;
        lz = lightZ;
        int n = CHUNK / voxel;
        m = n + 2;
        bot = new int[m * m];
        top = new int[m * m];
        maxTop = Integer.MIN_VALUE;
        float[] column = new float[2];
        boolean any = false;
        // (con una columna de más alrededor, para la sombra de los bordes)
        for (int j = -1; j <= n; j++) {
            for (int i = -1; i <= n; i++) {
                double x = originX + (i + 0.5) * voxel;
                double z = originZ + (j + 0.5) * voxel;
                if (CloudField.column(x, z, amount, baseY, column)) {
                    int b = (int) Math.floor(column[0] / voxel);
                    int t = Math.max(b + 1, Math.round(column[1] / voxel));
                    int k = (j + 1) * m + (i + 1);
                    bot[k] = b;
                    top[k] = t;
                    maxTop = Math.max(maxTop, t);
                    if (i >= 0 && j >= 0 && i < n && j < n) {
                        any = true;
                    }
                }
            }
        }
        if (!any) {
            quads[0] = 0;
            return null;
        }
        if (com.comfyghoster.comfysatmosphere.Config.CLOUD_VARIETY.get()) {
            varyBlocks(originX, originZ, voxel, n);
        }
        BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        int count = 0;
        // Arriba (+Y) y abajo (-Y): tiras a lo largo de x, a la misma altura y con la misma sombra en las esquinas
        for (int dir = 0; dir < 2; dir++) {
            for (int j = 0; j < n; j++) {
                int i = 0;
                while (i < n) {
                    if (!column(i, j)) {
                        i++;
                        continue;
                    }
                    int y = dir == 0 ? top(i, j) - 1 : bot(i, j);
                    int sig = signature(dir, i, y, j);
                    int run = 1;
                    while (i + run < n && column(i + run, j) && (dir == 0 ? top(i + run, j) - 1 : bot(i + run, j)) == y
                            && signature(dir, i + run, y, j) == sig) {
                        run++;
                    }
                    emit(buffer, dir, i, y, j, run, 1, sig, voxel);
                    count++;
                    i += run;
                }
            }
        }
        // Los lados (+X, -X, +Z, -Z): en cada columna, las capas que dan al aire, juntas hacia arriba mientras la sombra sea igual
        for (int dir = 2; dir < 6; dir++) {
            int dx = DX[dir];
            int dz = DZ[dir];
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    if (!column(i, j)) {
                        continue;
                    }
                    int ni = i + dx;
                    int nj = j + dz;
                    boolean border = ni < 0 || nj < 0 || ni >= n || nj >= n;
                    int b = bot(i, j);
                    int t = top(i, j);
                    int y = b;
                    while (y < t) {
                        if (!border && solid(ni, y, nj)) {
                            y++;
                            continue;
                        }
                        int sig = signature(dir, i, y, j);
                        int run = 1;
                        while (y + run < t && (border || !solid(ni, y + run, nj)) && signature(dir, i, y + run, j) == sig) {
                            run++;
                        }
                        emit(buffer, dir, i, y, j, 1, run, sig, voxel);
                        count++;
                        y += run;
                    }
                }
            }
        }
        quads[0] = count;
        bot = null;
        top = null;
        return count == 0 ? null : buffer.buildOrThrow();
    }

    // ---- Las 6 direcciones: 0 = arriba, 1 = abajo, 2 = +X, 3 = -X, 4 = +Z, 5 = -Z
    private static final int[] DX = { 0, 0, 1, -1, 0, 0 };
    private static final int[] DY = { 1, -1, 0, 0, 0, 0 };
    private static final int[] DZ = { 0, 0, 0, 0, 1, -1 };
    // Los dos ejes de cada cara (para buscar los vecinos de cada esquina): {x, y, z} de cada uno
    private static final int[][] T1 = { { 1, 0, 0 }, { 1, 0, 0 }, { 0, 0, 1 }, { 0, 0, 1 }, { 1, 0, 0 }, { 1, 0, 0 } };
    private static final int[][] T2 = { { 0, 0, 1 }, { 0, 0, 1 }, { 0, 1, 0 }, { 0, 1, 0 }, { 0, 1, 0 }, { 0, 1, 0 } };

    private static boolean column(int i, int j) {
        int k = (j + 1) * m + (i + 1);
        return top[k] != bot[k];
    }

    private static int top(int i, int j) {
        return top[(j + 1) * m + (i + 1)];
    }

    private static int bot(int i, int j) {
        return bot[(j + 1) * m + (i + 1)];
    }

    // ¿Hay un cubito en (i, y, j)? (fuera de lo calculado, no)
    private static boolean solid(int i, int y, int j) {
        if (i < -1 || j < -1 || i > m - 2 || j > m - 2) {
            return false;
        }
        int k = (j + 1) * m + (i + 1);
        return y >= bot[k] && y < top[k];
    }

    // LA SOMBRA DE UNA CARA, PLANA Y BLOQUE A BLOQUE (2026-12-21; antes era por esquinas, con degradados suaves): toda la cara del cubito
    // (i, y, j) lleva el mismo tono, así cada bloque se lee como un bloque. Se guarda en un número:
    //  - bits 0-2: lo TAPADO que está el cubito (0 = al aire, 7 = muy encerrado). Suma dos cosas:
    //      * los cubitos que tiene ENCIMA en su columna (cuanto más abajo en una nube gruesa, más oscuro: por columnas)
    //      * los cubitos de AL LADO de la cara (los 8 que rodean la casilla de aire que tiene delante): rincones, escalones y grietas
    //  - bits 3-4: la luz del sol que le llega (de 0 = a oscuras a 3 = luz plena): cuánta nube atraviesa el rayo hacia el sol, así el
    //    interior y la base se oscurecen y las partes finas dejan pasar luz
    //  - bits 5-6: lo gruesa que es la nube en esa columna (0 = una capa fina, 3 = muy gruesa)
    //  - bits 7-9: a qué altura de toda la capa llega la cima de esa columna (las torres altas, algo más claras)
    private static int signature(int dir, int i, int y, int j) {
        int fx = i + DX[dir];
        int fy = y + DY[dir];
        int fz = j + DZ[dir];
        int[] t1 = T1[dir];
        int[] t2 = T2[dir];
        // Los 8 vecinos de la casilla de delante, en el plano de la cara: los de los lados cuentan 2 y los de las esquinas 1 (0 a 12)
        int ring = 0;
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) {
                    continue;
                }
                if (solid(fx + a * t1[0] + b * t2[0], fy + a * t1[1] + b * t2[1], fz + a * t1[2] + b * t2[2])) {
                    ring += a == 0 || b == 0 ? 2 : 1;
                }
            }
        }
        int k = (j + 1) * m + (i + 1);
        // Los cubitos que tiene encima (la cara de arriba no tiene ninguno: da al cielo)
        int above = dir == 0 ? 0 : Math.max(0, top[k] - 1 - y);
        int occ = Math.min(7, Math.min(4, (above + 1) / 2) + (ring + 1) / 3);
        int sig = occ;
        int hits = depthToLight(i + 0.5f + DX[dir] * 0.51f, y + 0.5f + DY[dir] * 0.51f, j + 0.5f + DZ[dir] * 0.51f);
        int light = hits == 0 ? 3 : hits <= 2 ? 2 : hits <= 5 ? 1 : 0;
        sig |= light << 3;
        int thick = top[k] - bot[k];
        int thickLevel = thick <= 2 ? 0 : thick <= 5 ? 1 : thick <= 10 ? 2 : 3;
        sig |= thickLevel << 5;
        // (la altura de la cima de la columna, en bloques de verdad: top está en cubitos)
        float layer = Math.max(0.0f, Math.min(1.0f, (top[k] * voxelSize - (layerBase - 6.0f)) / 110.0f));
        sig |= Math.round(layer * 7.0f) << 7;
        return sig;
    }

    // Desde el centro de una cara (en cubitos), un rayo hacia la luz: cuantos cubitos de nube atraviesa antes de salir (la "profundidad
    // optica"; se cuenta hasta 8, mas ya es oscuridad total)
    private static int depthToLight(float x, float y, float z) {
        int hits = 0;
        int lastI = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        int lastJ = Integer.MIN_VALUE;
        for (int s = 1; s <= 48; s++) {
            float t = s * 0.6f;
            float py = y + ly * t;
            if (py >= maxTop) {
                break;
            }
            int i = (int) Math.floor(x + lx * t);
            int j = (int) Math.floor(z + lz * t);
            if (i < -1 || j < -1 || i > m - 2 || j > m - 2) {
                break;
            }
            int cy = (int) Math.floor(py);
            if ((i != lastI || cy != lastY || j != lastJ) && solid(i, cy, j)) {
                hits++;
                if (hits >= 8) {
                    break;
                }
            }
            lastI = i;
            lastY = cy;
            lastJ = j;
        }
        return hits;
    }

    // Una cara (o una tira de caras iguales): la del cubito (i, y, j) en la dirección dir, alargada "along" cubitos en x (arriba/abajo) o
    // "up" cubitos hacia arriba (lados)
    private static void emit(BufferBuilder buffer, int dir, int i, int y, int j, int along, int up, int sig, int voxel) {
        float x0 = i * voxel;
        float x1 = (i + along) * voxel;
        float y0 = y * voxel;
        float y1 = (y + up) * voxel;
        float z0 = j * voxel;
        float z1 = (j + 1) * voxel;
        float[][] p = new float[4][];
        switch (dir) {
            case 0 -> {
                p[0] = new float[] { x0, y1, z0 };
                p[1] = new float[] { x0, y1, z1 };
                p[2] = new float[] { x1, y1, z1 };
                p[3] = new float[] { x1, y1, z0 };
            }
            case 1 -> {
                p[0] = new float[] { x0, y0, z0 };
                p[1] = new float[] { x1, y0, z0 };
                p[2] = new float[] { x1, y0, z1 };
                p[3] = new float[] { x0, y0, z1 };
            }
            case 2 -> {
                p[0] = new float[] { x1, y0, z0 };
                p[1] = new float[] { x1, y1, z0 };
                p[2] = new float[] { x1, y1, z1 };
                p[3] = new float[] { x1, y0, z1 };
            }
            case 3 -> {
                p[0] = new float[] { x0, y0, z1 };
                p[1] = new float[] { x0, y1, z1 };
                p[2] = new float[] { x0, y1, z0 };
                p[3] = new float[] { x0, y0, z0 };
            }
            case 4 -> {
                p[0] = new float[] { x1, y0, z1 };
                p[1] = new float[] { x1, y1, z1 };
                p[2] = new float[] { x0, y1, z1 };
                p[3] = new float[] { x0, y0, z1 };
            }
            default -> {
                p[0] = new float[] { x0, y0, z0 };
                p[1] = new float[] { x0, y1, z0 };
                p[2] = new float[] { x1, y1, z0 };
                p[3] = new float[] { x1, y0, z0 };
            }
        }
        // Las 4 esquinas con LOS MISMOS valores: la cara sale de un solo tono (bloque a bloque, sin degradados). En el rojo, a qué altura
        // de toda la capa llega la cima de esa columna; en el verde, lo despejado que está el cubito (255 al aire, 0 muy encerrado); en el
        // azul, cuánta luz del sol le llega (255 plena, 0 nada); en el alfa, lo FINA que es la nube ahí (255 = una capa fina)
        int height = ((sig >> 7) & 7) * 255 / 7;
        int clear = 255 - (sig & 7) * 255 / 7;
        int sun = ((sig >> 3) & 3) * 85;
        int thin = 255 - ((sig >> 5) & 3) * 85;
        for (int c = 0; c < 4; c++) {
            buffer.addVertex(p[c][0], p[c][1], p[c][2]).setColor(height, clear, sun, thin).setNormal(DX[dir], DY[dir], DZ[dir]);
        }
    }
}
