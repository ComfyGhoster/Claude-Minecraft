package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.comfyghoster.comfystales.Appearance;

// LOS PEINADOS (Appearance.HAIR_STYLES) y las barbas, hechos con cubitos (HairVoxels). Cada peinado son dos cosas:
// - el CASCO: el pelo pegado a la cabeza, por capas. Cada lado de la cabeza se reparte en mechones de 2 a 4 cubitos de ancho, y cada
//   mechón tiene su largo, su grosor, su tono y la punta en pico; por eso los bordes salen escalonados e irregulares. Las capas de fuera
//   acaban antes que las de dentro, como un corte a capas
// - los MECHONES SUELTOS (Lock): melenas, coletas, trenzas, pinchos... Son tiras que salen de un punto de la cabeza; HairRenderer las
//   deja caer con la gravedad y las apoya en la espalda, el pecho o los hombros
// Todo sale de números fijos (la semilla de cada peinado): el mismo peinado es igual en todos los ordenadores
final class HairStyles {
    // Un mechón suelto. Medidas en píxeles de la skin y en el espacio de la cabeza (Y hacia abajo):
    // (x, y, z): de dónde sale; (dx, dy, dz): hacia dónde lo lanza el peinado; hold: cuánto manda eso y no la gravedad en el primer tramo (1:
    // rígido) y keep: cuánto de eso queda en cada tramo siguiente; facing: hacia dónde mira su cara de fuera (grados: 0 atrás, 180 delante, 90 a
    // su izquierda); voxels: sus cubitos (y de 0 a length medios píxeles); rest: dónde se apoya
    record Lock(float x, float y, float z, float dx, float dy, float dz, float hold, float keep, float facing, int length, HairVoxels voxels,
            Rest rest) {
    }

    // BACK: cae por la espalda; FRONT: por el pecho; NONE: no toca el cuerpo (y con casco o sombrero no se ve)
    enum Rest {
        BACK, FRONT, NONE
    }

    record Style(HairVoxels cap, List<Lock> locks) {
    }

    enum Side {
        FRONT, BACK, RIGHT, LEFT
    }

    // Hacia dónde va el pelo de arriba: hacia delante y atrás, hacia los lados (desde la raya) o en remolino desde la coronilla
    private enum Flow {
        FORWARD, PARTED, CROWN
    }

    private interface Length {
        int at(int u);
    }

    private interface Height {
        int at(int x, int z);
    }

    // Cómo reparte un lado sus mechones: de qué mechón es cada columna, lo lejos que está de su centro (0 a 1) y los dados de cada mechón
    private static final class Strands {
        final int[] id;
        final float[] off;
        final float[] length = new float[64];
        final float[] depth = new float[64];
        final int[] tone = new int[64];

        Strands(int n, int min, int max, Random random) {
            id = new int[n];
            off = new float[n];
            int at = 0;
            for (int lock = 0; at < n; lock++) {
                int width = Math.min(n - at, min + random.nextInt(max - min + 1));
                for (int i = 0; i < width; i++) {
                    id[at + i] = lock;
                    off[at + i] = width < 2 ? 0.0f : Math.abs(i - (width - 1) / 2.0f) / ((width - 1) / 2.0f);
                }
                length[lock] = random.nextFloat() * 2.0f - 1.0f;
                depth[lock] = random.nextFloat();
                // (nunca dos mechones seguidos del mismo tono)
                do {
                    tone[lock] = random.nextInt(5) - 2;
                } while (lock > 0 && tone[lock] == tone[lock - 1]);
                at += width;
            }
        }
    }

    private final Random random;
    private final HairVoxels cap = HairVoxels.head();
    private final List<Lock> locks = new ArrayList<>();
    private final Strands alongX;
    private final Strands backX;
    private final Strands rightZ;
    private final Strands leftZ;
    // Lo irregular del corte: cuánto varía el largo de cada mechón y cuánto se afinan las puntas (medios píxeles)
    private float jag = 1.5f;
    private float tip = 1.5f;
    // Cuánto acaba antes cada capa de fuera
    private int layerStep = 3;
    // Con qué frecuencia un mechón abulta una capa más
    private float puffs = 0.4f;

    private HairStyles(long seed) {
        random = new Random(seed * 7919L + 13L);
        alongX = new Strands(16, 2, 4, random);
        backX = new Strands(16, 2, 4, random);
        rightZ = new Strands(16, 2, 4, random);
        leftZ = new Strands(16, 2, 4, random);
    }

    // ================================================================ los peinados
    static Style hair(int style) {
        HairStyles h = new HairStyles(style);
        h.build(Appearance.HAIR_STYLES[style]);
        h.corners();
        return new Style(h.cap, h.locks);
    }

    private void build(String name) {
        switch (name) {
            // ------------------------------------------------ cortos
            // Muy corto: una capa fina con el borde limpio
            case "painted_short" -> {
                jag = 0.5f;
                tip = 0.0f;
                puffs = 0.0f;
                top(1, Flow.FORWARD, null);
                side(Side.FRONT, 1, u -> u < 2 || u > 13 ? 3 : 2);
                sides(1, u -> temple(u, 4, 8, 5, 9));
                side(Side.BACK, 1, u -> 11);
            }
            // Corto: hacia delante, con patillas y la nuca a capas
            case "short" -> {
                top(2, Flow.FORWARD, null);
                side(Side.FRONT, 2, u -> u < 2 || u > 13 ? 6 : 4 + (u < 7 ? 1 : 0));
                sides(2, u -> temple(u, 7, 10, 7, 12));
                side(Side.BACK, 2, u -> 13);
            }
            // Despeinado: mechones largos hacia todas partes
            case "messy" -> {
                jag = 2.5f;
                tip = 2.0f;
                puffs = 0.6f;
                top(2, Flow.CROWN, null);
                side(Side.FRONT, 2, u -> 6);
                sides(2, u -> temple(u, 8, 11, 8, 12));
                side(Side.BACK, 2, u -> 13);
                for (int i = 0; i < 20; i++) {
                    double angle = i * 2.399963;
                    double r = 1.0 + Math.sqrt(i / 20.0) * 6.0;
                    tuft((int) Math.round(Math.cos(angle) * r), (int) Math.round(Math.sin(angle) * r) + 1, angle + 0.6 + random.nextFloat() * 0.7,
                            5 + random.nextInt(4));
                }
            }
            // De punta: pinchos gruesos hacia arriba y un poco hacia fuera
            case "spiky" -> {
                top(2, Flow.FORWARD, null);
                side(Side.FRONT, 1, u -> 3);
                sides(1, u -> temple(u, 6, 9, 6, 11));
                side(Side.BACK, 2, u -> 11);
                for (int row = 0; row < 4; row++) {
                    for (int i = 0; i < 3 + row % 2; i++) {
                        float x = (i - (2 + row % 2) / 2.0f) * 2.4f;
                        float z = -3.1f + row * 2.1f;
                        spike(x, -8.4f, z, x * 0.13f, -1.0f, z * 0.13f - 0.12f, 6 + random.nextInt(3) - (row == 3 ? 1 : 0), 4);
                    }
                }
            }
            // Engominado: todo hacia atrás, liso y pegado
            case "slicked" -> {
                jag = 0.8f;
                puffs = 0.25f;
                top(2, Flow.FORWARD, (x, z) -> z < -4 ? 1 : 0);
                side(Side.FRONT, 1, u -> 2);
                sides(1, u -> temple(u, 5, 9, 7, 13));
                side(Side.BACK, 2, u -> 15);
            }
            // Tupé: corto por los lados y alto por delante
            case "quiff" -> {
                puffs = 0.5f;
                top(2, Flow.FORWARD, (x, z) -> z < -6 ? 3 : z < -3 ? 4 : z < 0 ? 2 : z < 3 ? 1 : 0);
                side(Side.FRONT, 1, u -> 2);
                sides(1, u -> temple(u, 4, 9, 6, 10));
                side(Side.BACK, 1, u -> 11);
                // (la onda de delante sobresale de la frente)
                for (int x = -7; x < 7; x++) {
                    for (int y = -20 - (x < 2 ? 1 : 0); y < -16; y++) {
                        cap.set(x, y, -9, tone(alongX, x + 8, y + 22) + 1);
                        if (y < -17 && x > -7 && x < 6) {
                            cap.set(x, y, -10, tone(alongX, x + 8, y + 22) + 2);
                        }
                    }
                }
            }
            // Degradado: los lados casi rapados y arriba una mata de pelo echada a un lado
            case "undercut" -> {
                jag = 2.0f;
                puffs = 0.5f;
                top(3, Flow.PARTED, (x, z) -> x > 2 ? 1 : 0);
                side(Side.FRONT, 2, u -> u > 10 ? 8 : u > 6 ? 6 : u > 2 ? 4 : 2);
                side(Side.LEFT, 2, u -> u < 13 ? 7 - u / 5 : 3);
                side(Side.RIGHT, 1, u -> temple(u, 3, 5, 3, 5));
                side(Side.BACK, 1, u -> 7);
            }
            // Raya al lado: peinado, con el flequillo barriendo la frente
            case "side_part" -> {
                jag = 1.0f;
                top(2, Flow.PARTED, (x, z) -> x == PART ? -1 : x > PART && x < 5 ? 1 : 0);
                side(Side.FRONT, 2, u -> u < 4 ? 3 : u < 6 ? 2 : Math.min(8, 3 + (u - 5) * 2 / 3));
                sides(2, u -> temple(u, 7, 10, 7, 12));
                side(Side.BACK, 2, u -> 13);
            }
            // Pixie: corto y ligero, con el flequillo largo de lado y puntas en la nuca
            case "pixie" -> {
                jag = 1.8f;
                tip = 2.0f;
                top(2, Flow.CROWN, null);
                side(Side.FRONT, 2, u -> 4 + u * 5 / 15);
                sides(2, u -> u < 3 ? 13 : u < 5 ? 10 : u < 11 ? 8 : 12);
                side(Side.BACK, 2, u -> 14);
            }
            // Cresta: los lados rapados y una franja alta de pinchos de delante atrás
            case "mohawk" -> {
                for (int z = -9; z < 9; z++) {
                    int high = z < -6 ? 6 : z < 5 ? 8 : 6;
                    int notch = Math.floorMod(z, 3) == 0 ? 2 : Math.floorMod(z, 3) == 1 ? 0 : 1;
                    for (int x = -3; x < 3; x++) {
                        int h = high - notch - (x == -3 || x == 2 ? 3 : x == -2 || x == 1 ? 1 : 0);
                        for (int k = 0; k < h; k++) {
                            cap.set(x, -17 - k, z, 7 + Math.floorDiv(z, 3) % 2 + (k > h - 3 ? 2 : 0) - (k < 2 ? 2 : 0) + random.nextInt(2));
                        }
                    }
                }
                for (int y = -16; y < -3; y++) {
                    int depth = y < -10 ? 5 : y < -6 ? 3 : 1;
                    for (int x = -2; x < 2; x++) {
                        for (int d = 0; d < depth - (Math.floorMod(y, 3) == 0 ? 1 : 0); d++) {
                            cap.set(x, y, 8 + d, 8 + (d == depth - 1 ? 1 : 0) - (y > -6 ? 1 : 0) + random.nextInt(2));
                        }
                    }
                }
            }
            // ------------------------------------------------ medios
            // Tazón: liso y redondo, con el flequillo recto por encima de las cejas
            case "painted_fringe" -> {
                jag = 0.6f;
                tip = 0.6f;
                layerStep = 1;
                top(2, Flow.CROWN, null);
                side(Side.FRONT, 2, u -> 6);
                sides(2, u -> u < 2 ? 8 : 10);
                side(Side.BACK, 2, u -> 11);
            }
            // Cortina: raya en medio y dos ondas que se abren a los lados de la cara
            case "curtains" -> {
                jag = 1.0f;
                top(2, Flow.PARTED, (x, z) -> x == -1 || x == 0 ? -1 : Math.abs(x) < 5 ? 1 : 0);
                side(Side.FRONT, 2, u -> {
                    int m = u < 8 ? 7 - u : u - 8;
                    return m < 1 ? 1 : 1 + m * 3 / 2 + (m > 5 ? 1 : 0);
                });
                sides(2, u -> u < 3 ? 12 : u < 10 ? 9 : 12);
                side(Side.BACK, 2, u -> 14);
            }
            // Flequillo de lado, largo: tapa casi un ojo
            case "emo" -> {
                jag = 1.6f;
                tip = 2.2f;
                top(2, Flow.PARTED, (x, z) -> x > PART ? 1 : 0);
                side(Side.FRONT, 2, u -> u < 3 ? 5 : u < 5 ? 3 : Math.min(12, 4 + (u - 5)));
                sides(2, u -> u < 4 ? 15 : 13);
                side(Side.BACK, 2, u -> 15);
                hang(Side.BACK, 5, 2.0f, 5, 1.0f);
            }
            // Media melena: hasta la barbilla, con las puntas hacia dentro y flequillo
            case "bob" -> {
                jag = 0.8f;
                tip = 1.0f;
                layerStep = 1;
                top(2, Flow.PARTED, (x, z) -> x == PART ? -1 : 0);
                side(Side.FRONT, 2, u -> u < 2 || u > 13 ? 13 : 5 + (u > 8 ? 1 : 0));
                sides(3, u -> 15);
                side(Side.BACK, 3, u -> 15);
            }
            // Greñas (wolf cut): muchas capas desordenadas y la nuca larga
            case "wolf" -> {
                jag = 2.4f;
                tip = 2.4f;
                puffs = 0.6f;
                top(3, Flow.CROWN, null);
                side(Side.FRONT, 2, u -> u < 3 || u > 12 ? 11 : 6);
                sides(3, u -> u < 4 ? 14 : 12);
                side(Side.BACK, 3, u -> 14);
                hang(Side.BACK, 6, 7.0f, 4, 2.0f);
            }
            // Mullet: corto por delante y largo por detrás
            case "mullet" -> {
                puffs = 0.6f;
                top(3, Flow.FORWARD, null);
                side(Side.FRONT, 2, u -> 4);
                sides(2, u -> temple(u, 6, 9, 7, 15));
                side(Side.BACK, 3, u -> 16);
                hang(Side.BACK, 6, 11.0f, 4, 1.5f);
            }
            // Rizado: una mata de rizos hasta la mandíbula
            case "curly" -> {
                top(2, Flow.CROWN, null);
                side(Side.FRONT, 1, u -> 4);
                sides(2, u -> 12);
                side(Side.BACK, 2, u -> 13);
                curls(78, 2.4f, 0.0f);
            }
            // Afro: una bola grande y mullida
            case "afro" -> {
                blob(0.0f, -10.5f, 0.9f, 14.6f, 13.4f, 14.0f, 7, true);
                curls(120, 1.9f, 4.2f);
            }
            // Rastas: gruesas, hasta los hombros
            case "dreads" -> {
                top(2, Flow.CROWN, null);
                side(Side.FRONT, 1, u -> 3);
                sides(2, u -> u < 2 ? 5 : 9);
                side(Side.BACK, 2, u -> 11);
                for (int i = 0; i < 5; i++) {
                    float z = -2.3f + i * 1.45f;
                    dread(-4.5f, -5.4f, z, -90.0f, 9 + random.nextInt(3), Rest.NONE);
                    dread(4.5f, -5.4f, z, 90.0f, 9 + random.nextInt(3), Rest.NONE);
                }
                for (int i = 0; i < 6; i++) {
                    dread(-3.5f + i * 1.4f, -5.2f, 4.5f + (i % 2) * 0.35f, 0.0f, 20 + random.nextInt(6), Rest.BACK);
                }
            }
            // ------------------------------------------------ largos
            // Largo: liso, con la raya en medio y mechones por delante de los hombros
            case "long" -> {
                jag = 0.8f;
                layerStep = 1;
                top(2, Flow.PARTED, (x, z) -> x == -1 || x == 0 ? -1 : 0);
                side(Side.FRONT, 2, u -> {
                    int m = u < 8 ? 7 - u : u - 8;
                    return m < 2 ? 1 : m < 6 ? m : 14;
                });
                sides(2, u -> 15);
                side(Side.BACK, 2, u -> 15);
                hang(Side.BACK, 7, 20.0f, 4, 1.5f);
                framing(17, 4);
            }
            // Largo a capas: con mucho cuerpo, flequillo de lado y las capas escalonadas
            case "painted_long" -> {
                jag = 2.0f;
                tip = 2.2f;
                puffs = 0.55f;
                top(3, Flow.PARTED, (x, z) -> x == PART ? -1 : 0);
                side(Side.FRONT, 2, u -> u < 2 ? 12 : u < 4 ? 6 : u < 6 ? 3 : u > 13 ? 13 : Math.min(8, 3 + (u - 5) * 2 / 3));
                sides(3, u -> 15);
                side(Side.BACK, 3, u -> 16);
                hang(Side.BACK, 7, 16.0f, 4, 4.0f);
                hang(Side.BACK, 5, 8.0f, 5, 2.0f);
                framing(12, 4);
            }
            // Ondulado: melena larga con ondas
            case "wavy" -> {
                jag = 1.8f;
                puffs = 0.6f;
                top(3, Flow.PARTED, (x, z) -> x == PART ? -1 : 0);
                side(Side.FRONT, 2, u -> u < 3 ? 13 : u < 5 ? 5 : u < 6 ? 2 : u > 12 ? 13 : 3 + (u - 5) * 2 / 3);
                sides(3, u -> 15);
                side(Side.BACK, 3, u -> 15);
                for (int i = 0; i < 6; i++) {
                    wave(-3.4f + i * 1.36f, -2.6f, 4.3f + (i % 2) * 0.35f, 0.0f, 19 + random.nextInt(5), Rest.BACK);
                }
                wave(-3.6f, -2.4f, -4.35f, 180.0f, 15, Rest.FRONT);
                wave(3.6f, -2.4f, -4.35f, 180.0f, 16, Rest.FRONT);
            }
            // Princesa: muy largo y liso, el flequillo recto y dos mechones cortados a la altura de la mejilla
            case "hime" -> {
                jag = 0.3f;
                tip = 0.0f;
                layerStep = 1;
                top(2, Flow.CROWN, null);
                side(Side.FRONT, 2, u -> u < 2 || u > 13 ? 13 : 6);
                sides(2, u -> u < 4 ? 13 : 15);
                side(Side.BACK, 2, u -> 15);
                hang(Side.BACK, 7, 26.0f, 4, 0.4f);
            }
            // ------------------------------------------------ recogidos
            // Coleta: recogido hacia atrás, con dos mechones sueltos en las sienes
            case "ponytail" -> {
                gathered();
                tail(0.0f, -5.4f, 4.9f, 0.0f, 0.15f, 1.0f, 0.9f, 0.3f, 0.0f, 24, 7, Rest.BACK);
                temples(9);
            }
            // Coleta alta: sale de la coronilla
            case "high_ponytail" -> {
                gathered();
                tail(0.0f, -8.4f, 3.2f, 0.0f, -0.55f, 1.0f, 1.0f, 0.42f, 0.0f, 31, 7, Rest.BACK);
                temples(11);
            }
            // Dos coletas, una a cada lado
            case "twintails" -> {
                gathered();
                fringe(6);
                tail(-4.4f, -6.2f, 2.4f, -1.0f, 0.1f, 0.3f, 0.85f, 0.22f, -90.0f, 25, 6, Rest.BACK);
                tail(4.4f, -6.2f, 2.4f, 1.0f, 0.1f, 0.3f, 0.85f, 0.22f, 90.0f, 25, 6, Rest.BACK);
            }
            // Moño bajo, mullido, con mechones sueltos
            case "bun" -> {
                gathered();
                blob(0.0f, -14.0f, 12.0f, 4.6f, 4.4f, 4.2f, 8, false);
                ring(0.0f, -14.0f, 9.0f);
                temples(9);
            }
            // Semirrecogido: la melena suelta y lo de arriba atado atrás
            case "half_up" -> {
                jag = 1.4f;
                top(2, Flow.FORWARD, null);
                side(Side.FRONT, 1, u -> u < 2 || u > 13 ? 11 : 2);
                sides(2, u -> 15);
                side(Side.BACK, 3, u -> 16);
                hang(Side.BACK, 7, 15.0f, 4, 2.5f);
                tail(0.0f, -6.6f, 5.2f, 0.0f, 0.1f, 1.0f, 0.85f, 0.2f, 0.0f, 15, 5, Rest.BACK);
                temples(12);
            }
            // Trenzas: dos, por delante de los hombros
            case "braids" -> {
                gathered();
                fringe(5);
                braid(-4.3f, -2.2f, -3.2f, -0.25f, 1.0f, -0.25f, 180.0f, 20, Rest.FRONT);
                braid(4.3f, -2.2f, -3.2f, 0.25f, 1.0f, -0.25f, 180.0f, 20, Rest.FRONT);
            }
            // Una trenza gruesa por la espalda
            case "back_braid" -> {
                gathered();
                fringe(5);
                braid(0.0f, -3.2f, 4.6f, 0.0f, 0.6f, 0.8f, 0.0f, 27, Rest.BACK);
                temples(10);
            }
            // Nórdico: los lados rapados y lo de arriba trenzado hacia atrás
            case "norse" -> {
                jag = 1.0f;
                for (int x = -5; x < 5; x++) {
                    for (int z = -8; z < 8; z++) {
                        int h = 2 + (Math.abs(x) < 3 ? 1 : 0) + (Math.floorMod(z, 4) < 2 && Math.abs(x) < 4 ? 1 : 0);
                        for (int k = 0; k < h; k++) {
                            cap.set(x, -17 - k, z, tone(alongX, x + 8, z + 8) + (Math.floorMod(z, 4) == 3 ? -2 : 0) + (k == h - 1 ? 1 : 0));
                        }
                    }
                }
                side(Side.FRONT, 1, u -> u > 3 && u < 12 ? 2 : 0);
                side(Side.BACK, 2, u -> u > 3 && u < 12 ? 10 : 0);
                braid(0.0f, -4.6f, 4.8f, 0.0f, 0.4f, 0.9f, 0.0f, 22, Rest.BACK);
            }
            default -> {
                top(2, Flow.FORWARD, null);
                side(Side.FRONT, 2, u -> 4);
                sides(2, u -> temple(u, 7, 10, 7, 12));
                side(Side.BACK, 2, u -> 13);
            }
        }
    }

    // La columna de la raya al lado (a la derecha de la cabeza)
    private static final int PART = -4;

    // El borde de un lado de la cabeza: la sien, la patilla (delante de la oreja), el arco de la oreja y la nuca
    private static int temple(int u, int temple, int sideburn, int ear, int nape) {
        return u < 1 ? temple : u < 5 ? sideburn : u < 11 ? ear : nape;
    }

    // El pelo recogido hacia atrás (coletas, moños, trenzas)
    private void gathered() {
        jag = 0.6f;
        tip = 0.5f;
        puffs = 0.35f;
        top(2, Flow.FORWARD, null);
        side(Side.FRONT, 1, u -> u < 3 || u > 12 ? 4 : 2);
        sides(1, u -> temple(u, 7, 9, 8, 12));
        side(Side.BACK, 2, u -> 13 - Math.abs(u * 2 - 15) / 5);
    }

    private void fringe(int length) {
        jag = 1.2f;
        tip = 1.5f;
        side(Side.FRONT, 2, u -> u < 2 || u > 13 ? length + 4 : length);
    }

    // ================================================================ el casco
    private int tone(Strands s, int u, int along) {
        int lock = s.id[Math.floorMod(u, s.id.length)];
        // Vetas: columnas finas algo más claras o más oscuras dentro de cada mechón, que cambian de vez en cuando a lo largo
        int hash = (u * 73856093) ^ ((along + s.tone[lock] * 5 + 40) / 5 * 19349663);
        int streak = Math.floorMod(hash >> 4, 7);
        return 8 + s.tone[lock] + (streak == 0 ? 2 : streak == 1 ? -2 : streak < 4 ? 1 : 0);
    }

    // El pelo de arriba: "layers" capas, más los mechones que abultan y lo que añada "extra"
    private void top(int layers, Flow flow, Height extra) {
        Strands crown = new Strands(24, 2, 3, random);
        for (int x = -8; x < 8; x++) {
            for (int z = -8; z < 8; z++) {
                Strands s;
                int u;
                int along;
                int root;
                if (flow == Flow.PARTED) {
                    s = x < 0 ? rightZ : leftZ;
                    u = z + 8;
                    along = Math.abs(x) + 8;
                    root = 9;
                } else if (flow == Flow.CROWN) {
                    // (el remolino, un poco atrás)
                    double angle = Math.atan2(z - 2.5, x + 0.5) + Math.hypot(x + 0.5, z - 2.5) * 0.09;
                    s = crown;
                    u = (int) Math.floor((angle + Math.PI) / (Math.PI * 2.0) * 23.99);
                    along = (int) Math.hypot(x, z - 2.5) + 8;
                    root = Math.hypot(x + 0.5, z - 2.5) < 2.0 ? along : -1;
                } else {
                    s = alongX;
                    u = x + 8;
                    along = z + 8;
                    root = -1;
                }
                int lock = s.id[Math.floorMod(u, s.id.length)];
                int h = layers + (s.depth[lock] < puffs ? 1 : 0) + (extra != null ? extra.at(x, z) : 0);
                // (los bordes, redondeados)
                int edge = Math.min(Math.min(x + 8, 7 - x), Math.min(z + 8, 7 - z));
                h = Math.max(1, Math.min(h, edge + Math.max(1, layers - 1) + (extra != null && z < 0 ? Math.max(0, extra.at(x, z)) : 0)));
                for (int k = 0; k < h; k++) {
                    cap.set(x, -17 - k, z, tone(s, u, along) + (k == h - 1 && k > 0 ? 1 : 0) + (along == root ? -2 : 0));
                }
            }
        }
    }

    private void sides(int layers, Length length) {
        side(Side.RIGHT, layers, length);
        side(Side.LEFT, layers, length);
    }

    // Un lado del casco: por cada columna (u: en la cara y la nuca, de su derecha a su izquierda; en los lados, de delante atrás), cuántos
    // medios píxeles baja desde lo alto de la cabeza (0: nada)
    private void side(Side side, int layers, Length length) {
        Strands s = switch (side) {
            case FRONT -> alongX;
            case BACK -> backX;
            case RIGHT -> rightZ;
            case LEFT -> leftZ;
        };
        for (int u = 0; u < 16; u++) {
            int wanted = length.at(u);
            if (wanted <= 0) {
                continue;
            }
            int lock = s.id[u];
            int bottom = Math.max(1, Math.min(side == Side.BACK ? 19 : 16, Math.round(wanted + s.length[lock] * jag - s.off[u] * tip)));
            int thick = layers + (s.depth[lock] < puffs && layers > 1 ? 1 : 0);
            for (int d = 0; d < thick; d++) {
                int end = d == 0 ? bottom : bottom - d * layerStep + Math.round(s.depth[lock] * 2.0f);
                for (int r = Math.max(0, d - 1); r < Math.min(end, bottom); r++) {
                    // De la raíz a la punta: oscuro al nacer, un brillo a media altura y las puntas de la capa de fuera, claras
                    int shade = r < 1 ? -1 : r >= 3 && r <= 5 ? 1 : 0;
                    if (r >= bottom - 2) {
                        shade += d == thick - 1 ? 1 : -1;
                    }
                    put(side, u, r, d, tone(s, u, r) + shade + (d == 0 && thick > 1 ? -1 : 0));
                }
            }
        }
    }

    private void put(Side side, int u, int r, int d, int tone) {
        int y = -16 + r;
        switch (side) {
            case FRONT -> cap.set(-8 + u, y, -9 - d, tone);
            case BACK -> cap.set(-8 + u, y, 8 + d, tone);
            case RIGHT -> cap.set(-9 - d, y, -8 + u, tone);
            case LEFT -> cap.set(8 + d, y, -8 + u, tone);
        }
    }

    // Las esquinas entre un lado y otro (y entre los lados y lo de arriba), que quedarían como un hueco: se rellenan, algo redondeadas
    private void corners() {
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int y = -16; y < 4; y++) {
                    for (int a = 0; a < 3; a++) {
                        for (int b = 0; a + b < 2; b++) {
                            int x = sx < 0 ? -9 - a : 8 + a;
                            int z = sz < 0 ? -9 - b : 8 + b;
                            int fromSide = cap.get(x, y, sz < 0 ? -8 : 7);
                            int fromFace = cap.get(sx < 0 ? -8 : 7, y, z);
                            if (fromSide != 0 && fromFace != 0 && !cap.filled(x, y, z)) {
                                cap.set(x, y, z, Math.min(fromSide, fromFace));
                            }
                        }
                    }
                }
            }
        }
        for (int i = -8; i < 8; i++) {
            for (int[] edge : new int[][] { { i, -9, i, -8 }, { i, 8, i, 7 }, { -9, i, -8, i }, { 8, i, 7, i } }) {
                if (cap.filled(edge[0], -16, edge[1]) && cap.filled(edge[2], -17, edge[3])) {
                    cap.set(edge[0], -17, edge[1], cap.get(edge[0], -16, edge[1]) + 1);
                }
            }
        }
    }

    // ================================================================ rizos y bolas
    // Una bola de pelo (centro y radios en medios píxeles). "face": deja la cara al aire
    private void blob(float cx, float cy, float cz, float rx, float ry, float rz, int tone, boolean face) {
        for (int x = (int) (cx - rx) - 1; x <= cx + rx + 1; x++) {
            for (int y = (int) (cy - ry) - 1; y <= cy + ry + 1; y++) {
                for (int z = (int) (cz - rz) - 1; z <= cz + rz + 1; z++) {
                    float dx = (x + 0.5f - cx) / rx;
                    float dy = (y + 0.5f - cy) / ry;
                    float dz = (z + 0.5f - cz) / rz;
                    if (dx * dx + dy * dy + dz * dz <= 1.0f && !(face && offFace(x, y, z))) {
                        // (en espiral, para que se vea enrollado)
                        int swirl = Math.floorMod((int) Math.floor(Math.atan2(dy, dx) * 2.5 + dz * 4.0), 3) - 1;
                        cap.set(x, y, z, tone + swirl + (dy < -0.4f ? 1 : dy > 0.5f ? -1 : 0));
                    }
                }
            }
        }
    }

    // ¿Está este cubito delante de la cara (de la frente para abajo)?
    private static boolean offFace(int x, int y, int z) {
        return z < -8 && y >= -12 && x >= -8 && x < 8 || z < -4 && y >= -10 && (x < -8 || x >= 8) || y >= 0 && z < 4;
    }

    // Rizos: bolitas repartidas por igual sobre la cabeza (o sobre una bola "out" medios píxeles más grande), cada una con su tono
    private void curls(int count, float radius, float out) {
        for (int i = 0; i < count; i++) {
            // (repartidas en espiral, la forma más pareja de cubrir una esfera)
            double h = 1.0 - (i + 0.5) / count * 1.62;
            double angle = i * 2.399963;
            double r = Math.sqrt(1.0 - h * h);
            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;
            double y = -h;
            // De la esfera a la caja de la cabeza (o a la bola)
            double scale = out > 0.0f ? 9.6 + out : 9.2 / Math.max(Math.max(Math.abs(x), Math.abs(z)), Math.abs(y) * 0.98);
            float cx = (float) (x * Math.min(scale, 12.5));
            float cy = (float) (y * Math.min(scale, 12.5)) - (out > 0.0f ? 10.5f : 8.5f);
            float cz = (float) (z * Math.min(scale, 12.5)) + 0.5f;
            float size = radius + random.nextFloat() * 0.8f;
            if (offFace(Math.round(cx), Math.round(cy + size * 0.6f), Math.round(cz - size * 0.5f))) {
                continue;
            }
            blob(cx, cy, cz, size, size, size, 6 + random.nextInt(5), true);
        }
    }

    // La goma alrededor de un moño
    private void ring(float cx, float cy, float z) {
        for (int x = -4; x < 4; x++) {
            for (int y = -4; y < 4; y++) {
                if (Math.hypot(x + 0.5, y + 0.5) < 3.4) {
                    cap.set(Math.round(cx) + x, Math.round(cy) + y, Math.round(z), HairVoxels.TIE);
                }
            }
        }
    }

    // ================================================================ los mechones sueltos
    private interface Width {
        // (medio ancho, medio fondo) en cubitos a esa altura, para quien quiera otra forma
        float at(int y);
    }

    // Los cubitos de un mechón: w de ancho por d de fondo (la cara de fuera hacia +Z), "length" de largo, con las columnas de los bordes más
    // cortas (la punta en pico)
    private HairVoxels strip(int w, int d, int length, float point, int shade, Width width) {
        HairVoxels v = new HairVoxels(-w, 0, -1, w + 1, length + 1, d + 1, false);
        int half = w / 2;
        int[] column = new int[w + 1];
        for (int i = 0; i <= w; i++) {
            column[i] = random.nextInt(4) - 1;
        }
        for (int i = 0; i < w; i++) {
            float off = w < 2 ? 0.0f : Math.abs(i - (w - 1) / 2.0f) / ((w - 1) / 2.0f);
            for (int k = 0; k < d; k++) {
                int end = Math.round(length - off * point - (k == d - 1 && d > 1 ? point * 0.7f : 0.0f) - random.nextFloat() * Math.min(1.5f, point));
                for (int y = 0; y < end; y++) {
                    if (width != null) {
                        float r = width.at(y);
                        if (Math.abs(i + 0.5f - w / 2.0f) > r || Math.abs(k + 0.5f - d / 2.0f) > Math.max(0.5f, r * d / w)) {
                            continue;
                        }
                    }
                    int band = Math.floorMod(((i * 73856093) ^ ((y + column[i] * 5 + 20) / 6 * 19349663)) >> 4, 6);
                    v.set(i - half, y, k, 7 + shade + column[i] + (band == 0 ? 2 : band == 1 ? -2 : band == 2 ? 1 : 0) + (y > end - 3 ? 1 : 0) + (k == d - 1 ? 1 : 0));
                }
            }
        }
        return v;
    }

    // Oscurece la raíz de un mechón (lo que nace debajo del casco) y aclara la punta: así se funde con el pelo del que sale
    private static HairVoxels rooted(HairVoxels v, int dark, int length) {
        for (int x = -12; x < 13; x++) {
            for (int y = 0; y < length; y++) {
                for (int z = -12; z < 13; z++) {
                    int tone = v.get(x, y, z);
                    if (tone != 0 && tone != HairVoxels.TIE) {
                        v.set(x, y, z, tone + (y < dark ? -2 : y < dark + 3 ? -1 : y > length - 5 ? 1 : 0));
                    }
                }
            }
        }
        return v;
    }

    // Una fila de mechones que cuelgan de la nuca: "count" repartidos, "length" medios píxeles desde el borde del casco
    private void hang(Side side, int count, float length, int width, float uneven) {
        float span = 7.6f;
        for (int i = 0; i < count; i++) {
            float x = -span / 2.0f + span * (i + 0.5f) / count;
            // (alternos: uno más fuera que el de al lado, para que se vean por separado y no coincidan)
            float z = 4.15f + (i % 2) * 0.32f + random.nextFloat() * 0.1f;
            // (los de los lados, algo más cortos)
            float edge = Math.abs(i - (count - 1) / 2.0f) / (count / 2.0f);
            int total = Math.round(6 + length - edge * edge * uneven + (random.nextFloat() - 0.5f) * uneven);
            locks.add(new Lock(x, -3.0f, z, 0.0f, 1.0f, 0.1f, 0.35f, 0.4f, 0.0f, total,
                    rooted(strip(width, 2, total, Math.min(3.0f, 0.4f + uneven), random.nextInt(4) - 2, null), 8, total), Rest.BACK));
        }
    }

    // Dos mechones que enmarcan la cara y caen por delante de los hombros
    private void framing(int length, int width) {
        for (int s = -1; s <= 1; s += 2) {
            int total = length + random.nextInt(3);
            locks.add(new Lock(3.35f * s, -3.0f, -4.2f, 0.12f * s, 1.0f, -0.05f, 0.4f, 0.4f, 180.0f, total,
                    rooted(strip(width, 2, total, 2.5f, random.nextInt(3) - 2, null), 7, total), Rest.FRONT));
        }
    }

    // Dos mechoncitos sueltos delante de las orejas (en los recogidos)
    private void temples(int length) {
        for (int s = -1; s <= 1; s += 2) {
            locks.add(new Lock(4.05f * s, -6.6f, -3.3f, 0.12f * s, 1.0f, -0.06f, 0.5f, 0.6f, 90.0f * s, length,
                    strip(3, 1, length, 2.5f, 1, null), Rest.NONE));
        }
    }

    // Un mechoncito revuelto: nace en lo alto de la cabeza (medios píxeles), va hacia "turn" y se levanta hasta despegarse
    private void tuft(int x, int z, double turn, int length) {
        int shade = random.nextInt(5) - 2;
        boolean alongZ = Math.abs(Math.sin(turn)) > Math.abs(Math.cos(turn));
        for (int i = 0; i < length; i++) {
            int px = (int) Math.round(x + Math.cos(turn) * i);
            int pz = (int) Math.round(z + Math.sin(turn) * i);
            int height = 3 + (i + 1) / 3;
            for (int w = 0; w < (i == length - 1 ? 1 : 2); w++) {
                // (macizo al nacer; la punta, al aire)
                for (int k = i < length - 2 ? 0 : height - 2; k < height; k++) {
                    cap.set(px + (alongZ ? w : 0), -17 - k, pz + (alongZ ? 0 : w), 8 + shade + (k == height - 1 ? 1 : -1) + (i == length - 1 ? 1 : 0) - w);
                }
            }
        }
    }

    private void spike(float x, float y, float z, float dx, float dy, float dz, int length, int width) {
        locks.add(new Lock(x, y, z, dx, dy, dz, 1.0f, 1.0f, 0.0f, length,
                rooted(centered(strip(width, width, length, 0.0f, random.nextInt(3) - 1, r -> width / 2.0f * (1.02f - r / (float) length * 0.8f)), width),
                        2, length),
                Rest.NONE));
    }

    // Un mechón centrado en su eje (los que no se apoyan en nada: pinchos, coletas, trenzas)
    private static HairVoxels centered(HairVoxels v, int depth) {
        HairVoxels out = new HairVoxels(-12, 0, -12, 12, 64, 12, false);
        for (int x = -10; x < 11; x++) {
            for (int y = 0; y < 64; y++) {
                for (int z = 0; z < 12; z++) {
                    int tone = v.get(x, y, z);
                    if (tone != 0) {
                        out.set(x, y, z - depth / 2, tone);
                    }
                }
            }
        }
        return out;
    }

    // Una coleta: estrecha en la goma, se abre y acaba en punta
    private void tail(float x, float y, float z, float dx, float dy, float dz, float hold, float keep, float facing, int length, int width,
            Rest rest) {
        float half = width / 2.0f;
        HairVoxels v = new HairVoxels(-12, 0, -12, 12, 64, 12, false);
        // Redonda y con vetas a lo largo: cada columna tiene su tono y su largo, así que la punta queda deshilachada
        for (int i = -width; i < width; i++) {
            for (int k = -width; k < width; k++) {
                float off = (float) Math.hypot(i + 0.5f, k + 0.5f);
                int own = random.nextInt(5) - 2;
                int end = Math.round(length - off * 1.9f - random.nextFloat() * 3.0f);
                for (int r = 0; r < end; r++) {
                    float t = r / (float) length;
                    float wide = r < 1 ? half * 0.75f : r < 3 ? half * 0.6f : half * (r < 5 ? 0.85f : t < 0.6f ? 1.08f : 1.08f - (t - 0.6f) * 1.1f);
                    if (off > wide) {
                        continue;
                    }
                    int band = Math.floorMod(((i * 73856093) ^ (k * 83492791) ^ ((r + own * 5 + 20) / 6 * 19349663)) >> 4, 6);
                    v.set(i, r, k, r == 1 || r == 2 ? HairVoxels.TIE
                            : 8 + own + (band == 0 ? 2 : band == 1 ? -2 : 0) + (r < 5 ? -2 : t > 0.25f && t < 0.4f ? 1 : r > end - 3 ? 1 : 0));
                }
            }
        }
        locks.add(new Lock(x, y, z, dx, dy, dz, hold, keep, facing, length, v, rest));
    }

    // Una trenza: nudos que se cruzan a un lado y a otro, la goma y la punta suelta
    private void braid(float x, float y, float z, float dx, float dy, float dz, float facing, int length, Rest rest) {
        HairVoxels v = new HairVoxels(-12, 0, -12, 12, 64, 12, false);
        int tie = length - 5;
        for (int r = 0; r < length; r++) {
            int knot = r / 3;
            int in = r % 3;
            boolean loose = r > tie + 1;
            float half = r == tie || r == tie + 1 ? 1.0f : loose ? 1.6f - (r - tie - 2) * 0.25f : in == 2 ? 1.5f : 2.4f - r / (float) length * 0.5f;
            for (int i = -3; i < 3; i++) {
                for (int k = -2; k < 2; k++) {
                    if (Math.abs(i + 0.5f) > half || Math.abs(k + 0.5f) > half * 0.8f) {
                        continue;
                    }
                    // (cada nudo, dos gajos en V: uno claro y otro oscuro, que se alternan)
                    boolean bright = (i < 0) == (knot % 2 == 0);
                    int tone = r == tie || r == tie + 1 ? HairVoxels.TIE
                            : 8 + (loose ? (i & 1) : bright ? 2 : -1) + (in == 2 ? -2 : in == 0 ? 1 : 0);
                    v.set(i, r, k, tone);
                }
            }
        }
        locks.add(new Lock(x, y, z, dx, dy, dz, 0.8f, 0.35f, facing, length, v, rest));
    }

    // Una rasta: un cordón redondeado con anillos
    private void dread(float x, float y, float z, float facing, int length, Rest rest) {
        HairVoxels v = new HairVoxels(-12, 0, -12, 12, 64, 12, false);
        int shade = random.nextInt(4) - 2;
        int start = random.nextInt(3);
        for (int r = 0; r < length; r++) {
            for (int i = -1; i < 2; i++) {
                for (int k = -1; k < 1; k++) {
                    if (r > length - 2 && i != 0) {
                        continue;
                    }
                    v.set(i, r, k, 8 + shade + (Math.floorMod(r + start + i, 4) == 0 ? -2 : Math.floorMod(r + start, 4) == 2 ? 1 : 0));
                }
            }
        }
        float out = (float) Math.toRadians(facing);
        locks.add(new Lock(x, y, z, (float) Math.sin(out) * 0.35f, 1.0f, (float) Math.cos(out) * 0.35f, 0.7f, 0.5f, facing, length, v, rest));
    }

    // Un mechón ondulado: se mueve a un lado y a otro mientras baja
    private void wave(float x, float y, float z, float facing, int length, Rest rest) {
        HairVoxels flat = rooted(strip(4, 2, length, 2.5f, random.nextInt(4) - 2, null), 6, length);
        HairVoxels v = new HairVoxels(-12, 0, -12, 12, 64, 12, false);
        int phase = random.nextInt(8);
        for (int r = 0; r < length; r++) {
            int shift = Math.round((float) Math.sin((r + phase) * Math.PI / 4.5) * 1.1f);
            int crest = Math.floorMod(r + phase, 9) < 3 ? 1 : Math.floorMod(r + phase, 9) > 6 ? -1 : 0;
            for (int i = -4; i < 5; i++) {
                for (int k = 0; k < 2; k++) {
                    int tone = flat.get(i, r, k);
                    if (tone != 0) {
                        v.set(i + shift, r, k + (crest > 0 ? 1 : 0), tone + crest);
                        if (crest > 0 && k == 0) {
                            v.set(i + shift, r, 0, tone);
                        }
                    }
                }
            }
        }
        locks.add(new Lock(x, y, z, 0.0f, 1.0f, facing > 90.0f ? -0.1f : 0.1f, 0.35f, 0.4f, facing, length, v, rest));
    }

    // ================================================================ las barbas (Appearance.BEARD_STYLES, desde el bigote)
    static Style beard(int style) {
        HairStyles h = new HairStyles(100 + style);
        switch (style) {
            case 2 -> h.mustache(true);
            case 3 -> {
                h.mustache(false);
                h.chin(3, 2, 2);
            }
            case 4 -> h.jaw(1, 0);
            case 5 -> h.jaw(2, 3);
            case 6 -> {
                h.jaw(2, 3);
                // La barba larga: mechones que caen sobre el pecho
                for (int i = 0; i < 4; i++) {
                    int length = 15 - Math.abs(i * 2 - 3) * 2 + h.random.nextInt(2);
                    h.locks.add(new Lock(-2.55f + i * 1.7f, -0.6f, -4.3f - (i % 2) * 0.3f, 0.0f, 1.0f, -0.12f, 0.5f, 0.5f, 180.0f, length,
                            h.strip(4, 2, length, 3.0f, i % 2 == 0 ? -1 : 1, null), Rest.FRONT));
                }
            }
            default -> {
            }
        }
        h.corners();
        return new Style(h.cap, h.locks);
    }

    // Bigote (la boca, en y = -4 y -3, queda al aire)
    private void mustache(boolean thick) {
        for (int x = -5; x < 5; x++) {
            int m = x < 0 ? -1 - x : x;
            for (int y = -6; y < (m > 3 ? -3 : m > 2 ? -4 : -4 - (m == 0 ? 1 : 0)); y++) {
                cap.set(x, y, -9, tone(alongX, x + 8, y + 16) - (m == 0 ? 2 : 0));
                if (thick && y > -6 && m > 0 && y < -3) {
                    cap.set(x, y, -10, tone(alongX, x + 8, y + 16) + 1);
                }
            }
        }
    }

    // La barbilla: "half" de medio ancho, "layers" de grueso y "longer" por debajo de la cabeza
    private void chin(int half, int layers, int longer) {
        for (int x = -half; x < half; x++) {
            int m = x < 0 ? -1 - x : x;
            int end = longer - (m >= half - 1 ? 1 : 0) + (alongX.length[alongX.id[x + 8]] > 0.3f ? 1 : 0);
            for (int y = -2; y < end; y++) {
                for (int d = 0; d < layers; d++) {
                    if (d == 0 || (y > -2 && y < end - 1)) {
                        cap.set(x, y, -9 - d, tone(alongX, x + 8, y + 16) + (y >= end - 2 ? 1 : 0));
                    }
                }
                // (por debajo de la barbilla también hay pelo)
                if (y >= 0) {
                    for (int z = -8; z < -4; z++) {
                        cap.set(x, y, z, 6);
                    }
                }
            }
        }
    }

    // Barba por toda la mandíbula: mejillas, bigote, barbilla y los lados hasta la patilla
    private void jaw(int layers, int longer) {
        mustache(true);
        chin(8, layers, longer);
        for (int x = -8; x < 8; x++) {
            int m = x < 0 ? -1 - x : x;
            if (m < 3) {
                continue;
            }
            for (int y = m > 6 ? -9 : m > 4 ? -7 : -4; y < -1; y++) {
                for (int d = 0; d < layers; d++) {
                    if (d == 0 || y > -5) {
                        cap.set(x, y, -9 - d, tone(alongX, x + 8, y + 16));
                    }
                }
            }
        }
        for (int s = 0; s < 2; s++) {
            for (int z = -8; z < 1; z++) {
                int start = z < -5 ? -8 : z < -1 ? -6 : -10;
                int end = z < -4 ? longer - 1 : z < -1 ? Math.min(0, longer - 2) : -3;
                for (int y = start; y < end; y++) {
                    for (int d = 0; d < layers; d++) {
                        if (d == 0 || (y > start + 1 && y < end - 1 && z < -2)) {
                            cap.set(s == 0 ? -9 - d : 8 + d, y, z, tone(s == 0 ? rightZ : leftZ, z + 8, y + 16));
                        }
                    }
                }
            }
        }
    }
}
