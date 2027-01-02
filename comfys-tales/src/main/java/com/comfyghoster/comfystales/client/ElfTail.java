package com.comfyghoster.comfystales.client;

import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscore.api.client.WorldWind;
import com.comfyghoster.comfyscore.api.client.RenderedEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// La cola del Elfo, pequeña como la de un conejo y acabada en punta, con FÍSICA, como la capa (MantleCloth): una cuerda de segmentos simulada en el mundo (Verlet), solo visual y
// solo en tu pantalla. La base va clavada a la cadera (con la pose real del torso en cada fotograma); el resto se mueve con su inercia
// (se queda atrás al girar y al correr, se levanta al caer), con algo de gravedad y amortiguación, y un "músculo" que tira de cada
// segmento hacia su forma natural: hacia atrás, algo curvada hacia arriba en la punta, y meneándose a un lado y a otro (más corriendo).
// Choca con el glúteo y el paño de detrás (un muro detrás del cuerpo) y con el suelo. Se dibuja con cajas de la textura del ciervo, una
// por segmento, cada una girada hacia el siguiente punto. Si un fotograma no se puede simular, se dibuja en su forma natural
final class ElfTail {
    private static final float PX = 1.0f / 16.0f;
    // Segmentos: largo (píxeles), grosor (píxeles) y dónde está su caja en la textura
    private static final float[] LENGTH = { 2.0f, 2.0f, 2.0f };
    private static final int[] SIZE = { 3, 2, 1 };
    private static final int[][] UV = { { 40, 0 }, { 52, 0 }, { 40, 8 } };
    private static final int SEGMENTS = LENGTH.length;
    private static final int POINTS = SEGMENTS + 1;
    // De dónde sale (espacio del torso, píxeles): en la parte de atrás de la cadera, por fuera del paño de detrás
    private static final float BASE_Y = 10.8f;
    private static final float BASE_Z = 4.8f;
    // Forma natural: ángulo de cada segmento desde "colgando" hacia atrás (radianes). Va hacia atrás y la punta se curva hacia arriba
    private static final float[] REST_ANGLE = { 1.35f, 1.8f, 2.25f };

    private static final double GRAVITY = 8.0;
    private static final double DAMPING = 2.5;
    // Lo fuerte que el "músculo" lleva cada punto a su forma natural (por segundo): menos = más floja y con más inercia
    private static final double MUSCLE = 14.0;
    private static final int ITERATIONS = 6;
    private static final double SUBSTEP = 1.0 / 90.0;
    private static final int MAX_SUBSTEPS = 4;
    private static final double MAX_FRAME_DT = 0.05;
    private static final double MAX_PIN_DISTANCE = 4.0;
    private static final double TELEPORT_DISTANCE = 3.0;
    // Muro de detrás del cuerpo (espacio del torso, píxeles): la cola no se mete por detrás del glúteo ni del paño
    private static final float WALL_Z = 4.7f;
    private static final float WALL_TOP = 9.0f;
    private static final float WALL_BOTTOM = 26.0f;
    private static final float WALL_HALF_WIDTH = 5.5f;

    private static final class Sim {
        final double[] cur = new double[POINTS * 3];
        final double[] prev = new double[POINTS * 3];
        final float[] local = new float[POINTS * 3];
        boolean init;
        boolean valid;
        long lastNanos;
        double basePrevX;
        double basePrevY;
        double basePrevZ;
    }

    private static final Map<Object, Sim> SIMS = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static ModelPart[] segments;

    private ElfTail() {
    }

    private static ModelPart[] segments() {
        if (segments == null) {
            segments = new ModelPart[SEGMENTS];
            for (int i = 0; i < SEGMENTS; i++) {
                MeshDefinition mesh = new MeshDefinition();
                float half = SIZE[i] / 2.0f;
                // (cada caja va de y = 0 a y = largo, centrada: así se pone en un punto y apunta al siguiente)
                mesh.getRoot().addOrReplaceChild("segment", CubeListBuilder.create().texOffs(UV[i][0], UV[i][1]).addBox(-half, -0.3f, -half,
                        SIZE[i], (int) Math.ceil(LENGTH[i]), SIZE[i]), PartPose.ZERO);
                segments[i] = LayerDefinition.create(mesh, 64, 64).bakeRoot();
            }
        }
        return segments;
    }

    // La forma natural de la cola en el espacio del torso (bloques): "time" en ticks, "speed" de 0 (quieta) a 1 (corriendo)
    private static void restPoints(float time, float speed, float[] out) {
        out[0] = 0.0f;
        out[1] = BASE_Y * PX;
        out[2] = BASE_Z * PX;
        float wagAmp = 0.12f + 0.2f * speed;
        float wagSpeed = 0.2f + 0.3f * speed;
        for (int i = 0; i < SEGMENTS; i++) {
            float angle = REST_ANGLE[i] - 0.15f * speed;
            float wag = wagAmp * (0.5f + 0.25f * i) * Mth.sin(time * wagSpeed - i * 0.75f);
            float len = LENGTH[i] * PX;
            float dx = Mth.sin(wag) * Mth.sin(angle);
            float dy = Mth.cos(angle);
            float dz = Mth.cos(wag) * Mth.sin(angle);
            float norm = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            int k = i * 3;
            out[k + 3] = out[k] + dx / norm * len;
            out[k + 4] = out[k + 1] + dy / norm * len;
            out[k + 5] = out[k + 2] + dz / norm * len;
        }
    }

    // Avanza la simulación de este jugador hasta este fotograma ("pose" = la del torso). false = este fotograma no vale
    static boolean update(AbstractClientPlayer player, PoseStack pose, float partialTicks, float ageInTicks, float speed) {
        Sim sim = SIMS.computeIfAbsent(player, p -> new Sim());
        // (en la pasada de las sombras la pose no va respecto a la cámara: se usa la forma del último fotograma)
        if (RenderedEntity.inShadows()) {
            return sim.valid;
        }
        sim.valid = false;
        try {
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            sim.valid = step(sim, new Matrix4f(pose.last().pose()), camera, player.getPosition(partialTicks), ageInTicks,
                    Mth.clamp(speed, 0.0f, 1.0f));
        } catch (RuntimeException e) {
            sim.init = false;
        }
        return sim.valid;
    }

    private static boolean step(Sim sim, Matrix4f toWorld, Vec3 camera, Vec3 feet, float time, float speed) {
        Matrix4f toLocal = new Matrix4f(toWorld).invert();
        Vector3f v = new Vector3f();
        // La forma natural de este fotograma, en el mundo: la base es el punto clavado; los demás, hacia donde tira el músculo
        float[] rest = new float[POINTS * 3];
        restPoints(time, speed, rest);
        double[] target = new double[POINTS * 3];
        for (int p = 0; p < POINTS; p++) {
            toWorld.transformPosition(rest[p * 3], rest[p * 3 + 1], rest[p * 3 + 2], v);
            target[p * 3] = v.x + camera.x;
            target[p * 3 + 1] = v.y + camera.y;
            target[p * 3 + 2] = v.z + camera.z;
        }
        double baseDistance = Math.sqrt(sq(target[0] - feet.x) + sq(target[1] - feet.y) + sq(target[2] - feet.z));
        if (!(baseDistance < MAX_PIN_DISTANCE)) {
            return false;
        }
        long now = WorldWind.nanos();
        double dt = Mth.clamp((now - sim.lastNanos) / 1.0e9, 0.0, MAX_FRAME_DT);
        boolean teleported = sim.init && Math.sqrt(sq(target[0] - sim.basePrevX) + sq(target[1] - sim.basePrevY)
                + sq(target[2] - sim.basePrevZ)) > TELEPORT_DISTANCE;
        if (!sim.init || teleported || sim.lastNanos == 0L) {
            System.arraycopy(target, 0, sim.cur, 0, target.length);
            System.arraycopy(target, 0, sim.prev, 0, target.length);
            sim.basePrevX = target[0];
            sim.basePrevY = target[1];
            sim.basePrevZ = target[2];
            sim.init = true;
            sim.lastNanos = now;
            dt = 0.0;
        }
        sim.lastNanos = now;
        if (dt > 1.0e-4) {
            int steps = Mth.clamp((int) Math.ceil(dt / SUBSTEP), 1, MAX_SUBSTEPS);
            double h = dt / steps;
            double keep = Math.max(0.0, 1.0 - DAMPING * h);
            double pullStep = Math.min(1.0, MUSCLE * h);
            for (int s = 0; s < steps; s++) {
                double t = (s + 1.0) / steps;
                // La base va de donde estaba a donde está ahora, paso a paso
                sim.prev[0] = sim.cur[0];
                sim.prev[1] = sim.cur[1];
                sim.prev[2] = sim.cur[2];
                sim.cur[0] = sim.basePrevX + (target[0] - sim.basePrevX) * t;
                sim.cur[1] = sim.basePrevY + (target[1] - sim.basePrevY) * t;
                sim.cur[2] = sim.basePrevZ + (target[2] - sim.basePrevZ) * t;
                // Verlet con gravedad
                for (int p = 1; p < POINTS; p++) {
                    int k = p * 3;
                    double nx = sim.cur[k] + (sim.cur[k] - sim.prev[k]) * keep;
                    double ny = sim.cur[k + 1] + (sim.cur[k + 1] - sim.prev[k + 1]) * keep - GRAVITY * h * h;
                    double nz = sim.cur[k + 2] + (sim.cur[k + 2] - sim.prev[k + 2]) * keep;
                    sim.prev[k] = sim.cur[k];
                    sim.prev[k + 1] = sim.cur[k + 1];
                    sim.prev[k + 2] = sim.cur[k + 2];
                    sim.cur[k] = nx;
                    sim.cur[k + 1] = ny;
                    sim.cur[k + 2] = nz;
                }
                // El músculo: cada punto se acerca a donde estaría en la forma natural (relativo al punto anterior, para que la curva se
                // mantenga aunque la cola se haya ido hacia un lado)
                for (int p = 1; p < POINTS; p++) {
                    int k = p * 3;
                    int b = (p - 1) * 3;
                    for (int c = 0; c < 3; c++) {
                        double want = sim.cur[b + c] + (target[k + c] - target[b + c]);
                        sim.cur[k + c] += (want - sim.cur[k + c]) * pullStep;
                    }
                }
                for (int it = 0; it < ITERATIONS; it++) {
                    for (int p = 0; p < SEGMENTS; p++) {
                        keepLength(sim, p, LENGTH[p] * PX);
                    }
                }
                collide(sim, toWorld, toLocal, camera, feet.y, v);
            }
            sim.basePrevX = target[0];
            sim.basePrevY = target[1];
            sim.basePrevZ = target[2];
        }
        for (int p = 0; p < POINTS; p++) {
            int k = p * 3;
            if (!Double.isFinite(sim.cur[k]) || !Double.isFinite(sim.cur[k + 1]) || !Double.isFinite(sim.cur[k + 2])) {
                sim.init = false;
                return false;
            }
            toLocal.transformPosition((float) (sim.cur[k] - camera.x), (float) (sim.cur[k + 1] - camera.y),
                    (float) (sim.cur[k + 2] - camera.z), v);
            sim.local[k] = v.x;
            sim.local[k + 1] = v.y;
            sim.local[k + 2] = v.z;
        }
        return true;
    }

    // El segmento p no se estira ni se encoge (la base no se mueve)
    private static void keepLength(Sim sim, int p, double rest) {
        int a = p * 3;
        int b = (p + 1) * 3;
        double dx = sim.cur[b] - sim.cur[a];
        double dy = sim.cur[b + 1] - sim.cur[a + 1];
        double dz = sim.cur[b + 2] - sim.cur[a + 2];
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance < 1.0e-9) {
            return;
        }
        double wa = p == 0 ? 0.0 : 1.0;
        double wb = 1.0;
        double correction = (distance - rest) / distance / (wa + wb);
        sim.cur[a] += dx * correction * wa;
        sim.cur[a + 1] += dy * correction * wa;
        sim.cur[a + 2] += dz * correction * wa;
        sim.cur[b] -= dx * correction * wb;
        sim.cur[b + 1] -= dy * correction * wb;
        sim.cur[b + 2] -= dz * correction * wb;
    }

    private static void collide(Sim sim, Matrix4f toWorld, Matrix4f toLocal, Vec3 camera, double floorY, Vector3f v) {
        for (int p = 1; p < POINTS; p++) {
            int k = p * 3;
            toLocal.transformPosition((float) (sim.cur[k] - camera.x), (float) (sim.cur[k + 1] - camera.y),
                    (float) (sim.cur[k + 2] - camera.z), v);
            if (v.z < WALL_Z * PX && v.y > WALL_TOP * PX && v.y < WALL_BOTTOM * PX && Math.abs(v.x) < WALL_HALF_WIDTH * PX) {
                v.z = WALL_Z * PX;
                toWorld.transformPosition(v);
                sim.cur[k] = v.x + camera.x;
                sim.cur[k + 1] = v.y + camera.y;
                sim.cur[k + 2] = v.z + camera.z;
            }
            if (sim.cur[k + 1] < floorY + 0.03) {
                sim.cur[k + 1] = floorY + 0.03;
                sim.prev[k + 1] = Math.max(sim.prev[k + 1], sim.cur[k + 1]);
            }
        }
    }

    // Dibuja la cola simulada de este jugador (con la pose del torso). consumer: con la textura del ciervo
    static void draw(Object key, PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        Sim sim = SIMS.get(key);
        if (sim != null && sim.valid) {
            drawPoints(pose, consumer, light, overlay, sim.local);
        }
    }

    // La cola en su forma natural (en los menús, o si un fotograma no se puede simular)
    static void drawRest(PoseStack pose, VertexConsumer consumer, int light, int overlay, float time, float speed) {
        float[] points = new float[POINTS * 3];
        restPoints(time, speed, points);
        drawPoints(pose, consumer, light, overlay, points);
    }

    // Cada segmento: su caja puesta en su punto y girada para apuntar al siguiente
    private static void drawPoints(PoseStack pose, VertexConsumer consumer, int light, int overlay, float[] points) {
        ModelPart[] parts = segments();
        Vector3f up = new Vector3f(0.0f, 1.0f, 0.0f);
        for (int i = 0; i < SEGMENTS; i++) {
            int a = i * 3;
            int b = a + 3;
            Vector3f dir = new Vector3f(points[b] - points[a], points[b + 1] - points[a + 1], points[b + 2] - points[a + 2]);
            if (dir.lengthSquared() < 1.0e-10f) {
                continue;
            }
            dir.normalize();
            pose.pushPose();
            pose.translate(points[a], points[a + 1], points[a + 2]);
            pose.mulPose(new Quaternionf().rotationTo(up, dir));
            parts[i].render(pose, consumer, light, overlay);
            pose.popPose();
        }
    }

    private static double sq(double value) {
        return value * value;
    }
}
