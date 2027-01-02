package com.comfyghoster.comfystales.client;

import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfyscore.api.client.WorldWind;
import com.comfyghoster.comfyscore.api.client.RenderedEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Un paño de TELA SIMULADA colgado del torso, como el faldón del manto (MantleCloth) pero con sus medidas como parámetros: así sirve
// para otras telas (los dos paños del taparrabos del Elfo). Misma física (Verlet, gravedad, rozamiento con el aire, brisa, sin
// estirarse) y mismos choques (con el cuerpo y las piernas, el suelo y la altura de donde cuelga), solo en tu pantalla.
// Cada paño (cada objeto Cloth) guarda la simulación de cada jugador que lo lleva.
// side = +1: cuelga DETRÁS del cuerpo (como el manto); -1: DELANTE
final class Cloth {
    // Medidas en píxeles de la skin (1/16 de bloque), en el espacio del torso (Y hacia abajo, el personaje mira hacia -Z).
    // u0/v0/uw/vh: el trozo de la textura (64x64) que se pinta en el paño, igual en las dos caras
    record Spec(int cols, int rows, float halfWidth, float height, float topY, float distance, int side, float wallDistance,
            float wallHalfWidth, float wallTop, float wallBottom, float u0, float v0, float uw, float vh) {
    }

    private static final float PX = 1.0f / 16.0f;
    // La cadera (de donde giran las piernas), en el espacio del torso
    private static final float HIP_Y = 12.0f * PX;
    // La física: la de MantleCloth, algo más pesada (cuero suave en vez de tela de capa)
    private static final double GRAVITY = 18.0;
    private static final double WATER_GRAVITY_FACTOR = 0.15;
    private static final double DRAG_NORMAL = 0.9;
    private static final double DRAG_SIDE = 0.5;
    private static final double MAX_DRAG_ACCEL = 12.0;
    private static final double DAMPING = 2.2;
    private static final double BREEZE = 0.25;
    private static final int ITERATIONS = 8;
    private static final double BEND_STIFFNESS = 0.35;
    private static final double SHEAR_STIFFNESS = 0.6;
    private static final double SUBSTEP = 1.0 / 90.0;
    private static final int MAX_SUBSTEPS = 4;
    private static final double MAX_FRAME_DT = 0.05;
    private static final double CEILING_MARGIN = 0.03;
    private static final double MAX_PIN_DISTANCE = 4.0;
    private static final double TELEPORT_DISTANCE = 3.0;

    private final Spec spec;
    private final int points;
    private final float planeZ;
    private final float dx;
    private final float dy;

    private final class Sim {
        final double[] cur = new double[points * 3];
        final double[] prev = new double[points * 3];
        final double[] pinPrev = new double[spec.cols() * 3];
        final float[] local = new float[points * 3];
        boolean init;
        // Cuánto va adelantada (paño de delante) o atrasada (paño de detrás) la pierna que más, en radianes (ver collide)
        float legAngle;
        boolean valid;
        long lastNanos;
    }

    private final Map<Object, Sim> sims = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    Cloth(Spec spec) {
        this.spec = spec;
        this.points = spec.cols() * spec.rows();
        this.planeZ = spec.side() * spec.distance() * PX;
        this.dx = 2.0f * spec.halfWidth() * PX / (spec.cols() - 1);
        this.dy = spec.height() * PX / (spec.rows() - 1);
    }

    private int idx(int i, int j) {
        return j * spec.cols() + i;
    }

    private float restX(int i) {
        return -spec.halfWidth() * PX + i * dx;
    }

    private float restY(int j) {
        return spec.topY() * PX + j * dy;
    }

    // Avanza la simulación hasta este fotograma ("pose" = la del torso). false = este fotograma no vale (se pinta el paño rígido)
    // legAngle: cuánto se adelanta (paño de delante) o se atrasa (paño de detrás) la pierna que más, en radianes
    boolean update(AbstractClientPlayer player, PoseStack pose, float partialTicks, float legAngle) {
        Sim sim = sims.computeIfAbsent(player, p -> new Sim());
        // (en la pasada de las sombras la pose no va respecto a la cámara: se usa la forma del último fotograma)
        if (RenderedEntity.inShadows()) {
            return sim.valid;
        }
        sim.valid = false;
        sim.legAngle = Math.max(0.0f, legAngle);
        try {
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            sim.valid = step(sim, new Matrix4f(pose.last().pose()), camera, player.getPosition(partialTicks), player.isInWater());
        } catch (RuntimeException e) {
            sim.init = false;
        }
        return sim.valid;
    }

    private boolean step(Sim sim, Matrix4f toWorld, Vec3 camera, Vec3 feet, boolean water) {
        int cols = spec.cols();
        int rows = spec.rows();
        Matrix4f toLocal = new Matrix4f(toWorld).invert();
        Vector3f v = new Vector3f();
        double[] pins = new double[cols * 3];
        for (int i = 0; i < cols; i++) {
            toWorld.transformPosition(restX(i), restY(0), planeZ, v);
            pins[i * 3] = v.x + camera.x;
            pins[i * 3 + 1] = v.y + camera.y;
            pins[i * 3 + 2] = v.z + camera.z;
        }
        double maxPinY = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < cols; i++) {
            maxPinY = Math.max(maxPinY, pins[i * 3 + 1]);
        }
        int mid = cols / 2 * 3;
        double pinDistance = Math.sqrt(sq(pins[mid] - feet.x) + sq(pins[mid + 1] - feet.y) + sq(pins[mid + 2] - feet.z));
        if (!(pinDistance < MAX_PIN_DISTANCE)) {
            return false;
        }
        long now = WorldWind.nanos();
        double dt = Mth.clamp((now - sim.lastNanos) / 1.0e9, 0.0, MAX_FRAME_DT);
        boolean teleported = sim.init && Math.sqrt(sq(pins[mid] - sim.pinPrev[mid]) + sq(pins[mid + 1] - sim.pinPrev[mid + 1])
                + sq(pins[mid + 2] - sim.pinPrev[mid + 2])) > TELEPORT_DISTANCE;
        if (!sim.init || teleported || sim.lastNanos == 0L) {
            for (int j = 0; j < rows; j++) {
                for (int i = 0; i < cols; i++) {
                    toWorld.transformPosition(restX(i), restY(j), planeZ, v);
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
        Vector3f out = toWorld.transformDirection(new Vector3f(0.0f, 0.0f, spec.side())).normalize();
        Vector3f side = toWorld.transformDirection(new Vector3f(1.0f, 0.0f, 0.0f)).normalize();
        double gravity = water ? GRAVITY * WATER_GRAVITY_FACTOR : GRAVITY;
        double dragScale = water ? 2.5 : 1.0;
        double time = now / 1.0e9;
        if (dt > 1.0e-4) {
            int steps = Mth.clamp((int) Math.ceil(dt / SUBSTEP), 1, MAX_SUBSTEPS);
            double h = dt / steps;
            for (int s = 0; s < steps; s++) {
                double t = (s + 1.0) / steps;
                for (int i = 0; i < cols; i++) {
                    int k = idx(i, 0) * 3;
                    for (int c = 0; c < 3; c++) {
                        double value = sim.pinPrev[i * 3 + c] + (pins[i * 3 + c] - sim.pinPrev[i * 3 + c]) * t;
                        sim.prev[k + c] = sim.cur[k + c];
                        sim.cur[k + c] = value;
                    }
                }
                integrate(sim, h, gravity, dragScale, out, side, time);
                for (int it = 0; it < ITERATIONS; it++) {
                    constrain(sim);
                }
                collide(sim, toWorld, toLocal, camera, feet.y, maxPinY + CEILING_MARGIN, v);
            }
        } else {
            for (int i = 0; i < cols; i++) {
                int k = idx(i, 0) * 3;
                sim.cur[k] = pins[i * 3];
                sim.cur[k + 1] = pins[i * 3 + 1];
                sim.cur[k + 2] = pins[i * 3 + 2];
            }
        }
        System.arraycopy(pins, 0, sim.pinPrev, 0, pins.length);
        for (int p = 0; p < points; p++) {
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

    private void integrate(Sim sim, double h, double gravity, double dragScale, Vector3f out, Vector3f side, double time) {
        double keep = Math.max(0.0, 1.0 - DAMPING * h);
        double[] normals = new double[points * 3];
        normals(sim.cur, normals);
        for (int j = 1; j < spec.rows(); j++) {
            double lower = (double) j / (spec.rows() - 1);
            for (int i = 0; i < spec.cols(); i++) {
                int k = idx(i, j) * 3;
                double vx = (sim.cur[k] - sim.prev[k]) / h;
                double vy = (sim.cur[k + 1] - sim.prev[k + 1]) / h;
                double vz = (sim.cur[k + 2] - sim.prev[k + 2]) / h;
                double nx = normals[k];
                double ny = normals[k + 1];
                double nz = normals[k + 2];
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
                // Brisa suave, hacia fuera del cuerpo y de lado, más en el bajo
                double breezeOut = BREEZE * (0.5 + 0.5 * Math.sin(time * 1.3 + i * 0.7 + j * 0.4)) * lower;
                double breezeSide = BREEZE * 0.6 * Math.sin(time * 0.9 + j * 0.5 + i * 0.3) * lower;
                ax += out.x * breezeOut + side.x * breezeSide;
                ay += out.y * breezeOut + side.y * breezeSide - gravity;
                az += out.z * breezeOut + side.z * breezeSide;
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

    private void normals(double[] pos, double[] out) {
        for (int j = 0; j < spec.rows(); j++) {
            for (int i = 0; i < spec.cols(); i++) {
                int l = idx(Math.max(i - 1, 0), j) * 3;
                int r = idx(Math.min(i + 1, spec.cols() - 1), j) * 3;
                int u = idx(i, Math.max(j - 1, 0)) * 3;
                int d = idx(i, Math.min(j + 1, spec.rows() - 1)) * 3;
                double ax = pos[r] - pos[l];
                double ay = pos[r + 1] - pos[l + 1];
                double az = pos[r + 2] - pos[l + 2];
                double bx = pos[d] - pos[u];
                double by = pos[d + 1] - pos[u + 1];
                double bz = pos[d + 2] - pos[u + 2];
                double cx = ay * bz - az * by;
                double cy = az * bx - ax * bz;
                double cz = ax * by - ay * bx;
                double length = Math.sqrt(cx * cx + cy * cy + cz * cz);
                int k = idx(i, j) * 3;
                if (length < 1.0e-9) {
                    out[k] = 0.0;
                    out[k + 1] = 0.0;
                    out[k + 2] = 1.0;
                } else {
                    out[k] = cx / length;
                    out[k + 1] = cy / length;
                    out[k + 2] = cz / length;
                }
            }
        }
    }

    private void constrain(Sim sim) {
        double diagonal = Math.sqrt(dx * dx + dy * dy);
        int cols = spec.cols();
        int rows = spec.rows();
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                if (i + 1 < cols) {
                    pull(sim, idx(i, j), idx(i + 1, j), dx, 1.0);
                }
                if (j + 1 < rows) {
                    pull(sim, idx(i, j), idx(i, j + 1), dy, 1.0);
                }
                if (i + 1 < cols && j + 1 < rows) {
                    pull(sim, idx(i, j), idx(i + 1, j + 1), diagonal, SHEAR_STIFFNESS);
                    pull(sim, idx(i + 1, j), idx(i, j + 1), diagonal, SHEAR_STIFFNESS);
                }
                if (j + 2 < rows) {
                    pull(sim, idx(i, j), idx(i, j + 2), 2.0f * dy, BEND_STIFFNESS);
                }
                if (i + 2 < cols) {
                    pull(sim, idx(i, j), idx(i + 2, j), 2.0f * dx, BEND_STIFFNESS);
                }
            }
        }
    }

    private void pull(Sim sim, int a, int b, double rest, double stiffness) {
        int ka = a * 3;
        int kb = b * 3;
        double ddx = sim.cur[kb] - sim.cur[ka];
        double ddy = sim.cur[kb + 1] - sim.cur[ka + 1];
        double ddz = sim.cur[kb + 2] - sim.cur[ka + 2];
        double distance = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
        if (distance < 1.0e-9) {
            return;
        }
        double wa = a < spec.cols() ? 0.0 : 1.0;
        double wb = b < spec.cols() ? 0.0 : 1.0;
        double total = wa + wb;
        if (total == 0.0) {
            return;
        }
        double correction = (distance - rest) / distance * stiffness / total;
        sim.cur[ka] += ddx * correction * wa;
        sim.cur[ka + 1] += ddy * correction * wa;
        sim.cur[ka + 2] += ddz * correction * wa;
        sim.cur[kb] -= ddx * correction * wb;
        sim.cur[kb + 1] -= ddy * correction * wb;
        sim.cur[kb + 2] -= ddz * correction * wb;
    }

    // Choques: con el cuerpo y las piernas (un muro delante o detrás, según el lado), el suelo y la altura de donde cuelga
    private void collide(Sim sim, Matrix4f toWorld, Matrix4f toLocal, Vec3 camera, double floorY, double ceilingY, Vector3f v) {
        float wallZ = spec.wallDistance() * PX;
        float halfWidth = spec.wallHalfWidth() * PX;
        float top = spec.wallTop() * PX;
        float bottom = spec.wallBottom() * PX;
        int side = spec.side();
        Vector3f p = new Vector3f();
        for (int j = 1; j < spec.rows(); j++) {
            for (int i = 0; i < spec.cols(); i++) {
                int k = idx(i, j) * 3;
                toLocal.transformPosition((float) (sim.cur[k] - camera.x), (float) (sim.cur[k + 1] - camera.y),
                        (float) (sim.cur[k + 2] - camera.z), v);
                // Por debajo de la cadera el muro sigue a la pierna más adelantada (o más atrasada, para el paño de detrás): si la pierna va
                // hacia delante, la tela se apoya por encima del muslo en vez de quedar tapada por él
                float limit = wallZ + (float) (Math.max(0.0f, v.y - HIP_Y) * Math.tan(Math.min(sim.legAngle, 1.2f)));
                if (side * v.z < limit && Math.abs(v.x) < halfWidth && v.y > top && v.y < bottom) {
                    v.z = side * limit;
                    toWorld.transformPosition(v);
                    sim.cur[k] = v.x + camera.x;
                    sim.cur[k + 1] = v.y + camera.y;
                    sim.cur[k + 2] = v.z + camera.z;
                    toLocal.transformPosition((float) (sim.prev[k] - camera.x), (float) (sim.prev[k + 1] - camera.y),
                            (float) (sim.prev[k + 2] - camera.z), p);
                    if (side * p.z < limit) {
                        p.z = side * limit;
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

    // Pinta la tela simulada de este jugador (con la pose del torso)
    void draw(Object key, PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        Sim sim = sims.get(key);
        if (sim != null && sim.valid) {
            drawMesh(pose, consumer, light, overlay, sim.local);
        }
    }

    // El paño rígido (cuando la tela no se puede simular, o en los menús): una lámina que cuelga y se levanta "swing" radianes hacia fuera
    void drawRest(PoseStack pose, VertexConsumer consumer, int light, int overlay, float swing) {
        float[] local = new float[points * 3];
        for (int j = 0; j < spec.rows(); j++) {
            float down = j * dy;
            for (int i = 0; i < spec.cols(); i++) {
                int k = idx(i, j) * 3;
                local[k] = restX(i);
                local[k + 1] = restY(0) + down * Mth.cos(swing);
                local[k + 2] = planeZ + spec.side() * down * Mth.sin(swing);
            }
        }
        drawMesh(pose, consumer, light, overlay, local);
    }

    private void drawMesh(PoseStack pose, VertexConsumer consumer, int light, int overlay, float[] local) {
        PoseStack.Pose last = pose.last();
        double[] asDouble = new double[local.length];
        for (int n = 0; n < local.length; n++) {
            asDouble[n] = local[n];
        }
        double[] normals = new double[points * 3];
        normals(asDouble, normals);
        int cols = spec.cols();
        for (int j = 0; j < spec.rows() - 1; j++) {
            for (int i = 0; i < cols - 1; i++) {
                // La cara que se ve desde detrás del personaje (+z) y la que se ve desde delante (-z), con la textura sin espejar en cada una
                vertex(consumer, last, local, normals, i, j, uBack(i), vOf(j), light, overlay, 1.0f);
                vertex(consumer, last, local, normals, i + 1, j, uBack(i + 1), vOf(j), light, overlay, 1.0f);
                vertex(consumer, last, local, normals, i + 1, j + 1, uBack(i + 1), vOf(j + 1), light, overlay, 1.0f);
                vertex(consumer, last, local, normals, i, j + 1, uBack(i), vOf(j + 1), light, overlay, 1.0f);
                vertex(consumer, last, local, normals, i + 1, j, uFront(i + 1), vOf(j), light, overlay, -1.0f);
                vertex(consumer, last, local, normals, i, j, uFront(i), vOf(j), light, overlay, -1.0f);
                vertex(consumer, last, local, normals, i, j + 1, uFront(i), vOf(j + 1), light, overlay, -1.0f);
                vertex(consumer, last, local, normals, i + 1, j + 1, uFront(i + 1), vOf(j + 1), light, overlay, -1.0f);
            }
        }
    }

    private float uBack(int i) {
        return (spec.u0() + spec.uw() * i / (spec.cols() - 1)) / 64.0f;
    }

    private float uFront(int i) {
        return (spec.u0() + spec.uw() * (1.0f - (float) i / (spec.cols() - 1))) / 64.0f;
    }

    private float vOf(int j) {
        return (spec.v0() + spec.vh() * j / (spec.rows() - 1)) / 64.0f;
    }

    private void vertex(VertexConsumer consumer, PoseStack.Pose pose, float[] local, double[] normals, int i, int j, float u, float v,
            int light, int overlay, float facing) {
        int k = idx(i, j) * 3;
        consumer.addVertex(pose, local[k], local[k + 1], local[k + 2]).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light)
                .setNormal(pose, (float) normals[k] * facing, (float) normals[k + 1] * facing, (float) normals[k + 2] * facing);
    }

    private static double sq(double value) {
        return value * value;
    }
}
