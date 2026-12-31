package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;

// EL PELO, EN CUBITOS. Una rejilla de cubitos de medio píxel de la skin (el doble de detalle que ella, como el cuerpo de NakedSkins) que
// se rellena con mechones y luego se convierte en una malla: solo salen las caras que se ven, cada una con su tono. Como todo el pelo es
// una sola pieza maciza, no hay cajas superpuestas ni caras que coincidan (que parpadearían).
// Medidas en MEDIOS PÍXELES, con los ejes de los modelos de Minecraft: Y hacia abajo y la cara mirando a -Z. La cabeza ocupa de
// (-8,-16,-8) a (8,0,8).
// Cada cubito guarda su TONO: de 1 (el más oscuro) a TONES (el más claro); TIE es la goma o la cinta, que no se tiñe del color del pelo
final class HairVoxels {
    static final int TONES = 15;
    static final int TIE = 16;

    // Una cara ya calculada: 4 esquinas (píxeles de la skin), hacia dónde mira (DIRS) y su tono
    record Face(float[] corners, int dir, int tone) {
    }

    static final int[][] DIRS = { { -1, 0, 0 }, { 1, 0, 0 }, { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 } };

    private final int x0;
    private final int y0;
    private final int z0;
    private final int nx;
    private final int ny;
    private final int nz;
    private final byte[] cells;
    // ¿Va sobre la cabeza? (entonces las caras pegadas a ella no se dibujan: no se ven)
    private final boolean onHead;

    HairVoxels(int x0, int y0, int z0, int x1, int y1, int z1, boolean onHead) {
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.nx = x1 - x0;
        this.ny = y1 - y0;
        this.nz = z1 - z0;
        this.cells = new byte[nx * ny * nz];
        this.onHead = onHead;
    }

    static HairVoxels head() {
        return new HairVoxels(-22, -34, -22, 22, 8, 22, true);
    }

    private int index(int x, int y, int z) {
        int i = x - x0;
        int j = y - y0;
        int k = z - z0;
        return i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz ? -1 : (i * ny + j) * nz + k;
    }

    int get(int x, int y, int z) {
        int i = index(x, y, z);
        return i < 0 ? 0 : cells[i];
    }

    boolean filled(int x, int y, int z) {
        return get(x, y, z) != 0;
    }

    static boolean insideHead(int x, int y, int z) {
        return x >= -8 && x < 8 && y >= -16 && y < 0 && z >= -8 && z < 8;
    }

    void set(int x, int y, int z, int tone) {
        int i = index(x, y, z);
        if (i >= 0 && !(onHead && insideHead(x, y, z))) {
            cells[i] = (byte) (tone == 0 || tone == TIE ? tone : Math.max(1, Math.min(TONES, tone)));
        }
    }

    interface Test {
        boolean keep(int x, int y, int z);
    }

    // Una copia solo con los cubitos que cumplen algo (lo que asoma por debajo de un sombrero, el hueco de las orejas...)
    HairVoxels filter(Test test) {
        HairVoxels copy = new HairVoxels(x0, y0, z0, x0 + nx, y0 + ny, z0 + nz, onHead);
        for (int x = x0; x < x0 + nx; x++) {
            for (int y = y0; y < y0 + ny; y++) {
                for (int z = z0; z < z0 + nz; z++) {
                    int i = index(x, y, z);
                    if (cells[i] != 0 && test.keep(x, y, z)) {
                        copy.cells[i] = cells[i];
                    }
                }
            }
        }
        return copy;
    }

    // ---------------------------------------------------------------- de cubitos a caras
    // Las caras vecinas del mismo tono se juntan en una más grande (primero a lo largo del mechón). "split": cada cuántos medios píxeles de
    // alto se cortan a la fuerza (los mechones que cuelgan se doblan por ahí); 0 = nunca
    List<Face> faces(int split) {
        List<Face> out = new ArrayList<>();
        int[] size = { nx, ny, nz };
        int[] origin = { x0, y0, z0 };
        for (int dir = 0; dir < 6; dir++) {
            int axis = dir / 2;
            // a: a lo largo del mechón (de arriba abajo; en las caras de arriba y abajo, de delante atrás); b: el otro eje
            int a = axis == 1 ? 2 : 1;
            int b = 3 - axis - a;
            int[][] tones = new int[size[b]][size[a]];
            int[] p = new int[3];
            for (int s = 0; s < size[axis]; s++) {
                p[axis] = origin[axis] + s;
                for (int j = 0; j < size[b]; j++) {
                    p[b] = origin[b] + j;
                    for (int i = 0; i < size[a]; i++) {
                        p[a] = origin[a] + i;
                        tones[j][i] = tone(p[0], p[1], p[2], dir);
                    }
                }
                for (int j = 0; j < size[b]; j++) {
                    for (int i = 0; i < size[a]; i++) {
                        int tone = tones[j][i];
                        if (tone == 0) {
                            continue;
                        }
                        int length = 1;
                        while (i + length < size[a] && tones[j][i + length] == tone
                                && !(split > 0 && a == 1 && (origin[1] + i + length) % split == 0)) {
                            length++;
                        }
                        int width = 1;
                        while (j + width < size[b] && same(tones[j + width], i, length, tone)) {
                            width++;
                        }
                        for (int w = 0; w < width; w++) {
                            java.util.Arrays.fill(tones[j + w], i, i + length, 0);
                        }
                        out.add(face(dir, axis, a, b, origin[axis] + s + dir % 2, origin[a] + i, length, origin[b] + j, width, tone));
                    }
                }
            }
        }
        return out;
    }

    private static boolean same(int[] row, int from, int length, int tone) {
        for (int i = from; i < from + length; i++) {
            if (row[i] != tone) {
                return false;
            }
        }
        return true;
    }

    private static Face face(int dir, int axis, int a, int b, int plane, int a0, int la, int b0, int lb, int tone) {
        float[] c = new float[12];
        for (int i = 0; i < 4; i++) {
            c[i * 3 + axis] = plane * 0.5f;
            c[i * 3 + a] = (i == 1 || i == 2 ? a0 + la : a0) * 0.5f;
            c[i * 3 + b] = (i >= 2 ? b0 + lb : b0) * 0.5f;
        }
        return new Face(c, dir, tone);
    }

    // El tono de una cara (0: no se ve), con la sombra que le hacen los cubitos de alrededor: los rincones y lo que queda debajo de otro
    // mechón, más oscuros. Es lo que separa unos mechones de otros
    private int tone(int x, int y, int z, int dir) {
        int cell = get(x, y, z);
        int[] d = DIRS[dir];
        int qx = x + d[0];
        int qy = y + d[1];
        int qz = z + d[2];
        if (cell == 0 || filled(qx, qy, qz) || (onHead && insideHead(qx, qy, qz))) {
            return 0;
        }
        if (cell == TIE) {
            return TIE;
        }
        int shadow = 0;
        for (int[] side : DIRS) {
            if (side[0] * d[0] + side[1] * d[1] + side[2] * d[2] == 0 && filled(qx + side[0], qy + side[1], qz + side[2])) {
                // (lo de encima tapa más la luz)
                shadow += side[1] < 0 ? 2 : 1;
            }
        }
        return Math.max(1, cell - Math.min(3, shadow) - (dir == 3 ? 2 : 0));
    }
}
