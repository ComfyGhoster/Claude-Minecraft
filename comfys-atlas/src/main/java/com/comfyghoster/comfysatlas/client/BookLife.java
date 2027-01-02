package com.comfyghoster.comfysatlas.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysatlas.client.screen.AtlasArt;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LO VIVO DEL LIBRO: las hojas y las flores de la enredadera, los zarcillos que cuelgan y la cinta. Cada hoja es un muelle clavado en la tapa cuya punta
// se mueve en el MUNDO, como el pelo de Comfy's Tales: se queda atrás al girarte, tiembla al andar y al abrir el libro, y la empuja el viento de Comfy's
// Atmosphere (sin él, una brisa muy suave). Los zarcillos y la cinta son cuerdas que cuelgan. Solo visual; cada jugador que se ve tiene las suyas.
// Solo avanza una vez por fotograma: si el libro se dibuja otra vez (sombras), se pinta donde ya estaba
public final class BookLife {
    private static final double MAX_DISTANCE = 32.0;
    // Sin dibujarse más de esto (segundos), o si se ha ido más lejos que esto de golpe (bloques), se empieza de cero
    private static final double STALE = 0.5;
    private static final double JUMP = 3.0;
    private static final double STEP = 1.0 / 120.0;
    // La fuerza del tallo de cada hoja, lo que la frena y lo que la empuja el aire
    private static final double STIFF = 150.0;
    private static final double DAMP = 7.5;
    private static final double DRAG = 1.7;
    private static final double GRAVITY = 9.0;

    // Una hoja en reposo: en qué mitad está, de dónde nace, hacia dónde apunta (con su largo) y hacia dónde mira su cara. kind = cuál de la piel (-1 = flor)
    private record Leaf(int side, Vector3f base, Vector3f tip, Vector3f face, int kind, float phase) {
    }

    // Una cuerda que cuelga: side 0 = del lomo (la cinta)
    private record Rope(int side, Vector3f anchor, int nodes, float length) {
    }

    private static final List<Leaf> LEAVES = new ArrayList<>();
    private static final List<Rope> ROPES = new ArrayList<>();
    private static final int ROPE_POINTS;

    static {
        Random random = new Random(77);
        for (int side = -1; side <= 1; side += 2) {
            // La mata: en la punta de arriba de la tapa izquierda y en la de abajo de la derecha (las mismas que en la pantalla grande)
            float end = side;
            float cx = side * 1.03f;
            float cz = end * 0.53f;
            for (int i = 0; i < 17; i++) {
                float a = (i + random.nextFloat() * 0.7f) / 17.0f * Mth.TWO_PI;
                float ring = i % 3;
                float up = 0.25f + ring * 0.42f + random.nextFloat() * 0.25f;
                float len = 0.25f - ring * 0.035f + random.nextFloat() * 0.05f;
                leaf(random, side, cx + Mth.cos(a) * 0.025f, BookModel.COVER + 0.02f + ring * 0.012f, cz + Mth.sin(a) * 0.025f, a, up, len,
                        ring == 0 ? 2 + 2 * random.nextInt(2) : random.nextInt(14) == 0 ? 5 : random.nextInt(2) * 3);
            }
            for (int i = 0; i < 3; i++) {
                float a = 0.8f + i * 2.1f;
                bloom(random, side, cx + Mth.cos(a) * 0.07f, BookModel.COVER + 0.03f, cz + Mth.sin(a) * 0.07f, a, 0.13f);
            }
            // Las hojas de las dos ramas
            for (int branch = 0; branch < 2; branch++) {
                List<float[]> path = path(side, branch);
                for (int i = 2; i + 1 < path.size(); i++) {
                    float[] p = path.get(i);
                    float[] q = path.get(i + 1);
                    float t = i / (float) path.size();
                    float along = (float) Mth.atan2(q[1] - p[1], q[0] - p[0]);
                    float turn = (i % 2 == 0 ? 1.0f : -1.0f) * (0.75f + random.nextFloat() * 0.5f);
                    if (i % 5 == 4) {
                        bloom(random, side, p[0], BookModel.COVER + 0.02f, p[1], along + turn, 0.085f);
                    } else {
                        leaf(random, side, p[0], BookModel.COVER + 0.015f, p[1], along + turn, 0.45f + random.nextFloat() * 0.35f, 0.17f - t * 0.06f,
                                random.nextInt(9) == 0 ? 5 : random.nextInt(5));
                    }
                }
            }
            ROPES.add(new Rope(side, new Vector3f(side * 1.1f, 0.03f, end * 0.42f), 6, 0.075f));
            ROPES.add(new Rope(side, new Vector3f(side * 0.9f, 0.03f, end * 0.61f), 5, 0.07f));
        }
        ROPES.add(new Rope(0, new Vector3f(0.03f, 0.03f, 0.6f), 8, 0.065f));
        ROPE_POINTS = ROPES.stream().mapToInt(Rope::nodes).sum();
    }

    private BookLife() {
    }

    private static void leaf(Random random, int side, float x, float y, float z, float angle, float up, float len, int kind) {
        float flat = Mth.cos(up) * len;
        Vector3f dir = new Vector3f(Mth.cos(angle) * flat, Mth.sin(up) * len, Mth.sin(angle) * flat);
        // (la cara mira hacia arriba y un poco hacia atrás, ladeada a su aire)
        Vector3f face = new Vector3f(-Mth.cos(angle) * Mth.sin(up), Mth.cos(up), -Mth.sin(angle) * Mth.sin(up)).add((random.nextFloat() - 0.5f) * 0.7f, 0,
                (random.nextFloat() - 0.5f) * 0.7f).normalize();
        LEAVES.add(new Leaf(side, new Vector3f(x, y, z), dir, face, kind, random.nextFloat() * 6.28f));
    }

    private static void bloom(Random random, int side, float x, float y, float z, float angle, float size) {
        LEAVES.add(new Leaf(side, new Vector3f(x, y, z), new Vector3f(Mth.cos(angle) * size * 0.5f, size * 0.9f, Mth.sin(angle) * size * 0.5f),
                new Vector3f(Mth.cos(angle) * size, 0, Mth.sin(angle) * size), -1, random.nextFloat() * 6.28f));
    }

    // Por dónde va el tallo de cada rama (x, z), por el margen de la tapa: branch 0 = a lo largo del borde largo, 1 = hacia el otro extremo
    private static List<float[]> path(int side, int branch) {
        List<float[]> points = new ArrayList<>();
        int count = branch == 0 ? 11 : 9;
        for (int i = 0; i <= count; i++) {
            float sway = Mth.sin(i * 1.3f + branch) * 0.014f;
            points.add(branch == 0 ? new float[] { side * (1.03f - i * 0.065f), side * (0.545f + sway) }
                    : new float[] { side * (1.045f + sway), side * (0.53f - i * 0.07f) });
        }
        return points;
    }

    // Los tallos: palitos pegados a la tapa (no se mueven)
    static void stems(BookMesh mesh, int side) {
        for (int branch = 0; branch < 2; branch++) {
            List<float[]> path = path(side, branch);
            for (int i = 0; i + 1 < path.size(); i++) {
                float[] a = path.get(i);
                float[] b = path.get(i + 1);
                float w = 0.009f;
                float y = BookModel.COVER;
                mesh.box(Math.min(a[0], b[0]) - w, y, Math.min(a[1], b[1]) - w, Math.max(a[0], b[0]) + w, y + 0.018f, Math.max(a[1], b[1]) + w, AtlasArt.SKIN_BARK, 3, 4, 1);
            }
        }
    }

    // ---- El movimiento

    private static final class Life {
        final double[] tip = new double[LEAVES.size() * 3];
        final double[] vel = new double[LEAVES.size() * 3];
        final double[] rope = new double[ROPE_POINTS * 3];
        final double[] before = new double[ROPE_POINTS * 3];
        // Dónde estaba en reposo cada punta en el fotograma anterior (para saber a qué velocidad se mueve el libro)
        final double[] rest = new double[LEAVES.size() * 3];
        final double[] held = new double[ROPES.size() * 3];
        // (para las pruebas: el último viento)
        final Vector3f air = new Vector3f();
        long nanos;
        long frame = -1L;
        boolean started;
    }

    // (aparte el que se ve en las manos planas de Minecraft: en ese mismo fotograma, el cuerpo entero se dibuja para su sombra, en otro sitio)
    private static final Map<AbstractClientPlayer, Life[]> LIVES = new WeakHashMap<>();
    private static long frame;

    static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        frame++;
    }

    private static MethodHandle wind;
    private static MethodHandle shadows;
    private static boolean looked;

    // ¿Se están dibujando las sombras de Comfy's Atmosphere? Ahí el personaje está medido desde otro origen: si la física contara ese dibujo, creería que
    // el libro va y viene a toda velocidad
    private static boolean inShadows() {
        if (!looked) {
            look();
        }
        if (shadows != null) {
            try {
                return (boolean) shadows.invokeExact();
            } catch (Throwable e) {
                shadows = null;
            }
        }
        return false;
    }

    private static void look() {
        looked = true;
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        try {
            wind = lookup.findStatic(Class.forName("com.comfyghoster.comfysatmosphere.wind.WindField"), "at",
                    MethodType.methodType(void.class, double.class, double.class, double.class, Vector3f.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            wind = null;
        }
        try {
            shadows = lookup.findStatic(Class.forName("com.comfyghoster.comfysatmosphere.shadow.EntityShadows"), "isRendering",
                    MethodType.methodType(boolean.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            shadows = null;
        }
    }

    // Una ráfaga que recorre el libro en la dirección del viento: cada punto la nota un poco después que el anterior (phase = su pequeña diferencia)
    private static double gust(double seconds, double x, double z, Vector3f air, double phase) {
        double speed = Math.hypot(air.x, air.z);
        double along = speed < 0.01 ? 0.0 : (x * air.x + z * air.z) / speed;
        return 1.0 + 0.38 * Math.sin(seconds * 2.3 - along * 5.0) + 0.17 * Math.sin(seconds * 5.1 - along * 9.0 + phase * 0.25);
    }

    // El viento de Comfy's Atmosphere en ese punto (bloques por segundo); sin ese mod, una brisa que va y viene
    private static Vector3f windAt(Vec3 at, double seconds) {
        Vector3f out = new Vector3f();
        if (!looked) {
            look();
        }
        if (wind != null) {
            try {
                wind.invokeExact(at.x, at.y, at.z, out);
                return out;
            } catch (Throwable e) {
                wind = null;
            }
        }
        return out.set((float) Math.sin(seconds * 0.7) * 0.8f, 0, (float) Math.cos(seconds * 0.53) * 0.6f);
    }

    static void render(Matrix4f left, Matrix4f right, Matrix4f spine, MultiBufferSource buffers, int light, @Nullable AbstractClientPlayer holder, boolean hands) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        float scale = (float) Math.sqrt(spine.m00() * spine.m00() + spine.m01() * spine.m01() + spine.m02() * spine.m02());
        Vector3f center = spine.transformPosition(0, 0, 0, new Vector3f());
        // (muy lejos, o en una pantalla, donde todo mide decenas de píxeles: quietas)
        boolean alive = holder != null && scale < 2.0f && center.length() < MAX_DISTANCE;
        Life life = alive ? LIVES.computeIfAbsent(holder, h -> new Life[] { new Life(), new Life() })[hands ? 1 : 0] : new Life();
        advance(life, left, right, spine, cam, scale, alive, new Vec3(center.x + cam.x, center.y + cam.y, center.z + cam.z));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(BookSkin.SKIN));
        Vector3f base = new Vector3f();
        Vector3f face = new Vector3f();
        Vector3f dir = new Vector3f();
        for (int i = 0; i < LEAVES.size(); i++) {
            Leaf leaf = LEAVES.get(i);
            Matrix4f m = leaf.side < 0 ? left : right;
            m.transformPosition(leaf.base, base);
            m.transformDirection(leaf.face, face);
            // (en reposo, más lo que se dobla: así sale bien aunque este dibujo no sea el que la mueve)
            m.transformDirection(leaf.tip, dir);
            dir.add((float) (life.tip[i * 3] - life.rest[i * 3]), (float) (life.tip[i * 3 + 1] - life.rest[i * 3 + 1]), (float) (life.tip[i * 3 + 2] - life.rest[i * 3 + 2]));
            if (leaf.kind < 0) {
                flower(vc, light, base, dir, face);
            } else {
                blade(vc, light, base, dir, face.normalize(), leaf.kind, 0.3f);
            }
        }
        int at = 0;
        for (int i = 0; i < ROPES.size(); i++) {
            Rope rope = ROPES.get(i);
            (rope.side < 0 ? left : rope.side > 0 ? right : spine).transformPosition(rope.anchor, base);
            rope(vc, light, life, at, i, rope, base, scale, spine);
            at += rope.nodes;
        }
    }

    private static void advance(Life life, Matrix4f left, Matrix4f right, Matrix4f spine, Vec3 cam, float scale, boolean alive, Vec3 where) {
        long now = System.nanoTime();
        double dt = (now - life.nanos) / 1.0e9;
        boolean paused = Minecraft.getInstance().isPaused();
        if (life.started && (life.frame == frame || dt < 0.002 || paused || inShadows())) {
            if (paused) {
                life.nanos = now;
            }
            return;
        }
        int n = LEAVES.size();
        double[] rest = new double[n * 3];
        double[] root = new double[n * 3];
        Vector3f p = new Vector3f();
        for (int i = 0; i < n; i++) {
            Leaf leaf = LEAVES.get(i);
            Matrix4f m = leaf.side < 0 ? left : right;
            store(root, i, m.transformPosition(leaf.base, p), cam);
            store(rest, i, m.transformPosition(leaf.base.x + leaf.tip.x, leaf.base.y + leaf.tip.y, leaf.base.z + leaf.tip.z, p), cam);
        }
        double[] held = new double[ROPES.size() * 3];
        for (int i = 0; i < ROPES.size(); i++) {
            Rope rope = ROPES.get(i);
            store(held, i, (rope.side < 0 ? left : rope.side > 0 ? right : spine).transformPosition(rope.anchor, p), cam);
        }
        boolean restart = !life.started || dt > STALE || Math.abs(rest[0] - life.rest[0]) + Math.abs(rest[1] - life.rest[1]) + Math.abs(rest[2] - life.rest[2]) > JUMP;
        life.nanos = now;
        life.frame = frame;
        if (restart) {
            // (si lo primero que se dibuja es su sombra, se empieza de verdad en el siguiente)
            life.started = !alive || !inShadows();
            System.arraycopy(rest, 0, life.tip, 0, rest.length);
            java.util.Arrays.fill(life.vel, 0.0);
            int at = 0;
            for (int i = 0; i < ROPES.size(); i++) {
                for (int k = 0; k < ROPES.get(i).nodes; k++, at++) {
                    life.rope[at * 3] = held[i * 3];
                    life.rope[at * 3 + 1] = held[i * 3 + 1] - k * ROPES.get(i).length * scale;
                    life.rope[at * 3 + 2] = held[i * 3 + 2];
                }
            }
            System.arraycopy(life.rope, 0, life.before, 0, life.rope.length);
        } else if (alive) {
            double seconds = now / 1.0e9 % 10000.0;
            Vector3f air = windAt(where, seconds);
            life.air.set(air);
            dt = Math.min(dt, 0.1);
            int steps = Math.max(1, (int) Math.ceil(dt / STEP));
            double h = dt / steps;
            for (int s = 1; s <= steps; s++) {
                double k = s / (double) steps;
                leaves(life, rest, root, air, seconds, h, k, dt, scale);
                ropes(life, held, air, seconds, h, k, scale);
            }
        }
        System.arraycopy(rest, 0, life.rest, 0, rest.length);
        System.arraycopy(held, 0, life.held, 0, held.length);
    }

    private static void store(double[] to, int i, Vector3f p, Vec3 cam) {
        to[i * 3] = p.x + cam.x;
        to[i * 3 + 1] = p.y + cam.y;
        to[i * 3 + 2] = p.z + cam.z;
    }

    private static void leaves(Life life, double[] rest, double[] root, Vector3f air, double seconds, double h, double k, double dt, float scale) {
        for (int i = 0; i < LEAVES.size(); i++) {
            Leaf leaf = LEAVES.get(i);
            double gust = gust(seconds, rest[i * 3], rest[i * 3 + 2], air, leaf.phase);
            // (y un temblor pequeño hacia arriba y abajo, más vivo cuanto más sopla)
            double flutter = Math.sin(seconds * 13.0 + leaf.phase) * 0.14 * Math.hypot(air.x, air.z);
            double far = 0.0;
            for (int c = 0; c < 3; c++) {
                int at = i * 3 + c;
                double target = Mth.lerp(k, life.rest[at], rest[at]);
                double speed = Mth.clamp((rest[at] - life.rest[at]) / dt, -14.0, 14.0);
                double wind = (c == 0 ? air.x : c == 1 ? air.y + flutter : air.z) * gust;
                life.vel[at] += (STIFF * (target - life.tip[at]) + DAMP * (speed - life.vel[at]) + DRAG * (wind - life.vel[at])) * h;
                life.tip[at] += life.vel[at] * h;
                far += (life.tip[at] - target) * (life.tip[at] - target);
            }
            // (como mucho se dobla tanto como mide)
            double limit = leaf.tip.length() * scale * 0.85;
            if (far > limit * limit) {
                double back = limit / Math.sqrt(far);
                for (int c = 0; c < 3; c++) {
                    int at = i * 3 + c;
                    double target = Mth.lerp(k, life.rest[at], rest[at]);
                    life.tip[at] = target + (life.tip[at] - target) * back;
                }
            }
        }
    }

    private static void ropes(Life life, double[] held, Vector3f air, double seconds, double h, double k, float scale) {
        int first = 0;
        for (int r = 0; r < ROPES.size(); r++) {
            Rope rope = ROPES.get(r);
            double gust = gust(seconds, held[r * 3], held[r * 3 + 2], air, r);
            for (int i = 1; i < rope.nodes; i++) {
                for (int c = 0; c < 3; c++) {
                    int at = (first + i) * 3 + c;
                    double speed = (life.rope[at] - life.before[at]) / h;
                    double wind = (c == 0 ? air.x : c == 1 ? air.y : air.z) * gust;
                    double push = 2.6 * (wind - speed) - (c == 1 ? GRAVITY : 0.0);
                    life.before[at] = life.rope[at];
                    life.rope[at] += Mth.clamp(speed + push * h, -12.0, 12.0) * h;
                }
            }
            double link = rope.length * scale;
            for (int pass = 0; pass < 5; pass++) {
                for (int c = 0; c < 3; c++) {
                    life.rope[first * 3 + c] = Mth.lerp(k, life.held[r * 3 + c], held[r * 3 + c]);
                }
                for (int i = 1; i < rope.nodes; i++) {
                    int a = (first + i - 1) * 3;
                    int b = (first + i) * 3;
                    double dx = life.rope[b] - life.rope[a];
                    double dy = life.rope[b + 1] - life.rope[a + 1];
                    double dz = life.rope[b + 2] - life.rope[a + 2];
                    double d = Math.max(1.0e-9, Math.sqrt(dx * dx + dy * dy + dz * dz));
                    double fix = (d - link) / d;
                    double share = i == 1 ? 0.0 : 0.5;
                    life.rope[a] += dx * fix * share;
                    life.rope[a + 1] += dy * fix * share;
                    life.rope[a + 2] += dz * fix * share;
                    life.rope[b] -= dx * fix * (1.0 - share);
                    life.rope[b + 1] -= dy * fix * (1.0 - share);
                    life.rope[b + 2] -= dz * fix * (1.0 - share);
                }
            }
            first += rope.nodes;
        }
    }

    // (para las pruebas) hacia dónde se inclinan de media las hojas, en milésimas de bloque, y el viento que notan
    public static String debug(AbstractClientPlayer player, boolean hands) {
        Life[] lives = LIVES.get(player);
        if (lives == null) {
            return "-";
        }
        Life life = lives[hands ? 1 : 0];
        double[] lean = new double[3];
        for (int i = 0; i < life.tip.length; i++) {
            lean[i % 3] += (life.tip[i] - life.rest[i]) * 1000.0 / LEAVES.size();
        }
        return String.format(java.util.Locale.ROOT, "inclinacion (%.1f %.1f %.1f) viento (%.1f %.1f %.1f)", lean[0], lean[1], lean[2], life.air.x, life.air.y, life.air.z);
    }

    // ---- El dibujo

    // Una hoja doblada por su nervio: dos mitades que forman una V suave
    private static void blade(VertexConsumer vc, int light, Vector3f base, Vector3f dir, Vector3f face, int kind, float wide) {
        float len = dir.length();
        if (len < 1.0e-6f) {
            return;
        }
        Vector3f side = new Vector3f(dir).cross(face).normalize(len * wide);
        Vector3f up = new Vector3f(side).cross(dir).normalize(len * 0.1f);
        float u0 = (AtlasArt.SKIN_LEAF[0] + kind * AtlasArt.SKIN_LEAF[2]) / (float) AtlasArt.SKIN;
        float u1 = u0 + (AtlasArt.SKIN_LEAF[2] - 0.5f) / AtlasArt.SKIN;
        float v0 = AtlasArt.SKIN_LEAF[1] / (float) AtlasArt.SKIN;
        float half = AtlasArt.SKIN_LEAF[3] * 0.5f / AtlasArt.SKIN;
        for (int s = -1; s <= 1; s += 2) {
            float ex = side.x * s + up.x;
            float ey = side.y * s + up.y;
            float ez = side.z * s + up.z;
            Vector3f normal = new Vector3f(dir).cross(ex, ey, ez).normalize(s);
            if (normal.dot(up) < 0) {
                normal.negate();
            }
            float v = s < 0 ? v0 : v0 + 2 * half;
            vertex(vc, light, base.x, base.y, base.z, u0, v0 + half, normal);
            vertex(vc, light, base.x + dir.x, base.y + dir.y, base.z + dir.z, u1, v0 + half, normal);
            vertex(vc, light, base.x + dir.x + ex, base.y + dir.y + ey, base.z + dir.z + ez, u1, v, normal);
            vertex(vc, light, base.x + ex, base.y + ey, base.z + ez, u0, v, normal);
        }
    }

    // Una flor: su cara mira hacia donde apunta el tallo. across = lo que mide
    private static void flower(VertexConsumer vc, int light, Vector3f base, Vector3f stem, Vector3f across) {
        float size = across.length() * 0.62f;
        Vector3f normal = new Vector3f(stem).normalize();
        Vector3f a = new Vector3f(across).cross(normal).normalize(size);
        Vector3f b = new Vector3f(normal).cross(a).normalize(size);
        float x = base.x + stem.x * 0.8f;
        float y = base.y + stem.y * 0.8f;
        float z = base.z + stem.z * 0.8f;
        int[] r = AtlasArt.SKIN_FLOWER;
        float u0 = r[0] / (float) AtlasArt.SKIN;
        float v0 = r[1] / (float) AtlasArt.SKIN;
        float u1 = (r[0] + r[2]) / (float) AtlasArt.SKIN;
        float v1 = (r[1] + r[3]) / (float) AtlasArt.SKIN;
        vertex(vc, light, x - a.x - b.x, y - a.y - b.y, z - a.z - b.z, u0, v0, normal);
        vertex(vc, light, x - a.x + b.x, y - a.y + b.y, z - a.z + b.z, u0, v1, normal);
        vertex(vc, light, x + a.x + b.x, y + a.y + b.y, z + a.z + b.z, u1, v1, normal);
        vertex(vc, light, x + a.x - b.x, y + a.y - b.y, z + a.z - b.z, u1, v0, normal);
    }

    private static void rope(VertexConsumer vc, int light, Life life, int first, int index, Rope rope, Vector3f anchor, float scale, Matrix4f spine) {
        boolean ribbon = rope.side == 0;
        Vector3f across = spine.transformDirection(1, 0, 0, new Vector3f()).normalize((ribbon ? 0.036f : 0.008f) * scale);
        Vector3f normal = spine.transformDirection(0, 1, 0, new Vector3f()).normalize();
        Vector3f p = new Vector3f();
        Vector3f q = new Vector3f();
        for (int i = 0; i + 1 < rope.nodes; i++) {
            node(life, first + i, index, anchor, p);
            node(life, first + i + 1, index, anchor, q);
            int[] r = ribbon ? AtlasArt.SKIN_RIBBON : AtlasArt.SKIN_BARK;
            float u0 = (ribbon ? r[0] : r[0] + 3.2f) / AtlasArt.SKIN;
            float u1 = (ribbon ? r[0] + r[2] : r[0] + 3.8f) / AtlasArt.SKIN;
            float v0 = ribbon ? (r[1] + r[3] * i / (rope.nodes - 1.0f)) / AtlasArt.SKIN : (r[1] + 0.2f) / AtlasArt.SKIN;
            float v1 = ribbon ? (r[1] + r[3] * (i + 1) / (rope.nodes - 1.0f)) / AtlasArt.SKIN : (r[1] + 0.8f) / AtlasArt.SKIN;
            vertex(vc, light, p.x - across.x, p.y - across.y, p.z - across.z, u0, v0, normal);
            vertex(vc, light, q.x - across.x, q.y - across.y, q.z - across.z, u0, v1, normal);
            vertex(vc, light, q.x + across.x, q.y + across.y, q.z + across.z, u1, v1, normal);
            vertex(vc, light, p.x + across.x, p.y + across.y, p.z + across.z, u1, v0, normal);
            if (!ribbon) {
                // (las hojitas del zarcillo, a un lado y a otro)
                Vector3f down = new Vector3f(q).sub(p).normalize();
                float turn = i % 2 == 0 ? 1.0f : -1.0f;
                Vector3f dir = new Vector3f(across).normalize(turn).add(down.x * 0.8f, down.y * 0.8f, down.z * 0.8f).normalize((0.13f - i * 0.012f) * scale);
                blade(vc, light, q, dir, normal, (first + i) % 5, 0.3f);
            }
        }
    }

    private static void node(Life life, int i, int rope, Vector3f anchor, Vector3f out) {
        out.set(anchor).add((float) (life.rope[i * 3] - life.held[rope * 3]), (float) (life.rope[i * 3 + 1] - life.held[rope * 3 + 1]),
                (float) (life.rope[i * 3 + 2] - life.held[rope * 3 + 2]));
    }

    private static void vertex(VertexConsumer vc, int light, float x, float y, float z, float u, float v, Vector3f normal) {
        // (con más luz de arriba de la que les toca: las hojas verdes se transparentan)
        float up = normal.y + 1.1f;
        float len = Math.max(0.01f, Mth.sqrt(normal.x * normal.x + up * up + normal.z * normal.z));
        vc.addVertex(x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(normal.x / len, up / len, normal.z / len);
    }
}
