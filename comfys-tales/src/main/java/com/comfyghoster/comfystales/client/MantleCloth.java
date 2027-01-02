package com.comfyghoster.comfystales.client;

import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfyscore.api.client.RenderedEntity;
import com.comfyghoster.comfyscore.api.client.WorldWind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// El faldón del manto del Elfo como TELA SIMULADA (en vez de una lámina rígida que solo se inclina): una malla de COLS x ROWS
// puntos con física de Verlet, solo visual y solo en tu pantalla (cada cliente simula la de todos los elfos que ve).
// - La fila de arriba está CLAVADA a los hombros, calculada con la pose real del torso en cada fotograma (así sigue las animaciones
//   de Player Animator: la voltereta, la patada giratoria, agacharse...)
// - Los demás puntos se mueven en el MUNDO: gravedad (poca: tela súper ligera), rozamiento del aire contra la cara de la tela
//   (empuja la tela hacia atrás al correr y la hace ondear), una brisa suave y varias pasadas de restricciones de distancia (sin
//   estirarse, cortes y dobleces)
// - Choca con la espalda y las piernas del jugador (un muro detrás de él, en el espacio del torso) y con el suelo
// - Se pinta ella misma con la textura del manto (cara de fuera = 17..34, cara de dentro = 0..17, como el cubo original)
// Si algo falla (fotograma raro, p. ej. el pase de sombras de un shader), update devuelve false y se usa el faldón rígido de antes.
final class MantleCloth {
    private static final int COLS = 7;
    private static final int ROWS = 8;
    private static final int POINTS = COLS * ROWS;

    // Medidas del faldón original (píxeles de la skin / 16 = bloques), en el espacio del torso: cuelga de (0, 0,5, 3,6)
    private static final float PX = 1.0f / 16.0f;
    private static final float HALF_WIDTH = 8.5f * PX;
    private static final float HEIGHT = 14.0f * PX;
    private static final float TOP_Y = 0.5f * PX;
    private static final float BACK_Z = 3.6f * PX;
    private static final float DX = 2.0f * HALF_WIDTH / (COLS - 1);
    private static final float DY = HEIGHT / (ROWS - 1);

    // ---- Ajustes de la tela (los que no son private los usa también el pelo largo, HairPhysics). Primera versión "súper ligera" (gravedad 5, rozamiento 2,2, amortiguación 0,35): se movía exagerado al
    // correr y se descontrolaba. Ahora es ligera PERO CON PESO: más gravedad, mucho menos empuje del aire, más amortiguación y
    // dobleces más firmes. Para volver a más suelta: bajar GRAVITY/DAMPING y subir DRAG_NORMAL
    // Gravedad (bloques/s²; la real sería ~30) y su reducción dentro del agua
    static final double GRAVITY = 15.0;
    static final double WATER_GRAVITY_FACTOR = 0.15;
    // Rozamiento con el aire, por segundo: contra la cara de la tela (la hincha y la mece) y a lo largo de ella
    private static final double DRAG_NORMAL = 1.0;
    private static final double DRAG_SIDE = 0.6;
    // Tope de ese empuje (bloques/s²): corriendo, la tela se levanta unos 20-25°, no sale volando
    private static final double MAX_DRAG_ACCEL = 14.0;
    // Pérdida de velocidad por segundo (0 = nunca se frena): frena el aleteo y el rebote
    static final double DAMPING = 1.8;
    // Brisa suave (bloques/s²) para que no parezca congelada cuando se está quieto
    static final double BREEZE_BACK = 0.3;
    static final double BREEZE_SIDE = 0.2;
    // Restricciones: pasadas por subpaso y rigidez de los dobleces (menos = más suelta y ondulante)
    private static final int ITERATIONS = 8;
    private static final double BEND_STIFFNESS = 0.3;
    private static final double SHEAR_STIFFNESS = 0.6;
    // Pasos de simulación: máximo tamaño de cada uno (s) y cuántos como mucho por fotograma
    static final double SUBSTEP = 1.0 / 90.0;
    private static final int MAX_SUBSTEPS = 4;
    private static final double MAX_FRAME_DT = 0.05;
    // Muro de la espalda y las piernas (en el espacio del torso): z mínima, mitad de ancho y rango de altura (bloques)
    private static final float WALL_Z = 2.5f * PX;
    private static final float WALL_HALF_WIDTH = 9.0f * PX;
    private static final float WALL_TOP = -0.5f * PX;
    private static final float WALL_BOTTOM = 26.0f * PX;
    // Margen (bloques) por encima de la fila clavada hasta donde puede subir la tela
    private static final double CEILING_MARGIN = 0.03;
    // Si los puntos clavados quedan más lejos que esto del jugador, el fotograma no es fiable (se usa el faldón rígido)
    private static final double MAX_PIN_DISTANCE = 4.0;
    // Si los puntos clavados saltan más que esto entre dos fotogramas (teletransporte), la tela se recoloca
    private static final double TELEPORT_DISTANCE = 3.0;

    private static final class Sim {
        // Posiciones en el mundo ahora y en el paso anterior (Verlet), y puntos clavados del fotograma anterior
        final double[] cur = new double[POINTS * 3];
        final double[] prev = new double[POINTS * 3];
        final double[] pinPrev = new double[COLS * 3];
        // Posiciones en el espacio del torso para pintar
        final float[] local = new float[POINTS * 3];
        boolean init;
        boolean valid;
        long lastNanos;
    }

    // Una tela por jugador del mundo, o por quien la pida (el personaje del menú principal usa su RacePreview como clave)
    private static final Map<Object, Sim> SIMS = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private MantleCloth() {
    }

    private static int idx(int i, int j) {
        return j * COLS + i;
    }

    private static float restX(int i) {
        return -HALF_WIDTH + i * DX;
    }

    private static float restY(int j) {
        return TOP_Y + j * DY;
    }

    // Avanza la simulación hasta este fotograma. "pose" = la del torso (body.translateAndRotate ya hecho). false = no se puede
    // usar la tela este fotograma
    static boolean update(AbstractClientPlayer player, PoseStack pose, float partialTicks) {
        Sim sim = SIMS.computeIfAbsent(player, p -> new Sim());
        // (en la pasada de las sombras la pose no va respecto a la cámara: se usa la forma del último fotograma)
        if (RenderedEntity.inShadows()) {
            return sim.valid;
        }
        sim.valid = false;
        try {
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            sim.valid = step(sim, new Matrix4f(pose.last().pose()), camera, player.getPosition(partialTicks), player.isInWater(),
                    null, 0.0);
        } catch (RuntimeException e) {
            sim.init = false;
        }
        return sim.valid;
    }

    // La tela del personaje del MENÚ PRINCIPAL (pantalla, no mundo): el personaje está quieto, así que se simula directamente en
    // el espacio del torso (en bloques) con el eje Y invertido para que "arriba" sea +Y como en el mundo. No hay cámara ni suelo.
    // "wind" = hacia dónde sopla el viento, en el espacio del torso (+x = el lado izquierdo del personaje, +z = su espalda), y
    // "windSpeed" = su velocidad media en bloques/s; sopla a rachas
    static boolean updateMenu(Object key, Vector3f wind, double windSpeed) {
        Sim sim = SIMS.computeIfAbsent(key, k -> new Sim());
        sim.valid = false;
        try {
            // El personaje del menú respira y se mece un poco con el viento: el torso se balancea unos grados, y la tela (que va en el mundo)
            // se queda atrás y ondea, como al moverse en el juego. Si no, con el torso clavado quedaba colgando casi sin moverse
            double time = System.nanoTime() / 1.0e9;
            float roll = (float) (0.045 * Math.sin(time * 1.25) + 0.02 * Math.sin(time * 2.9 + 0.7));
            float pitch = (float) (0.03 * Math.sin(time * 0.95 + 1.1) + 0.015 * Math.sin(time * 2.3));
            sim.valid = step(sim, new Matrix4f().rotateZ(roll).rotateX(pitch).scale(1.0f, -1.0f, 1.0f), Vec3.ZERO, null, false, wind, windSpeed);
        } catch (RuntimeException e) {
            sim.init = false;
        }
        return sim.valid;
    }

    // feet = null: sin suelo ni comprobación de distancia (el menú). windLocal != null: hay viento (ver updateMenu)
    private static boolean step(Sim sim, Matrix4f toWorld, Vec3 camera, Vec3 feet, boolean water, Vector3f windLocal,
            double windSpeed) {
        Matrix4f toLocal = new Matrix4f(toWorld).invert();
        Vector3f v = new Vector3f();

        // Los puntos clavados de este fotograma (la fila de arriba en su sitio de reposo, según la pose del torso)
        double[] pins = new double[COLS * 3];
        for (int i = 0; i < COLS; i++) {
            toWorld.transformPosition(restX(i), TOP_Y, BACK_Z, v);
            pins[i * 3] = v.x + camera.x;
            pins[i * 3 + 1] = v.y + camera.y;
            pins[i * 3 + 2] = v.z + camera.z;
        }
        // La tela no puede subir por encima de donde está clavada (si no, al correr se levantaba por encima de los hombros)
        double maxPinY = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < COLS; i++) {
            maxPinY = Math.max(maxPinY, pins[i * 3 + 1]);
        }
        int mid = COLS / 2 * 3;
        if (feet != null) {
            double pinDistance = Math.sqrt(sq(pins[mid] - feet.x) + sq(pins[mid + 1] - feet.y) + sq(pins[mid + 2] - feet.z));
            if (!(pinDistance < MAX_PIN_DISTANCE)) {
                return false;
            }
        }

        // (en el mundo, el reloj del viento, que se para con la pausa; en el menú principal, el de siempre)
        long now = feet == null ? System.nanoTime() : WorldWind.nanos();
        double dt = Mth.clamp((now - sim.lastNanos) / 1.0e9, 0.0, MAX_FRAME_DT);
        boolean teleported = sim.init && Math.sqrt(sq(pins[mid] - sim.pinPrev[mid]) + sq(pins[mid + 1] - sim.pinPrev[mid + 1])
                + sq(pins[mid + 2] - sim.pinPrev[mid + 2])) > TELEPORT_DISTANCE;
        if (!sim.init || teleported || sim.lastNanos == 0L) {
            // Todo en reposo, colgando de los hombros
            for (int j = 0; j < ROWS; j++) {
                for (int i = 0; i < COLS; i++) {
                    toWorld.transformPosition(restX(i), restY(j), BACK_Z, v);
                    int k = idx(i, j) * 3;
                    sim.cur[k] = sim.prev[k] = v.x + camera.x;
                    sim.cur[k + 1] = sim.prev[k + 1] = v.y + camera.y;
                    sim.cur[k + 2] = sim.prev[k + 2] = v.z + camera.z;
                }
            }
            System.arraycopy(pins, 0, sim.pinPrev, 0, pins.length);
            sim.init = true;
            sim.lastNanos = now;
            dt = 0.0;
        }
        sim.lastNanos = now;

        // Hacia dónde cae el aire detrás del jugador y hacia el lado, para la brisa (direcciones del espacio del torso)
        Vector3f back = toWorld.transformDirection(new Vector3f(0.0f, 0.0f, 1.0f)).normalize();
        Vector3f side = toWorld.transformDirection(new Vector3f(1.0f, 0.0f, 0.0f)).normalize();
        double gravity = water ? GRAVITY * WATER_GRAVITY_FACTOR : GRAVITY;
        double dragScale = water ? 2.5 : 1.0;
        double time = now / 1.0e9;
        // El viento del menú (velocidad del aire, en el mundo de la simulación): sopla a rachas, nunca del todo quieto
        Vector3f windVel = new Vector3f();
        if (windLocal != null && windSpeed > 0.0) {
            toWorld.transformDirection(windLocal, windVel);
            if (windVel.lengthSquared() > 1.0E-6f) {
                windVel.normalize();
            }
            // (rachas de unos 3-7 segundos, con ráfagas más rápidas encima: nunca del todo quieta ni siempre igual)
            double gust = 0.55 + 0.40 * Math.sin(time * 0.9) + 0.25 * Math.sin(time * 2.1 + 1.3) + 0.12 * Math.sin(time * 3.3 + 0.4);
            windVel.mul((float) (windSpeed * Math.max(0.15, gust)));
            // La dirección del viento también cambia despacio (unos 28 grados a cada lado): no empuja siempre igual
            windVel.rotateY((float) (0.5 * Math.sin(time * 0.31) + 0.18 * Math.sin(time * 0.83 + 2.0)));
        }
        // EL VIENTO DEL MUNDO (Comfy's Atmosphere), a la altura de los hombros. Cuanto más sopla, más ondas recorren la tela
        double waves = windLocal != null ? 1.0 : 0.0;
        if (feet != null && !water) {
            WorldWind.at(pins[mid], pins[mid + 1], pins[mid + 2], windVel);
            waves = Math.min(1.0, windVel.length() / 6.0);
        }
        double floorY = feet != null ? feet.y : Double.NEGATIVE_INFINITY;

        double moveX = 0.0;
        double moveY = 0.0;
        double moveZ = 0.0;
        if (dt > 1.0e-4) {
            int steps = Mth.clamp((int) Math.ceil(dt / SUBSTEP), 1, MAX_SUBSTEPS);
            double h = dt / steps;
            for (int s = 0; s < steps; s++) {
                double t = (s + 1.0) / steps;
                // La fila de arriba va de donde estaba a donde está ahora, paso a paso
                for (int i = 0; i < COLS; i++) {
                    int k = idx(i, 0) * 3;
                    for (int c = 0; c < 3; c++) {
                        double value = sim.pinPrev[i * 3 + c] + (pins[i * 3 + c] - sim.pinPrev[i * 3 + c]) * t;
                        sim.prev[k + c] = sim.cur[k + c];
                        sim.cur[k + c] = value;
                    }
                }
                integrate(sim, h, gravity, dragScale, back, side, time, windVel, windLocal == null, waves);
                for (int it = 0; it < ITERATIONS; it++) {
                    constrain(sim);
                }
                collide(sim, toWorld, toLocal, camera, floorY, maxPinY + CEILING_MARGIN, v);
            }
            System.arraycopy(pins, 0, sim.pinPrev, 0, pins.length);
        } else {
            // El tiempo no ha avanzado: es otra pasada del mismo fotograma (la sombra y la pantalla, que no colocan el cuerpo exactamente igual) o
            // el juego está en pausa. La tela no se recalcula: se pinta entera, movida a donde están ahora los hombros
            moveX = pins[mid] - sim.pinPrev[mid];
            moveY = pins[mid + 1] - sim.pinPrev[mid + 1];
            moveZ = pins[mid + 2] - sim.pinPrev[mid + 2];
        }

        // A comprobar que no se ha vuelto loca (números rotos) y pasar todo al espacio del torso para pintar
        for (int p = 0; p < POINTS; p++) {
            int k = p * 3;
            if (!Double.isFinite(sim.cur[k]) || !Double.isFinite(sim.cur[k + 1]) || !Double.isFinite(sim.cur[k + 2])) {
                sim.init = false;
                return false;
            }
            toLocal.transformPosition((float) (sim.cur[k] + moveX - camera.x), (float) (sim.cur[k + 1] + moveY - camera.y),
                    (float) (sim.cur[k + 2] + moveZ - camera.z), v);
            sim.local[k] = v.x;
            sim.local[k + 1] = v.y;
            sim.local[k + 2] = v.z;
        }
        return true;
    }

    // Verlet: nueva posición = actual + velocidad (con algo de pérdida) + aceleración·h²
    private static void integrate(Sim sim, double h, double gravity, double dragScale, Vector3f back, Vector3f side, double time,
            Vector3f wind, boolean breeze, double waves) {
        double keep = Math.max(0.0, 1.0 - DAMPING * h);
        double[] normals = new double[POINTS * 3];
        computeNormals(sim, normals);
        for (int j = 1; j < ROWS; j++) {
            double lower = (double) j / (ROWS - 1);
            for (int i = 0; i < COLS; i++) {
                int p = idx(i, j);
                int k = p * 3;
                // Velocidad RELATIVA al aire (si hay viento, el aire se mueve y empuja la tela por su cara)
                // En el menú el viento no es igual en toda la tela: llega en ondas que la recorren (cada columna y fila a destiempo), más fuerte
                // en el bajo, que cuelga suelto, y con aleteo vertical. Así se pliega y ondea como la del juego en vez de quedar plana
                double local = 1.0;
                double flutter = 0.0;
                if (waves > 0.0) {
                    local = Mth.lerp(waves, 1.0, (0.35 + 0.95 * lower) * (1.0 + 0.55 * Math.sin(time * 2.7 + i * 1.15 - j * 0.75) + 0.30 * Math.sin(time * 4.6 + j * 1.9 + i * 0.5)));
                    flutter = 4.5 * waves * lower * Math.sin(time * 3.4 + i * 0.9 + j * 1.1);
                }
                double vx = (sim.cur[k] - sim.prev[k]) / h - wind.x * local;
                double vy = (sim.cur[k + 1] - sim.prev[k + 1]) / h - wind.y * local - flutter;
                double vz = (sim.cur[k + 2] - sim.prev[k + 2]) / h - wind.z * local;
                double nx = normals[k];
                double ny = normals[k + 1];
                double nz = normals[k + 2];
                // Rozamiento del aire: contra la cara de la tela (la parte de la velocidad que va en la dirección de la normal) y
                // a lo largo de ella
                double along = vx * nx + vy * ny + vz * nz;
                double ax = -DRAG_NORMAL * dragScale * along * nx - DRAG_SIDE * dragScale * (vx - along * nx);
                double ay = -DRAG_NORMAL * dragScale * along * ny - DRAG_SIDE * dragScale * (vy - along * ny);
                double az = -DRAG_NORMAL * dragScale * along * nz - DRAG_SIDE * dragScale * (vz - along * nz);
                double magnitude = Math.sqrt(ax * ax + ay * ay + az * az);
                if (magnitude > MAX_DRAG_ACCEL) {
                    double scale = MAX_DRAG_ACCEL / magnitude;
                    ax *= scale;
                    ay *= scale;
                    az *= scale;
                }
                // Brisa: más en la parte de abajo, que es la que cuelga suelta
                // (en el menú no hace falta: ya hay viento de verdad)
                double breezeBack = !breeze ? 0.0 : BREEZE_BACK * (0.5 + 0.5 * Math.sin(time * 1.1 + i * 0.7 + j * 0.35)) * lower;
                double breezeSide = !breeze ? 0.0 : BREEZE_SIDE * Math.sin(time * 0.8 + j * 0.5 + i * 0.3) * lower;
                ax += back.x * breezeBack + side.x * breezeSide;
                ay += back.y * breezeBack + side.y * breezeSide - gravity;
                az += back.z * breezeBack + side.z * breezeSide;
                double h2 = h * h;
                double nxPos = sim.cur[k] + (sim.cur[k] - sim.prev[k]) * keep + ax * h2;
                double nyPos = sim.cur[k + 1] + (sim.cur[k + 1] - sim.prev[k + 1]) * keep + ay * h2;
                double nzPos = sim.cur[k + 2] + (sim.cur[k + 2] - sim.prev[k + 2]) * keep + az * h2;
                sim.prev[k] = sim.cur[k];
                sim.prev[k + 1] = sim.cur[k + 1];
                sim.prev[k + 2] = sim.cur[k + 2];
                sim.cur[k] = nxPos;
                sim.cur[k + 1] = nyPos;
                sim.cur[k + 2] = nzPos;
            }
        }
    }

    // La normal de la tela en cada punto (cruce de las diagonales de sus vecinos), unitaria
    private static void computeNormals(Sim sim, double[] normals) {
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                int l = idx(Math.max(i - 1, 0), j) * 3;
                int r = idx(Math.min(i + 1, COLS - 1), j) * 3;
                int u = idx(i, Math.max(j - 1, 0)) * 3;
                int d = idx(i, Math.min(j + 1, ROWS - 1)) * 3;
                double ax = sim.cur[r] - sim.cur[l];
                double ay = sim.cur[r + 1] - sim.cur[l + 1];
                double az = sim.cur[r + 2] - sim.cur[l + 2];
                double bx = sim.cur[d] - sim.cur[u];
                double by = sim.cur[d + 1] - sim.cur[u + 1];
                double bz = sim.cur[d + 2] - sim.cur[u + 2];
                double cx = ay * bz - az * by;
                double cy = az * bx - ax * bz;
                double cz = ax * by - ay * bx;
                double length = Math.sqrt(cx * cx + cy * cy + cz * cz);
                int k = idx(i, j) * 3;
                if (length < 1.0e-9) {
                    normals[k] = 0.0;
                    normals[k + 1] = 0.0;
                    normals[k + 2] = 1.0;
                } else {
                    normals[k] = cx / length;
                    normals[k + 1] = cy / length;
                    normals[k + 2] = cz / length;
                }
            }
        }
    }

    // Una pasada de restricciones de distancia: la tela no se estira ni se encoge (la fila de arriba está clavada)
    private static void constrain(Sim sim) {
        double diagonal = Math.sqrt(DX * DX + DY * DY);
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                if (i + 1 < COLS) {
                    pull(sim, idx(i, j), idx(i + 1, j), DX, 1.0);
                }
                if (j + 1 < ROWS) {
                    pull(sim, idx(i, j), idx(i, j + 1), DY, 1.0);
                }
                if (i + 1 < COLS && j + 1 < ROWS) {
                    pull(sim, idx(i, j), idx(i + 1, j + 1), diagonal, SHEAR_STIFFNESS);
                    pull(sim, idx(i + 1, j), idx(i, j + 1), diagonal, SHEAR_STIFFNESS);
                }
                // Dobleces: se resiste a plegarse del todo, poco (tela ligera)
                if (j + 2 < ROWS) {
                    pull(sim, idx(i, j), idx(i, j + 2), 2.0f * DY, BEND_STIFFNESS);
                }
                if (i + 2 < COLS) {
                    pull(sim, idx(i, j), idx(i + 2, j), 2.0f * DX, BEND_STIFFNESS);
                }
            }
        }
    }

    private static void pull(Sim sim, int a, int b, double rest, double stiffness) {
        int ka = a * 3;
        int kb = b * 3;
        double dx = sim.cur[kb] - sim.cur[ka];
        double dy = sim.cur[kb + 1] - sim.cur[ka + 1];
        double dz = sim.cur[kb + 2] - sim.cur[ka + 2];
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance < 1.0e-9) {
            return;
        }
        // Los puntos de la fila de arriba no se mueven
        double wa = a < COLS ? 0.0 : 1.0;
        double wb = b < COLS ? 0.0 : 1.0;
        double total = wa + wb;
        if (total == 0.0) {
            return;
        }
        double correction = (distance - rest) / distance * stiffness / total;
        sim.cur[ka] += dx * correction * wa;
        sim.cur[ka + 1] += dy * correction * wa;
        sim.cur[ka + 2] += dz * correction * wa;
        sim.cur[kb] -= dx * correction * wb;
        sim.cur[kb + 1] -= dy * correction * wb;
        sim.cur[kb + 2] -= dz * correction * wb;
    }

    // Choques: con el muro de la espalda y las piernas (en el espacio del torso), con el suelo y con el "techo" (la altura de los
    // hombros). Al chocar se anula también la velocidad contra la superficie (si no, la tela rebotaba y vibraba contra la espalda)
    private static void collide(Sim sim, Matrix4f toWorld, Matrix4f toLocal, Vec3 camera, double floorY, double ceilingY,
            Vector3f v) {
        Vector3f p = new Vector3f();
        for (int j = 1; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                int k = idx(i, j) * 3;
                toLocal.transformPosition((float) (sim.cur[k] - camera.x), (float) (sim.cur[k + 1] - camera.y),
                        (float) (sim.cur[k + 2] - camera.z), v);
                if (v.z < WALL_Z && Math.abs(v.x) < WALL_HALF_WIDTH && v.y > WALL_TOP && v.y < WALL_BOTTOM) {
                    v.z = WALL_Z;
                    toWorld.transformPosition(v);
                    sim.cur[k] = v.x + camera.x;
                    sim.cur[k + 1] = v.y + camera.y;
                    sim.cur[k + 2] = v.z + camera.z;
                    // El punto anterior, también contra el muro: velocidad en la dirección del muro = 0
                    toLocal.transformPosition((float) (sim.prev[k] - camera.x), (float) (sim.prev[k + 1] - camera.y),
                            (float) (sim.prev[k + 2] - camera.z), p);
                    if (p.z < WALL_Z) {
                        p.z = WALL_Z;
                        toWorld.transformPosition(p);
                        sim.prev[k] = p.x + camera.x;
                        sim.prev[k + 1] = p.y + camera.y;
                        sim.prev[k + 2] = p.z + camera.z;
                    }
                }
                if (sim.cur[k + 1] < floorY + 0.02) {
                    sim.cur[k + 1] = floorY + 0.02;
                    sim.prev[k + 1] = Math.max(sim.prev[k + 1], sim.cur[k + 1]);
                }
                if (sim.cur[k + 1] > ceilingY) {
                    sim.cur[k + 1] = ceilingY;
                    sim.prev[k + 1] = Math.min(sim.prev[k + 1], ceilingY);
                }
            }
        }
    }

    // Pinta la tela con la pose del torso. consumer: con la textura del manto
    static void draw(Object key, PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        Sim sim = SIMS.get(key);
        if (sim == null || !sim.valid) {
            return;
        }
        PoseStack.Pose last = pose.last();
        float[] normals = new float[POINTS * 3];
        localNormals(sim, normals);
        for (int j = 0; j < ROWS - 1; j++) {
            for (int i = 0; i < COLS - 1; i++) {
                // Cara de fuera (hacia atrás): mismo orden de vértices y mismas coordenadas de textura que el cubo original
                vertex(consumer, last, sim, normals, i, j, uOuter(i), vOf(j), light, overlay, 1.0f);
                vertex(consumer, last, sim, normals, i + 1, j, uOuter(i + 1), vOf(j), light, overlay, 1.0f);
                vertex(consumer, last, sim, normals, i + 1, j + 1, uOuter(i + 1), vOf(j + 1), light, overlay, 1.0f);
                vertex(consumer, last, sim, normals, i, j + 1, uOuter(i), vOf(j + 1), light, overlay, 1.0f);
                // Cara de dentro (hacia el cuerpo): al revés
                vertex(consumer, last, sim, normals, i + 1, j, uInner(i + 1), vOf(j), light, overlay, -1.0f);
                vertex(consumer, last, sim, normals, i, j, uInner(i), vOf(j), light, overlay, -1.0f);
                vertex(consumer, last, sim, normals, i, j + 1, uInner(i), vOf(j + 1), light, overlay, -1.0f);
                vertex(consumer, last, sim, normals, i + 1, j + 1, uInner(i + 1), vOf(j + 1), light, overlay, -1.0f);
            }
        }
    }

    // Textura 64x64: el faldón está en (0,18) con 17x14; la cara de fuera (la de atrás del cubo) en u 17..34, y va espejada en x
    // (el borde izquierdo del cubo, minX, es u = 34); la de dentro en u 0..17
    private static float uOuter(int i) {
        return (34.0f - 17.0f * i / (COLS - 1)) / 64.0f;
    }

    private static float uInner(int i) {
        return (17.0f * i / (COLS - 1)) / 64.0f;
    }

    private static float vOf(int j) {
        return (18.0f + 14.0f * j / (ROWS - 1)) / 64.0f;
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Sim sim, float[] normals, int i, int j, float u,
            float v, int light, int overlay, float facing) {
        int k = idx(i, j) * 3;
        consumer.addVertex(pose, sim.local[k], sim.local[k + 1], sim.local[k + 2]).setColor(-1).setUv(u, v).setOverlay(overlay)
                .setLight(light).setNormal(pose, normals[k] * facing, normals[k + 1] * facing, normals[k + 2] * facing);
    }

    // Normales suaves en el espacio del torso (apuntan hacia atrás, +z, en reposo)
    private static void localNormals(Sim sim, float[] normals) {
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                int l = idx(Math.max(i - 1, 0), j) * 3;
                int r = idx(Math.min(i + 1, COLS - 1), j) * 3;
                int u = idx(i, Math.max(j - 1, 0)) * 3;
                int d = idx(i, Math.min(j + 1, ROWS - 1)) * 3;
                float ax = sim.local[r] - sim.local[l];
                float ay = sim.local[r + 1] - sim.local[l + 1];
                float az = sim.local[r + 2] - sim.local[l + 2];
                float bx = sim.local[d] - sim.local[u];
                float by = sim.local[d + 1] - sim.local[u + 1];
                float bz = sim.local[d + 2] - sim.local[u + 2];
                float cx = ay * bz - az * by;
                float cy = az * bx - ax * bz;
                float cz = ax * by - ay * bx;
                float length = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                int k = idx(i, j) * 3;
                if (length < 1.0e-9f) {
                    normals[k] = 0.0f;
                    normals[k + 1] = 0.0f;
                    normals[k + 2] = 1.0f;
                } else {
                    normals[k] = cx / length;
                    normals[k + 1] = cy / length;
                    normals[k + 2] = cz / length;
                }
            }
        }
    }

    private static double sq(double value) {
        return value * value;
    }
}
