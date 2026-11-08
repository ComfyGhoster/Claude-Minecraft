package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Matrix4f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.SpinAction;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// La estela blanca del giro (al estilo de las de Afterswing), que además enseña hasta dónde llega el golpe:
// - mientras gira: una banda luminosa en forma de anillo, a la altura de la espada, desde cerca del cuerpo hasta el radio
//   del ataque. Su borde delantero va con el brazo y detrás deja una cola que se difumina
// - al acabar la vuelta: un círculo completo y fino en el borde del radio, que se desvanece
// Se dibuja con el mismo tipo de luz que los rayos (suma brillo y no le afecta la oscuridad), así que se ve también de noche
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class SpinTrail {
    // Altura de la estela (sobre los pies) y dónde empieza (desde el centro del jugador)
    private static final double HEIGHT = 1.0;
    private static final double INNER_RADIUS = 0.6;
    // Grados de cola detrás del borde delantero, tamaño de cada trozo y opacidad máxima
    private static final double TAIL_DEGREES = 260.0;
    private static final double STEP_DEGREES = 6.0;
    private static final float MAX_ALPHA = 0.55f;
    // Ticks que tarda en desvanecerse todo al terminar el giro, y grosor del círculo final (bloques)
    private static final float FADE_TICKS = 8.0f;
    private static final double EDGE_WIDTH = 0.18;
    // Grados de más que gira al salir de la pose de carga (que tiene el torso girado 35°, como CHARGE_BODY_YAW en SpinAnimations)
    private static final double EXTRA_DEGREES = 35.0;

    // kick = patada giratoria (estilo ágil): su estela es la difuminada y verde de las demás patadas (LegTrail), no la blanca de
    // la espada
    private record Trail(int entityId, long startTick, float baseYaw, double radius, int turns, int spinTicks, boolean kick) {
    }

    private static final List<Trail> TRAILS = new ArrayList<>();

    private SpinTrail() {
    }

    // Un giro acaba de empezar (el tuyo o el de otro jugador)
    public static void start(Entity player, SpinAction action) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        boolean great = action.isGreat();
        double radius = great ? Config.GREAT_SPIN_RADIUS.get() : Config.SPIN_RADIUS.get();
        float yaw = player instanceof LivingEntity living ? living.yBodyRot : player.getYRot();
        int turns = great ? 2 : 1;
        int spinTicks = SpinAnimations.lengthTicks(action) - 2;
        TRAILS.add(new Trail(player.getId(), level.getGameTime(), yaw, radius, turns, spinTicks, action.isKick()));
        // La sombra en el suelo blando y, con Rustling Leaves, el remolino que aparta las hojas
        SweepMarks.add(level, player.position(), radius);
        LeavesCompat.spin(player.position(), radius);
    }

    public static void clear() {
        TRAILS.clear();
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

        Iterator<Trail> iterator = TRAILS.iterator();
        while (iterator.hasNext()) {
            Trail trail = iterator.next();
            double age = now - trail.startTick();
            Entity player = level.getEntity(trail.entityId());
            if (age > trail.spinTicks() + FADE_TICKS || age < -1.0 || player == null) {
                iterator.remove();
                continue;
            }
            Vec3 center = player.getPosition(partialTick).add(0.0, HEIGHT, 0.0);
            poseStack.pushPose();
            poseStack.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
            Matrix4f matrix = poseStack.last().pose();

            // Lo que ha girado ya, con la misma curva que la animación (rápido al principio, frenando al final)
            double progress = Mth.clamp(age / trail.spinTicks(), 0.0, 1.0);
            double eased = 1.0 - (1.0 - progress) * (1.0 - progress);
            double total = 360.0 * trail.turns() + EXTRA_DEGREES;
            // Hacia dónde apunta el brazo (a la derecha del cuerpo) en grados de Minecraft. El giro va hacia la izquierda:
            // el ángulo baja desde base + total hasta base
            double lead = trail.baseYaw() + total * (1.0 - eased);
            // Al acabar la vuelta todo se desvanece
            float fade = age <= trail.spinTicks() ? 1.0f : 1.0f - (float) ((age - trail.spinTicks()) / FADE_TICKS);
            // La cola no puede ser más larga que lo que ya ha barrido
            double tail = Math.min(TAIL_DEGREES, total * eased);
            if (trail.kick()) {
                // Patada: la misma estela suave de las demás patadas (capas, bordes difuminados, punta que entra poco a poco)
                for (double offset = 0.0; offset < tail; offset += LegTrail.STEP_DEGREES) {
                    double next = Math.min(tail, offset + LegTrail.STEP_DEGREES);
                    float alphaFrom = LegTrail.MAX_ALPHA * fade * LegTrail.along(offset, TAIL_DEGREES);
                    float alphaTo = LegTrail.MAX_ALPHA * fade * LegTrail.along(next, TAIL_DEGREES);
                    softBand(buffer, matrix, lead + offset, lead + next, INNER_RADIUS, trail.radius(), alphaFrom, alphaTo);
                }
                // Círculo final en el borde del radio, también difuminado (un anillo más ancho que se apaga por los dos lados)
                if (age > trail.spinTicks() * 0.7) {
                    float edgeAlpha = LegTrail.MAX_ALPHA * fade * 0.7f;
                    for (double angle = 0.0; angle < 360.0; angle += LegTrail.STEP_DEGREES) {
                        softBand(buffer, matrix, angle, angle + LegTrail.STEP_DEGREES, trail.radius() - SOFT_EDGE_WIDTH, trail.radius(),
                                edgeAlpha, edgeAlpha);
                    }
                }
                poseStack.popPose();
                continue;
            }
            for (double offset = 0.0; offset < tail; offset += STEP_DEGREES) {
                double next = Math.min(tail, offset + STEP_DEGREES);
                // Opaca junto al borde delantero y transparente al final de la cola
                float alphaFrom = MAX_ALPHA * fade * (float) (1.0 - offset / TAIL_DEGREES);
                float alphaTo = MAX_ALPHA * fade * (float) (1.0 - next / TAIL_DEGREES);
                band(buffer, matrix, lead + offset, lead + next, INNER_RADIUS, trail.radius(), alphaFrom, alphaTo);
            }
            // Círculo final en el borde del radio
            if (age > trail.spinTicks() * 0.7) {
                float edgeAlpha = MAX_ALPHA * fade * 0.8f;
                for (double angle = 0.0; angle < 360.0; angle += STEP_DEGREES) {
                    band(buffer, matrix, angle, angle + STEP_DEGREES, trail.radius() - EDGE_WIDTH, trail.radius(), edgeAlpha, edgeAlpha);
                }
            }
            poseStack.popPose();
        }
        buffers.endBatch(RenderType.lightning());
    }

    // Ancho del anillo final de la patada (bloques): más ancho que el del giro de espada porque se difumina por los dos lados
    private static final double SOFT_EDGE_WIDTH = 0.45;

    // Un trozo de anillo DIFUMINADO (el de las patadas): 3 capas a distinta altura y, en cada una, 3 franjas de dentro a fuera
    // cuya opacidad sube desde 0, llega al máximo cerca del exterior y vuelve a 0 (los mismos números que LegTrail). Sin ningún
    // borde duro. Verde claro muy suave, como la estela de las demás patadas
    private static void softBand(VertexConsumer buffer, Matrix4f matrix, double fromYaw, double toYaw, double inner, double outer,
            float alphaFrom, float alphaTo) {
        if (alphaFrom <= 0.0f && alphaTo <= 0.0f) {
            return;
        }
        // El brazo derecho, con el cuerpo mirando a "yaw", apunta hacia (-cos, -sin)
        float x0 = (float) -Math.cos(Math.toRadians(fromYaw));
        float z0 = (float) -Math.sin(Math.toRadians(fromYaw));
        float x1 = (float) -Math.cos(Math.toRadians(toYaw));
        float z1 = (float) -Math.sin(Math.toRadians(toYaw));
        double span = outer - inner;
        for (int layer = 0; layer < LegTrail.LAYER_HEIGHTS.length; layer++) {
            float y = (float) LegTrail.LAYER_HEIGHTS[layer];
            float layerWeight = LegTrail.LAYER_WEIGHTS[layer];
            for (int ring = 0; ring < LegTrail.RING_POSITIONS.length - 1; ring++) {
                float rIn = (float) (inner + span * LegTrail.RING_POSITIONS[ring]);
                float rOut = (float) (inner + span * LegTrail.RING_POSITIONS[ring + 1]);
                float wIn = LegTrail.RING_WEIGHTS[ring] * layerWeight;
                float wOut = LegTrail.RING_WEIGHTS[ring + 1] * layerWeight;
                LegTrail.quad(buffer, matrix, x0, z0, x1, z1, y, rIn, rOut, alphaFrom * wIn, alphaFrom * wOut, alphaTo * wOut,
                        alphaTo * wIn);
            }
        }
    }

    // Un trozo de anillo plano entre dos ángulos (grados de Minecraft) y dos radios. Se dibuja por las dos caras, para que se
    // vea igual desde arriba y desde abajo
    private static void band(VertexConsumer buffer, Matrix4f matrix, double fromYaw, double toYaw, double inner, double outer,
            float alphaFrom, float alphaTo) {
        if (alphaFrom <= 0.0f && alphaTo <= 0.0f) {
            return;
        }
        // El brazo derecho, con el cuerpo mirando a "yaw", apunta hacia (-cos, -sin)
        float x0 = (float) -Math.cos(Math.toRadians(fromYaw));
        float z0 = (float) -Math.sin(Math.toRadians(fromYaw));
        float x1 = (float) -Math.cos(Math.toRadians(toYaw));
        float z1 = (float) -Math.sin(Math.toRadians(toYaw));
        int a0 = Mth.clamp((int) (alphaFrom * 255.0f), 0, 255);
        int a1 = Mth.clamp((int) (alphaTo * 255.0f), 0, 255);
        float in = (float) inner;
        float out = (float) outer;
        // El borde de fuera brilla más que el de dentro: así se lee bien hasta dónde llega
        int innerA0 = a0 / 3;
        int innerA1 = a1 / 3;
        buffer.addVertex(matrix, x0 * in, 0.0f, z0 * in).setColor(255, 255, 255, innerA0);
        buffer.addVertex(matrix, x0 * out, 0.0f, z0 * out).setColor(255, 255, 255, a0);
        buffer.addVertex(matrix, x1 * out, 0.0f, z1 * out).setColor(255, 255, 255, a1);
        buffer.addVertex(matrix, x1 * in, 0.0f, z1 * in).setColor(255, 255, 255, innerA1);
        // La otra cara (mismo cuadrado con el orden al revés)
        buffer.addVertex(matrix, x1 * in, 0.0f, z1 * in).setColor(255, 255, 255, innerA1);
        buffer.addVertex(matrix, x1 * out, 0.0f, z1 * out).setColor(255, 255, 255, a1);
        buffer.addVertex(matrix, x0 * out, 0.0f, z0 * out).setColor(255, 255, 255, a0);
        buffer.addVertex(matrix, x0 * in, 0.0f, z0 * in).setColor(255, 255, 255, innerA0);
    }
}
