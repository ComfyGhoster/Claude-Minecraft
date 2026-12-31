package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Más viento en el ataque giratorio (como el del dash de Comfy's Movements), además de su estela de siempre:
// - rachas de viento que dan vueltas alrededor del cuerpo siguiendo al arma, a varias alturas
// - una onda de aire que se abre por el suelo al empezar (en el gran giro, otra a mitad) y niebla baja alrededor al acabar
// - CHISPITAS: puntos de luz redondos y pequeños que salen despedidos del círculo del arma, como en el ataque giratorio de las
//   aventuras clásicas (del color del aura: azuladas en el giro, doradas en el gran giro; blancas a patadas)
// Todo va con el reloj de quien gira (HitStop): en cada golpe que acierta se queda quieto con él, y luego sigue
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class SpinWindFx {
    private static final ResourceLocation[] TRAILS = { FxRenderTypes.texture("estela_0"), FxRenderTypes.texture("estela_1"),
            FxRenderTypes.texture("estela_2") };
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final ResourceLocation MIST = FxRenderTypes.texture("niebla");
    private static final ResourceLocation SPARK = FxRenderTypes.texture("chispa");
    private static final int[] WIND = { 235, 245, 255 };
    private static final int SAMPLES = 16;

    // Un giro: quién, dónde (los pies al empezar), hacia dónde miraba, su radio, vueltas, lo que dura y cuándo empezó (en el reloj de
    // quien gira)
    private record Spin(int owner, Vec3 center, float yaw, double radius, int turns, int ticks, boolean great, boolean kick, double start,
            double phase, int[] color, double tilt) {
        // El giro en el aire: el viento va con el jugador, que se está moviendo
        Spin at(Vec3 feet) {
            return new Spin(owner, feet, yaw, radius, turns, ticks, great, kick, start, phase, color, tilt);
        }

        double total() {
            return 360.0 * turns + 35.0;
        }

        // Grados que lleva el arma (igual que la estela del giro: sale de la derecha y gira a la izquierda, frenando al final)
        double angleAt(double age) {
            double p = Mth.clamp(age / ticks, 0.0, 1.0);
            double eased = 1.0 - (1.0 - p) * (1.0 - p);
            return -90.0 - total() + total() * eased;
        }

        double life() {
            return ticks * 1.5 + 22.0;
        }
    }

    private record Spark(int owner, Vec3 from, Vec3 velocity, double born, double life, float size, int[] color, double twinkle) {
    }

    private static final List<Spin> SPINS = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();

    private SpinWindFx() {
    }

    // Un punto alrededor de quien gira: a "angle" grados de donde miraba (positivo = a su izquierda), a "radius" bloques
    private static Vec3 around(Spin spin, double angle, double radius, double height) {
        double yaw = Math.toRadians(spin.yaw());
        double a = Math.toRadians(angle);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double lx = Math.cos(yaw);
        double lz = Math.sin(yaw);
        double x = (fx * Math.cos(a) + lx * Math.sin(a)) * radius;
        double z = (fz * Math.cos(a) + lz * Math.sin(a)) * radius;
        // (ladeado: sube por la izquierda y baja por la derecha)
        return spin.center().add(x, height + Math.sin(a) * radius * Math.tan(Math.toRadians(spin.tilt())), z);
    }

    // Empieza un giro (lo llama SpinTrail, para el tuyo y el de los demás)
    static void start(Entity player, double radius, int turns, int spinTicks, float yaw, boolean great, boolean kick,
            double tilt) {
        if (!Config.SPIN_WIND.get()) {
            return;
        }
        double now = HitStop.localTime(player.getId(), FxClock.now());
        int[] color = kick ? new int[] { 255, 255, 255 } : ChargeFx.swordSpinColor(great);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Spin spin = new Spin(player.getId(), player.position(), yaw, radius, turns, Math.max(4, spinTicks), great, kick, now,
                random.nextDouble() * 6.0, color, tilt);
        SPINS.add(spin);
        // Las chispitas: salen a lo largo del giro, donde pasa el arma, hacia delante en su giro y algo hacia fuera y arriba
        int count = kick ? 16 : great ? 46 : 28;
        for (int i = 0; i < count; i++) {
            double at = (0.04 + 0.92 * random.nextDouble()) * spin.ticks();
            double angle = spin.angleAt(at);
            double r = radius * (0.75 + 0.35 * random.nextDouble());
            double height = kick ? 0.3 + 0.35 * random.nextDouble() : 0.65 + 0.7 * random.nextDouble();
            Vec3 from = around(spin, angle, r, height);
            Vec3 tangent = around(spin, angle + 90.0, 1.0, 0.0).subtract(spin.center());
            Vec3 outward = around(spin, angle, 1.0, 0.0).subtract(spin.center());
            double speed = 0.1 + 0.12 * random.nextDouble();
            Vec3 velocity = tangent.scale(speed).add(outward.scale(0.03 + 0.07 * random.nextDouble())).add(0.0,
                    0.01 + 0.05 * random.nextDouble(), 0.0);
            SPARKS.add(new Spark(player.getId(), from, velocity, now + at, 10.0 + 12.0 * random.nextDouble(),
                    (float) (0.05 + 0.055 * random.nextDouble()), random.nextFloat() < 0.25f ? new int[] { 255, 255, 255 } : color,
                    random.nextDouble() * 6.0));
        }
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (SPINS.isEmpty() && SPARKS.isEmpty())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SPINS.clear();
            SPARKS.clear();
            return;
        }
        double globalNow = FxClock.now();
        // (se borra lo que ya acabó, o si el reloj saltó: otro mundo)
        SPINS.removeIf(s -> {
            double age = HitStop.localTime(s.owner(), globalNow) - s.start();
            return age > s.life() || age < -40.0;
        });
        SPARKS.removeIf(s -> {
            double age = HitStop.localTime(s.owner(), globalNow) - s.born();
            return age > s.life() || age < -80.0;
        });
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        SPINS.replaceAll(s -> {
            Entity owner = s.tilt() != 0.0 ? mc.level.getEntity(s.owner()) : null;
            return owner == null ? s : s.at(owner.getPosition(partialTick));
        });
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        Matrix4f matrix = poseStack.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vector3f left = event.getCamera().getLeftVector();
        Vector3f up = event.getCamera().getUpVector();

        // 1) Ondas en el suelo y niebla al acabar
        VertexConsumer rings = buffers.getBuffer(FxRenderTypes.soft(RING));
        for (Spin spin : SPINS) {
            if (spin.tilt() != 0.0) {
                continue;
            }
            double age = HitStop.localTime(spin.owner(), globalNow) - spin.start();
            groundRing(rings, matrix, spin, camera, age, 0.0, 11.0, spin.radius() * 1.15, 0.5f);
            if (spin.great()) {
                groundRing(rings, matrix, spin, camera, age, spin.ticks() * 0.5, 12.0, spin.radius() * 1.35, 0.45f);
            }
        }
        buffers.endBatch(FxRenderTypes.soft(RING));
        VertexConsumer mist = buffers.getBuffer(FxRenderTypes.soft(MIST));
        for (Spin spin : SPINS) {
            if (spin.tilt() != 0.0) {
                continue;
            }
            double age = HitStop.localTime(spin.owner(), globalNow) - spin.start();
            mist(mist, matrix, spin, camera, left, up, age);
        }
        buffers.endBatch(FxRenderTypes.soft(MIST));

        // 2) Las rachas que dan vueltas (una pasada por textura)
        for (int t = 0; t < TRAILS.length; t++) {
            VertexConsumer buffer = buffers.getBuffer(FxRenderTypes.soft(TRAILS[t]));
            for (Spin spin : SPINS) {
                double age = HitStop.localTime(spin.owner(), globalNow) - spin.start();
                int streaks = spin.great() ? 6 : 4;
                for (int i = t; i < streaks; i += TRAILS.length) {
                    streak(buffer, matrix, spin, camera, age, i, streaks);
                }
            }
            buffers.endBatch(FxRenderTypes.soft(TRAILS[t]));
        }

        // 3) Las chispitas (suman luz: brillan también de noche)
        VertexConsumer sparks = buffers.getBuffer(FxRenderTypes.glow(SPARK));
        for (Spark spark : SPARKS) {
            double age = HitStop.localTime(spark.owner(), globalNow) - spark.born();
            if (age <= 0.0) {
                continue;
            }
            // Se frena con el aire y cae un poco
            double drag = (1.0 - Math.exp(-0.12 * age)) / 0.12;
            Vec3 pos = spark.from().add(spark.velocity().scale(drag)).add(0.0, -0.0025 * age * age, 0.0);
            float fade = (float) (Math.pow(1.0 - Math.min(1.0, age / spark.life()), 1.2) * Math.min(1.0, age * 2.0));
            float size = spark.size() * (0.75f + 0.35f * (float) Math.sin(age * 1.4 + spark.twinkle()));
            billboard(sparks, matrix, pos.subtract(camera), left, up, size, spark.color(), fade);
        }
        buffers.endBatch(FxRenderTypes.glow(SPARK));
    }

    // Una onda plana que se abre por el suelo desde los pies, "delay" ticks después de empezar
    private static void groundRing(VertexConsumer buffer, Matrix4f matrix, Spin spin, Vec3 camera, double age, double delay, double life,
            double maxRadius, float alpha) {
        double t = (age - delay) / life;
        if (t <= 0.0 || t >= 1.0) {
            return;
        }
        double eased = 1.0 - Math.pow(1.0 - t, 3.0);
        double size = 0.4 + (maxRadius - 0.4) * eased;
        float a = alpha * (float) Math.pow(1.0 - t, 1.3) * (float) Math.min(1.0, t * 8.0);
        double cos = Math.cos(spin.phase()) * size;
        double sin = Math.sin(spin.phase()) * size;
        double x = spin.center().x - camera.x;
        double y = spin.center().y + 0.04 - camera.y;
        double z = spin.center().z - camera.z;
        FxRenderTypes.vertex(buffer, matrix, x - cos + sin, y, z - sin - cos, 0.0f, 0.0f, WIND, a);
        FxRenderTypes.vertex(buffer, matrix, x + cos + sin, y, z + sin - cos, 1.0f, 0.0f, WIND, a);
        FxRenderTypes.vertex(buffer, matrix, x + cos - sin, y, z + sin + cos, 1.0f, 1.0f, WIND, a);
        FxRenderTypes.vertex(buffer, matrix, x - cos - sin, y, z - sin + cos, 0.0f, 1.0f, WIND, a);
    }

    // Niebla baja alrededor al acabar el giro: nubecillas en el círculo del arma que crecen y se deshacen
    private static void mist(VertexConsumer buffer, Matrix4f matrix, Spin spin, Vec3 camera, Vector3f left, Vector3f up, double age) {
        double t = (age - spin.ticks() * 0.55) / 18.0;
        if (t <= 0.0 || t >= 1.0) {
            return;
        }
        int puffs = spin.great() ? 12 : 8;
        for (int i = 0; i < puffs; i++) {
            double angle = spin.phase() * 57.0 + i * 360.0 / puffs;
            Vec3 p = around(spin, angle, spin.radius() * (0.75 + 0.15 * Math.sin(i * 2.3)), 0.2 + 0.25 * t);
            float alpha = 0.4f * (float) Math.pow(1.0 - t, 1.6) * (float) Math.min(1.0, t * 6.0);
            double size = (0.45 + 0.7 * (1.0 - Math.pow(1.0 - t, 3.0))) * (0.85 + 0.3 * Math.abs(Math.sin(i * 1.7)));
            billboard(buffer, matrix, p.subtract(camera), left, up, (float) size, WIND, alpha);
        }
    }

    // Una racha que da vueltas: un arco de cara a la cámara que sigue al arma con algo de retraso, a su altura y su radio; la cola se
    // recoge al acabar
    private static void streak(VertexConsumer buffer, Matrix4f matrix, Spin spin, Vec3 camera, double age, int index, int count) {
        double lag = index * 0.7;
        double tailTicks = spin.ticks() * (spin.great() ? 0.3 : 0.38);
        double headAge = age - lag;
        if (headAge <= 0.0 || headAge - tailTicks >= spin.ticks()) {
            return;
        }
        double head = spin.angleAt(headAge);
        double tail = spin.angleAt(headAge - tailTicks);
        if (head - tail < 2.0) {
            return;
        }
        double height = spin.kick() ? 0.2 + 0.18 * index : 0.35 + 1.2 * index / Math.max(1, count - 1);
        double radius = spin.radius() * (0.62 + 0.3 * ((index * 0.37) % 1.0));
        double width = 0.22 + 0.1 * ((index * 0.61) % 1.0);
        float alpha = 0.5f * (float) Math.min(1.0, headAge * 1.5);
        Vec3 prevA = null;
        Vec3 prevB = null;
        float prevU = 0.0f;
        float prevAlpha = 0.0f;
        for (int k = 0; k <= SAMPLES; k++) {
            double s = (double) k / SAMPLES;
            double angle = head - (head - tail) * s;
            double wave = Math.sin(angle * 0.05 + spin.phase() + index) * 0.06;
            Vec3 p = around(spin, angle, radius, height + wave).subtract(camera);
            Vec3 next = around(spin, angle - 3.0, radius, height + wave).subtract(camera);
            Vec3 tangent = next.subtract(p);
            Vec3 side = tangent.cross(p.scale(-1.0));
            double length = side.length();
            side = length < 1.0E-6 ? new Vec3(0, 1, 0) : side.scale(1.0 / length);
            double half = width * 0.5 * (1.0 - 0.5 * s);
            Vec3 a = p.subtract(side.scale(half));
            Vec3 b = p.add(side.scale(half));
            float u = (float) s;
            float vertexAlpha = alpha * (float) (1.0 - 0.6 * s);
            if (prevA != null) {
                FxRenderTypes.vertex(buffer, matrix, prevA.x, prevA.y, prevA.z, prevU, 0.0f, WIND, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, prevB.x, prevB.y, prevB.z, prevU, 1.0f, WIND, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, b.x, b.y, b.z, u, 1.0f, WIND, vertexAlpha);
                FxRenderTypes.vertex(buffer, matrix, a.x, a.y, a.z, u, 0.0f, WIND, vertexAlpha);
            }
            prevA = a;
            prevB = b;
            prevU = u;
            prevAlpha = vertexAlpha;
        }
    }

    // Un cuadrado de cara a la cámara en "at" (relativo a la cámara)
    private static void billboard(VertexConsumer buffer, Matrix4f matrix, Vec3 at, Vector3f left, Vector3f up, float size, int[] color,
            float alpha) {
        double lx = left.x() * size;
        double ly = left.y() * size;
        double lz = left.z() * size;
        double ux = up.x() * size;
        double uy = up.y() * size;
        double uz = up.z() * size;
        FxRenderTypes.vertex(buffer, matrix, at.x - lx - ux, at.y - ly - uy, at.z - lz - uz, 0.0f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, at.x + lx - ux, at.y + ly - uy, at.z + lz - uz, 1.0f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, at.x + lx + ux, at.y + ly + uy, at.z + lz + uz, 1.0f, 0.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, at.x - lx + ux, at.y - ly + uy, at.z - lz + uz, 0.0f, 0.0f, color, alpha);
    }

    static void clear() {
        SPINS.clear();
        SPARKS.clear();
    }
}
