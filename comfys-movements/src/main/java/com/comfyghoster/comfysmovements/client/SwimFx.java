package com.comfyghoster.comfysmovements.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.joml.Matrix4f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Las estelas del nado, HD (las mismas texturas que WindFx, teñidas de azul claro y blanco, como el agua) en vez de partículas:
// - estelas finas que van dejando atrás las manos, los pies y la cadera mientras se nada rápido (y al planear tras un dash)
// - el dash: un anillo plano que sale de los pies, pequeño al principio, y se va abriendo hasta desaparecer (otro más flojo
//   detrás), más rachas de agua que se quedan atrás donde se dio el impulso, como las del doble salto (WindFx)
// - el salto de delfín: además, unas ondas horizontales sobre la superficie por donde se sale
// - unas pocas burbujas (las de Minecraft, baratas)
// Solo es dibujo: cada jugador lo calcula en su ordenador, también para lo que hacen los demás (con la opción swimEffects)
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class SwimFx {
    private static final ResourceLocation[] TRAILS = { FxRenderTypes.texture("estela_0"), FxRenderTypes.texture("estela_1"),
            FxRenderTypes.texture("estela_2") };
    private static final ResourceLocation WISP = FxRenderTypes.texture("hilo");
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final ResourceLocation[] STRIP_TEXTURES = { TRAILS[0], TRAILS[1], TRAILS[2], WISP };
    // Azul muy claro y blanco
    private static final float[] WATER = { 0.70f, 0.90f, 1.0f };
    private static final float[] FOAM = { 1.0f, 1.0f, 1.0f };
    // Puntos (ticks) que recuerda cada estela: más = más larga
    private static final int RIBBON_POINTS = 14;
    // Cuántos puntos pierde por tick una estela cuando ya no se nada rápido (se recoge)
    private static final int RIBBON_SHRINK = 2;
    private static final int SAMPLES = 12;
    // En primera persona tus propias estelas se ven más tenues (las tienes pegadas a la cámara)
    private static final float FIRST_PERSON_ALPHA = 0.5f;
    private static final Random RANDOM = new Random();

    // Una estela que sigue a una pieza (mano, pie, cadera): los puntos por los que ha pasado, el más reciente primero
    private static final class Ribbon {
        final ArrayDeque<Vec3> points = new ArrayDeque<>();

        void push(Vec3 point) {
            points.addFirst(point);
            while (points.size() > RIBBON_POINTS) {
                points.removeLast();
            }
        }

        void shrink() {
            for (int i = 0; i < RIBBON_SHRINK && !points.isEmpty(); i++) {
                points.removeLast();
            }
        }
    }

    // Ancho en la cabeza y en la cola (bloques), opacidad y textura de cada una de las cinco estelas de un nadador
    // (mano derecha, mano izquierda, pie derecho, pie izquierdo, cadera)
    private static final double[] RIBBON_WIDTH = { 0.13, 0.13, 0.17, 0.17, 0.34 };
    private static final float[] RIBBON_ALPHA = { 0.6f, 0.6f, 0.5f, 0.5f, 0.32f };
    private static final Map<Integer, Ribbon[]> RIBBONS = new HashMap<>();

    // Una racha de agua del dash: se queda donde se dio el impulso, saliendo del cuerpo hacia atrás (contra "dir") con un pequeño remolino.
    // La punta la recorre en "travel" ticks y la cola la sigue "lag" ticks después: cuando la alcanza, desaparece (como en WindFx)
    private record Streak(ResourceLocation texture, double angle, double twist, double r0, double r1, double offset, double length,
            double width, double delay, double travel, double lag, float alpha, boolean foam) {
        double life() {
            return delay + lag + travel;
        }
    }

    // Un anillo plano que se abre y se desvanece, de cara a "normal"
    private record Ring(Vec3 center, Vec3 normal, double r0, double r1, double delay, double life, float alpha, double rotation) {
    }

    private record Burst(int owner, Vec3 origin, Vec3 dir, double start, List<Streak> streaks, List<Ring> rings) {
        double life() {
            double life = 0.0;
            for (Streak s : streaks) {
                life = Math.max(life, s.life());
            }
            for (Ring r : rings) {
                life = Math.max(life, r.delay() + r.life());
            }
            return life;
        }
    }

    private static final List<Burst> BURSTS = new ArrayList<>();

    // Un trozo de cinta ya calculada: sus puntos (relativos a la cámara), cuánto mide de ancho en la cabeza y en la cola...
    private record Strip(ResourceLocation texture, Vec3[] points, double headWidth, double tailWidth, float alpha, float[] color,
            double tailFade) {
    }

    private SwimFx() {
    }

    // El dash o el salto de delfín de un jugador (lo llama MoveAnimator.play: el tuyo y el de los demás)
    public static void onMove(AbstractClientPlayer player, Move move) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !Config.SWIM_EFFECTS.get()) {
            return;
        }
        Vec3 dir = player.getLookAngle();
        Vec3 center = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
        double swirl = RANDOM.nextBoolean() ? 1.0 : -1.0;

        List<Streak> streaks = new ArrayList<>();
        // Ocho rachas alrededor del cuerpo (anchas, con textura de estela) y cuatro hilos finos
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4.0 + (RANDOM.nextDouble() - 0.5) * 0.5;
            streaks.add(new Streak(TRAILS[RANDOM.nextInt(TRAILS.length)], angle, swirl * (0.4 + RANDOM.nextDouble() * 0.6),
                    0.12 + RANDOM.nextDouble() * 0.12, 0.4 + RANDOM.nextDouble() * 0.35, 0.1 + RANDOM.nextDouble() * 0.5,
                    1.8 + RANDOM.nextDouble() * 1.6, 0.2 + RANDOM.nextDouble() * 0.1, RANDOM.nextDouble() * 1.5, 6.0, 3.5,
                    0.42f + RANDOM.nextFloat() * 0.15f, i % 3 == 0));
        }
        for (int i = 0; i < 4; i++) {
            streaks.add(new Streak(WISP, RANDOM.nextDouble() * Math.PI * 2.0, swirl * (0.6 + RANDOM.nextDouble() * 0.5),
                    0.15 + RANDOM.nextDouble() * 0.15, 0.55 + RANDOM.nextDouble() * 0.3, 0.2 + RANDOM.nextDouble() * 0.4,
                    2.4 + RANDOM.nextDouble() * 1.2, 0.07, 0.8 + RANDOM.nextDouble() * 1.2, 7.0, 4.0, 0.5f, true));
        }

        List<Ring> rings = new ArrayList<>();
        // El anillo de los pies (pequeño al principio) y otro más flojo detrás
        rings.add(new Ring(center.subtract(dir.scale(0.6)), dir, 0.12, 1.5, 0.0, 14.0, 0.75f, RANDOM.nextDouble() * Math.PI * 2.0));
        rings.add(new Ring(center.subtract(dir.scale(1.1)), dir, 0.1, 1.1, 3.0, 12.0, 0.4f, RANDOM.nextDouble() * Math.PI * 2.0));
        if (move == Move.DOLPHIN_LEAP) {
            // Ondas horizontales en la superficie, por donde sale
            double surface = SwimController.surfaceY(level, player.getX(), player.getEyeY(), player.getZ(), 4.0);
            if (!Double.isNaN(surface)) {
                Vec3 at = new Vec3(player.getX(), surface + 0.03, player.getZ());
                Vec3 up = new Vec3(0.0, 1.0, 0.0);
                rings.add(new Ring(at, up, 0.3, 2.4, 0.0, 16.0, 0.7f, RANDOM.nextDouble() * Math.PI * 2.0));
                rings.add(new Ring(at.add(0.0, 0.01, 0.0), up, 0.2, 3.3, 3.0, 18.0, 0.4f, RANDOM.nextDouble() * Math.PI * 2.0));
            }
        }
        BURSTS.add(new Burst(player.getId(), center, dir, level.getGameTime(), streaks, rings));
        // Unas burbujas (solo si hay agua alrededor)
        if (level.getFluidState(BlockPos.containing(center)).is(FluidTags.WATER)) {
            for (int i = 0; i < 8; i++) {
                level.addParticle(ParticleTypes.BUBBLE, center.x + (RANDOM.nextDouble() - 0.5) * 0.7, center.y + (RANDOM.nextDouble() - 0.5) * 0.5,
                        center.z + (RANDOM.nextDouble() - 0.5) * 0.7, -dir.x * 0.12, -dir.y * 0.12 + 0.03, -dir.z * 0.12);
            }
        }
    }

    // Cada tick (lo llama MovementController): apunta por dónde pasan las manos y los pies de quien nada rápido, y suelta unas burbujas
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            RIBBONS.clear();
            BURSTS.clear();
            return;
        }
        boolean enabled = Config.SWIM_EFFECTS.get();
        for (AbstractClientPlayer player : level.players()) {
            Vec3[] anchors = enabled ? SwimAnimator.anchors(player) : null;
            // Sumergiéndose a pico: una columna de burbujas que se queda atrás
            if (enabled && SwimAnimator.isSinking(player)) {
                for (int i = 0; i < 4; i++) {
                    level.addParticle(ParticleTypes.BUBBLE, player.getRandomX(0.7), player.getY() + 1.0 + RANDOM.nextDouble() * 1.1, player.getRandomZ(0.7), 0.0, 0.12, 0.0);
                }
            }
            Ribbon[] ribbons = RIBBONS.get(player.getId());
            if (anchors != null) {
                if (ribbons == null) {
                    ribbons = new Ribbon[anchors.length];
                    for (int i = 0; i < ribbons.length; i++) {
                        ribbons[i] = new Ribbon();
                    }
                    RIBBONS.put(player.getId(), ribbons);
                }
                for (int i = 0; i < ribbons.length; i++) {
                    ribbons[i].push(anchors[i]);
                }
                // Con la cabeza bajo el agua, una burbuja de vez en cuando por detrás de los pies
                if (player.isUnderWater() && level.getGameTime() % 4 == 0) {
                    Vec3 foot = anchors[2 + RANDOM.nextInt(2)];
                    level.addParticle(ParticleTypes.BUBBLE, foot.x, foot.y, foot.z, 0.0, 0.04, 0.0);
                }
            } else if (ribbons != null) {
                boolean any = false;
                for (Ribbon ribbon : ribbons) {
                    ribbon.shrink();
                    any |= !ribbon.points.isEmpty();
                }
                if (!any) {
                    RIBBONS.remove(player.getId());
                }
            }
        }
        // Estelas de jugadores que ya no están a la vista
        RIBBONS.keySet().removeIf(id -> !(level.getEntity(id) instanceof AbstractClientPlayer));
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (RIBBONS.isEmpty() && BURSTS.isEmpty())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            RIBBONS.clear();
            BURSTS.clear();
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = level.getGameTime() + partialTick;
        // Si el mundo cambia (otra dimensión, otra partida) el tiempo del mundo salta: también se borra
        BURSTS.removeIf(burst -> now - burst.start() > burst.life() + 1.0 || now - burst.start() < -40.0);
        if (RIBBONS.isEmpty() && BURSTS.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int localId = mc.player != null ? mc.player.getId() : -1;
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Primero se calculan todas las cintas (estelas de manos y pies y rachas del dash) y luego se dibujan juntas por textura
        List<Strip> strips = new ArrayList<>();
        for (Map.Entry<Integer, Ribbon[]> entry : RIBBONS.entrySet()) {
            Entity owner = level.getEntity(entry.getKey());
            float dim = firstPerson && owner != null && owner.getId() == localId ? FIRST_PERSON_ALPHA : 1.0f;
            Ribbon[] ribbons = entry.getValue();
            for (int i = 0; i < ribbons.length; i++) {
                Strip strip = ribbonStrip(ribbons[i], i, camera, partialTick, dim);
                if (strip != null) {
                    strips.add(strip);
                }
            }
        }
        for (Burst burst : BURSTS) {
            float dim = firstPerson && burst.owner() == localId ? FIRST_PERSON_ALPHA : 1.0f;
            for (Streak streak : burst.streaks()) {
                double age = now - burst.start() - streak.delay();
                if (age > 0.0 && age < streak.lag() + streak.travel()) {
                    Strip strip = streakStrip(burst, streak, age, camera, dim);
                    if (strip != null) {
                        strips.add(strip);
                    }
                }
            }
        }

        if (!strips.isEmpty()) {
            for (ResourceLocation texture : STRIP_TEXTURES) {
                VertexConsumer buffer = null;
                for (Strip strip : strips) {
                    if (strip.texture() != texture) {
                        continue;
                    }
                    if (buffer == null) {
                        buffer = buffers.getBuffer(FxRenderTypes.soft(texture));
                    }
                    poseStack.pushPose();
                    drawStrip(buffer, poseStack.last().pose(), strip);
                    poseStack.popPose();
                }
                if (buffer != null) {
                    buffers.endBatch(FxRenderTypes.soft(texture));
                }
            }
        }

        VertexConsumer ringBuffer = null;
        for (Burst burst : BURSTS) {
            float dim = firstPerson && burst.owner() == localId ? FIRST_PERSON_ALPHA : 1.0f;
            for (Ring ring : burst.rings()) {
                double age = now - burst.start() - ring.delay();
                if (age <= 0.0 || age >= ring.life()) {
                    continue;
                }
                if (ringBuffer == null) {
                    ringBuffer = buffers.getBuffer(FxRenderTypes.soft(RING));
                }
                poseStack.pushPose();
                drawRing(ringBuffer, poseStack.last().pose(), ring, age / ring.life(), dim, camera);
                poseStack.popPose();
            }
        }
        if (ringBuffer != null) {
            buffers.endBatch(FxRenderTypes.soft(RING));
        }
    }

    // La cinta de una estela de mano, pie o cadera: por los puntos por los que pasó. El primero se interpola entre los dos últimos ticks
    // para ir pegado al cuerpo (que Minecraft dibuja entre un tick y el siguiente)
    private static Strip ribbonStrip(Ribbon ribbon, int index, Vec3 camera, float partialTick, float dim) {
        if (ribbon.points.size() < 3) {
            return null;
        }
        // El primero (el más reciente) va primero en la lista; los demás, cada vez más viejos
        List<Vec3> history = new ArrayList<>(ribbon.points);
        Vec3[] points = new Vec3[history.size()];
        points[0] = history.get(1).lerp(history.get(0), partialTick).subtract(camera);
        for (int k = 1; k < points.length; k++) {
            points[k] = history.get(k).subtract(camera);
        }
        float[] color = index == 4 ? WATER : (index < 2 ? FOAM : WATER);
        ResourceLocation texture = index == 4 ? TRAILS[0] : index < 2 ? TRAILS[1 + (index % 2)] : WISP;
        return new Strip(texture, points, RIBBON_WIDTH[index], RIBBON_WIDTH[index] * 0.15, RIBBON_ALPHA[index] * dim, color, 1.0);
    }

    // La cinta de una racha del dash: la parte visible va de la cola a la punta, y las dos frenan al final (como en WindFx)
    private static Strip streakStrip(Burst burst, Streak streak, double age, Vec3 camera, float dim) {
        double head = easeOut(Mth.clamp(age / streak.travel(), 0.0, 1.0));
        double tail = easeOut(Mth.clamp((age - streak.lag()) / streak.travel(), 0.0, 1.0));
        if (head - tail < 1.0E-3) {
            return null;
        }
        float fade = (float) Math.min(1.0, age) * (float) (1.0 - Mth.clamp((age - streak.travel()) / streak.lag(), 0.0, 1.0) * 0.6);
        Vec3 dir = burst.dir();
        Vec3 side = Math.abs(dir.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 p = dir.cross(side).normalize();
        Vec3 q = dir.cross(p).normalize();
        Vec3[] points = new Vec3[SAMPLES + 1];
        for (int k = 0; k <= SAMPLES; k++) {
            double s = head - (head - tail) * k / SAMPLES;
            double angle = streak.angle() + streak.twist() * s;
            double radius = streak.r0() + (streak.r1() - streak.r0()) * s;
            Vec3 around = p.scale(Math.cos(angle) * radius).add(q.scale(Math.sin(angle) * radius));
            points[k] = burst.origin().subtract(dir.scale(streak.offset() + streak.length() * s)).add(around).subtract(camera);
        }
        return new Strip(streak.texture(), points, streak.width(), streak.width() * 0.55, streak.alpha() * dim * fade,
                streak.foam() ? FOAM : WATER, 0.0);
    }

    // Una cinta de cara a la cámara que pasa por los puntos del Strip (relativos a la cámara, que está en el origen). La textura
    // va a lo largo (u: 0 en la cabeza, 1 en la cola) y a lo ancho (v)
    private static void drawStrip(VertexConsumer buffer, Matrix4f matrix, Strip strip) {
        Vec3[] points = strip.points();
        int last = points.length - 1;
        double[] prevA = null;
        double[] prevB = null;
        float prevU = 0.0f;
        float prevAlpha = 0.0f;
        float[] c = strip.color();
        for (int k = 0; k <= last; k++) {
            Vec3 p = points[k];
            Vec3 from = points[Math.max(0, k - 1)];
            Vec3 to = points[Math.min(last, k + 1)];
            double tx = to.x - from.x;
            double ty = to.y - from.y;
            double tz = to.z - from.z;
            // Hacia la cámara (que está en el origen)
            double vx = -p.x;
            double vy = -p.y;
            double vz = -p.z;
            double sx = ty * vz - tz * vy;
            double sy = tz * vx - tx * vz;
            double sz = tx * vy - ty * vx;
            double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (length < 1.0E-7) {
                sx = 1.0;
                sy = 0.0;
                sz = 0.0;
                length = 1.0;
            }
            float u = (float) k / last;
            double half = Mth.lerp(u, strip.headWidth(), strip.tailWidth()) * 0.5 / length;
            double[] a = { p.x - sx * half, p.y - sy * half, p.z - sz * half };
            double[] b = { p.x + sx * half, p.y + sy * half, p.z + sz * half };
            // La cola se desvanece del todo (estelas) o solo un poco (rachas)
            float alpha = strip.alpha() * (float) (1.0 - strip.tailFade() * Math.pow(u, 1.2) * 0.95);
            if (prevA != null) {
                FxRenderTypes.vertex(buffer, matrix, prevA[0], prevA[1], prevA[2], prevU, 0.0f, c[0], c[1], c[2], prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, prevB[0], prevB[1], prevB[2], prevU, 1.0f, c[0], c[1], c[2], prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, b[0], b[1], b[2], u, 1.0f, c[0], c[1], c[2], alpha);
                FxRenderTypes.vertex(buffer, matrix, a[0], a[1], a[2], u, 0.0f, c[0], c[1], c[2], alpha);
            }
            prevA = a;
            prevB = b;
            prevU = u;
            prevAlpha = alpha;
        }
    }

    // Un anillo plano, de cara a su "normal", que se abre rápido y se desvanece. Girado al azar: la onda está rota a trozos y así no
    // sale siempre igual
    private static void drawRing(VertexConsumer buffer, Matrix4f matrix, Ring ring, double progress, float dim, Vec3 camera) {
        double size = ring.r0() + (ring.r1() - ring.r0()) * easeOut(progress);
        float alpha = ring.alpha() * dim * (float) Math.pow(1.0 - progress, 1.3) * (float) Math.min(1.0, progress * 8.0);
        Vec3 normal = ring.normal();
        Vec3 side = Math.abs(normal.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 u = normal.cross(side).normalize();
        Vec3 v = normal.cross(u).normalize();
        double cos = Math.cos(ring.rotation()) * size;
        double sin = Math.sin(ring.rotation()) * size;
        // Los dos ejes del cuadrado que lleva el anillo dibujado, ya girados
        Vec3 ax = u.scale(cos).add(v.scale(sin));
        Vec3 ay = u.scale(-sin).add(v.scale(cos));
        Vec3 c = ring.center().subtract(camera);
        float[] color = WATER;
        corner(buffer, matrix, c.subtract(ax).subtract(ay), 0.0f, 0.0f, color, alpha);
        corner(buffer, matrix, c.add(ax).subtract(ay), 1.0f, 0.0f, color, alpha);
        corner(buffer, matrix, c.add(ax).add(ay), 1.0f, 1.0f, color, alpha);
        corner(buffer, matrix, c.subtract(ax).add(ay), 0.0f, 1.0f, color, alpha);
    }

    private static void corner(VertexConsumer buffer, Matrix4f matrix, Vec3 p, float u, float v, float[] color, float alpha) {
        FxRenderTypes.vertex(buffer, matrix, p.x, p.y, p.z, u, v, color[0], color[1], color[2], alpha);
    }

    private static double easeOut(double p) {
        double q = 1.0 - p;
        return 1.0 - q * q * q;
    }
}
