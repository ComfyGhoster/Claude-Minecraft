package com.comfyghoster.comfysatmosphere.water;

import java.util.Random;

// LA FÍSICA DE LOS PÍXELES DE AGUA de las olas (ver ShoreWaves). Cada píxel es una partícula con posición y velocidad que:
// - cae con gravedad (9,8 bloques/s², la de verdad: un bloque es un metro) y frena con el aire;
// - se comporta como MASA DE AGUA: con sus vecinas (rejilla hash espacial) hace la "doble relajación de densidad" de Clavet et al.
//   (2005, "Particle-based viscoelastic fluid simulation"): si hay pocas vecinas cerca se atraen (cohesión: el agua se mantiene junta,
//   en láminas y chorros), si hay demasiadas se apartan (no se apelotonan), y una viscosidad suave iguala sus velocidades (se mueven
//   como un cuerpo, no como confeti);
// - CHOCA con el suelo real (las formas de colisión de los bloques, ver ShoreMap): sube escalones pequeños empujada por su inercia,
//   rebota amortiguada contra las paredes y las rocas (salpicando hacia arriba en abanico) y desliza con rozamiento por la arena;
// - en tierra, vuelve hacia el mar (la resaca: la pendiente de la playa) y se va filtrando en la arena, que queda mojada;
// - al volver a entrar en el agua del mar se reabsorbe; si llega rápida, flota un rato como espuma (la ola rota que avanza).
// Va a paso fijo: 2 pasos de 1/40 s por tick, ligado a los ticks del juego (se para con la pausa) y la posición de antes del tick se
// guarda para dibujar interpolando (independiente de los FPS). Todo en arrays planos: no se crea ningún objeto por partícula.
final class SurfParticles {
    static final int CAP = 4096;

    static final byte RIDGE = 0;
    static final byte BREAKER = 1;
    static final byte FOAM = 2;

    static final byte GROUND = 1;
    static final byte FLOAT = 2;

    private static final float G = 9.8f;
    // El radio de interacción con las vecinas (4 píxeles) y la densidad de reposo / rigideces de la relajación
    private static final float H = 0.25f;
    private static final float RHO0 = 1.0f;
    private static final float K = 30.0f;
    private static final float KNEAR = 90.0f;
    private static final float VISC = 0.12f;
    // El escalón más alto que el agua sube por su inercia (más alto es una pared: choca)
    private static final float STEP = 0.3f;

    final float[] x = new float[CAP];
    final float[] y = new float[CAP];
    final float[] z = new float[CAP];
    // La posición al empezar el tick (para dibujar interpolando)
    final float[] px = new float[CAP];
    final float[] py = new float[CAP];
    final float[] pz = new float[CAP];
    // La posición al empezar el paso (la velocidad sale de cuánto se movió)
    private final float[] sx = new float[CAP];
    private final float[] sy = new float[CAP];
    private final float[] sz = new float[CAP];
    final float[] vx = new float[CAP];
    final float[] vy = new float[CAP];
    final float[] vz = new float[CAP];
    final float[] life = new float[CAP];
    final float[] foam = new float[CAP];
    final float[] size = new float[CAP];
    private final float[] wetTime = new float[CAP];
    final byte[] kind = new byte[CAP];
    final byte[] flags = new byte[CAP];
    private final boolean[] dead = new boolean[CAP];
    private final float[] dvx = new float[CAP];
    private final float[] dvy = new float[CAP];
    private final float[] dvz = new float[CAP];
    int count;

    // La rejilla hash: celdas de H de lado; head = la primera partícula de cada casilla, next = la siguiente de la misma casilla
    private static final int TABLE = 8192;
    private final int[] head = new int[TABLE];
    private final int[] next = new int[CAP];
    // Las vecinas de la partícula que se está relajando (se buscan una vez y se usan dos: la densidad y el empuje)
    private static final int NB_MAX = 48;
    private final int[] nb = new int[NB_MAX];
    private final Random random = new Random();

    // Solo para el informe: cuántas se reabsorbieron, chocaron contra paredes y salpicaron al caer
    int absorbed;
    int wallHits;
    int plunges;

    void clear() {
        count = 0;
    }

    boolean spawn(float x0, float y0, float z0, float vx0, float vy0, float vz0, byte k, float foam0, float size0, float life0) {
        if (count >= CAP) {
            return false;
        }
        int i = count++;
        x[i] = x0;
        y[i] = y0;
        z[i] = z0;
        px[i] = x0;
        py[i] = y0;
        pz[i] = z0;
        vx[i] = vx0;
        vy[i] = vy0;
        vz[i] = vz0;
        kind[i] = k;
        foam[i] = foam0;
        size[i] = size0;
        life[i] = life0;
        wetTime[i] = 0.0f;
        flags[i] = 0;
        dead[i] = false;
        return true;
    }

    // El mapa cambió de origen: las partículas se mueven en local para seguir en el mismo sitio del mundo
    void shift(float dx, float dz) {
        for (int i = 0; i < count; i++) {
            x[i] += dx;
            z[i] += dz;
            px[i] += dx;
            pz[i] += dz;
        }
    }

    // Un tick: se guarda la posición de partida (para interpolar) y se dan los pasos
    void tick(ShoreMap map, int steps, float dt, float windX, float windZ) {
        for (int i = 0; i < count; i++) {
            px[i] = x[i];
            py[i] = y[i];
            pz[i] = z[i];
        }
        for (int s = 0; s < steps; s++) {
            step(map, dt, windX, windZ);
        }
    }

    private static int hash(int ix, int iy, int iz) {
        return ((ix * 73856093) ^ (iy * 19349663) ^ (iz * 83492791)) & (TABLE - 1);
    }

    private void buildGrid() {
        java.util.Arrays.fill(head, -1);
        for (int i = 0; i < count; i++) {
            int h = hash((int) Math.floor(x[i] / H), (int) Math.floor(y[i] / H), (int) Math.floor(z[i] / H));
            next[i] = head[h];
            head[h] = i;
        }
    }

    private void step(ShoreMap map, float dt, float windX, float windZ) {
        int n = count;
        // 1) Las fuerzas: gravedad, aire, rozamiento con el suelo, la resaca (vuelta al mar) y el viento en la espuma que vuela
        float air = (float) Math.exp(-0.25f * dt);
        for (int i = 0; i < n; i++) {
            byte f = flags[i];
            if ((f & FLOAT) != 0) {
                // Flotando en el agua: sin caer, frenando y empujada hacia la orilla (la ola rota avanza)
                float drag = (float) Math.exp(-0.9f * dt);
                vx[i] *= drag;
                vz[i] *= drag;
                int c = map.column(x[i], z[i]);
                if (c >= 0 && map.type[c] == ShoreMap.SEA && map.dist[c] < 3.5f) {
                    vx[i] += map.nx[c] * 0.7f * dt;
                    vz[i] += map.nz[c] * 0.7f * dt;
                }
                continue;
            }
            vy[i] -= G * dt;
            if ((f & GROUND) != 0) {
                int c = map.column(x[i], z[i]);
                float speed = (float) Math.sqrt(vx[i] * vx[i] + vz[i] * vz[i]);
                // Rozamiento con la arena (más fuerte cuando ya casi no se mueve: se queda la lámina fina y se filtra)
                float fr = (float) Math.exp(-(1.0f + (speed < 0.25f ? 2.5f : 0.0f)) * dt);
                vx[i] *= fr;
                vz[i] *= fr;
                if (c >= 0 && map.type[c] == ShoreMap.LAND) {
                    // La pendiente de la playa: los bloques son planos, pero el agua de una ola vuelve al mar bajando (más cerca de la orilla)
                    float back = map.dist[c] <= 3.5f ? 1.8f : 0.8f;
                    vx[i] += map.nx[c] * back * dt;
                    vz[i] += map.nz[c] * back * dt;
                    // Y las pendientes de verdad (losas, escaleras, escalones bajos): baja por ellas
                    float h0 = map.groundAt(x[i] - 0.25f, z[i]);
                    float h1 = map.groundAt(x[i] + 0.25f, z[i]);
                    float h2 = map.groundAt(x[i], z[i] - 0.25f);
                    float h3 = map.groundAt(x[i], z[i] + 0.25f);
                    if (!Float.isNaN(h0 + h1 + h2 + h3)) {
                        float gx = clampSlope(h1 - h0);
                        float gz = clampSlope(h3 - h2);
                        vx[i] -= G * 0.5f * gx * dt;
                        vz[i] -= G * 0.5f * gz * dt;
                    }
                }
                // Se va filtrando en la arena
                life[i] -= dt * 0.7f;
                wetTime[i] += dt;
            } else {
                vx[i] *= air;
                vy[i] *= air;
                vz[i] *= air;
                // El viento se lleva la espuma y las gotas sueltas (en tormenta, la ola "humea")
                float push = 0.2f + 0.8f * foam[i];
                vx[i] += windX * push * dt;
                vz[i] += windZ * push * dt;
            }
        }
        // 2) La viscosidad: cada una se acerca a la velocidad media de sus vecinas (XSPH)
        buildGrid();
        for (int i = 0; i < n; i++) {
            float ax = 0.0f;
            float ay = 0.0f;
            float az = 0.0f;
            float wsum = 0.0f;
            int cx = (int) Math.floor(x[i] / H);
            int cy = (int) Math.floor(y[i] / H);
            int cz = (int) Math.floor(z[i] / H);
            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        for (int j = head[hash(cx + ox, cy + oy, cz + oz)]; j >= 0; j = next[j]) {
                            if (j == i) {
                                continue;
                            }
                            float dx = x[j] - x[i];
                            float dy = y[j] - y[i];
                            float dz = z[j] - z[i];
                            float r2 = dx * dx + dy * dy + dz * dz;
                            if (r2 >= H * H) {
                                continue;
                            }
                            float w = 1.0f - (float) Math.sqrt(r2) / H;
                            ax += (vx[j] - vx[i]) * w;
                            ay += (vy[j] - vy[i]) * w;
                            az += (vz[j] - vz[i]) * w;
                            wsum += w;
                        }
                    }
                }
            }
            // (la media ponderada de la diferencia; con pocas vecinas, menos efecto)
            float k = wsum > 0.0f ? VISC * Math.min(wsum, 1.0f) / wsum : 0.0f;
            dvx[i] = ax * k;
            dvy[i] = ay * k;
            dvz[i] = az * k;
        }
        // 3) Se mueven
        for (int i = 0; i < n; i++) {
            if ((flags[i] & FLOAT) == 0) {
                vx[i] += dvx[i];
                vy[i] += dvy[i];
                vz[i] += dvz[i];
            }
            sx[i] = x[i];
            sy[i] = y[i];
            sz[i] = z[i];
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            z[i] += vz[i] * dt;
        }
        // 4) La doble relajación de densidad (cohesión y separación), moviendo las posiciones
        buildGrid();
        float dt2 = dt * dt;
        for (int i = 0; i < n; i++) {
            float rho = 0.0f;
            float rhoNear = 0.0f;
            int nbCount = 0;
            int cx = (int) Math.floor(x[i] / H);
            int cy = (int) Math.floor(y[i] / H);
            int cz = (int) Math.floor(z[i] / H);
            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        for (int j = head[hash(cx + ox, cy + oy, cz + oz)]; j >= 0; j = next[j]) {
                            if (j == i) {
                                continue;
                            }
                            float dx = x[j] - x[i];
                            float dy = y[j] - y[i];
                            float dz = z[j] - z[i];
                            float r2 = dx * dx + dy * dy + dz * dz;
                            if (r2 >= H * H) {
                                continue;
                            }
                            float q = 1.0f - (float) Math.sqrt(r2) / H;
                            rho += q * q;
                            rhoNear += q * q * q;
                            if (nbCount < NB_MAX) {
                                nb[nbCount++] = j;
                            }
                        }
                    }
                }
            }
            if (rho <= 0.0f) {
                continue;
            }
            float pressure = K * (rho - RHO0);
            float pressureNear = KNEAR * rhoNear;
            float mx = 0.0f;
            float my = 0.0f;
            float mz = 0.0f;
            for (int t = 0; t < nbCount; t++) {
                int j = nb[t];
                {
                    {
                        {
                            float dx = x[j] - x[i];
                            float dy = y[j] - y[i];
                            float dz = z[j] - z[i];
                            float r2 = dx * dx + dy * dy + dz * dz;
                            if (r2 >= H * H || r2 < 1.0e-10f) {
                                continue;
                            }
                            float r = (float) Math.sqrt(r2);
                            float q = 1.0f - r / H;
                            float d = dt2 * (pressure * q + pressureNear * q * q);
                            // (limitado, para que nunca salte)
                            d = Math.max(-0.02f, Math.min(0.03f, d)) * 0.5f / r;
                            // Las que están en el suelo o flotando no se levantan por las de encima (la lámina se queda pegada)
                            float ddx = dx * d;
                            float ddy = dy * d;
                            float ddz = dz * d;
                            x[j] += ddx;
                            z[j] += ddz;
                            if (flags[j] == 0) {
                                y[j] += ddy;
                            }
                            mx -= ddx;
                            my -= ddy;
                            mz -= ddz;
                        }
                    }
                }
            }
            x[i] += mx;
            z[i] += mz;
            if (flags[i] == 0) {
                y[i] += my;
            }
        }
        // 5) La velocidad nueva sale de cuánto se movió, y 6) choques con el suelo y con el agua
        float inv = 1.0f / dt;
        for (int i = 0; i < n; i++) {
            vx[i] = (x[i] - sx[i]) * inv;
            vy[i] = (y[i] - sy[i]) * inv;
            vz[i] = (z[i] - sz[i]) * inv;
            collide(map, i, dt);
        }
        // Las que se acabaron (reabsorbidas, filtradas o fuera del mapa) se quitan poniendo la última en su sitio
        for (int i = count - 1; i >= 0; i--) {
            if (dead[i]) {
                move(--count, i);
            }
        }
    }

    private static float clampSlope(float dh) {
        // (un desnivel de más de un escalón no es pendiente: es una pared, la trata el choque)
        if (dh > STEP || dh < -STEP) {
            return 0.0f;
        }
        return dh / 0.5f;
    }

    // (se recorre de atrás adelante: la última ya está comprobada y viva)
    private void move(int from, int to) {
        dead[to] = false;
        if (from == to) {
            return;
        }
        x[to] = x[from];
        y[to] = y[from];
        z[to] = z[from];
        px[to] = px[from];
        py[to] = py[from];
        pz[to] = pz[from];
        vx[to] = vx[from];
        vy[to] = vy[from];
        vz[to] = vz[from];
        life[to] = life[from];
        foam[to] = foam[from];
        size[to] = size[from];
        wetTime[to] = wetTime[from];
        kind[to] = kind[from];
        flags[to] = flags[from];
        dead[from] = false;
    }

    private void collide(ShoreMap map, int i, float dt) {
        life[i] -= dt;
        foam[i] = Math.max(0.0f, foam[i] - dt * 0.45f);
        float r = size[i] * 0.5f;
        float h = map.groundAt(x[i], z[i]);
        if (Float.isNaN(h) || life[i] <= 0.0f) {
            dead[i] = true;
            return;
        }
        byte fl = 0;
        float bottom = y[i] - r;
        if (bottom < h) {
            float hPrev = map.groundAt(sx[i], sz[i]);
            float prevBottom = sy[i] - r;
            if (!Float.isNaN(hPrev) && hPrev < h && h - Math.max(prevBottom, hPrev) > STEP) {
                // UNA PARED (roca, escalón alto): se vuelve al sitio de antes y la velocidad contra la pared rebota amortiguada. Si llega
                // con fuerza, el agua sube por la pared y salpica en abanico
                int gxNow = (int) Math.floor(x[i] * ShoreMap.SUB);
                int gzNow = (int) Math.floor(z[i] * ShoreMap.SUB);
                int gxPrev = (int) Math.floor(sx[i] * ShoreMap.SUB);
                int gzPrev = (int) Math.floor(sz[i] * ShoreMap.SUB);
                float wnx = Integer.signum(gxPrev - gxNow);
                float wnz = Integer.signum(gzPrev - gzNow);
                float len = (float) Math.sqrt(wnx * wnx + wnz * wnz);
                x[i] = sx[i];
                z[i] = sz[i];
                if (len > 0.0f) {
                    wnx /= len;
                    wnz /= len;
                    float vn = vx[i] * wnx + vz[i] * wnz;
                    if (vn < 0.0f) {
                        float hit = -vn;
                        vx[i] -= 1.25f * vn * wnx;
                        vz[i] -= 1.25f * vn * wnz;
                        if (hit > 0.6f) {
                            vy[i] = Math.max(vy[i], 0.0f) + hit * (0.8f + random.nextFloat() * 1.1f);
                            float side = (random.nextFloat() - 0.5f) * hit * 1.2f;
                            vx[i] += -wnz * side;
                            vz[i] += wnx * side;
                            foam[i] = 1.0f;
                            kind[i] = FOAM;
                            wallHits++;
                            // (contra la roca, un buen manto blanco al pie)
                            map.addFoam(x[i], z[i], 2, (int) (190 + 60 * Math.min(1.0f, hit)));
                        }
                    }
                }
                if (y[i] - r < hPrev) {
                    y[i] = hPrev + r;
                    if (vy[i] < 0.0f) {
                        vy[i] = 0.0f;
                    }
                    fl |= GROUND;
                }
            } else {
                // El suelo (o un escalón bajo, que sube por inercia): se posa con un rebote muy pequeño si caía deprisa
                y[i] = h + r;
                if (vy[i] < 0.0f) {
                    vy[i] = vy[i] < -2.5f ? -vy[i] * 0.15f : 0.0f;
                }
                fl |= GROUND;
            }
        } else if (bottom < h + 0.02f) {
            fl |= GROUND;
        }
        // El agua
        int c = map.column(x[i], z[i]);
        if (c < 0) {
            dead[i] = true;
            return;
        }
        byte t = map.type[c];
        if (t == ShoreMap.SEA || t == ShoreMap.OTHER_WATER) {
            float ws = map.waterY[c];
            if (y[i] - r < ws) {
                float depth = ws - (y[i] - r);
                float vh = (float) Math.sqrt(vx[i] * vx[i] + vz[i] * vz[i]);
                if (kind[i] == RIDGE || t == ShoreMap.OTHER_WATER) {
                    // La loma de la ola que aún no ha roto: vuelve al agua al bajar
                    if (vy[i] <= 0.0f) {
                        dead[i] = true;
                        absorbed++;
                        return;
                    }
                } else if (kind[i] == BREAKER && vy[i] < -1.8f && random.nextFloat() < 0.4f) {
                    // El labio de la ola cae con fuerza y salpica: rebota hacia arriba y se vuelve espuma
                    y[i] = ws + r;
                    vy[i] = -vy[i] * 0.35f + random.nextFloat() * 0.5f;
                    vx[i] *= 0.8f;
                    vz[i] *= 0.8f;
                    foam[i] = 1.0f;
                    kind[i] = FOAM;
                    plunges++;
                    map.addFoam(x[i], z[i], 2, 255);
                } else if (vh < 0.45f || wetTime[i] > 1.6f || depth > 0.4f) {
                    // Despacio o ya mucho rato en el agua: se reabsorbe
                    dead[i] = true;
                    absorbed++;
                    return;
                } else {
                    // Rápida: flota en la superficie como espuma de la ola rota y sigue hacia la orilla
                    y[i] = ws + r * 0.5f;
                    if (vy[i] < 0.0f) {
                        vy[i] = 0.0f;
                    }
                    kind[i] = FOAM;
                    fl = FLOAT;
                    wetTime[i] += dt;
                    foam[i] = Math.max(foam[i], 0.45f);
                    map.addFoam(x[i], z[i], 1, 215);
                }
            }
        } else if (t == ShoreMap.LAND && (fl & GROUND) != 0) {
            // (y al subir por la arena va dejando su línea de espuma)
            if (foam[i] > 0.12f) {
                map.addFoam(x[i], z[i], 0, (int) (120 + 130 * foam[i]));
            }
            // (moja lo que pisa la lámina: algo más ancha que el píxel)
            float w = size[i] * 0.5f + 0.06f;
            map.markWet(x[i] - w, z[i] - w);
            map.markWet(x[i] + w, z[i] - w);
            map.markWet(x[i] - w, z[i] + w);
            map.markWet(x[i] + w, z[i] + w);
        } else if (t == ShoreMap.NONE) {
            dead[i] = true;
            return;
        }
        flags[i] = fl;
    }
}
