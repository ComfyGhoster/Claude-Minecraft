package com.comfyghoster.comfyscombat.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.MaceFxPayload;
import com.comfyghoster.comfyscombat.MaceTossPayload;
import com.comfyghoster.comfyscombat.StuckTrident;
import com.comfyghoster.comfyscombat.Swords;
import com.comfyghoster.comfyscombat.ThrownMace;
import com.comfyghoster.comfyscombat.TridentPayload;
import com.comfyghoster.comfyscore.api.client.GroundWave;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Los efectos del MAZO en el cliente (todo es DIBUJO: nada de esto cambia el mundo):
// 1) El AZOTE AL SUELO: los bloques de alrededor saltan en una onda que se abre desde donde cae el mazo (copias dibujadas de los bloques que
//    suben y vuelven a su sitio; los bloques de verdad no se mueven nunca), con un destello, la marca en el suelo y la pantalla temblando.
// 2) El remate BUMERÁN: una copia del mazo vuela girando hasta el enemigo y vuelve a la mano (mientras, el de la mano no se dibuja).
// 3) El RASTRO DE LUZ del mazo lanzado (y del tridente lanzado, en color mar): una estela luminosa que sigue su vuelo y sus rebotes y se apaga en unos segundos, un camino tenue
//    de motas que dura más, y, cuando queda en el suelo, una baliza: una columna de luz suave que se ve de lejos (más tenue de cerca). El
//    dueño lo ve bien (y con el contorno); los demás, muy tenue. Brilla de verdad de noche (luz que se suma, como los destellos de impacto).
//    (Comfy's Atmosphere no tiene, de momento, un puente para que otros mods añadan luces dinámicas: por eso es luz dibujada y partículas)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class MaceFx {
    private static final ResourceLocation LINE = FxRenderTypes.texture("hilo");
    private static final ResourceLocation FLASH = FxRenderTypes.texture("impacto");
    private static final ResourceLocation GLOW = FxRenderTypes.texture("luz");
    private static final ResourceLocation SPARK = FxRenderTypes.texture("chispa");

    // ---- Rastro: lo que dura la estela, las motas del camino y la altura de la baliza
    private static final double TRAIL_TICKS = 60.0;
    private static final double MOTE_TICKS = 400.0;
    private static final double BEACON_HEIGHT = 14.0;
    private static final int[] GOLD = { 255, 205, 110 };
    private static final int[] PALE = { 210, 215, 255 };
    private static final int[] SEA = { 95, 225, 215 };
    private static final int[] WHITE = { 255, 255, 255 };

    private record Toss(int playerId, int targetId, Vec3 aim, double start, int out, int back, ItemStack stack, Vec3[] hitAt,
            ArrayDeque<Vec3> streak) {
    }

    private static final class Trail {
        final ArrayDeque<double[]> points = new ArrayDeque<>();
        boolean own;
        int[] color;
        long lastSeen;
    }

    private static final Map<Integer, Toss> TOSSES = new HashMap<>();
    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    // x, y, z, tiempo, de quién (0 = de otro, 1 = tu mazo, 2 = tu tridente)
    private static final List<double[]> MOTES = new ArrayList<>();
    private static long ticks;

    private MaceFx() {
    }

    // Al arrancar el cliente: el mazo lanzado propio lleva contorno (se ve a través de las paredes)
    public static void init() {
        registerLight();
        ThrownMace.clientGlow = MaceFx::isOwn;
        StuckTrident.Glow.client = trident -> ((StuckTrident) trident).comfyscombat$isOf(Minecraft.getInstance().player);
    }

    // Un arma lanzada que se señala: si es tuya, si espera quieta, si está clavada en un techo o una pared (entonces no lleva columna: un resplandor
    // redondo), dónde va su luz y de dónde sale la columna
    private record Thrown(boolean own, boolean resting, boolean hanging, Vec3 center, Vec3 base, int[] color) {
    }

    // (null = no es un arma lanzada por un jugador)
    private static Thrown thrown(ClientLevel level, Entity e, float partial) {
        Vec3 at = e.getPosition(partial);
        if (e instanceof ThrownMace mace) {
            boolean own = isOwn(mace);
            return new Thrown(own, mace.isResting(), false, at.add(0.0, 0.25, 0.0), at, own ? GOLD : PALE);
        }
        if (!(e instanceof ThrownTrident trident)) {
            return null;
        }
        boolean own = ((StuckTrident) trident).comfyscombat$isOf(Minecraft.getInstance().player);
        // (los de los ahogados no)
        if (!own && !(trident.getOwner() instanceof Player)) {
            return null;
        }
        Vec3 tail = StuckTrident.tail(trident).add(at.subtract(trident.position()));
        boolean resting = ((StuckTrident) trident).comfyscombat$stuck();
        return new Thrown(own, resting, resting && StuckTrident.hanging(trident), at.lerp(tail, 0.5), tail, own ? SEA : PALE);
    }

    public static void onTrident(TridentPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(payload.trident()) instanceof StuckTrident trident) {
            trident.comfyscombat$onPayload(payload);
        }
    }

    private static boolean isOwn(ThrownMace mace) {
        Minecraft mc = Minecraft.getInstance();
        UUID owner = mace.getOwnerUUID();
        return mc.player != null && owner != null && owner.equals(mc.player.getUUID());
    }

    // ================================================================================================================
    // 1) El azote al suelo
    public static void onFx(MaceFxPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 center = new Vec3(payload.x(), payload.y(), payload.z());
        boolean slam = payload.kind() != MaceFxPayload.HIT;
        double radius = payload.radius();
        // (al caer en creativo, de medio bloque a dos según la altura)
        double peak = payload.kind() == MaceFxPayload.LANDING ? 0.25 + radius * 0.125 : slam ? (payload.great() ? 1.0 : 0.7) : 0.35;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        // (la onda de bloques es de Comfy's Core: también la usa el "trasero al suelo" de Comfy's Movements)
        if (Config.MACE_SLAM_BLOCKS.get()) {
            GroundWave.add(level, center, radius, slam ? 0.9 : 0.6, peak);
        }
        ImpactFx.flashAt(center.add(0.0, 0.3, 0.0), (float) (slam ? radius * 0.55 : 1.4), true);
        SweepMarks.add(level, center, radius);
        if (mc.player != null) {
            double d = mc.player.position().distanceTo(center);
            boolean own = mc.player.getId() == payload.playerId();
            if (own || d < radius * 2.0) {
                CameraShake.kick(slam ? (own || d < radius ? 3 : 2) : 1);
            }
        }
        // (polvo que sale despedido alrededor, en el anillo de la onda)
        if (slam) {
            int puffs = (int) (radius * 10);
            for (int i = 0; i < puffs; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0;
                double dist = radius * (0.3 + random.nextDouble() * 0.7);
                level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, center.x + Math.cos(angle) * dist, center.y + 0.2,
                        center.z + Math.sin(angle) * dist, Math.cos(angle) * 0.03, 0.02 + random.nextDouble() * 0.03, Math.sin(angle) * 0.03);
            }
        }
    }

    // ================================================================================================================
    // 2) El bumerán
    public static void onToss(MaceTossPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(payload.playerId());
        if (!(entity instanceof LivingEntity thrower)) {
            return;
        }
        ItemStack stack = thrower.getMainHandItem().copy();
        TOSSES.put(payload.playerId(), new Toss(payload.playerId(), payload.targetId(), new Vec3(payload.tx(), payload.ty(), payload.tz()),
                FxClock.now(), Math.max(1, payload.outTicks()), Math.max(1, payload.backTicks()), stack, new Vec3[1], new ArrayDeque<>()));
    }

    // ¿No se dibuja este mazo en la mano? (va volando de bumerán)
    public static boolean hidesHeld(LivingEntity entity, ItemStack stack) {
        if (TOSSES.isEmpty() || !Swords.isMace(stack)) {
            return false;
        }
        Toss toss = TOSSES.get(entity.getId());
        return toss != null && FxClock.now() - toss.start() < toss.out() + toss.back();
    }

    // Dónde va la copia del mazo ahora (null = ya volvió)
    private static Vec3 tossPosition(ClientLevel level, Toss toss, double now, float partial) {
        Entity entity = level.getEntity(toss.playerId());
        if (entity == null) {
            return null;
        }
        double t = now - toss.start();
        if (t < 0.0 || t > toss.out() + toss.back()) {
            return null;
        }
        Vec3 hand = hand(entity, partial);
        if (t <= toss.out()) {
            double f = t / toss.out();
            double e = 1.0 - (1.0 - f) * (1.0 - f);
            Vec3 target = toss.aim();
            if (toss.targetId() >= 0 && level.getEntity(toss.targetId()) instanceof Entity victim) {
                target = victim.getPosition(partial).add(0.0, victim.getBbHeight() * 0.5, 0.0);
            }
            Vec3 at = hand.lerp(target, e).add(0.0, Math.sin(Math.PI * f) * 0.7, 0.0);
            toss.hitAt()[0] = target;
            return at;
        }
        Vec3 from = toss.hitAt()[0] != null ? toss.hitAt()[0] : toss.aim();
        double g = (t - toss.out()) / toss.back();
        double e = g * g * (3.0 - 2.0 * g);
        return from.lerp(hand, e).add(0.0, Math.sin(Math.PI * g) * 0.5, 0.0);
    }

    private static Vec3 hand(Entity entity, float partial) {
        Vec3 p = entity.getPosition(partial);
        float yaw = (entity instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot) : entity.getYRot())
                * Mth.DEG_TO_RAD;
        // (la mano derecha: a la derecha del cuerpo y algo por delante, a la altura del pecho)
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        return p.add(rx * 0.35 + fx * 0.3, entity.getBbHeight() * 0.72, rz * 0.35 + fz * 0.3);
    }

    // En primera persona, la mano no dibuja el mazo mientras vuela
    @SubscribeEvent
    static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getHand() == InteractionHand.MAIN_HAND && mc.player != null && hidesHeld(mc.player, event.getItemStack())) {
            event.setCanceled(true);
        }
    }

    // ================================================================================================================
    // 3) El rastro de luz del mazo lanzado
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) {
            return;
        }
        double now = FxClock.now();
        TOSSES.values().removeIf(t -> now - t.start() > t.out() + t.back() + 1);
        boolean on = Config.MACE_TRAIL.get() && Config.MACE_TRAIL_INTENSITY.get() > 0.0;
        double intensity = Config.MACE_TRAIL_INTENSITY.get();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (Entity e : level.entitiesForRendering()) {
            Thrown thrown = on ? thrown(level, e, 1.0f) : null;
            if (thrown == null) {
                continue;
            }
            Trail trail = TRAILS.computeIfAbsent(e.getId(), id -> new Trail());
            trail.lastSeen = ticks;
            trail.own = thrown.own();
            trail.color = thrown.color();
            Vec3 c = thrown.center();
            if (!thrown.resting()) {
                double[] last = trail.points.peekLast();
                if (last == null || c.distanceToSqr(last[0], last[1], last[2]) > 0.0025) {
                    trail.points.addLast(new double[] { c.x, c.y, c.z, now });
                }
                if (ticks % 2 == 0) {
                    MOTES.add(new double[] { c.x + (random.nextDouble() - 0.5) * 0.15, c.y - 0.1, c.z + (random.nextDouble() - 0.5) * 0.15, now,
                            !trail.own ? 0 : e instanceof ThrownMace ? 1 : 2 });
                }
            } else if (trail.own && random.nextDouble() < 0.25 * intensity) {
                // (la baliza suelta chispas que suben despacio)
                level.addParticle(ParticleTypes.END_ROD, c.x + (random.nextDouble() - 0.5) * 0.4, c.y + random.nextDouble() * 0.6,
                        c.z + (random.nextDouble() - 0.5) * 0.4, 0.0, 0.03 + random.nextDouble() * 0.03, 0.0);
            }
        }
        Iterator<Map.Entry<Integer, Trail>> it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            Trail trail = it.next().getValue();
            while (!trail.points.isEmpty() && now - trail.points.peekFirst()[3] > TRAIL_TICKS) {
                trail.points.pollFirst();
            }
            if (trail.points.isEmpty() && ticks - trail.lastSeen > 20) {
                it.remove();
            }
        }
        MOTES.removeIf(m -> now - m[3] > MOTE_TICKS);
        if (MOTES.size() > 4000) {
            MOTES.subList(0, MOTES.size() - 4000).clear();
        }
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            renderSolid(event, mc, level);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            renderGlow(event, mc, level);
        }
    }

    // Las copias del mazo bumerán
    private static void renderSolid(RenderLevelStageEvent event, Minecraft mc, ClientLevel level) {
        if (TOSSES.isEmpty()) {
            return;
        }
        double now = FxClock.now();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Toss toss : TOSSES.values()) {
            Vec3 at = tossPosition(level, toss, now, partial);
            if (at == null) {
                continue;
            }
            toss.streak().addLast(at);
            while (toss.streak().size() > 7) {
                toss.streak().pollFirst();
            }
            double t = now - toss.start();
            Entity thrower = level.getEntity(toss.playerId());
            float yaw = thrower == null ? 0.0f : thrower.getYRot();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.mulPose(Axis.XP.rotationDegrees((float) (t * 55.0)));
            pose.scale(1.25f, 1.25f, 1.25f);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(at));
            mc.getItemRenderer().renderStatic(toss.stack(), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, level,
                    toss.playerId());
            pose.popPose();
        }
        buffers.endBatch();
    }

    // La luz: la estela y las motas del mazo lanzado, su baliza y la racha del bumerán
    private static void renderGlow(RenderLevelStageEvent event, Minecraft mc, ClientLevel level) {
        boolean on = Config.MACE_TRAIL.get() && Config.MACE_TRAIL_INTENSITY.get() > 0.0;
        if ((TRAILS.isEmpty() || !on) && TOSSES.isEmpty() && MOTES.isEmpty()) {
            return;
        }
        double now = FxClock.now();
        float intensity = (float) (double) Config.MACE_TRAIL_INTENSITY.get();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        Quaternionf rotation = event.getCamera().rotation();
        Vector3f left = rotation.transform(new Vector3f(1.0f, 0.0f, 0.0f));
        Vector3f up = rotation.transform(new Vector3f(0.0f, 1.0f, 0.0f));
        PoseStack pose = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Dos pasadas: una translúcida (se ve de día) y otra que suma luz (brilla de noche)
        for (boolean glow : new boolean[] { false, true }) {
            float passAlpha = glow ? 0.9f : 0.45f;
            VertexConsumer lines = buffers.getBuffer(glow ? FxRenderTypes.glow(LINE) : FxRenderTypes.soft(LINE));
            if (on) {
                // La estela del vuelo
                for (Trail trail : TRAILS.values()) {
                    double[] prev = null;
                    float own = trail.own ? 1.0f : 0.22f;
                    for (double[] p : trail.points) {
                        if (prev != null) {
                            double age = (now - p[3]) / TRAIL_TICKS;
                            float alpha = (float) Math.pow(Math.max(0.0, 1.0 - age), 1.4) * passAlpha * intensity * own;
                            float width = (float) (0.08 + 0.16 * Math.max(0.0, 1.0 - age));
                            streak(lines, matrix, new Vec3(prev[0] - camera.x, prev[1] - camera.y, prev[2] - camera.z),
                                    new Vec3(p[0] - camera.x, p[1] - camera.y, p[2] - camera.z), width, trail.color, alpha);
                        }
                        prev = p;
                    }
                }
                // La baliza sobre el mazo que espera en el suelo
                for (Entity e : level.entitiesForRendering()) {
                    Thrown thrown = thrown(level, e, partial);
                    if (thrown == null || !thrown.resting() || thrown.hanging()) {
                        continue;
                    }
                    boolean own = thrown.own();
                    Vec3 base = thrown.base().subtract(camera);
                    double dist = base.length();
                    // (más tenue de cerca, para no deslumbrar)
                    float near = (float) Mth.clamp((dist - 2.5) / 10.0, 0.35, 1.0);
                    float pulse = 0.85f + 0.15f * Mth.sin((float) now * 0.12f);
                    float alpha = passAlpha * intensity * near * pulse * (own ? 1.0f : 0.18f);
                    // (un núcleo y un halo ancho y suave alrededor; los dos se ensanchan con la distancia para que se vea de lejos)
                    float width = 0.22f + (float) Math.min(dist, 96.0) * 0.012f;
                    beam(lines, matrix, base, BEACON_HEIGHT, width, thrown.color(), alpha);
                }
            }
            // La racha del bumerán
            for (Toss toss : TOSSES.values()) {
                Vec3 prev = null;
                int i = 0;
                for (Vec3 p : toss.streak()) {
                    if (prev != null) {
                        float alpha = passAlpha * (float) i / toss.streak().size();
                        streak(lines, matrix, prev.subtract(camera), p.subtract(camera), 0.12f, WHITE, alpha * 0.8f);
                    }
                    prev = p;
                    i++;
                }
            }
            buffers.endBatch(glow ? FxRenderTypes.glow(LINE) : FxRenderTypes.soft(LINE));
            if (!on) {
                continue;
            }
            // El halo sobre el mazo que espera
            VertexConsumer flashes = buffers.getBuffer(glow ? FxRenderTypes.glow(FLASH) : FxRenderTypes.soft(FLASH));
            for (Entity e : level.entitiesForRendering()) {
                Thrown thrown = thrown(level, e, partial);
                if (thrown == null || thrown.hanging()) {
                    continue;
                }
                boolean own = thrown.own();
                Vec3 c = thrown.center().subtract(camera);
                float pulse = 0.8f + 0.2f * Mth.sin((float) now * 0.15f);
                billboard(flashes, matrix, c, left, up, thrown.resting() ? 1.1f * pulse : 0.7f, thrown.color(),
                        passAlpha * intensity * (own ? 0.8f : 0.15f));
                // (y el halo de la baliza: la columna ancha y suave, con la textura del destello, que de lejos es lo que más se ve)
                if (thrown.resting()) {
                    Vec3 base = thrown.base().subtract(camera);
                    double dist = base.length();
                    float near = (float) Mth.clamp((dist - 2.5) / 10.0, 0.3, 1.0);
                    float width = (0.22f + (float) Math.min(dist, 96.0) * 0.012f) * 3.2f;
                    beam(flashes, matrix, base, BEACON_HEIGHT * 0.85, width, thrown.color(),
                            passAlpha * intensity * near * pulse * (own ? 0.75f : 0.12f));
                }
            }
            buffers.endBatch(glow ? FxRenderTypes.glow(FLASH) : FxRenderTypes.soft(FLASH));
            if (glow) {
                renderHanging(buffers, matrix, level, camera, left, up, partial, now, intensity);
            }
            // El camino de motas
            VertexConsumer sparks = buffers.getBuffer(glow ? FxRenderTypes.glow(SPARK) : FxRenderTypes.soft(SPARK));
            for (double[] m : MOTES) {
                double age = (now - m[3]) / MOTE_TICKS;
                float twinkle = 0.7f + 0.3f * Mth.sin((float) (now * 0.2 + m[0] * 7.0 + m[2] * 5.0));
                float alpha = (float) Math.pow(Math.max(0.0, 1.0 - age), 1.2) * passAlpha * intensity * twinkle * (m[4] > 0 ? 0.7f : 0.12f);
                billboard(sparks, matrix, new Vec3(m[0] - camera.x, m[1] - camera.y, m[2] - camera.z), left, up, 0.11f,
                        m[4] > 1 ? SEA : m[4] > 0 ? GOLD : PALE, alpha);
            }
            buffers.endBatch(glow ? FxRenderTypes.glow(SPARK) : FxRenderTypes.soft(SPARK));
        }
    }

    // Una estela de "from" a "to" (relativos a la cámara), de cara a la cámara
    private static void streak(VertexConsumer buffer, Matrix4f matrix, Vec3 from, Vec3 to, float width, int[] color, float alpha) {
        Vec3 dir = to.subtract(from);
        Vec3 side = dir.cross(to.scale(-1.0));
        double length = side.length();
        if (length < 1.0E-7 || alpha <= 0.003f) {
            return;
        }
        side = side.scale(width / length);
        FxRenderTypes.vertex(buffer, matrix, from.x - side.x, from.y - side.y, from.z - side.z, 0.0f, 0.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, from.x + side.x, from.y + side.y, from.z + side.z, 0.0f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, to.x + side.x, to.y + side.y, to.z + side.z, 1.0f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, to.x - side.x, to.y - side.y, to.z - side.z, 1.0f, 0.0f, color, alpha);
    }

    // EL RESPLANDOR del tridente clavado en un techo o una pared: como una lámpara encendida ahí, un centro claro que se difumina en un halo ancho y respira
    // despacio. Solo suma luz, y lo fuerte que es va en el color: con poca opacidad el juego descarta los bordes y se veían anillos. De lejos crecen algo, para que se sigan viendo. (La luz que cae en los bloques la pone Atmosphere: lightOf)
    private static void renderHanging(MultiBufferSource.BufferSource buffers, Matrix4f matrix, ClientLevel level, Vec3 camera, Vector3f left, Vector3f up,
            float partial, double now, float strength) {
        VertexConsumer buffer = null;
        for (Entity e : level.entitiesForRendering()) {
            Thrown thrown = e instanceof ThrownTrident ? thrown(level, e, partial) : null;
            if (thrown == null || !thrown.hanging()) {
                continue;
            }
            if (buffer == null) {
                buffer = buffers.getBuffer(FxRenderTypes.glow(GLOW));
            }
            Vec3 c = thrown.center().subtract(camera);
            double dist = c.length();
            // (un poco hacia la cámara: así la pared no corta el halo por la mitad)
            c = c.scale(1.0 - Math.min(0.9, dist * 0.4) / Math.max(0.1, dist));
            float breath = 1.0f + 0.07f * Mth.sin((float) now * 0.09f);
            float size = (1.0f + (float) Math.min(dist, 120.0) * 0.022f) * breath;
            float a = Math.min(1.0f, strength * (thrown.own() ? 1.0f : 0.25f));
            int[] color = thrown.color();
            int[] wide = { (int) (color[0] * a), (int) (color[1] * a), (int) (color[2] * a) };
            int[] core = { (int) ((color[0] + 255) * 0.3f * a), (int) ((color[1] + 255) * 0.3f * a), (int) ((color[2] + 255) * 0.3f * a) };
            // (el halo ancho, tendido sobre la pared o el techo: de cara a la cámara, la propia pared lo cortaba en línea recta)
            Direction face = ((StuckTrident) e).comfyscombat$face();
            if (face != null) {
                Vec3 flat = e.getPosition(partial).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.2)).subtract(camera);
                boolean vertical = face.getAxis().isVertical();
                Vector3f side = vertical ? new Vector3f(1.0f, 0.0f, 0.0f) : face.getClockWise().step();
                billboard(buffer, matrix, flat, side, vertical ? new Vector3f(0.0f, 0.0f, 1.0f) : new Vector3f(0.0f, 1.0f, 0.0f), 7.0f * size, wide, 1.0f);
            }
            billboard(buffer, matrix, c, left, up, 2.2f * size, core, 1.0f);
        }
        if (buffer != null) {
            buffers.endBatch(FxRenderTypes.glow(GLOW));
        }
    }

    // La luz de verdad que da (para Comfy's Atmosphere, api.EntityLights): { nivel, rojo, verde, azul, x, y, z desde la entidad }
    private static float[] lightOf(Entity e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (!(e instanceof ThrownTrident) || level == null || !Config.MACE_TRAIL.get() || Config.MACE_TRAIL_INTENSITY.get() <= 0.0) {
            return null;
        }
        Thrown thrown = thrown(level, e, 1.0f);
        if (thrown == null || !thrown.hanging()) {
            return null;
        }
        Vec3 from = thrown.center().subtract(e.position());
        int[] c = thrown.color();
        float bright = Math.max(c[0], Math.max(c[1], c[2]));
        return new float[] { thrown.own() ? 12.0f : 5.0f, c[0] / bright, c[1] / bright, c[2] / bright, (float) from.x, (float) from.y, (float) from.z };
    }

    private static void registerLight() {
        if (!ModList.get().isLoaded("comfysatmosphere")) {
            return;
        }
        try {
            Function<Entity, float[]> light = MaceFx::lightOf;
            Class.forName("com.comfyghoster.comfysatmosphere.api.EntityLights").getMethod("register", Function.class).invoke(null, light);
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysCombat.LOGGER.info("This Comfy's Atmosphere version cannot take lights from other mods: the stuck trident only glows");
        }
    }

    // La columna de luz: vertical, girada hacia la cámara, brillante abajo y apagándose hacia arriba
    private static void beam(VertexConsumer buffer, Matrix4f matrix, Vec3 base, double height, float width, int[] color, float alpha) {
        if (alpha <= 0.003f) {
            return;
        }
        double hx = base.x;
        double hz = base.z;
        double len = Math.sqrt(hx * hx + hz * hz);
        double sx = len < 1.0E-4 ? width : -hz / len * width;
        double sz = len < 1.0E-4 ? 0.0 : hx / len * width;
        // (en dos tramos: el de abajo más intenso)
        double mid = height * 0.25;
        FxRenderTypes.vertex(buffer, matrix, base.x - sx, base.y, base.z - sz, 0.5f, 0.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, base.x + sx, base.y, base.z + sz, 0.5f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, base.x + sx, base.y + mid, base.z + sz, 0.5f, 1.0f, color, alpha * 0.7f);
        FxRenderTypes.vertex(buffer, matrix, base.x - sx, base.y + mid, base.z - sz, 0.5f, 0.0f, color, alpha * 0.7f);
        FxRenderTypes.vertex(buffer, matrix, base.x - sx, base.y + mid, base.z - sz, 0.5f, 0.0f, color, alpha * 0.7f);
        FxRenderTypes.vertex(buffer, matrix, base.x + sx, base.y + mid, base.z + sz, 0.5f, 1.0f, color, alpha * 0.7f);
        FxRenderTypes.vertex(buffer, matrix, base.x + sx * 0.6, base.y + height, base.z + sz * 0.6, 0.5f, 1.0f, color, 0.0f);
        FxRenderTypes.vertex(buffer, matrix, base.x - sx * 0.6, base.y + height, base.z - sz * 0.6, 0.5f, 0.0f, color, 0.0f);
    }

    private static void billboard(VertexConsumer buffer, Matrix4f matrix, Vec3 c, Vector3f left, Vector3f up, float size, int[] color,
            float alpha) {
        if (alpha <= 0.003f) {
            return;
        }
        float h = size * 0.5f;
        float[][] corners = { { -1, -1, 0, 1 }, { 1, -1, 1, 1 }, { 1, 1, 1, 0 }, { -1, 1, 0, 0 } };
        for (float[] k : corners) {
            FxRenderTypes.vertex(buffer, matrix, c.x + (left.x() * k[0] + up.x() * k[1]) * h, c.y + (left.y() * k[0] + up.y() * k[1]) * h,
                    c.z + (left.z() * k[0] + up.z() * k[1]) * h, k[2], k[3], color, alpha);
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        GroundWave.clear();
        TOSSES.clear();
        TRAILS.clear();
        MOTES.clear();
    }

    // Pruebas (DevMaceTest): cuántos bloques están saltando ahora, si hay un bumerán en vuelo y cuántas motas del rastro hay
    public static int devJumpingBlocks() {
        return GroundWave.count();
    }

    public static int devTosses() {
        return TOSSES.size();
    }

    public static int devMotes() {
        return MOTES.size();
    }
}
