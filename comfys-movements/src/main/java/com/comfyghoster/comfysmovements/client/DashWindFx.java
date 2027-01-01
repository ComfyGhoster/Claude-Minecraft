package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// El viento del dash (Q). Inspirado en el "mist step" (niebla al moverse rápido), pero hecho a nuestra manera: estelas HD como las del
// doble salto, no partículas:
// - Al arrancar: una onda de aire en el suelo y otra de pie, de cara a donde va (el aire que empuja), y un poco de polvo del suelo
// - Por el camino: rachas de viento a lo largo del recorrido (a la altura de los pies, de la cintura y del pecho, más dos hilos finos)
//   y una niebla baja, que se deshacen empezando por la cola
// - Fantasmas: copias translúcidas del cuerpo, blanco azulado, que se quedan donde iba pasando, con la pose que tenía, y se desvanecen
// Sale en tu dash, en el de los demás jugadores y en el de Asha (cada ordenador lo dibuja; no viaja nada por la red)
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class DashWindFx {
    private static final ResourceLocation[] TRAILS = { FxRenderTypes.texture("estela_0"), FxRenderTypes.texture("estela_1"),
            FxRenderTypes.texture("estela_2") };
    private static final ResourceLocation WISP = FxRenderTypes.texture("hilo");
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final ResourceLocation MIST = FxRenderTypes.texture("niebla");
    private static final ResourceLocation GHOST = FxRenderTypes.texture("fantasma");

    // Lo que tarda en deshacerse cada trozo de las rachas desde que el cuerpo pasó por ahí (ticks)
    private static final double TRAIL_LIFE = 10.0;
    // La niebla: lo que dura cada nube y cada cuánto camino sale una (bloques)
    private static final double MIST_LIFE = 18.0;
    private static final double MIST_SPACING = 0.5;
    // Las ondas del arranque
    private static final double GROUND_RING_LIFE = 11.0;
    private static final double PUSH_RING_LIFE = 7.0;
    // Los fantasmas: cuánto duran, su opacidad al nacer, la distancia mínima entre uno y el siguiente y cuántos como mucho
    private static final double GHOST_LIFE = 9.0;
    private static final float GHOST_ALPHA = 0.5f;
    private static final double GHOST_SPACING = 0.7;
    private static final int MAX_GHOSTS = 4;
    // En primera persona tu propio viento se ve más tenue (lo tienes justo alrededor de la cámara)
    private static final float FIRST_PERSON_ALPHA = 0.5f;
    // Puntos intermedios entre dos posiciones (una por tick): el recorrido se dibuja como una curva suave, no a tramos rectos
    private static final int SUBDIVISIONS = 4;

    private record Point(Vec3 pos, double time) {
    }

    // Una racha a lo largo del recorrido: su textura, su altura (para un cuerpo de 1,8 bloques), cuánto se aparta a un lado, su ancho,
    // su opacidad y cuánto ondula
    private record Strand(ResourceLocation texture, double height, double side, double width, float alpha, double wave) {
    }

    private static final Strand[] STRANDS = {
            new Strand(TRAILS[0], 0.22, 0.15, 0.5, 0.6f, 0.04),
            new Strand(TRAILS[1], 0.8, -0.2, 0.4, 0.5f, 0.07),
            new Strand(TRAILS[2], 1.35, 0.12, 0.3, 0.42f, 0.06),
            new Strand(WISP, 1.05, 0.4, 0.07, 0.55f, 0.12),
            new Strand(WISP, 0.5, -0.45, 0.06, 0.5f, 0.1) };
    private static final ResourceLocation[] STRAND_TEXTURES = { TRAILS[0], TRAILS[1], TRAILS[2], WISP };

    // Un dash en marcha: el recorrido que va haciendo (una posición por tick) y sus fantasmas
    private static final class Dash {
        final int owner;
        final double start;
        int trackTicks;
        // Ticks al empezar en los que estar quieto no cuenta como haberse parado
        double patience = 3.0;
        // Altura del cuerpo (1,8 un jugador normal): las alturas del viento van en proporción
        final double height;
        final double phase;
        final List<Point> points = new ArrayList<>();
        // Hacia dónde va (horizontal): al principio, hacia donde mira según el movimiento; luego, hacia donde se movió de verdad
        Vec3 direction;
        boolean directionMeasured;
        // Dash potenciado (corriendo rápido): ondas más grandes, más fantasmas, más polvo y estela más larga
        boolean boosted;
        boolean tracking = true;
        double end;
        int ghosts;
        Vec3 lastGhost;
        long lastGhostTick = Long.MIN_VALUE;

        Dash(int owner, double start, int trackTicks, double height, Vec3 direction, double phase) {
            this.owner = owner;
            this.start = start;
            this.trackTicks = trackTicks;
            this.height = height;
            this.direction = direction;
            this.phase = phase;
        }

        double scale() {
            return Mth.clamp(height / 1.8, 0.3, 3.0);
        }
    }

    // La pose de una parte del cuerpo (posición, giro, escala y si se ve)
    private record PartState(float x, float y, float z, float xRot, float yRot, float zRot, float xScale, float yScale, float zScale,
            boolean visible) {
        static PartState of(ModelPart part) {
            return new PartState(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale, part.zScale,
                    part.visible);
        }

        void apply(ModelPart part) {
            part.x = x;
            part.y = y;
            part.z = z;
            part.xRot = xRot;
            part.yRot = yRot;
            part.zRot = zRot;
            part.xScale = xScale;
            part.yScale = yScale;
            part.zScale = zScale;
            part.visible = visible;
        }
    }

    // Un fantasma: el modelo del cuerpo, la pose de sus partes y dónde estaba (la matriz con la que se dibujó, relativa a la cámara de
    // ese momento, y dónde estaba esa cámara)
    private record Ghost(int owner, HumanoidModel<?> model, PartState[] parts, Matrix4f pose, Matrix3f normal, Vec3 camera, Vec3 at,
            double born) {
    }

    private static final List<Dash> DASHES = new ArrayList<>();
    private static final List<Ghost> GHOSTS = new ArrayList<>();
    private static final Random RANDOM = new Random();

    private DashWindFx() {
    }

    // Empieza un dash (lo llaman MoveAnimator, para los jugadores, y MobMoveAnimator, para Asha)
    public static void start(LivingEntity entity, Move move) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (!Config.DASH_WIND.get() && !Config.DASH_AFTERIMAGES.get())) {
            return;
        }
        double now = mc.level.getGameTime();
        // Si aún seguía el anterior (dos dash seguidos), ese deja de seguir al cuerpo y se deshace solo
        for (Dash dash : DASHES) {
            if (dash.owner == entity.getId() && dash.tracking) {
                stop(dash, now);
            }
        }
        Vec3 direction = directionOf(entity, move);
        // (el tuyo y el de los demás: FastSprint sabe quién corre rápido, a los demás se lo cuenta el servidor)
        boolean boosted = entity instanceof net.minecraft.client.player.AbstractClientPlayer player && FastSprint.isFast(player);
        Dash dash = new Dash(entity.getId(), now, (move.holdsUntilLanding() ? 14 : 8) + (boosted ? 5 : 0), entity.getBbHeight(), direction,
                RANDOM.nextDouble() * 6.0);
        dash.boosted = boosted;
        if (move == Move.GROUND_POUND) {
            // (primero da la voltereta en el sitio: aún no se ha parado; y la caída puede ser larga)
            dash.patience = GroundPound.SPIN_TICKS + 3;
            dash.trackTicks = 40;
        }
        dash.points.add(new Point(entity.position(), now));
        DASHES.add(dash);
        if (Config.DASH_WIND.get()) {
            dust(mc.level, entity, direction, boosted ? 18 : 8);
        }
    }

    // Hacia dónde va según el movimiento (hasta que se mida de verdad en el siguiente tick)
    private static Vec3 directionOf(LivingEntity entity, Move move) {
        float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        Vec3 left = new Vec3(forward.z, 0.0, -forward.x);
        return switch (move) {
            case DASH_BACK, BACK_HANDSPRING -> forward.scale(-1.0);
            case DASH_LEFT -> left;
            case DASH_RIGHT -> left.scale(-1.0);
            default -> forward;
        };
    }

    // Un poco del suelo que salta hacia atrás al arrancar (solo si está pisando algo)
    private static void dust(ClientLevel level, LivingEntity entity, Vec3 direction, int count) {
        if (!entity.onGround()) {
            return;
        }
        BlockState state = level.getBlockState(entity.getOnPos());
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, state);
        Vec3 pos = entity.position();
        for (int i = 0; i < count; i++) {
            double spread = (RANDOM.nextDouble() - 0.5) * 0.6;
            level.addParticle(particle, pos.x + direction.z * spread, pos.y + 0.05, pos.z - direction.x * spread,
                    -direction.x * (0.12 + RANDOM.nextDouble() * 0.15) + (RANDOM.nextDouble() - 0.5) * 0.08, 0.1 + RANDOM.nextDouble() * 0.12,
                    -direction.z * (0.12 + RANDOM.nextDouble() * 0.15) + (RANDOM.nextDouble() - 0.5) * 0.08);
        }
    }

    private static void stop(Dash dash, double now) {
        dash.tracking = false;
        dash.end = now;
    }

    // Cada tick: apunta por dónde va cada dash; deja de seguirlo al acabar (o si se para en seco, por ejemplo contra una pared)
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            DASHES.clear();
            GHOSTS.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        double now = level.getGameTime();
        for (Dash dash : DASHES) {
            if (!dash.tracking) {
                continue;
            }
            Entity entity = level.getEntity(dash.owner);
            double age = now - dash.start;
            if (entity == null || entity.isRemoved() || age < 0.0) {
                stop(dash, now);
                continue;
            }
            Vec3 pos = entity.position();
            Vec3 last = dash.points.get(dash.points.size() - 1).pos();
            double moved = pos.distanceTo(last);
            if (moved > 6.0) {
                // (un teletransporte, no el dash)
                stop(dash, now);
                continue;
            }
            if (moved > 0.03) {
                dash.points.add(new Point(pos, now));
            }
            if (!dash.directionMeasured) {
                Vec3 flat = new Vec3(pos.x - dash.points.get(0).pos().x, 0.0, pos.z - dash.points.get(0).pos().z);
                if (flat.lengthSqr() > 0.04) {
                    dash.direction = flat.normalize();
                    dash.directionMeasured = true;
                }
            }
            if (age >= dash.trackTicks || (age >= dash.patience && moved < 0.05)) {
                stop(dash, now);
            }
        }
        double keep = Math.max(MIST_LIFE, TRAIL_LIFE) + 2.0;
        // (si el mundo cambia, el tiempo del mundo salta: también se borra)
        DASHES.removeIf(d -> (!d.tracking && now - d.end > keep) || now - d.start < -40.0 || now - d.start > 400.0);
        GHOSTS.removeIf(g -> now - g.born() > GHOST_LIFE + 1.0 || now - g.born() < -40.0);
    }

    // Lo llama la capa de los fantasmas al dibujar a alguien: si está en pleno dash y toca un fantasma, guarda su pose tal cual se
    // está dibujando (la matriz y las partes del cuerpo)
    static void capture(LivingEntity entity, HumanoidModel<?> model, PoseStack poseStack, float partialTick) {
        if (DASHES.isEmpty() || !Config.DASH_AFTERIMAGES.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Dash dash = null;
        for (Dash d : DASHES) {
            if (d.owner == entity.getId() && d.tracking) {
                dash = d;
            }
        }
        long tick = mc.level.getGameTime();
        if (dash == null || dash.ghosts >= (dash.boosted ? MAX_GHOSTS + 3 : MAX_GHOSTS) || dash.lastGhostTick == tick || tick - dash.start >= dash.trackTicks - 1) {
            return;
        }
        Vec3 pos = entity.getPosition(partialTick);
        if (dash.lastGhost != null && pos.distanceTo(dash.lastGhost) < GHOST_SPACING) {
            return;
        }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        Matrix4f pose = poseStack.last().pose();
        // Solo el dibujo del cuerpo en el mundo (no el del inventario, por ejemplo): su matriz tiene que estar donde está el cuerpo
        Vec3 rel = pos.subtract(camera);
        if (Math.abs(pose.m30() - rel.x) > 2.5 || Math.abs(pose.m31() - rel.y - entity.getBbHeight() * 0.78) > 2.5
                || Math.abs(pose.m32() - rel.z) > 2.5) {
            return;
        }
        ModelPart[] parts = partsOf(model);
        PartState[] states = new PartState[parts.length];
        for (int i = 0; i < parts.length; i++) {
            states[i] = PartState.of(parts[i]);
        }
        GHOSTS.add(new Ghost(entity.getId(), model, states, new Matrix4f(pose), new Matrix3f(poseStack.last().normal()), camera, pos,
                tick + partialTick));
        dash.ghosts++;
        dash.lastGhost = pos;
        dash.lastGhostTick = tick;
    }

    // Las partes del cuerpo que tiene un fantasma (sin la segunda capa de la skin: así es una silueta limpia)
    private static ModelPart[] partsOf(HumanoidModel<?> model) {
        return new ModelPart[] { model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg };
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (DASHES.isEmpty() && GHOSTS.isEmpty())) {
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
        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int localId = mc.player != null ? mc.player.getId() : -1;
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        if (Config.DASH_AFTERIMAGES.get() && !GHOSTS.isEmpty()) {
            renderGhosts(level, partialTick, poseStack, buffers, camera, now, firstPerson, localId);
        }
        if (!Config.DASH_WIND.get() || DASHES.isEmpty()) {
            return;
        }
        Matrix4f matrix = poseStack.last().pose();
        Vector3f left = event.getCamera().getLeftVector();
        Vector3f up = event.getCamera().getUpVector();
        // El recorrido de cada dash, suavizado (con la posición de este momento al final, si aún sigue al cuerpo)
        List<Path> paths = new ArrayList<>();
        for (Dash dash : DASHES) {
            Path path = pathOf(level, dash, partialTick, now);
            if (path != null) {
                float dim = firstPerson && dash.owner == localId ? FIRST_PERSON_ALPHA : 1.0f;
                paths.add(new Path(dash, path.points, path.times, path.lengths, dim));
            }
        }

        // 1) La niebla baja
        VertexConsumer mist = buffers.getBuffer(FxRenderTypes.soft(MIST));
        for (Path path : paths) {
            drawMist(mist, matrix, path, camera, left, up, now);
        }
        buffers.endBatch(FxRenderTypes.soft(MIST));

        // 2) Las rachas (una pasada por textura: así se dibujan juntas todas las que la comparten)
        for (ResourceLocation texture : STRAND_TEXTURES) {
            VertexConsumer buffer = buffers.getBuffer(FxRenderTypes.soft(texture));
            for (Path path : paths) {
                for (int i = 0; i < STRANDS.length; i++) {
                    if (STRANDS[i].texture() == texture) {
                        drawStrand(buffer, matrix, path, STRANDS[i], i, camera, now);
                    }
                }
            }
            buffers.endBatch(FxRenderTypes.soft(texture));
        }

        // 3) Las ondas del arranque
        VertexConsumer rings = buffers.getBuffer(FxRenderTypes.soft(RING));
        for (Dash dash : DASHES) {
            float dim = firstPerson && dash.owner == localId ? FIRST_PERSON_ALPHA : 1.0f;
            drawRings(rings, matrix, dash, camera, now, dim);
        }
        buffers.endBatch(FxRenderTypes.soft(RING));
    }

    // Un recorrido listo para dibujar: puntos (suavizados), el momento en que pasó el cuerpo por cada uno y la distancia recorrida
    // hasta cada uno desde el principio
    private record Path(Dash dash, Vec3[] points, double[] times, double[] lengths, float dim) {
        double total() {
            return lengths[lengths.length - 1];
        }
    }

    private static Path pathOf(ClientLevel level, Dash dash, float partialTick, double now) {
        List<Point> raw = new ArrayList<>(dash.points);
        if (dash.tracking) {
            Entity entity = level.getEntity(dash.owner);
            if (entity != null) {
                Vec3 pos = entity.getPosition(partialTick);
                if (pos.distanceTo(raw.get(raw.size() - 1).pos()) > 0.02) {
                    raw.add(new Point(pos, now));
                }
            }
        }
        if (raw.size() < 2) {
            return null;
        }
        int n = raw.size();
        int count = (n - 1) * SUBDIVISIONS + 1;
        Vec3[] points = new Vec3[count];
        double[] times = new double[count];
        double[] lengths = new double[count];
        int k = 0;
        for (int i = 0; i < n - 1; i++) {
            Vec3 p0 = raw.get(Math.max(0, i - 1)).pos();
            Vec3 p1 = raw.get(i).pos();
            Vec3 p2 = raw.get(i + 1).pos();
            Vec3 p3 = raw.get(Math.min(n - 1, i + 2)).pos();
            for (int s = 0; s < SUBDIVISIONS; s++) {
                double t = (double) s / SUBDIVISIONS;
                points[k] = catmullRom(p0, p1, p2, p3, t);
                times[k] = raw.get(i).time() + (raw.get(i + 1).time() - raw.get(i).time()) * t;
                k++;
            }
        }
        points[k] = raw.get(n - 1).pos();
        times[k] = raw.get(n - 1).time();
        for (int i = 1; i < count; i++) {
            lengths[i] = lengths[i - 1] + points[i].distanceTo(points[i - 1]);
        }
        return new Path(dash, points, times, lengths, 1.0f);
    }

    private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return new Vec3(
                0.5 * (2 * p1.x + (-p0.x + p2.x) * t + (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2 + (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3),
                0.5 * (2 * p1.y + (-p0.y + p2.y) * t + (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * t2 + (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * t3),
                0.5 * (2 * p1.z + (-p0.z + p2.z) * t + (2 * p0.z - 5 * p1.z + 4 * p2.z - p3.z) * t2 + (-p0.z + 3 * p1.z - 3 * p2.z + p3.z) * t3));
    }

    // Cuánto queda de un trozo del viento que nació en "time" (1 recién nacido, 0 ya deshecho)
    private static double fade(double now, double time, double life) {
        double p = Mth.clamp((now - time) / life, 0.0, 1.0);
        return Math.pow(1.0 - p, 1.4);
    }

    // Una racha: una tira de cara a la cámara que sigue el recorrido a su altura, apartada un poco a un lado y ondulando. Más estrecha
    // y transparente hacia la cola (lo más viejo). La textura va a lo largo (u: 0 junto al cuerpo, 1 en la cola)
    private static void drawStrand(VertexConsumer buffer, Matrix4f matrix, Path path, Strand strand, int index, Vec3 camera, double now) {
        int count = path.points().length;
        // Desde el primer punto que aún se ve (y uno antes, ya transparente, para que no corte de golpe)
        int first = 0;
        while (first < count - 1 && fade(now, path.times()[first + 1], TRAIL_LIFE) <= 0.0) {
            first++;
        }
        if (count - first < 2) {
            return;
        }
        double scale = path.dash().scale();
        double headLength = path.total();
        double tailLength = path.lengths()[first];
        double visible = Math.max(1.0E-3, headLength - tailLength);
        double[] prevA = null;
        double[] prevB = null;
        float prevU = 0.0f;
        float prevAlpha = 0.0f;
        for (int i = first; i < count; i++) {
            Vec3 p = path.points()[i];
            Vec3 from = path.points()[Math.max(first, i - 1)];
            Vec3 to = path.points()[Math.min(count - 1, i + 1)];
            double tx = to.x - from.x;
            double ty = to.y - from.y;
            double tz = to.z - from.z;
            // A un lado: perpendicular al recorrido, en horizontal
            double flat = Math.sqrt(tx * tx + tz * tz);
            double sideX = flat > 1.0E-4 ? -tz / flat : path.dash().direction.z;
            double sideZ = flat > 1.0E-4 ? tx / flat : -path.dash().direction.x;
            double along = path.lengths()[i];
            double wave = Math.sin(along * 2.3 + path.dash().phase + index * 1.7) * strand.wave() * scale;
            double offset = strand.side() * scale * (1.0 + 0.25 * Math.sin(along * 1.3 + index));
            double px = p.x + sideX * offset - camera.x;
            double py = p.y + strand.height() * scale + wave - camera.y;
            double pz = p.z + sideZ * offset - camera.z;
            // Perpendicular a la tira y a la mirada (la tira siempre de cara a la cámara)
            double sx = ty * -pz - tz * -py;
            double sy = tz * -px - tx * -pz;
            double sz = tx * -py - ty * -px;
            double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (length < 1.0E-7) {
                sx = 0.0;
                sy = 1.0;
                sz = 0.0;
                length = 1.0;
            }
            double life = fade(now, path.times()[i], TRAIL_LIFE);
            double half = strand.width() * scale * 0.5 * (0.45 + 0.55 * life) / length;
            double[] a = { px - sx * half, py - sy * half, pz - sz * half };
            double[] b = { px + sx * half, py + sy * half, pz + sz * half };
            float u = (float) ((headLength - along) / visible);
            // (y entra con un fundido de un tick, para que no aparezca de golpe)
            float alpha = (float) (strand.alpha() * path.dim() * life * Math.min(1.0, (now - path.dash().start) * 1.5));
            if (prevA != null) {
                FxRenderTypes.vertex(buffer, matrix, prevA[0], prevA[1], prevA[2], prevU, 0.0f, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, prevB[0], prevB[1], prevB[2], prevU, 1.0f, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, b[0], b[1], b[2], u, 1.0f, alpha);
                FxRenderTypes.vertex(buffer, matrix, a[0], a[1], a[2], u, 0.0f, alpha);
            }
            prevA = a;
            prevB = b;
            prevU = u;
            prevAlpha = alpha;
        }
    }

    // La niebla: nubes suaves a ras de suelo a lo largo del camino (una cada medio bloque), que crecen, suben un poco y se deshacen
    private static void drawMist(VertexConsumer buffer, Matrix4f matrix, Path path, Vec3 camera, Vector3f left, Vector3f up, double now) {
        double scale = path.dash().scale();
        double total = path.total();
        int segment = 0;
        int index = 0;
        for (double d = 0.0; d <= total; d += MIST_SPACING, index++) {
            while (segment < path.lengths().length - 2 && path.lengths()[segment + 1] < d) {
                segment++;
            }
            double span = path.lengths()[segment + 1] - path.lengths()[segment];
            double t = span > 1.0E-6 ? (d - path.lengths()[segment]) / span : 0.0;
            Vec3 p = path.points()[segment].lerp(path.points()[segment + 1], t);
            double time = path.times()[segment] + (path.times()[segment + 1] - path.times()[segment]) * t;
            double age = now - time;
            if (age <= 0.0 || age >= MIST_LIFE) {
                continue;
            }
            double progress = age / MIST_LIFE;
            double h1 = hash(path.dash().phase, index, 1);
            double h2 = hash(path.dash().phase, index, 2);
            double size = (0.5 + 0.75 * easeOut(progress)) * (0.8 + 0.4 * h1) * scale;
            float alpha = (float) (0.46 * path.dim() * Math.pow(1.0 - progress, 1.6) * Math.min(1.0, age * 1.5));
            Vec3 dir = path.dash().direction;
            double sideways = (h2 - 0.5) * 0.45 * scale;
            double x = p.x + dir.z * sideways - camera.x;
            double y = p.y + (0.25 + 0.15 * h1 + 0.2 * progress) * scale - camera.y;
            double z = p.z - dir.x * sideways - camera.z;
            drawBillboard(buffer, matrix, x, y, z, left, up, size, h2 * Math.PI * 2.0 + progress * 0.6, alpha);
        }
    }

    // Las dos ondas del arranque: una plana en el suelo que se abre, y otra de pie, de cara a donde va, que se queda atrás
    private static void drawRings(VertexConsumer buffer, Matrix4f matrix, Dash dash, Vec3 camera, double now, float dim) {
        if (dash.points.isEmpty()) {
            return;
        }
        double age = now - dash.start;
        double scale = dash.scale() * (dash.boosted ? 1.6 : 1.0);
        Vec3 origin = dash.points.get(0).pos();
        if (age > 0.0 && age < GROUND_RING_LIFE) {
            double progress = age / GROUND_RING_LIFE;
            double size = (0.3 + 1.3 * easeOut(progress)) * scale;
            float alpha = (float) (0.5 * dim * Math.pow(1.0 - progress, 1.3) * Math.min(1.0, progress * 8.0));
            double cos = Math.cos(dash.phase) * size;
            double sin = Math.sin(dash.phase) * size;
            double x = origin.x - camera.x;
            double y = origin.y + 0.04 - camera.y;
            double z = origin.z - camera.z;
            FxRenderTypes.vertex(buffer, matrix, x - cos + sin, y, z - sin - cos, 0.0f, 0.0f, alpha);
            FxRenderTypes.vertex(buffer, matrix, x + cos + sin, y, z + sin - cos, 1.0f, 0.0f, alpha);
            FxRenderTypes.vertex(buffer, matrix, x + cos - sin, y, z + sin + cos, 1.0f, 1.0f, alpha);
            FxRenderTypes.vertex(buffer, matrix, x - cos - sin, y, z - sin + cos, 0.0f, 1.0f, alpha);
        }
        if (age > 0.0 && age < PUSH_RING_LIFE) {
            double progress = age / PUSH_RING_LIFE;
            double size = (0.25 + 0.95 * easeOut(progress)) * scale;
            float alpha = (float) (0.5 * dim * Math.pow(1.0 - progress, 1.3) * Math.min(1.0, progress * 8.0));
            Vec3 dir = dash.direction;
            // De pie, de cara a donde va: sus dos ejes son "de lado" (horizontal) y "arriba". Se queda un poco atrás
            Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
            Vec3 center = origin.add(0.0, 0.85 * scale, 0.0).subtract(dir.scale(0.2 + 0.35 * progress));
            double x = center.x - camera.x;
            double y = center.y - camera.y;
            double z = center.z - camera.z;
            FxRenderTypes.vertex(buffer, matrix, x - side.x * size, y - size, z - side.z * size, 0.0f, 0.0f, alpha);
            FxRenderTypes.vertex(buffer, matrix, x + side.x * size, y - size, z + side.z * size, 1.0f, 0.0f, alpha);
            FxRenderTypes.vertex(buffer, matrix, x + side.x * size, y + size, z + side.z * size, 1.0f, 1.0f, alpha);
            FxRenderTypes.vertex(buffer, matrix, x - side.x * size, y + size, z - side.z * size, 0.0f, 1.0f, alpha);
        }
    }

    // Los fantasmas: el cuerpo, con la pose guardada, dibujado con una textura blanca translúcida y sombreado según hacia dónde mira
    // cada cara (arriba más claro), para que se lea en 3D
    private static void renderGhosts(ClientLevel level, float partialTick, PoseStack eventPose, MultiBufferSource.BufferSource buffers, Vec3 camera, double now,
            boolean firstPerson, int localId) {
        VertexConsumer base = buffers.getBuffer(FxRenderTypes.ghost(GHOST));
        for (Ghost ghost : GHOSTS) {
            double age = now - ghost.born();
            if (age < 0.0 || age >= GHOST_LIFE) {
                continue;
            }
            double progress = age / GHOST_LIFE;
            float alpha = GHOST_ALPHA * (float) Math.pow(1.0 - progress, 1.3)
                    * (firstPerson && ghost.owner() == localId ? FIRST_PERSON_ALPHA : 1.0f);
            // Mientras el cuerpo sigue encima de su fantasma (al nacer, o si el dash se frena) no se ve: taparía el cuerpo de verdad
            Entity owner = level.getEntity(ghost.owner());
            if (owner != null) {
                double apart = owner.getPosition(partialTick).distanceTo(ghost.at());
                alpha *= (float) Mth.clamp((apart - 0.3) / 0.6, 0.0, 1.0);
            }
            if (alpha <= 0.01f) {
                continue;
            }
            PoseStack stack = new PoseStack();
            Vec3 shift = ghost.camera().subtract(camera);
            stack.last().pose().set(eventPose.last().pose()).translate((float) shift.x, (float) shift.y, (float) shift.z).mul(ghost.pose());
            stack.last().normal().set(eventPose.last().normal()).mul(ghost.normal());
            ModelPart[] parts = partsOf(ghost.model());
            PartState[] saved = new PartState[parts.length];
            for (int i = 0; i < parts.length; i++) {
                saved[i] = PartState.of(parts[i]);
                ghost.parts()[i].apply(parts[i]);
            }
            VertexConsumer shaded = new ShadedConsumer(base, alpha);
            try {
                for (ModelPart part : parts) {
                    part.render(stack, shaded, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
                }
            } finally {
                for (int i = 0; i < parts.length; i++) {
                    saved[i].apply(parts[i]);
                }
            }
        }
        buffers.endBatch(FxRenderTypes.ghost(GHOST));
    }

    // Pasa los vértices del cuerpo a la forma de dibujar de los efectos (posición, textura y color): blanco azulado, más claro en las
    // caras que miran hacia arriba y más oscuro en las de abajo
    private static final class ShadedConsumer implements VertexConsumer {
        private final VertexConsumer inner;
        private final int alpha;

        ShadedConsumer(VertexConsumer inner, float alpha) {
            this.inner = inner;
            this.alpha = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int packedOverlay, int packedLight, float normalX,
                float normalY, float normalZ) {
            float shade = Mth.clamp(0.82f + 0.18f * normalY - 0.06f * Math.abs(normalX), 0.6f, 1.0f);
            inner.addVertex(x, y, z).setUv(u, v).setColor((int) (222 * shade), (int) (238 * shade), (int) (255 * shade), alpha);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            inner.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            inner.setColor(red, green, blue, this.alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            inner.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
            return this;
        }
    }

    // Un cuadrado de cara a la cámara, girado "rotation" sobre sí mismo
    private static void drawBillboard(VertexConsumer buffer, Matrix4f matrix, double x, double y, double z, Vector3f left, Vector3f up,
            double size, double rotation, float alpha) {
        double cos = Math.cos(rotation) * size;
        double sin = Math.sin(rotation) * size;
        double ax = left.x() * cos + up.x() * sin;
        double ay = left.y() * cos + up.y() * sin;
        double az = left.z() * cos + up.z() * sin;
        double bx = -left.x() * sin + up.x() * cos;
        double by = -left.y() * sin + up.y() * cos;
        double bz = -left.z() * sin + up.z() * cos;
        FxRenderTypes.vertex(buffer, matrix, x - ax - bx, y - ay - by, z - az - bz, 0.0f, 0.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, x + ax - bx, y + ay - by, z + az - bz, 1.0f, 0.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, x + ax + bx, y + ay + by, z + az + bz, 1.0f, 1.0f, alpha);
        FxRenderTypes.vertex(buffer, matrix, x - ax + bx, y - ay + by, z - az + bz, 0.0f, 1.0f, alpha);
    }

    // Un número fijo entre 0 y 1 para cada nube (así no tiembla de un fotograma a otro)
    private static double hash(double seed, int index, int use) {
        long h = Double.doubleToLongBits(seed) * 31L + index * 374761393L + use * 668265263L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFFFFL) / (double) 0x1000000;
    }

    private static double easeOut(double p) {
        double q = 1.0 - p;
        return 1.0 - q * q * q;
    }

    // La capa que guarda los fantasmas: va en el dibujo de los jugadores (las dos formas de brazos) y en el de Asha. No dibuja nada;
    // solo mira la pose del cuerpo cuando toca un fantasma
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            Object renderer = event.getSkin(skin);
            if (renderer instanceof LivingEntityRenderer<?, ?> living) {
                addGhostLayer(living);
            }
        }
        for (EntityType<?> type : event.getEntityTypes()) {
            if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals("comfyscompanions")) {
                continue;
            }
            Object renderer = getRenderer(event, type);
            if (renderer instanceof LivingEntityRenderer<?, ?> living && living.getModel() instanceof HumanoidModel<?>) {
                addGhostLayer(living);
            }
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Object getRenderer(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        return event.getRenderer((EntityType) type);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void addGhostLayer(LivingEntityRenderer renderer) {
        renderer.addLayer(new GhostLayer(renderer));
    }

    private static final class GhostLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
        GhostLayer(RenderLayerParent<T, M> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing, float limbSwingAmount,
                float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (getParentModel() instanceof HumanoidModel<?> model) {
                capture(entity, model, poseStack, partialTick);
            }
        }
    }
}
