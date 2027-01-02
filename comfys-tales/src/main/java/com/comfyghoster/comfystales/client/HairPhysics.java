package com.comfyghoster.comfystales.client;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.comfyghoster.comfyscore.api.client.RenderedEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import com.comfyghoster.comfyscore.api.client.WorldWind;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

// EL PELO LARGO SE MUEVE: las melenas, coletas, trenzas y mechones que cuelgan son cuerdas con física, con la misma gravedad, el mismo
// aire y los mismos frenos que el manto del Elfo (MantleCloth), así que se mecen igual. Solo visual y solo en tu pantalla.
// - Cada cuerda está clavada en su sitio de la cabeza (con la pose real de este fotograma) y sus puntos se mueven en el MUNDO: por eso se
//   quedan atrás al correr, se levantan al caer y siguen de largo al girarse
// - La forma en reposo la da HairRenderer (el peinado, apoyado en el cuerpo): la cuerda tira hacia ella, mucho donde el pelo está sujeto
//   (la raíz, la goma) y casi nada en las puntas
// - Choca con la cabeza, con el torso (contando la ropa, la armadura y la capa) y con el suelo
// - En una pantalla (el creador, el inventario, el retrato del HUD) no hay mundo: se simula en el espacio de la pantalla, aparte
// Solo avanza una vez por fotograma: si el jugador se dibuja otra vez (sombras), se pinta donde ya estaba
public final class HairPhysics {
    // A partir de aquí (bloques) no se nota: la forma en reposo
    private static final double MAX_DISTANCE = 32.0;
    private static final double MAX_FRAME_DT = 0.1;
    // Sin dibujarse más de esto, se empieza de cero
    private static final double STALE = 0.5;
    private static final double TELEPORT_DISTANCE = 3.0;
    // Tope del empuje del aire: algo más que la gravedad, para que se levante al caer de alto sin salir disparado
    private static final double MAX_DRAG = MantleCloth.GRAVITY * 1.35;
    // El pelo roza consigo mismo: se calma antes que el manto (frena respecto a la cabeza, no respecto al aire: de eso se encarga DRAG)
    private static final double DAMPING = MantleCloth.DAMPING * 2.4;
    // Lo que se resiste a plegarse y con cuánta fuerza va cada mechón con los de al lado (si no, se abrían como las patas de una araña)
    private static final double BEND = 500.0;
    private static final double TOGETHER = 9.0;
    // Lo más que un punto puede ir por su cuenta respecto a la cabeza (bloques/s)
    private static final double MAX_SPEED = 9.0;
    // Con fotogramas pegadísimos no se avanza (se espera al siguiente), y la velocidad de la raíz va suavizada: un tirón de la pantalla
    // parecía que la cabeza iba a cien por hora y lanzaba el pelo por los aires
    private static final double MIN_FRAME_DT = 0.003;
    private static final double ROOT_TIME = 0.04;
    private static final double MAX_ROOT_SPEED = 60.0;
    private static final double MAX_STEP = 0.3;
    private static final double DRAG = 1.25;
    private static final int ITERATIONS = 4;
    static final int MAX = 16;

    // Las cuerdas de un jugador (en el mundo, o en una pantalla de un tamaño)
    private static final int GROUPS = 5;

    private static int group(HairStyles.Lock lock) {
        return Math.abs(lock.facing()) == 90.0f ? (lock.facing() < 0.0f ? 3 : 4) : lock.rest() == HairStyles.Rest.BACK ? 0 : lock.x() < 0.0f ? 1 : 2;
    }

    private static final class Sim {
        final Map<HairStyles.Lock, Strand> strands = new IdentityHashMap<>();
        long frame = -1L;
        long nanos;
        // La velocidad media de cada grupo de mechones (espalda, delante a cada lado...) en el fotograma anterior, y la suma de este
        final double[][] mean = new double[GROUPS][(MAX + 1) * 3];
        final double[][] sum = new double[GROUPS][(MAX + 1) * 3];
        final int[][] members = new int[GROUPS][MAX + 1];

        void nextFrame() {
            for (int g = 0; g < GROUPS; g++) {
                for (int i = 0; i <= MAX; i++) {
                    for (int c = 0; c < 3; c++) {
                        mean[g][i * 3 + c] = members[g][i] == 0 ? Double.NaN : sum[g][i * 3 + c] / members[g][i];
                        sum[g][i * 3 + c] = 0.0;
                    }
                    members[g][i] = 0;
                }
            }
        }
    }

    private static final class Strand {
        // En el mundo (bloques): dónde están los puntos y a qué velocidad van
        final double[] pos = new double[(MAX + 1) * 3];
        final double[] vel = new double[(MAX + 1) * 3];
        final double[] root = new double[3];
        // Lo último calculado, en el espacio del modelo (píxeles): lo que se pinta
        final float[] model = new float[(MAX + 1) * 3];
        int count = -1;
        long nanos;
    }

    private static final Map<AbstractClientPlayer, Map<Integer, Sim>> SIMS = new WeakHashMap<>();
    private static long frame;

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        frame++;
    }

    private final Sim sim;
    private final boolean advance;
    private final double dt;
    private final long nanos;
    // Del modelo (píxeles) al mundo (bloques, respecto a "origin") y al revés
    private final Matrix4f toWorld;
    private final Matrix4f toModel;
    private final Vec3 origin;
    private final double floor;
    private final boolean water;
    // Lo que se mueve el aire (las pantallas: el muñeco no anda de verdad)
    private final Vector3f air = new Vector3f();

    private HairPhysics(Sim sim, boolean advance, double dt, long nanos, Matrix4f toWorld, Vec3 origin, double floor, boolean water) {
        this.sim = sim;
        this.advance = advance;
        this.dt = dt;
        this.nanos = nanos;
        this.toWorld = toWorld;
        this.toModel = new Matrix4f(toWorld).invert();
        this.origin = origin;
        this.floor = floor;
        this.water = water;
    }

    // "pose": la del modelo entero, tal como llega a una capa. null: sin física (lejos o fotograma raro)
    static HairPhysics of(AbstractClientPlayer player, PoseStack pose, float partialTicks, float wind, float lift) {
        Matrix4f m = new Matrix4f(pose.last().pose());
        float scale = m.getColumn(0, new Vector3f()).length();
        if (!(scale > 1.0e-3f) || !Float.isFinite(scale)) {
            return null;
        }
        boolean screen = scale > 4.0f;
        boolean shadows = !screen && RenderedEntity.inShadows();
        Vec3 origin = Vec3.ZERO;
        double floor = Double.NEGATIVE_INFINITY;
        if (screen) {
            // Solo cuenta hacia dónde está girado el muñeco; en una pantalla "abajo" es +Y
            m.setTranslation(0.0f, 0.0f, 0.0f);
            // Cada eje de la pantalla, con su escala: el muñeco de Comfy's HUD se dibuja con la PROFUNDIDAD ESTIRADA (para que la armadura no se pelee con
            // la piel), y con una sola escala el espacio quedaba deformado: el pelo medía más de fondo que de ancho, no cabía en su largo y saltaba
            // de un lado a otro sin parar
            float wide = m.getRow(0, new Vector4f()).length();
            float tall = m.getRow(1, new Vector4f()).length();
            float deep = m.getRow(2, new Vector4f()).length();
            if (!(wide > 1.0e-3f) || !(tall > 1.0e-3f) || !(deep > 1.0e-3f)) {
                return null;
            }
            scale = wide;
            m = new Matrix4f().scaling(0.9375f / wide, -0.9375f / tall, 0.9375f / deep).mul(m);
        } else if (!shadows) {
            origin = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Vec3 feet = player.getPosition(partialTicks);
            if (feet.distanceToSqr(origin) > MAX_DISTANCE * MAX_DISTANCE) {
                return null;
            }
            // Los pies del modelo tienen que caer donde está el jugador; si no, es otro tipo de pase (las sombras de un shader)
            Vector3f at = m.transformPosition(new Vector3f(0.0f, 1.501f, 0.0f));
            if (feet.distanceToSqr(at.x + origin.x, at.y + origin.y, at.z + origin.z) > 9.0) {
                return null;
            }
            if (player.onGround()) {
                floor = feet.y + 0.03;
            }
        }
        m.scale(1.0f / 16.0f);
        // (cada tamaño de muñeco, el suyo: el retrato y el inventario pueden verse a la vez)
        int key = screen ? 1 + Math.round((float) (Math.log(scale) * 6.0)) : 0;
        Sim sim = SIMS.computeIfAbsent(player, p -> new java.util.HashMap<>()).computeIfAbsent(key, k -> new Sim());
        // (en el mundo, el reloj del viento, que se para con la pausa: si no, el pelo seguía ondeando con todo lo demás quieto. Los muñecos de las
        // pantallas, el de siempre: algunas pausan el juego)
        long now = screen ? System.nanoTime() : WorldWind.nanos();
        // (en la pasada de las sombras la pose no va respecto a la cámara: no se avanza, se pinta la forma del último fotograma)
        boolean advance = !shadows && sim.frame != frame;
        double dt = advance ? Mth.clamp((now - sim.nanos) / 1.0e9, 0.0, MAX_FRAME_DT) : 0.0;
        if (advance) {
            sim.frame = frame;
            advance = dt >= MIN_FRAME_DT;
        }
        if (advance) {
            sim.nanos = now;
            sim.nextFrame();
        }
        HairPhysics physics = new HairPhysics(sim, advance, dt, now, m, origin, floor, player.isInWater());
        if (screen) {
            // (en pausa no corre el aire: si se pausaba corriendo o cayendo, el muñeco se quedaba con ese viento para siempre)
            if (!Minecraft.getInstance().isPaused()) {
                m.transformDirection(physics.air.set(0.0f, -lift * 9.0f, wind * 7.0f)).mul(16.0f / 0.9375f);
            }
        } else if (!shadows) {
            // EL VIENTO DEL MUNDO (Comfy's Atmosphere), a la altura de la cabeza
            Vec3 eye = player.getEyePosition(partialTicks);
            WorldWind.at(eye.x, eye.y, eye.z, physics.air);
        }
        return physics;
    }

    // Avanza una cuerda. "points": al entrar, su forma en reposo (píxeles, espacio del modelo); al salir, dónde está
    void move(HairStyles.Lock lock, Vector3f[] points, int count, float radius, HairRenderer.Body body) {
        Strand s = sim.strands.computeIfAbsent(lock, l -> new Strand());
        if (!advance) {
            if (s.count == count && nanos - s.nanos < STALE * 1.0e9) {
                for (int i = 1; i <= count; i++) {
                    points[i].set(s.model[i * 3], s.model[i * 3 + 1], s.model[i * 3 + 2]);
                }
            }
            return;
        }
        Vector3f v = new Vector3f();
        double[] rest = new double[(count + 1) * 3];
        for (int i = 0; i <= count; i++) {
            toWorld.transformPosition(points[i], v);
            rest[i * 3] = v.x + origin.x;
            rest[i * 3 + 1] = v.y + origin.y;
            rest[i * 3 + 2] = v.z + origin.z;
        }
        double[] pos = s.pos;
        double[] vel = s.vel;
        double jump = distance(pos, 0, rest, 0);
        if (s.count != count || nanos - s.nanos > STALE * 1.0e9 || !(jump < TELEPORT_DISTANCE)) {
            System.arraycopy(rest, 0, pos, 0, rest.length);
            java.util.Arrays.fill(vel, 0.0);
            java.util.Arrays.fill(s.root, 0.0);
            s.count = count;
        }
        s.nanos = nanos;
        // Un salto en un solo fotograma (una corrección del servidor, un cambio brusco de pose) no es una carrera: el mechón se lleva entero
        if (Math.sqrt(square(rest[0] - pos[0] - s.root[0] * dt) + square(rest[1] - pos[1] - s.root[1] * dt)
                + square(rest[2] - pos[2] - s.root[2] * dt)) > MAX_STEP + 12.0 * dt) {
            for (int c = 0; c < 3; c++) {
                double shift = rest[c] - pos[c] - s.root[c] * dt;
                for (int i = 0; i <= count; i++) {
                    pos[i * 3 + c] += shift;
                }
            }
        }
        double[] from = { pos[0], pos[1], pos[2] };
        double[] old = new double[rest.length];
        double length = distance(rest, 0, rest, 3);
        double gravity = water ? MantleCloth.GRAVITY * MantleCloth.WATER_GRAVITY_FACTOR : MantleCloth.GRAVITY;
        double drag = water ? DRAG * 2.5 : DRAG;
        double time = nanos / 1.0e9;
        double phase = lock.x() * 0.9 + lock.z();
        // (con viento de verdad, cada mechón ondea a su ritmo: más deprisa cuanto más sopla)
        double blow = air.length();
        double wave = 1.0 + 0.4 * Math.sin(time * (2.0 + blow * 0.35) + phase) + 0.2 * Math.sin(time * 5.3 + phase * 1.7);
        double airX = air.x * wave;
        double airY = air.y + blow * 0.18 * Math.sin(time * (2.6 + blow * 0.3) + phase * 1.3);
        double airZ = air.z * wave;
        int steps = dt > 1.0e-5 ? Math.max(1, (int) Math.ceil(dt / MantleCloth.SUBSTEP)) : 0;
        double h = steps == 0 ? 0.0 : dt / steps;
        double keep = Math.exp(-DAMPING * h);
        // Contra qué se apoya cada punto (0: nada)
        double[] wall = new double[old.length];
        int group = group(lock);
        double[] mean = sim.mean[group];
        double together = 1.0 - Math.exp(-TOGETHER * h);
        double[] root = s.root;
        for (int c = 0; c < 3 && steps > 0; c++) {
            root[c] += (Mth.clamp((rest[c] - from[c]) / dt, -MAX_ROOT_SPEED, MAX_ROOT_SPEED) - root[c]) * (1.0 - Math.exp(-dt / ROOT_TIME));
        }
        for (int step = 1; step <= steps; step++) {
            java.util.Arrays.fill(wall, 0.0);
            System.arraycopy(pos, 0, old, 0, old.length);
            for (int c = 0; c < 3; c++) {
                pos[c] = from[c] + (rest[c] - from[c]) * step / steps;
            }
            for (int i = 1; i <= count; i++) {
                int k = i * 3;
                double lower = (double) i / count;
                double ax = -drag * (vel[k] - airX) + Math.sin(time * 0.8 + phase + i * 0.5) * MantleCloth.BREEZE_SIDE * lower;
                double ay = -drag * (vel[k + 1] - airY);
                double az = -drag * (vel[k + 2] - airZ) + Math.sin(time * 1.1 + phase + i * 0.35) * MantleCloth.BREEZE_BACK * lower;
                double push = Math.sqrt(ax * ax + ay * ay + az * az);
                double cap = push > MAX_DRAG ? MAX_DRAG / push : 1.0;
                vel[k] = root[0] + (vel[k] + ax * cap * h - root[0]) * keep;
                vel[k + 1] = root[1] + (vel[k + 1] + (ay * cap - gravity) * h - root[1]) * keep;
                vel[k + 2] = root[2] + (vel[k + 2] + az * cap * h - root[2]) * keep;
                for (int c = 0; c < 3; c++) {
                    if (!Double.isNaN(mean[k + c])) {
                        vel[k + c] += (mean[k + c] - vel[k + c]) * together;
                    }
                }
                pos[k] += vel[k] * h;
                pos[k + 1] += vel[k + 1] * h;
                pos[k + 2] += vel[k + 2] * h;
            }
            // El peinado: cada tramo tira hacia su dirección en reposo
            float hold = lock.hold();
            for (int i = 0; i < count; i++) {
                double stiffness = (110.0 + 5200.0 * hold * hold) * h * h;
                double f = stiffness / (1.0 + stiffness);
                for (int c = 0; c < 3; c++) {
                    int b = i * 3 + 3 + c;
                    pos[b] += (pos[b - 3] + rest[b] - rest[b - 3] - pos[b]) * f;
                }
                hold *= lock.keep();
            }
            // Que no haga picos: cada tramo tiende a seguir al anterior, con la curva que tiene en reposo
            double bend = BEND * h * h / (1.0 + BEND * h * h);
            for (int i = 2; i <= count; i++) {
                for (int c = 0; c < 3; c++) {
                    int b = i * 3 + c;
                    double curve = rest[b] - 2.0 * rest[b - 3] + rest[b - 6];
                    pos[b] += (2.0 * pos[b - 3] - pos[b - 6] + curve - pos[b]) * bend;
                }
            }
            for (int it = 0; it < ITERATIONS; it++) {
                for (int i = 0; i < count; i++) {
                    stretch(pos, i, length, i == 0 ? 0.0 : 0.5);
                }
                if (it == ITERATIONS - 2) {
                    collide(lock, pos, old, wall, count, radius, body, v);
                }
            }
            for (int i = 0; i < count; i++) {
                stretch(pos, i, length, 0.0);
            }
            collide(lock, pos, old, wall, count, radius, body, v);
            for (int k = 3; k < old.length; k += 3) {
                double x = (pos[k] - old[k]) / h;
                double y = (pos[k + 1] - old[k + 1]) / h;
                double z = (pos[k + 2] - old[k + 2]) / h;
                double normal = Math.sqrt(wall[k] * wall[k] + wall[k + 1] * wall[k + 1] + wall[k + 2] * wall[k + 2]);
                if (normal > 1.0e-9) {
                    // Apoyado en el cuerpo: ni lo empuja hacia dentro ni sale rebotado, y roza un poco
                    double into = Math.min(0.0, (x * wall[k] + y * wall[k + 1] + z * wall[k + 2]) / normal);
                    double rub = Math.exp(-4.0 * h);
                    x = (x - into * wall[k] / normal) * rub + root[0] * (1.0 - rub);
                    y = (y - into * wall[k + 1] / normal) * rub + root[1] * (1.0 - rub);
                    z = (z - into * wall[k + 2] / normal) * rub + root[2] * (1.0 - rub);
                }
                double dx = x - root[0];
                double dy = y - root[1];
                double dz = z - root[2];
                double speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double cap = speed > MAX_SPEED ? MAX_SPEED / speed : 1.0;
                vel[k] = root[0] + dx * cap;
                vel[k + 1] = root[1] + dy * cap;
                vel[k + 2] = root[2] + dz * cap;
            }
        }
        // Que se vea siempre unido a la cabeza, aunque este fotograma no haya avanzado
        for (int i = 0; i <= count; i++) {
            int k = i * 3;
            if (!Double.isFinite(pos[k]) || !Double.isFinite(pos[k + 1]) || !Double.isFinite(pos[k + 2])) {
                s.count = -1;
                return;
            }
        }
        System.arraycopy(rest, 0, pos, 0, 3);
        for (int i = 1; i <= count; i++) {
            sim.members[group][i]++;
            for (int c = 0; c < 3; c++) {
                sim.sum[group][i * 3 + c] += vel[i * 3 + c];
            }
        }
        for (int i = 1; i <= count; i++) {
            int k = i * 3;
            toModel.transformPosition(v.set((float) (pos[k] - origin.x), (float) (pos[k + 1] - origin.y), (float) (pos[k + 2] - origin.z)));
            points[i].set(v);
            s.model[k] = v.x;
            s.model[k + 1] = v.y;
            s.model[k + 2] = v.z;
        }
    }

    private static double square(double v) {
        return v * v;
    }

    private static double distance(double[] a, int i, double[] b, int j) {
        double x = a[i] - b[j];
        double y = a[i + 1] - b[j + 1];
        double z = a[i + 2] - b[j + 2];
        return Math.sqrt(x * x + y * y + z * z);
    }

    // El tramo i, de su largo. "share": cuánto se corrige en el punto de arriba (el resto, en el de abajo)
    private static void stretch(double[] pos, int i, double length, double share) {
        int a = i * 3;
        int b = a + 3;
        double d = distance(pos, a, pos, b);
        if (d < 1.0e-9) {
            return;
        }
        double f = (d - length) / d;
        for (int c = 0; c < 3; c++) {
            double move = (pos[b + c] - pos[a + c]) * f;
            pos[a + c] += move * share;
            pos[b + c] -= move * (1.0 - share);
        }
    }

    private void collide(HairStyles.Lock lock, double[] pos, double[] old, double[] wall, int count, float radius, HairRenderer.Body body, Vector3f v) {
        for (int i = 1; i <= count; i++) {
            int k = i * 3;
            if (pos[k + 1] < floor) {
                pos[k + 1] = floor;
            }
            toModel.transformPosition(v.set((float) (pos[k] - origin.x), (float) (pos[k + 1] - origin.y), (float) (pos[k + 2] - origin.z)));
            if (body.push(lock, v, radius)) {
                toWorld.transformPosition(v);
                double x = v.x + origin.x - pos[k];
                double y = v.y + origin.y - pos[k + 1];
                double z = v.z + origin.z - pos[k + 2];
                pos[k] += x;
                pos[k + 1] += y;
                pos[k + 2] += z;
                // (el empujón no cuenta como velocidad: si no, saldría disparado)
                old[k] += x;
                old[k + 1] += y;
                old[k + 2] += z;
                wall[k] += x;
                wall[k + 1] += y;
                wall[k + 2] += z;
            }
        }
    }
}
