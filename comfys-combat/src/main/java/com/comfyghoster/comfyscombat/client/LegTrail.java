package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Matrix4f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// La estela de los barridos de pierna (estilo ágil), como la del giro de espada (SpinTrail) pero a ras de suelo o a la altura de la
// pierna, y lo que pasa a la vez:
// - una banda luminosa que sigue a la pierna: su borde delantero recorre el arco y detrás deja una cola que se difumina
// - en los barridos que arrastran por el suelo: la sombra en el suelo blando (SweepMarks), el remolino de Rustling Leaves si está
//   instalado (LeavesCompat) y un aviso (LegSweepEvents) para que otros mods levanten hojas
// Se calcula en cada cliente cuando ve empezar el golpe (también para otros jugadores).
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class LegTrail {
    // (Algo menos que antes: ahora la banda tiene 3 capas que se suman y el centro brilla igual)
    static final float MAX_ALPHA = 0.36f;
    // Trozos de la estela en grados (más pequeños = más suave) y grados que tarda en llegar a toda su opacidad desde la punta
    static final double STEP_DEGREES = 4.0;
    private static final double HEAD_SOFT_DEGREES = 16.0;
    // Altura de cada capa respecto a la del arco y su opacidad relativa
    static final double[] LAYER_HEIGHTS = { -0.14, 0.0, 0.14 };
    static final float[] LAYER_WEIGHTS = { 0.4f, 1.0f, 0.4f };
    // Franjas de dentro (0) a fuera (1) y su opacidad: sube desde 0, el máximo cerca del exterior (así se sigue leyendo el
    // alcance) y vuelve a 0 en el borde
    static final double[] RING_POSITIONS = { 0.0, 0.3, 0.72, 1.0 };
    static final float[] RING_WEIGHTS = { 0.0f, 0.6f, 1.0f, 0.0f };
    // Ticks que tarda en desvanecerse la estela al acabar el arco
    private static final float FADE_TICKS = 6.0f;

    // Un arco de estela: empieza "delay" ticks después del golpe y dura "duration"; va de "from" a "to" (grados a la izquierda
    // de hacia donde mira el cuerpo; negativo = a la derecha), con una cola de "tail" grados. "leaves" = levanta hojas
    private record Arc(int delay, int duration, double from, double to, double height, double inner, double outer, double tail,
            boolean trail, double leavesRadius) {
    }

    private static Arc[] arcsOf(Strike strike) {
        return switch (strike) {
            // A ras de suelo, de derecha a izquierda; arrastra las hojas
            case LOW_SWEEP -> new Arc[] { new Arc(2, 3, -50, 85, 0.12, 0.5, 1.9, 110, true, 2.6) };
            // A la altura del muslo
            case ROUNDHOUSE -> new Arc[] { new Arc(2, 3, -50, 65, 0.9, 0.6, 2.1, 90, true, 0) };
            // Vuelta entera, baja
            case SPIN_SWEEP -> new Arc[] { new Arc(1, 5, 0, 360, 0.3, 0.5, 2.2, 230, true, 3.0) };
            // Solo el barrido hacia delante del final (la patada de arriba no deja estela), y levanta hojas al saltar y al
            // barrer
            case BACKFLIP_KICK -> new Arc[] { new Arc(5, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, false, 2.2),
                    new Arc(12, 3, -60, 60, 0.45, 0.6, 2.0, 90, true, 2.6) };
            // Patada giratoria en el aire: solo el último tramo de la vuelta, el de delante, a la altura del pecho; sin hojas
            case AIR_SPIN_KICK -> new Arc[] { new Arc(5, 3, -70, 25, 1.0, 0.6, 2.1, 90, true, 0) };
            default -> new Arc[0];
        };
    }

    private record Trail(int entityId, long startTick, float baseYaw, Arc arc, boolean[] fired) {
    }

    private static final List<Trail> TRAILS = new ArrayList<>();

    private LegTrail() {
    }

    // Un barrido de pierna acaba de empezar (el tuyo o el de otro jugador)
    static void start(AbstractClientPlayer player, Strike strike) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (Arc arc : arcsOf(strike)) {
            TRAILS.add(new Trail(player.getId(), level.getGameTime(), player.yBodyRot, arc, new boolean[1]));
        }
    }

    public static void clear() {
        TRAILS.clear();
    }

    // Cada tick: lo que ocurre al llegar el arco (hojas, sombra en el suelo, aviso a otros mods) y limpiar lo viejo
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            TRAILS.clear();
            return;
        }
        long now = level.getGameTime();
        Iterator<Trail> iterator = TRAILS.iterator();
        while (iterator.hasNext()) {
            Trail trail = iterator.next();
            Entity entity = level.getEntity(trail.entityId());
            long age = now - trail.startTick();
            if (entity == null || age > trail.arc().delay() + trail.arc().duration() + FADE_TICKS + 2) {
                iterator.remove();
                continue;
            }
            if (!trail.fired()[0] && age >= trail.arc().delay() && trail.arc().leavesRadius() > 0.0) {
                trail.fired()[0] = true;
                Vec3 feet = entity.position();
                LeavesCompat.spin(feet, trail.arc().leavesRadius());
                SweepMarks.add(level, feet, trail.arc().leavesRadius() * 0.7);
                LegSweepEvents.fire(entity);
            }
        }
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
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = level.getGameTime() + partialTick;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());

        for (Trail trail : TRAILS) {
            Arc arc = trail.arc();
            Entity entity = level.getEntity(trail.entityId());
            if (!arc.trail() || entity == null) {
                continue;
            }
            double age = now - trail.startTick() - arc.delay();
            if (age < 0.0 || age > arc.duration() + FADE_TICKS) {
                continue;
            }
            Vec3 base = entity.getPosition(partialTick);
            poseStack.pushPose();
            poseStack.translate(base.x - camera.x, base.y - camera.y, base.z - camera.z);
            Matrix4f matrix = poseStack.last().pose();

            double progress = Mth.clamp(age / Math.max(1, arc.duration()), 0.0, 1.0);
            double eased = 1.0 - (1.0 - progress) * (1.0 - progress);
            double lead = arc.from() + (arc.to() - arc.from()) * eased;
            float fade = age <= arc.duration() ? 1.0f : 1.0f - (float) ((age - arc.duration()) / FADE_TICKS);
            double travelled = Math.abs(lead - arc.from());
            double tail = Math.min(arc.tail(), travelled);
            double sign = Math.signum(arc.to() - arc.from());
            for (double offset = 0.0; offset < tail; offset += STEP_DEGREES) {
                double next = Math.min(tail, offset + STEP_DEGREES);
                float alphaFrom = MAX_ALPHA * fade * along(offset, arc.tail());
                float alphaTo = MAX_ALPHA * fade * along(next, arc.tail());
                band(buffer, matrix, trail.baseYaw(), lead - sign * offset, lead - sign * next, arc, alphaFrom, alphaTo);
            }
            poseStack.popPose();
        }
        buffers.endBatch(RenderType.lightning());
    }

    // Un trozo de la banda entre dos ángulos (a la izquierda de hacia donde mira el cuerpo) y los radios del arco, por las dos
    // caras. En Minecraft, hacia delante con "yaw" es (-sin, cos) y girar a la izquierda es restar al yaw
    private static void band(VertexConsumer buffer, Matrix4f matrix, float baseYaw, double fromLeft, double toLeft, Arc arc,
            float alphaFrom, float alphaTo) {
        if (alphaFrom <= 0.0f && alphaTo <= 0.0f) {
            return;
        }
        double yawA = Math.toRadians(baseYaw - fromLeft);
        double yawB = Math.toRadians(baseYaw - toLeft);
        float x0 = (float) -Math.sin(yawA);
        float z0 = (float) Math.cos(yawA);
        float x1 = (float) -Math.sin(yawB);
        float z1 = (float) Math.cos(yawB);
        double inner = arc.inner();
        double span = arc.outer() - arc.inner();
        // Difuminado: la banda son 3 capas a distinta altura (más tenues arriba y abajo) y cada capa, 3 franjas de fuera a dentro
        // cuya opacidad sube desde 0 en el borde interior, llega al máximo cerca del exterior y vuelve a 0 en el borde exterior.
        // Así no hay ningún borde duro, ni por los lados ni por arriba y abajo
        for (int layer = 0; layer < LAYER_HEIGHTS.length; layer++) {
            float y = (float) (arc.height() + LAYER_HEIGHTS[layer]);
            float layerWeight = LAYER_WEIGHTS[layer];
            for (int ring = 0; ring < RING_POSITIONS.length - 1; ring++) {
                float rIn = (float) (inner + span * RING_POSITIONS[ring]);
                float rOut = (float) (inner + span * RING_POSITIONS[ring + 1]);
                float wIn = RING_WEIGHTS[ring] * layerWeight;
                float wOut = RING_WEIGHTS[ring + 1] * layerWeight;
                quad(buffer, matrix, x0, z0, x1, z1, y, rIn, rOut, alphaFrom * wIn, alphaFrom * wOut, alphaTo * wOut, alphaTo * wIn);
            }
        }
    }

    // Un cuadrado plano entre dos ángulos y dos radios, con la opacidad de cada esquina, por las dos caras
    static void quad(VertexConsumer buffer, Matrix4f matrix, float x0, float z0, float x1, float z1, float y, float rIn,
            float rOut, float aInFrom, float aOutFrom, float aOutTo, float aInTo) {
        // Verde claro muy suave: se lee como "hojas y viento" sin dejar de valer para cualquier estilo
        int r = 235;
        int g = 255;
        int b = 225;
        int inFrom = Mth.clamp((int) (aInFrom * 255.0f), 0, 255);
        int outFrom = Mth.clamp((int) (aOutFrom * 255.0f), 0, 255);
        int outTo = Mth.clamp((int) (aOutTo * 255.0f), 0, 255);
        int inTo = Mth.clamp((int) (aInTo * 255.0f), 0, 255);
        buffer.addVertex(matrix, x0 * rIn, y, z0 * rIn).setColor(r, g, b, inFrom);
        buffer.addVertex(matrix, x0 * rOut, y, z0 * rOut).setColor(r, g, b, outFrom);
        buffer.addVertex(matrix, x1 * rOut, y, z1 * rOut).setColor(r, g, b, outTo);
        buffer.addVertex(matrix, x1 * rIn, y, z1 * rIn).setColor(r, g, b, inTo);
        buffer.addVertex(matrix, x1 * rIn, y, z1 * rIn).setColor(r, g, b, inTo);
        buffer.addVertex(matrix, x1 * rOut, y, z1 * rOut).setColor(r, g, b, outTo);
        buffer.addVertex(matrix, x0 * rOut, y, z0 * rOut).setColor(r, g, b, outFrom);
        buffer.addVertex(matrix, x0 * rIn, y, z0 * rIn).setColor(r, g, b, inFrom);
    }

    // Opacidad (0 a 1) a "offset" grados detrás del borde delantero, para una cola de "tail" grados: la punta delantera NO es
    // un corte seco, entra poco a poco (de 0,2 a 1 en los primeros grados), y la cola se apaga con una curva suave hasta 0
    static float along(double offset, double tail) {
        double head = Mth.clamp(0.2 + 0.8 * offset / HEAD_SOFT_DEGREES, 0.0, 1.0);
        double t = Mth.clamp(offset / Math.max(1.0, tail), 0.0, 1.0);
        double fadeOut = 1.0 - t * t * (3.0 - 2.0 * t);
        return (float) (head * fadeOut);
    }
}
