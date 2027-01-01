package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// LAS ESTELAS DEL DASH VOLANDO: grandes y REDONDAS, alrededor de todo el recorrido (las rachas finas y los fantasmas son los del dash de
// siempre, DashWindFx, que también salen):
//  - un tubo de aire que envuelve el camino y se abre al deshacerse, empezando por la cola
//  - bocanadas de aire redondas a lo largo del camino, que crecen y se deshacen
//  - anillos de pie, de cara a donde va, que se quedan atrás y crecen
//  - el estallido del arranque: dos anillos mucho mayores
// Cada ordenador lo dibuja para los jugadores que ve; con la opción dashWind apagada no sale
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
final class FlyFx {
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final ResourceLocation TUBE = FxRenderTypes.texture("estela_1");
    private static final ResourceLocation PUFF = FxRenderTypes.texture("niebla");
    private static final double PUFF_LIFE = 15.0;
    private static final double PUFF_SPACING = 0.8;
    private static final int TRACK_TICKS = 11;
    private static final double TUBE_LIFE = 11.0;
    private static final double RING_LIFE = 13.0;
    private static final double RING_SPACING = 2.2;
    private static final int SIDES = 18;
    // Lo que envuelve el tubo por cada vuelta de la textura
    private static final int WRAPS = 3;

    private record Point(Vec3 pos, double time) {
    }

    private record Ring(Vec3 center, Vec3 direction, double born, double from, double to, float alpha) {
    }

    private static final class Trail {
        final int owner;
        final double start;
        final List<Point> points = new ArrayList<>();
        final List<Ring> rings = new ArrayList<>();
        final List<Point> puffs = new ArrayList<>();
        double sinceRing;
        double sincePuff;

        Trail(int owner, double start) {
            this.owner = owner;
            this.start = start;
        }
    }

    private static final List<Trail> TRAILS = new ArrayList<>();

    private FlyFx() {
    }

    static void dash(AbstractClientPlayer player) {
        if (!Config.DASH_WIND.get() || player.level() == null) {
            return;
        }
        Trail trail = new Trail(player.getId(), player.level().getGameTime());
        trail.points.add(new Point(middle(player.position(), player), trail.start));
        TRAILS.add(trail);
    }

    private static Vec3 middle(Vec3 pos, Entity entity) {
        return pos.add(0.0, entity.getBbHeight() * 0.5, 0.0);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            TRAILS.clear();
            return;
        }
        if (mc.isPaused() || TRAILS.isEmpty()) {
            return;
        }
        double now = mc.level.getGameTime();
        for (Trail trail : TRAILS) {
            Entity entity = mc.level.getEntity(trail.owner);
            if (entity == null || now - trail.start > TRACK_TICKS) {
                continue;
            }
            Point last = trail.points.get(trail.points.size() - 1);
            Vec3 pos = middle(entity.position(), entity);
            Vec3 step = pos.subtract(last.pos());
            double length = step.length();
            if (length < 0.05 || length > 8.0) {
                continue;
            }
            Vec3 direction = step.scale(1.0 / length);
            if (trail.points.size() == 1) {
                // El estallido, donde empezó
                trail.rings.add(new Ring(last.pos(), direction, now, 0.6, 3.8, 1.0f));
                trail.rings.add(new Ring(last.pos().add(direction.scale(0.8)), direction, now + 1.5, 0.5, 2.7, 0.9f));
            }
            trail.points.add(new Point(pos, now));
            for (double d = PUFF_SPACING - trail.sincePuff; d < length; d += PUFF_SPACING) {
                trail.puffs.add(new Point(last.pos().add(direction.scale(d)), now - 1.0 + d / length));
                trail.sincePuff = -d;
            }
            trail.sincePuff += length;
            trail.sinceRing += length;
            if (trail.sinceRing >= RING_SPACING) {
                trail.sinceRing = 0.0;
                trail.rings.add(new Ring(last.pos(), direction, now, 0.7, 2.1, 0.8f));
            }
        }
        // (y si el mundo cambia, su reloj salta)
        TRAILS.removeIf(t -> now - t.start > TRACK_TICKS + RING_LIFE + 3.0 || now < t.start);
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || TRAILS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = level.getGameTime() + partial;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        Matrix4f matrix = poseStack.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType puffs = FxRenderTypes.soft(PUFF);
        VertexConsumer buffer = buffers.getBuffer(puffs);
        for (Trail trail : TRAILS) {
            for (int i = 0; i < trail.puffs.size(); i++) {
                double old = (now - trail.puffs.get(i).time()) / PUFF_LIFE;
                if (old <= 0.05 || old >= 1.0) {
                    continue;
                }
                Vec3 p = trail.puffs.get(i).pos().subtract(camera);
                // (una más grande y otra más pequeña, alternas, y cada una girada a su manera)
                double size = (0.55 + 1.0 * DashWindFx.easeOut(old)) * (i % 2 == 0 ? 1.15 : 0.85);
                float alpha = (float) (0.42 * Math.pow(1.0 - old, 1.5) * Math.min(1.0, old * 8.0)) * near(p.x, p.y, p.z);
                DashWindFx.drawBillboard(buffer, matrix, p.x, p.y, p.z, event.getCamera().getLeftVector(), event.getCamera().getUpVector(), size,
                        i * 1.7 + old * 0.8, alpha);
            }
        }
        buffers.endBatch(puffs);
        RenderType tube = FxRenderTypes.soft(TUBE);
        buffer = buffers.getBuffer(tube);
        for (Trail trail : TRAILS) {
            List<Point> points = new ArrayList<>(trail.points);
            Entity entity = level.getEntity(trail.owner);
            if (entity != null && now - trail.start < TRACK_TICKS) {
                // (hasta donde está ahora mismo el cuerpo, entre tick y tick: el último punto apuntado va por delante de lo que se ve)
                points.set(points.size() - 1, new Point(middle(entity.getPosition(partial), entity), now));
            }
            drawTube(buffer, matrix, points, camera, now);
        }
        buffers.endBatch(tube);
        RenderType rings = FxRenderTypes.soft(RING);
        buffer = buffers.getBuffer(rings);
        for (Trail trail : TRAILS) {
            for (Ring ring : trail.rings) {
                drawRing(buffer, matrix, ring, camera, now);
            }
        }
        buffers.endBatch(rings);
    }

    // Dos direcciones perpendiculares a esa (para dibujar un círculo de cara a ella)
    private static Vec3[] across(Vec3 direction) {
        Vec3 a = direction.cross(Math.abs(direction.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize();
        return new Vec3[] { a, direction.cross(a) };
    }

    // Lo que está pegado a la cámara se apaga (en primera persona taparía la vista)
    private static float near(double x, double y, double z) {
        return Mth.clamp((float) ((Math.sqrt(x * x + y * y + z * z) - 1.0) / 2.0), 0.0f, 1.0f);
    }

    private static void drawTube(VertexConsumer buffer, Matrix4f matrix, List<Point> points, Vec3 camera, double now) {
        int count = points.size();
        if (count < 2) {
            return;
        }
        double[][][] circles = new double[count][SIDES + 1][];
        float[] alphas = new float[count];
        for (int i = 0; i < count; i++) {
            Vec3 along = points.get(Math.min(count - 1, i + 1)).pos().subtract(points.get(Math.max(0, i - 1)).pos());
            Vec3[] axes = across(along.lengthSqr() > 1.0E-6 ? along.normalize() : new Vec3(0.0, 0.0, 1.0));
            double old = Mth.clamp((now - points.get(i).time()) / TUBE_LIFE, 0.0, 1.0);
            // (junto al cuerpo nace estrecho y transparente, como la punta de un cometa)
            double head = Mth.clamp(old * 5.0, 0.0, 1.0);
            double radius = (0.35 + 0.55 * head) + 0.7 * DashWindFx.easeOut(old);
            alphas[i] = (float) (0.85 * head * Math.pow(1.0 - old, 1.2));
            for (int s = 0; s <= SIDES; s++) {
                double angle = s * Math.PI * 2.0 / SIDES;
                Vec3 p = points.get(i).pos().add(axes[0].scale(Math.cos(angle) * radius)).add(axes[1].scale(Math.sin(angle) * radius)).subtract(camera);
                circles[i][s] = new double[] { p.x, p.y, p.z };
            }
        }
        for (int i = 1; i < count; i++) {
            float u0 = 1.0f - (i - 1) / (float) (count - 1);
            float u1 = 1.0f - i / (float) (count - 1);
            for (int s = 0; s < SIDES; s++) {
                // (la textura, ida y vuelta: así no se nota dónde se junta)
                float v0 = zigzag(s * 2.0f * WRAPS / SIDES);
                float v1 = zigzag((s + 1) * 2.0f * WRAPS / SIDES);
                vertex(buffer, matrix, circles[i - 1][s], u0, v0, alphas[i - 1]);
                vertex(buffer, matrix, circles[i - 1][s + 1], u0, v1, alphas[i - 1]);
                vertex(buffer, matrix, circles[i][s + 1], u1, v1, alphas[i]);
                vertex(buffer, matrix, circles[i][s], u1, v0, alphas[i]);
            }
        }
    }

    private static float zigzag(float x) {
        float r = x % 2.0f;
        return r > 1.0f ? 2.0f - r : r;
    }

    private static void drawRing(VertexConsumer buffer, Matrix4f matrix, Ring ring, Vec3 camera, double now) {
        double progress = (now - ring.born()) / RING_LIFE;
        if (progress <= 0.0 || progress >= 1.0) {
            return;
        }
        double size = Mth.lerp(DashWindFx.easeOut(progress), ring.from(), ring.to());
        float alpha = (float) (ring.alpha() * Math.pow(1.0 - progress, 1.3) * Math.min(1.0, progress * 8.0));
        Vec3[] axes = across(ring.direction());
        Vec3 c = ring.center().subtract(camera);
        for (int i = 0; i < 4; i++) {
            double a = i == 0 || i == 3 ? -size : size;
            double b = i < 2 ? -size : size;
            Vec3 p = c.add(axes[0].scale(a)).add(axes[1].scale(b));
            vertex(buffer, matrix, new double[] { p.x, p.y, p.z }, a < 0.0 ? 0.0f : 1.0f, b < 0.0 ? 0.0f : 1.0f, alpha);
        }
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, double[] p, float u, float v, float alpha) {
        FxRenderTypes.vertex(buffer, matrix, p[0], p[1], p[2], u, v, 0.86f, 0.95f, 1.0f, alpha * near(p[0], p[1], p[2]));
    }
}
