package com.comfyghoster.comfysatmosphere.clouds;

// LA FORMA DE LAS NUBES. Para cada columna del cielo dice si hay nube, dónde empieza (la base, casi plana) y dónde acaba (lo alta que
// es). Sale de "ruido": números al azar pero suaves, que cambian poco a poco de un sitio a otro. Varias capas de ruido juntas:
//  - una grande que decide las manchas de nubes (y cuánto cielo queda despejado, según la cantidad de nubes y la lluvia),
//  - otra que, en algunas zonas, levanta TORRES de cúmulos,
//  - y otra pequeña que hace los "bultitos" de arriba.
// Es una función pura (no guarda nada): la llaman a la vez el hilo que construye las nubes y nadie más
final class CloudField {
    private static final int SEED = 0x5EED_C10D;
    // NUBES DINÁMICAS: el tiempo de las nubes (minutos de juego) con el que se está construyendo (lo pone Clouds antes de cada trozo;
    // las nubes se construyen en un solo hilo). Con él cada nube nace, crece, se disipa, y los racimos se juntan y se separan
    static volatile float time;
    // Solo para las pruebas: muchas más nubes con figura
    static volatile boolean forceFigures;
    // El evento de nubes con el que construye el hilo de las nubes (lo pone antes de cada trabajo, como time)
    static volatile double[] event;

    // FIGURAS (raras): plantillas de 8x8 (fila de arriba primero; # = nube): corazón, pez, conejo, estrella y cara sonriente
    private static final String[][] FIGURES = {
            { ".##..##.", "########", "########", "########", ".######.", "..####..", "...##...", "........" },
            { "........", "..####..", ".######.#", "########", "##.####.", ".######.#", "..####..", "........" },
            { ".#...#..", ".#...#..", ".#...#..", ".#####..", "########", "#.###.##", ".#####..", "..#.#..." },
            { "...##...", "...##...", "########", ".######.", "..####..", ".######.", ".##..##.", "##....##" },
            { "..####..", ".######.", "##.##.##", "########", "#.####.#", "##....##", ".######.", "..####.." } };

    private CloudField() {
    }

    // La columna en (x, z) (en bloques, en el mapa de las nubes, que se mueve con el viento). out[0] = altura de la base, out[1] = altura de
    // arriba. false = cielo despejado. amount: 0 = casi sin nubes, 1 = casi cubierto
    // NUBES A DISTINTAS ALTURAS: el cielo se reparte en "celdas" irregulares (unos 110 bloques; cada columna pertenece a la celda cuyo
    // centro, movido al azar, tiene más cerca). Cada celda es una nube (o un grupo) con su CAPA:
    //  - baja (la mayoría): cúmulos gruesos de base plana y cima abultada, a veces torres
    //  - media (unos 30 bloques más arriba): más finas y anchas
    //  - alta (unos 65 más arriba): delgadas y estiradas, como cirros
    // Entre celdas vecinas queda una rendija de cielo, así dos nubes cercanas no se funden en una losa (y si se tocan, están a distinta
    // altura). Con lluvia (amount alto) las nubes bajan, se unen en una capa gris sin rendijas y, con tormenta, crecen torres enormes
    static boolean column(double x, double z, float amount, float baseY, float[] out) {
        return column(x, z, amount, baseY, out, event);
    }

    // LOS EVENTOS DE NUBES (ver CloudEvents): ev = {tipo + 1, centro x, centro z (en el campo), fuerza} o null. No se borran nubes con
    // transparencia: se cambia DE DÓNDE sale cada columna. En el círculo, la columna a distancia r del centro (fuera del hueco de radio R)
    // toma la nube que había más adentro: todo lo que había de 0 a R + ANCHO queda apretado entre R y R + ANCHO. Así las nubes de dentro se
    // ven empujadas hacia fuera y amontonadas en el borde (además ahí se sube la cobertura: un muro de nubes). En el camino, lo mismo pero
    // hacia los dos lados. En el cielo despejado, cada nube se encoge hasta irse (solo quedan algunas pequeñas y lejos)
    static boolean column(double x, double z, float amount, float baseY, float[] out, double[] ev) {
        float skyClear = 0.0f;
        double fromCenter = 1.0e9;
        // (cuánto está esta columna en el muro de nubes del borde: ahí las nubes se juntan en masas, como un racimo)
        float wallF = 0.0f;
        if (ev != null) {
            float s = (float) ev[3];
            double dx = x - ev[1];
            double dz = z - ev[2];
            if (ev[0] < 1.5) {
                double r = Math.sqrt(dx * dx + dz * dz);
                double ang = Math.atan2(dz, dx);
                // (el borde, irregular: entrantes grandes y bultos)
                double rough = 1.0 + 0.07 * Math.sin(ang * 5.0 + 1.3) + 0.05 * Math.sin(ang * 9.0 + 4.1)
                        + 0.22 * (fbm(Math.cos(ang) * 2.2 + 31.0, Math.sin(ang) * 2.2 - 7.0, 2) - 0.5);
                double hole = CloudEvents.RADIUS * s * rough;
                // (la franja donde se amontonan: ancha, para que no se aplasten en tiras)
                double band = 200.0 + 450.0 * s;
                if (r < hole) {
                    return false;
                }
                if (r < hole + band) {
                    // (lo que había en el 60 % central del hueco se deshace; lo demás se aparta: así el borde no se estira en anillos)
                    double from = hole * 0.6;
                    double src = from + (r - hole) * (hole + band - from) / band;
                    x = ev[1] + dx / r * src;
                    z = ev[2] + dz / r * src;
                }
                wallF = wallFactor(s, r - hole, band);
                amount = wall(amount, wallF);
            } else if (ev[0] < 2.5) {
                skyClear = s;
                fromCenter = Math.sqrt(dx * dx + dz * dz);
                amount *= 1.0f - 0.6f * s;
            } else {
                // (la orilla del camino ondula un poco a lo largo)
                double d = dz + 30.0 * (fbm(x / 220.0 + 3.0, 1.7, 2) - 0.5);
                // (orillas irregulares: entrantes grandes y dientes, distintos a cada lado)
                double side = d < 0.0 ? 11.0 : 23.0;
                double hw = CloudEvents.HALF_WIDTH * s * (1.0 + 0.5 * (fbm(x / 110.0 - 8.0, side, 2) - 0.5) + 0.25 * (fbm(x / 35.0 + 4.0, side + 3.0, 2) - 0.5));
                double band = 220.0 + 200.0 * s;
                double ad = Math.abs(d);
                if (ad < hw) {
                    return false;
                }
                if (ad < hw + band) {
                    double src = (ad - hw) * (hw + band) / band;
                    z = ev[2] + Math.signum(d) * src;
                }
                wallF = wallFactor(s, ad - hw, band);
                amount = wall(amount, wallF);
            }
        }
        float wet = smooth(0.72f, 0.95f, amount);
        float storm = smooth(0.9f, 1.0f, amount);
        // RACIMOS: un ruido muy grande (unos 700 bloques) decide la "densidad de la zona": en unas zonas muchas nubes se juntan y se
        // solapan formando grandes formaciones (cúmulos compuestos), en otras quedan nubes sueltas, y en otras cielo despejado
        float region = fbm(x / 480.0 + 41.0 + time * 0.05, z / 480.0 - 17.0 + time * 0.03, 3);
        // (los racimos grandes, sobre todo con lluvia: con buen tiempo las nubes van más sueltas, en grupos con cielo entre ellos)
        float cluster = smooth(0.53f, 0.64f, region) * (0.65f + 0.35f * wet);
        cluster *= 1.0f - skyClear;
        cluster = Math.max(cluster, wallF * 0.9f);
        float sparse = 1.0f - smooth(0.36f, 0.46f, region);
        // Zonas despejadas de verdad (sin lluvia): casi ninguna nube
        if (region < 0.36f && wet < 0.3f && wallF < 0.25f && hash((int) Math.floor(x / 56.0), (int) Math.floor(z / 56.0), 19) < 0.85f) {
            return false;
        }
        // ---- La celda (como un Voronoi): la más cercana y la distancia a la frontera con la segunda
        // (desde 2026-12-12, celdas de 80 bloques en vez de 56 y menos nubes diminutas: nubes más grandes, en grupos con más cielo entre
        // ellas, como en el estilo ilustrado)
        double cell = 80.0;
        double gx = x / cell;
        double gz = z / cell;
        int ix = (int) Math.floor(gx);
        int iz = (int) Math.floor(gz);
        double best = 1.0e9;
        double second = 1.0e9;
        int bx = 0;
        int bz = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = ix + dx;
                int cz = iz + dz;
                double px = cx + 0.1 + 0.8 * hash(cx, cz, 7);
                double pz = cz + 0.1 + 0.8 * hash(cx, cz, 8);
                double d = Math.sqrt((gx - px) * (gx - px) + (gz - pz) * (gz - pz));
                if (d < best) {
                    second = best;
                    best = d;
                    bx = cx;
                    bz = cz;
                } else if (d < second) {
                    second = d;
                }
            }
        }
        // La rendija entre nubes (en bloques, aprox.): con lluvia desaparece
        double border = (second - best) * cell * 0.5;
        if (border < (1.0f - wet) * (1.0f - cluster) * 3.2f) {
            return false;
        }
        float pick = hash(bx, bz, 9);
        int layer = pick < 0.6f ? 0 : pick < 0.83f ? 1 : 2;
        if (wet > 0.5f) {
            layer = 0;
        }
        // TAMAÑOS VARIADOS: cada celda es UNA nube de tamaño propio: muchas pequeñas (pocos bloques), medianas y pocas grandes. Fuera de
        // su radio (irregular, con ruido) no hay nube. Con lluvia el radio crece y se unen. Algunas celdas quedan vacías (cielo)
        if (hash(bx, bz, 12) > 0.4f + amount * 0.5f + wet + cluster * 0.8f - sparse * 0.25f) {
            return false;
        }
        // FIGURA (muy rara; nunca con lluvia): la celda entera es una plantilla estampada, que se deforma un poco con el tiempo
        if (wet < 0.3f && (hash(bx, bz, 17) < 0.015f || (forceFigures && hash(bx, bz, 17) < 0.3f))) {
            return figure(bx, bz, gx, gz, baseY, out);
        }
        // VIDA DE CADA NUBE: nace pequeña, crece, vive un rato y se disipa (encoge hasta irse); luego vuelve a nacer. Cada una con su ritmo
        float life = 9.0f + 8.0f * hash(bx, bz, 15);
        float lc = time / life + hash(bx, bz, 16);
        lc -= (float) Math.floor(lc);
        float grow = smooth(0.0f, 0.18f, lc) * (1.0f - smooth(0.78f, 1.0f, lc));
        if (grow < 0.05f && wet < 0.5f) {
            return false;
        }
        float sizePick = hash(bx, bz, 13);
        float radius = sizePick < 0.3f ? 0.18f + 0.08f * hash(bx, bz, 14) : sizePick < 0.85f ? 0.3f + 0.1f * hash(bx, bz, 14)
                : 0.48f + 0.14f * hash(bx, bz, 14);
        // (en los racimos las nubes crecen hasta tocar y solaparse con las vecinas: una formación grande hecha de varias)
        // (el contorno, irregular a dos escalas: entrantes grandes y dientes pequeños; así los lados no son paredes lisas)
        radius = Math.min(1.1f, radius * (0.7f + 0.45f * fbm(x / 14.0 + 5.0, z / 14.0 - 2.0, 2) + 0.3f * fbm(x / 5.0 - 11.0, z / 5.0 + 3.0, 2)) + wet * 0.6f + cluster * 0.6f);
        radius *= Math.max(0.25f + 0.75f * grow, wet);
        // (cielo despejado: cada nube se encoge hasta desaparecer; unas pocas, lejos, se quedan pequeñas)
        if (skyClear > 0.0f) {
            float keep = fromCenter > 380.0 && hash(bx, bz, 23) < 0.08f ? 0.4f : 0.0f;
            radius *= 1.0f + (keep - 1.0f) * skyClear;
        }
        float radial = smooth(0.0f, 0.45f, (float) ((radius - best) / radius));
        // (dentro de un racimo, entre nubes vecinas se rellena a manchas: se ven unidas en una masa, pero con entrantes y huecos, no una losa)
        radial = Math.max(radial, cluster * smooth(0.38f, 0.6f, fbm(x / 40.0 - 9.0 + time * 0.15, z / 40.0 + 4.0 - time * 0.1, 2)));
        if (radial <= 0.02f) {
            return false;
        }
        // (las pequeñas, más finas; las grandes, más gruesas)
        float sizeScale = 0.45f + radius * 1.3f;
        // Cada celda con su propia densidad (unas más llenas, otras sueltas)
        float density = 0.75f + 0.5f * hash(bx, bz, 10);

        float big = fbm(x / 600.0, z / 600.0, 3);
        float mid = fbm(x / 180.0 + 31.7, z / 180.0 - 12.3, 3);
        float c = (0.55f + 0.45f * (big * 0.4f + mid * 0.6f)) * density * radial;
        if (layer == 2) {
            // Altas: vetas estiradas
            c = (0.5f + 0.5f * fbm(x / 120.0 + 3.0, z / 30.0 - 7.0, 3)) * density * radial;
        }
        float threshold = 0.3f - amount * 0.15f;
        float cover = smooth(threshold, threshold + 0.2f, c);
        if (cover <= 0.02f) {
            return false;
        }
        // Huecos pequeños dentro de las nubes sueltas (no con lluvia)
        if (cover < 0.55f && fbm(x / 34.0 + 77.0, z / 34.0 - 5.0, 2) < 0.3f * (1.0f - wet)) {
            return false;
        }
        // BORDES DESHILACHADOS: cerca del borde de la nube (shape bajo) se caen columnas sueltas con un ruido fino: jirones, no un corte limpio
        float fray = fbm(x / 6.0 + 13.0, z / 6.0 - 21.0, 2);
        if (cover < 0.6f && fray > 0.45f + cover) {
            return false;
        }
        float shape = (float) Math.pow(cover, 0.65);
        float cauliflower = fbm(x / 58.0 + 9.1, z / 58.0 + 3.3, 3);
        float thick;
        float lift;
        if (layer == 0) {
            // Cúmulos: base plana, cima en cúpula y "coliflor"; en algunas zonas, torres (más con tormenta)
            float tower = smooth(0.38f, 0.7f, fbm(x / 340.0 - 71.1, z / 340.0 + 44.4, 3)) * (1.0f + 1.6f * storm);
            thick = 3.0f + shape * (16.0f + tower * 38.0f + wet * 14.0f) * (0.45f + 1.1f * cauliflower) * sizeScale;
            // CIMA DE COLIFLOR EN VARIOS NIVELES: bultos medianos (unos 18 bloques) y pequeños (unos 7) encima de la cúpula, más marcados
            // en el centro de la nube; con los cubitos pequeños de cerca se ven como escalones redondeados
            // (tres capas de bultos de tamaños distintos, unos 30, 14 y 6 bloques: solo suman hacia arriba, así sobresalen como cúpulas)
            float bulge = Math.max(0.0f, fbm(x / 30.0 - 3.3, z / 30.0 + 8.8, 2) - 0.42f) * 40.0f
                    + Math.max(0.0f, fbm(x / 14.0 + 1.7, z / 14.0 - 4.2, 2) - 0.42f) * 22.0f
                    + Math.max(0.0f, fbm(x / 6.0 - 7.1, z / 6.0 + 2.9, 2) - 0.4f) * 9.0f;
            thick = Math.max(3.0f, thick + bulge * shape * Math.min(1.0f, sizeScale));
            // PERFIL DE CÚPULA: cuanto más cerca del borde de la nube, más baja (raíz de la distancia al borde): los lados bajan en
            // escalones redondeados, no en una pared lisa de arriba abajo (dentro de un racimo, menos: es una masa)
            float inward = (float) Math.max(0.0, Math.min(1.0, (radius - best) / (radius * 0.85)));
            float dome = (float) Math.sqrt(inward);
            thick = Math.max(3.0f, thick * (0.18f + 0.82f * Math.max(dome, cluster * 0.7f)));
            lift = hash(bx, bz, 11) * 18.0f - wet * 10.0f;
        } else if (layer == 1) {
            thick = 3.0f + shape * 12.0f * (0.5f + cauliflower) * sizeScale;
            lift = 26.0f + hash(bx, bz, 11) * 22.0f;
        } else {
            thick = 2.0f + shape * 4.0f;
            // (muy altas: a lo lejos se ven sobre el horizonte, por encima de los cúmulos)
            lift = 70.0f + hash(bx, bz, 11) * 40.0f;
        }
        // ALTURA VARIABLE: por zonas muy grandes (unos 900 bloques) que se desplazan despacio con el tiempo, el cielo tiene nubes más
        // bajas o más altas (hasta unos 25 bloques arriba o abajo); con lluvia, todas bajan
        float zoneShift = (fbm(x / 900.0 - 23.0 + time * 0.02, z / 900.0 + 61.0 - time * 0.015, 2) - 0.5f) * 50.0f * (1.0f - wet);
        float base = baseY + lift + zoneShift + (fbm(x / 240.0 + 5.5, z / 240.0 - 8.2, 2) - 0.5f) * 6.0f;
        float top = base + thick;
        // LA BASE CON RELIEVE (no un plano): sube hacia los bordes de la nube (bordes redondeados), cuelgan bultos hacia abajo y hay
        // escalones (varios niveles de base dentro de la misma nube). Las bajas, más; las altas, casi nada
        float relief = layer == 0 ? 1.0f : layer == 1 ? 0.6f : 0.15f;
        float edgeRise = (1.0f - shape) * Math.min(thick * 0.45f, 16.0f);
        float lumps = fbm(x / 22.0 - 13.0, z / 22.0 + 41.0, 2);
        // (los cúmulos tienen la base casi plana: cuelga poco)
        float hang = Math.max(0.0f, lumps - 0.55f) * 12.0f * shape * sizeScale;
        float steps = (float) Math.floor(fbm(x / 60.0 + 3.0, z / 60.0 - 6.0, 2) * 4.0) * 2.5f;
        float bottom = base + (edgeRise - hang + steps) * relief;
        out[0] = Math.min(bottom, top - 3.0f);
        out[1] = top;
        return true;
    }

    // El muro de nubes del borde del hueco (0 a 1): fuerte justo fuera y bajando hacia los alrededores. edge = bloques desde el borde
    private static float wallFactor(float s, double edge, double band) {
        return s * (1.0f - smooth((float) band * 0.25f, (float) band * 0.8f, (float) edge));
    }

    // En el muro, más cobertura (sin llegar a la de lluvia, que vuelve las nubes grises y bajas)
    private static float wall(float amount, float wallF) {
        return Math.min(amount + 0.3f * wallF, Math.max(amount, 0.7f));
    }

    // Una celda con figura: su plantilla de 8x8 ocupa casi toda la celda, a una altura media y con poco grosor; los bordes ondulan
    private static boolean figure(int bx, int bz, double gx, double gz, float baseY, float[] out) {
        String[] rows = FIGURES[(int) (hash(bx, bz, 18) * FIGURES.length) % FIGURES.length];
        double cx = bx + 0.5;
        double cz = bz + 0.5;
        double wob = Math.sin(time * 0.6 + bx * 1.7) * 0.03;
        int col = (int) Math.floor(((gx - cx) / (0.8 + wob) + 0.5) * 8.0);
        int row = (int) Math.floor(((gz - cz) / (0.8 - wob) + 0.5) * 8.0);
        if (col < 0 || col > 7 || row < 0 || row > 7 || col >= rows[row].length() || rows[row].charAt(col) != '#') {
            return false;
        }
        float base = baseY + 18.0f + hash(bx, bz, 11) * 10.0f;
        out[0] = base;
        out[1] = base + 4.0f;
        return true;
    }

    // Varias capas de ruido, cada una el doble de fina y la mitad de fuerte (0 a 1)
    private static float fbm(double x, double z, int octaves) {
        float sum = 0.0f;
        float amp = 0.5f;
        float norm = 0.0f;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise(x, z, i);
            norm += amp;
            x = x * 2.03 + 17.3;
            z = z * 2.03 - 9.7;
            amp *= 0.5f;
        }
        return sum / norm;
    }

    // Ruido de valores: un número al azar en cada esquina de una rejilla, y entre medias se mezclan suavemente (0 a 1)
    private static float noise(double x, double z, int layer) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        float fx = (float) (x - x0);
        float fz = (float) (z - z0);
        float u = fx * fx * fx * (fx * (fx * 6.0f - 15.0f) + 10.0f);
        float v = fz * fz * fz * (fz * (fz * 6.0f - 15.0f) + 10.0f);
        float a = hash(x0, z0, layer);
        float b = hash(x0 + 1, z0, layer);
        float c = hash(x0, z0 + 1, layer);
        float d = hash(x0 + 1, z0 + 1, layer);
        float top = a + (b - a) * u;
        float bottom = c + (d - c) * u;
        return top + (bottom - top) * v;
    }

    private static float hash(int x, int z, int layer) {
        int h = x * 374761393 + z * 668265263 + layer * 1013904223 + SEED;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / 16777215.0f;
    }

    static float smooth(float edge0, float edge1, float x) {
        float t = Math.max(0.0f, Math.min(1.0f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0f - 2.0f * t);
    }
}
