package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import org.joml.Matrix4f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Estelas de viento HD (las mismas texturas que las estelas de los ataques de Comfy's Combat), en vez de partículas de
// Minecraft. Ahora mismo, las del doble salto: al empujar el aire hacia abajo con las manos, salen rachas de viento de las
// manos en diagonal hacia abajo y hacia fuera, otras más finas alrededor, unos hilos sueltos y dos ondas que se abren (a la
// altura de las manos y bajo los pies). Todo se queda donde se dio el salto: el jugador sube y el viento queda debajo.
// Solo es dibujo: cada jugador lo calcula en su ordenador (también para los saltos de los demás)
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class WindFx {
    private static final ResourceLocation[] TRAILS = { FxRenderTypes.texture("estela_0"), FxRenderTypes.texture("estela_1"),
            FxRenderTypes.texture("estela_2") };
    private static final ResourceLocation WISP = FxRenderTypes.texture("hilo");
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final ResourceLocation[] STRIP_TEXTURES = { TRAILS[0], TRAILS[1], TRAILS[2], WISP };
    // Puntos a lo largo de cada racha (más = más suave)
    private static final int SAMPLES = 14;
    // En primera persona tu propio viento se ve más tenue (lo tienes justo debajo de la cámara)
    private static final float FIRST_PERSON_ALPHA = 0.55f;

    // Una racha de viento: un recorrido fijo en el mundo, de "inicio" (junto al cuerpo) a "final" (lejos, abajo y afuera).
    // La punta lo recorre en "travel" ticks y la cola la sigue "lag" ticks después: cuando la alcanza, desaparece.
    // angle = dirección alrededor del jugador (radianes); twist = cuánto gira al bajar (remolino); r0/r1 = distancia al
    // centro al empezar y al acabar; y0/y1 = altura al empezar y al acabar (desde los pies); width = ancho (bloques)
    private record Streak(ResourceLocation texture, double angle, double twist, double r0, double r1, double y0, double y1,
            double width, double delay, double travel, double lag, float alpha, double phase) {
        double life() {
            return delay + lag + travel;
        }
    }

    // Una onda de aire: un anillo plano que se abre y se desvanece, a la altura "y" (desde los pies)
    private record Ring(double y, double r0, double r1, double delay, double life, float alpha, double rotation) {
    }

    private record Gust(int owner, Vec3 origin, double start, List<Streak> streaks, List<Ring> rings) {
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

    private static final List<Gust> GUSTS = new ArrayList<>();
    private static final Random RANDOM = new Random();

    // Golpes (abrir una puerta de un golpe): un destello de cara a la cámara y una onda de aire hacia donde va el golpe.
    // "normal" = hacia dónde va el golpe (horizontal); "rotation" = giro al azar del destello (así no sale siempre igual)
    private record Impact(int owner, Vec3 pos, Vec3 normal, double start, double rotation) {
    }

    private static final List<Impact> IMPACTS = new ArrayList<>();
    private static final ResourceLocation FLASH = FxRenderTypes.texture("impacto");
    // El hombro llega a la puerta 2 ticks después de empezar la animación (el mismo momento que el impact frame)
    private static final double IMPACT_DELAY_TICKS = MoveAnimator.DOOR_IMPACT_DELAY_TICKS;
    private static final double FLASH_TICKS = 6.0;
    private static final double IMPACT_RING_TICKS = 8.0;
    private static final double IMPACT_LIFE = IMPACT_DELAY_TICKS + Math.max(FLASH_TICKS, IMPACT_RING_TICKS);

    private WindFx() {
    }

    // El doble salto de un jugador (lo llama MoveAnimator al poner la animación: sirve para el tuyo y los de los demás)
    public static void doubleJump(AbstractClientPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // Ángulos alrededor del jugador: con este "yaw", (cos, sin) apunta a su izquierda; + PI, a su derecha; - PI/2, atrás
        double left = Math.toRadians(player.yBodyRot);
        // Todo el remolino gira hacia el mismo lado (al azar en cada salto)
        double swirl = RANDOM.nextBoolean() ? 1.0 : -1.0;
        List<Streak> streaks = new ArrayList<>();
        // Las dos principales salen de las manos (a los lados, un poco atrás) y bajan hacia fuera, adonde apuntan los brazos
        for (int side = 0; side < 2; side++) {
            double angle = side == 0 ? left - 0.3 : left + Math.PI + 0.3;
            streaks.add(new Streak(trail(), angle, swirl * 0.35, 0.42, 1.3, 0.8, -0.4, 0.32, 0.0, 5.0, 3.0, 0.8f,
                    RANDOM.nextDouble() * 6.0));
        }
        // Cuatro más finas alrededor del cuerpo, algo después
        for (int i = 0; i < 4; i++) {
            double angle = left + Math.PI / 4.0 + i * Math.PI / 2.0 + (RANDOM.nextDouble() - 0.5) * 0.5;
            streaks.add(new Streak(trail(), angle, swirl * (0.5 + RANDOM.nextDouble() * 0.3), 0.3 + RANDOM.nextDouble() * 0.1,
                    0.95 + RANDOM.nextDouble() * 0.3, 0.45 + RANDOM.nextDouble() * 0.35, -0.5 - RANDOM.nextDouble() * 0.25,
                    0.2 + RANDOM.nextDouble() * 0.06, 0.5 + RANDOM.nextDouble() * 0.8, 5.5, 3.0,
                    0.5f + RANDOM.nextFloat() * 0.15f, RANDOM.nextDouble() * 6.0));
        }
        // Hilos sueltos: finos, largos y más lentos (el aire que se va dispersando)
        for (int i = 0; i < 4; i++) {
            double angle = left + RANDOM.nextDouble() * Math.PI * 2.0;
            streaks.add(new Streak(WISP, angle, swirl * (0.7 + RANDOM.nextDouble() * 0.4), 0.25 + RANDOM.nextDouble() * 0.15,
                    1.1 + RANDOM.nextDouble() * 0.4, 0.6 + RANDOM.nextDouble() * 0.4, -0.7 - RANDOM.nextDouble() * 0.3, 0.07,
                    1.0 + RANDOM.nextDouble(), 7.0, 4.0, 0.5f, RANDOM.nextDouble() * 6.0));
        }
        List<Ring> rings = List.of(
                // El empujón de las manos
                new Ring(0.6, 0.35, 1.3, 0.0, 8.0, 0.55f, RANDOM.nextDouble() * Math.PI * 2.0),
                // Y el aire que llega abajo, más grande y un poco después
                new Ring(0.05, 0.3, 1.6, 1.5, 10.0, 0.4f, RANDOM.nextDouble() * Math.PI * 2.0));
        GUSTS.add(new Gust(player.getId(), player.position(), mc.level.getGameTime(), streaks, rings));
    }

    // El tajo al suelo del doble salto con el tridente (TridentJump): un abanico de rachas que baja por delante, del lado del arma al otro, y las ondas del
    // empujón contra el suelo ("down" bloques por debajo de los pies)
    public static void groundSlash(AbstractClientPlayer player, double down, double side) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        double front = Math.toRadians(player.yBodyRot) + Math.PI / 2.0;
        List<Streak> streaks = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            double u = i / 6.0;
            streaks.add(new Streak(i % 2 == 0 ? trail() : WISP, front + side * (1.5 - u * 0.25), -side * (2.9 + u * 0.3), 0.9 + u * 0.4, 1.4 + u * 0.6, 0.35 - u * 0.25,
                    -0.1 - u * 0.5, i % 2 == 0 ? 0.42 : 0.12, 1.0 + u, 4.0, 3.0, 0.85f - (float) u * 0.3f, RANDOM.nextDouble() * 6.0));
        }
        List<Ring> rings = List.of(new Ring(-down + 0.06, 0.4, 2.1, 2.5, 9.0, 0.75f, RANDOM.nextDouble() * Math.PI * 2.0),
                new Ring(0.05, 0.3, 1.2, 2.0, 7.0, 0.4f, RANDOM.nextDouble() * Math.PI * 2.0));
        GUSTS.add(new Gust(player.getId(), player.position(), mc.level.getGameTime(), streaks, rings));
    }

    // El golpe a una puerta (lo llama MoveAnimator al poner la animación: el tuyo y el de los demás). Sale delante del
    // jugador, a la altura del hombro, donde el hombro y el brazo dan con la puerta
    public static void doorBash(AbstractClientPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        Vec3 pos = player.position().add(forward.scale(0.6)).add(0.0, 1.3, 0.0);
        IMPACTS.add(new Impact(player.getId(), pos, forward, mc.level.getGameTime(), RANDOM.nextDouble() * Math.PI * 2.0));
    }

    // EL TRASERO AL SUELO contra el suelo: dos ondas grandes que se abren a ras de suelo y rachas que salen en todas direcciones
    public static void groundPound(AbstractClientPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        List<Streak> streaks = new ArrayList<>();
        int count = 12;
        for (int i = 0; i < count; i++) {
            double angle = (i + RANDOM.nextDouble() * 0.6) * Math.PI * 2.0 / count;
            boolean wisp = i % 3 == 2;
            streaks.add(new Streak(wisp ? WISP : trail(), angle, 0.15 * (RANDOM.nextDouble() - 0.5), 0.45, 2.3 + RANDOM.nextDouble() * 0.9, 0.12,
                    0.25 + RANDOM.nextDouble() * 0.45, wisp ? 0.08 : 0.34, RANDOM.nextDouble() * 0.5, 5.0, 3.5, 0.75f, RANDOM.nextDouble() * 6.0));
        }
        List<Ring> rings = List.of(new Ring(0.06, 0.4, 3.2, 0.0, 9.0, 0.8f, RANDOM.nextDouble() * Math.PI * 2.0),
                new Ring(0.12, 0.3, 2.1, 1.5, 9.0, 0.6f, RANDOM.nextDouble() * Math.PI * 2.0));
        GUSTS.add(new Gust(player.getId(), player.position(), mc.level.getGameTime(), streaks, rings));
    }

    private static ResourceLocation trail() {
        return TRAILS[RANDOM.nextInt(TRAILS.length)];
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (GUSTS.isEmpty() && IMPACTS.isEmpty())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            GUSTS.clear();
            IMPACTS.clear();
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = level.getGameTime() + partialTick;
        Iterator<Gust> iterator = GUSTS.iterator();
        while (iterator.hasNext()) {
            Gust gust = iterator.next();
            double age = now - gust.start();
            // Si el mundo cambia (otra dimensión, otra partida) el tiempo del mundo salta: también se borra
            if (age > gust.life() + 1.0 || age < -40.0) {
                iterator.remove();
            }
        }
        IMPACTS.removeIf(impact -> now - impact.start() > IMPACT_LIFE + 1.0 || now - impact.start() < -40.0);
        if (GUSTS.isEmpty() && IMPACTS.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int localId = mc.player != null ? mc.player.getId() : -1;
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        renderImpacts(event, buffers, poseStack, camera, now);

        // Una pasada por textura (así se dibujan juntas todas las que la comparten)
        for (ResourceLocation texture : STRIP_TEXTURES) {
            VertexConsumer buffer = null;
            for (Gust gust : GUSTS) {
                float dim = firstPerson && gust.owner() == localId ? FIRST_PERSON_ALPHA : 1.0f;
                Vec3 cameraLocal = camera.subtract(gust.origin());
                for (Streak streak : gust.streaks()) {
                    if (streak.texture() != texture) {
                        continue;
                    }
                    double age = now - gust.start() - streak.delay();
                    if (age <= 0.0 || age >= streak.lag() + streak.travel()) {
                        continue;
                    }
                    if (buffer == null) {
                        buffer = buffers.getBuffer(FxRenderTypes.soft(texture));
                    }
                    poseStack.pushPose();
                    poseStack.translate(gust.origin().x - camera.x, gust.origin().y - camera.y, gust.origin().z - camera.z);
                    drawStreak(buffer, poseStack.last().pose(), streak, age, dim, cameraLocal);
                    poseStack.popPose();
                }
            }
            if (buffer != null) {
                buffers.endBatch(FxRenderTypes.soft(texture));
            }
        }

        VertexConsumer ringBuffer = null;
        for (Gust gust : GUSTS) {
            float dim = firstPerson && gust.owner() == localId ? FIRST_PERSON_ALPHA : 1.0f;
            for (Ring ring : gust.rings()) {
                double age = now - gust.start() - ring.delay();
                if (age <= 0.0 || age >= ring.life()) {
                    continue;
                }
                if (ringBuffer == null) {
                    ringBuffer = buffers.getBuffer(FxRenderTypes.soft(RING));
                }
                poseStack.pushPose();
                poseStack.translate(gust.origin().x - camera.x, gust.origin().y - camera.y, gust.origin().z - camera.z);
                drawRing(ringBuffer, poseStack.last().pose(), ring, age / ring.life(), dim);
                poseStack.popPose();
            }
        }
        if (ringBuffer != null) {
            buffers.endBatch(FxRenderTypes.soft(RING));
        }
    }

    // Los golpes: primero los destellos (suman luz) y luego las ondas (aire translúcido)
    private static void renderImpacts(RenderLevelStageEvent event, MultiBufferSource.BufferSource buffers, PoseStack poseStack,
            Vec3 camera, double now) {
        if (IMPACTS.isEmpty()) {
            return;
        }
        org.joml.Vector3f left = event.getCamera().getLeftVector();
        org.joml.Vector3f up = event.getCamera().getUpVector();
        VertexConsumer flashBuffer = null;
        for (Impact impact : IMPACTS) {
            double age = now - impact.start() - IMPACT_DELAY_TICKS;
            if (age <= 0.0 || age >= FLASH_TICKS) {
                continue;
            }
            if (flashBuffer == null) {
                flashBuffer = buffers.getBuffer(FxRenderTypes.glow(FLASH));
            }
            double progress = age / FLASH_TICKS;
            // Aparece de golpe, crece un poco y se apaga
            double size = 0.45 + 0.55 * easeOut(Math.min(1.0, age / 2.5));
            float alpha = (float) Math.pow(1.0 - progress, 1.5);
            poseStack.pushPose();
            poseStack.translate(impact.pos().x - camera.x, impact.pos().y - camera.y, impact.pos().z - camera.z);
            drawBillboard(flashBuffer, poseStack.last().pose(), left, up, size, impact.rotation(), alpha);
            poseStack.popPose();
        }
        if (flashBuffer != null) {
            buffers.endBatch(FxRenderTypes.glow(FLASH));
        }
        VertexConsumer ringBuffer = null;
        for (Impact impact : IMPACTS) {
            double age = now - impact.start() - IMPACT_DELAY_TICKS;
            if (age <= 0.0 || age >= IMPACT_RING_TICKS) {
                continue;
            }
            if (ringBuffer == null) {
                ringBuffer = buffers.getBuffer(FxRenderTypes.soft(RING));
            }
            double progress = age / IMPACT_RING_TICKS;
            double size = 0.3 + 1.0 * easeOut(progress);
            float alpha = 0.6f * (float) Math.pow(1.0 - progress, 1.3);
            // El anillo de cara a hacia donde va el golpe: sus dos ejes son "de lado" (horizontal) y "arriba"
            Vec3 side = new Vec3(-impact.normal().z, 0.0, impact.normal().x);
            Vec3 center = impact.pos().add(impact.normal().scale(0.15 + 0.3 * progress));
            poseStack.pushPose();
            poseStack.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
            Matrix4f matrix = poseStack.last().pose();
            FxRenderTypes.vertex(ringBuffer, matrix, -side.x * size, -size, -side.z * size, 0.0f, 0.0f, alpha);
            FxRenderTypes.vertex(ringBuffer, matrix, side.x * size, -size, side.z * size, 1.0f, 0.0f, alpha);
            FxRenderTypes.vertex(ringBuffer, matrix, side.x * size, size, side.z * size, 1.0f, 1.0f, alpha);
            FxRenderTypes.vertex(ringBuffer, matrix, -side.x * size, size, -side.z * size, 0.0f, 1.0f, alpha);
            poseStack.popPose();
        }
        if (ringBuffer != null) {
            buffers.endBatch(FxRenderTypes.soft(RING));
        }
    }

    // Un cuadrado de cara a la cámara (con sus vectores "izquierda" y "arriba"), girado "rotation" sobre sí mismo
    private static void drawBillboard(VertexConsumer buffer, Matrix4f matrix, org.joml.Vector3f left, org.joml.Vector3f up,
            double size, double rotation, float alpha) {
        double cos = Math.cos(rotation) * size;
        double sin = Math.sin(rotation) * size;
        // Los dos ejes del cuadrado, ya girados
        double ax = left.x() * cos + up.x() * sin;
        double ay = left.y() * cos + up.y() * sin;
        double az = left.z() * cos + up.z() * sin;
        double bx = -left.x() * sin + up.x() * cos;
        double by = -left.y() * sin + up.y() * cos;
        double bz = -left.z() * sin + up.z() * cos;
        FxRenderTypes.vertex(buffer, matrix, -ax - bx, -ay - by, -az - bz, 0.0f, 0.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, ax - bx, ay - by, az - bz, 1.0f, 0.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, ax + bx, ay + by, az + bz, 1.0f, 1.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, -ax + bx, -ay + by, -az + bz, 0.0f, 1.0f, alpha);
    }

    // Un punto del recorrido de una racha (s = 0 al empezar, 1 al acabar), relativo a donde se dio el salto. Baja girando
    // un poco (remolino), se abre hacia fuera y ondula (no es una línea perfecta)
    private static double[] pointAt(Streak streak, double s) {
        double angle = streak.angle() + streak.twist() * s;
        double radius = streak.r0() + (streak.r1() - streak.r0()) * s + Math.sin(s * 5.0 + streak.phase()) * 0.05 * s;
        double y = streak.y0() + (streak.y1() - streak.y0()) * s;
        return new double[] { Math.cos(angle) * radius, y, Math.sin(angle) * radius };
    }

    // Lo visible de la racha va de la cola a la punta. Las dos frenan al final (empuje fuerte que se apaga)
    private static void drawStreak(VertexConsumer buffer, Matrix4f matrix, Streak streak, double age, float dim, Vec3 cameraLocal) {
        double head = easeOut(Mth.clamp(age / streak.travel(), 0.0, 1.0));
        double tail = easeOut(Mth.clamp((age - streak.lag()) / streak.travel(), 0.0, 1.0));
        if (head - tail < 1.0E-3) {
            return;
        }
        // Entra en un tick y se apaga del todo mientras la cola se recoge
        float fade = (float) Math.min(1.0, age) * (float) (1.0 - Mth.clamp((age - streak.travel()) / streak.lag(), 0.0, 1.0) * 0.6);
        double[][] points = new double[SAMPLES + 1][];
        for (int k = 0; k <= SAMPLES; k++) {
            points[k] = pointAt(streak, head - (head - tail) * k / SAMPLES);
        }
        // Una tira de cara a la cámara que pasa por esos puntos, más estrecha hacia la cola. La textura va a lo largo (u:
        // 0 en la punta, 1 en la cola) y a lo ancho (v)
        double[] prevA = null;
        double[] prevB = null;
        float prevU = 0.0f;
        float alphaBase = streak.alpha() * dim * fade;
        for (int k = 0; k <= SAMPLES; k++) {
            double[] p = points[k];
            double[] from = points[Math.max(0, k - 1)];
            double[] to = points[Math.min(SAMPLES, k + 1)];
            double tx = to[0] - from[0];
            double ty = to[1] - from[1];
            double tz = to[2] - from[2];
            double vx = cameraLocal.x - p[0];
            double vy = cameraLocal.y - p[1];
            double vz = cameraLocal.z - p[2];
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
            float u = (float) k / SAMPLES;
            double half = streak.width() * 0.5 * (1.0 - 0.45 * u) / length;
            double[] a = { p[0] - sx * half, p[1] - sy * half, p[2] - sz * half };
            double[] b = { p[0] + sx * half, p[1] + sy * half, p[2] + sz * half };
            if (prevA != null) {
                FxRenderTypes.vertex(buffer, matrix, prevA[0], prevA[1], prevA[2], prevU, 0.0f, alphaBase);
                FxRenderTypes.vertex(buffer, matrix, prevB[0], prevB[1], prevB[2], prevU, 1.0f, alphaBase);
                FxRenderTypes.vertex(buffer, matrix, b[0], b[1], b[2], u, 1.0f, alphaBase);
                FxRenderTypes.vertex(buffer, matrix, a[0], a[1], a[2], u, 0.0f, alphaBase);
            }
            prevA = a;
            prevB = b;
            prevU = u;
        }
    }

    // Un anillo plano (horizontal) que se abre rápido y se desvanece. Girado al azar: la onda está rota a trozos y así no
    // sale siempre igual
    private static void drawRing(VertexConsumer buffer, Matrix4f matrix, Ring ring, double progress, float dim) {
        double size = ring.r0() + (ring.r1() - ring.r0()) * easeOut(progress);
        float alpha = ring.alpha() * dim * (float) Math.pow(1.0 - progress, 1.3) * (float) Math.min(1.0, progress * 8.0);
        double cos = Math.cos(ring.rotation()) * size;
        double sin = Math.sin(ring.rotation()) * size;
        // Las cuatro esquinas del cuadrado que lleva el anillo dibujado, giradas
        FxRenderTypes.vertex(buffer, matrix, -cos + sin, ring.y(), -sin - cos, 0.0f, 0.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, cos + sin, ring.y(), sin - cos, 1.0f, 0.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, cos - sin, ring.y(), sin + cos, 1.0f, 1.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, -cos - sin, ring.y(), -sin + cos, 0.0f, 1.0f, alpha);
    }

    private static double easeOut(double p) {
        double q = 1.0 - p;
        return 1.0 - q * q * q;
    }
}
