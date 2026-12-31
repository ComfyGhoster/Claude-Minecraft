package com.comfyghoster.comfystimber.client;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;

import com.comfyghoster.comfystimber.ChopHitPayload;
import com.comfyghoster.comfystimber.ChopStatePayload;
import com.comfyghoster.comfystimber.ComfysTimber;
import com.comfyghoster.comfystimber.Config;
import com.comfyghoster.comfystimber.ServerTimber;
import com.comfyghoster.comfystimber.Trees;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LOS HACHAZOS EN EL CLIENTE: con un hacha, mirando un tronco de un árbol natural y manteniendo el botón de atacar, en vez de "minar" el
// tronco se dan hachazos a un ritmo (cada uno se manda al servidor, que es quien decide). Y se DIBUJA LA MUESCA de cada tronco a medio
// cortar: una cuña en la cara golpeada (con la madera de dentro, los anillos) y su perfil en V en los lados, más honda en cada etapa
@EventBusSubscriber(modid = ComfysTimber.MODID, value = Dist.CLIENT)
public final class ChopClient {
    private record Notch(int stage, Direction face) {
    }

    private static final Map<Long, Notch> NOTCHES = new HashMap<>();
    // Troncos que el servidor dijo que NO se talan (colocados, no son árbol...): se minan normal
    private static final LongOpenHashSet PLAIN = new LongOpenHashSet();
    // Cada cuántos ticks un hachazo mientras se mantiene el botón
    private static final int HIT_TICKS = 8;
    private static int ticks;
    private static int lastHit = -100;
    private static boolean holding;
    // Caché de "¿es un árbol?" (la búsqueda no se repite cada tick)
    private static long cachedPos = Long.MIN_VALUE;
    private static boolean cachedTree;
    private static int cachedAt;

    private ChopClient() {
    }

    public static void onState(ChopStatePayload payload) {
        long key = payload.pos().asLong();
        if (payload.stage() < 0) {
            PLAIN.add(key);
            NOTCHES.remove(key);
        } else if (payload.stage() == 0) {
            NOTCHES.remove(key);
        } else {
            NOTCHES.put(key, new Notch(payload.stage(), payload.face()));
        }
        DevTimberTest.onState(payload);
    }

    // ¿Este tronco se tala (y no se mina normal)?
    public static boolean intercepts(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player.isCreative() || mc.player.isSpectator() || !Config.ENABLED.get()) {
            return false;
        }
        if (Config.SNEAK_BREAKS_NORMALLY.get() && mc.player.isShiftKeyDown()) {
            return false;
        }
        if (!ServerTimber.isAxe(mc.player.getMainHandItem()) && Config.ONLY_WITH_AXE.get()) {
            return false;
        }
        if (PLAIN.contains(pos.asLong()) || !Trees.isLog(mc.level.getBlockState(pos))) {
            return false;
        }
        if (cachedPos != pos.asLong() || ticks - cachedAt > 40) {
            cachedPos = pos.asLong();
            cachedAt = ticks;
            cachedTree = Trees.find(mc.level, pos, 96, p -> false) != null;
        }
        return cachedTree;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.options.keyAttack.isDown()
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !intercepts(hit.getBlockPos())) {
            holding = false;
            return;
        }
        if (!holding) {
            holding = true;
            lastHit = ticks - HIT_TICKS;
        }
        if (ticks - lastHit >= HIT_TICKS) {
            lastHit = ticks;
            Direction face = hit.getDirection();
            if (face.getAxis().isVertical()) {
                face = mc.player.getDirection().getOpposite();
            }
            PacketDistributor.sendToServer(new ChopHitPayload(hit.getBlockPos(), face));
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        NOTCHES.clear();
        PLAIN.clear();
    }

    // ---- La muesca

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS || NOTCHES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        // (la vista de la cámara va en nuestra pila; la de RenderSystem se deja en identidad mientras dibujamos, sea cual sea la fase)
        PoseStack pose = new PoseStack();
        pose.mulPose(event.getModelViewMatrix());
        pose.translate(-cam.x, -cam.y, -cam.z);
        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.cutout());
        for (Map.Entry<Long, Notch> e : NOTCHES.entrySet()) {
            BlockPos pos = BlockPos.of(e.getKey());
            BlockState state = mc.level.getBlockState(pos);
            if (!Trees.isLog(state) || pos.distToCenterSqr(cam) > 64 * 64) {
                continue;
            }
            pose.pushPose();
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            drawNotch(vc, pose.last().pose(), innerSprite(state), e.getValue().stage(), e.getValue().face(),
                    LevelRenderer.getLightColor(mc.level, pos.relative(e.getValue().face())));
            pose.popPose();
        }
        buffers.endBatch(RenderType.cutout());
        mv.popMatrix();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
    }

    // La madera de dentro: la textura de la cara de arriba del tronco (los anillos)
    private static TextureAtlasSprite innerSprite(BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        var quads = model.getQuads(state, Direction.UP, RandomSource.create(42L));
        return quads.isEmpty() ? model.getParticleIcon() : quads.get(0).getSprite();
    }

    // La cuña: en la cara golpeada, una franja que se abre con la etapa (arriba la pendiente iluminada, abajo la sombreada) y, en las dos
    // caras de los lados, el perfil en V que se mete hacia dentro
    private static void drawNotch(VertexConsumer vc, Matrix4f m, TextureAtlasSprite sprite, int stage, Direction face, int light) {
        float c = 0.42f;
        float h = 0.14f + 0.08f * stage;
        float depth = 0.11f * stage;
        float e = 0.003f;
        float nx = face.getStepX();
        float nz = face.getStepZ();
        float tx = -nz;
        float tz = nx;
        // Un punto: (a lo largo de la cara t de 0 a 1, altura y, profundidad hacia dentro d)
        float top = c + h / 2.0f;
        float bot = c - h / 2.0f;
        // Cara golpeada (un poco por fuera, para que no parpadee con la del tronco)
        float[] a = point(0.0f, top, -e, nx, nz, tx, tz);
        float[] b = point(1.0f, top, -e, nx, nz, tx, tz);
        float[] cc = point(1.0f, c, -e, nx, nz, tx, tz);
        float[] d = point(0.0f, c, -e, nx, nz, tx, tz);
        quad(vc, m, sprite, a, b, cc, d, 0.85f, light, nx, 0, nz);
        float[] a2 = point(0.0f, c, -e, nx, nz, tx, tz);
        float[] b2 = point(1.0f, c, -e, nx, nz, tx, tz);
        float[] c2 = point(1.0f, bot, -e, nx, nz, tx, tz);
        float[] d2 = point(0.0f, bot, -e, nx, nz, tx, tz);
        quad(vc, m, sprite, a2, b2, c2, d2, 0.38f, light, nx, 0, nz);
        // La raya del fondo de la cuña (más oscura)
        float[] l1 = point(0.0f, c + 0.012f, -e * 2, nx, nz, tx, tz);
        float[] l2 = point(1.0f, c + 0.012f, -e * 2, nx, nz, tx, tz);
        float[] l3 = point(1.0f, c - 0.012f, -e * 2, nx, nz, tx, tz);
        float[] l4 = point(0.0f, c - 0.012f, -e * 2, nx, nz, tx, tz);
        quad(vc, m, sprite, l1, l2, l3, l4, 0.12f, light, nx, 0, nz);
        // Los perfiles en V de los lados (t = -e y t = 1 + e)
        for (float side : new float[] { -e, 1.0f + e }) {
            float[] p1 = point(side, top, 0.0f, nx, nz, tx, tz);
            float[] p2 = point(side, c, depth, nx, nz, tx, tz);
            float[] p3 = point(side, bot, 0.0f, nx, nz, tx, tz);
            float sx = side < 0.5f ? -tx : tx;
            float sz = side < 0.5f ? -tz : tz;
            quad(vc, m, sprite, p1, p2, p3, p3, 0.7f, light, sx, 0, sz);
        }
    }

    // Coordenadas dentro del bloque: t a lo largo de la cara, y altura, d profundidad hacia dentro desde la cara (negativo = por fuera)
    private static float[] point(float t, float y, float d, float nx, float nz, float tx, float tz) {
        float fx = 0.5f + nx * 0.5f - nx * d + tx * (t - 0.5f);
        float fz = 0.5f + nz * 0.5f - nz * d + tz * (t - 0.5f);
        return new float[] { fx, y, fz, t, y };
    }

    private static void quad(VertexConsumer vc, Matrix4f m, TextureAtlasSprite s, float[] a, float[] b, float[] c, float[] d, float shade, int light,
            float nx, float ny, float nz) {
        // (por las dos caras: así no importa hacia dónde mire la cuña)
        for (float[] p : new float[][] { a, b, c, d, d, c, b, a }) {
            vc.addVertex(m, p[0], p[1], p[2]).setColor(shade, shade * 0.95f, shade * 0.9f, 1.0f)
                    .setUv(s.getU(p[3]), s.getV(p[4])).setLight(light).setNormal(nx, ny, nz);
        }
    }

    // (para la prueba: por qué no se tala)
    static String why(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        return "creativo=" + mc.player.isCreative() + " activo=" + Config.ENABLED.get() + " hacha=" + ServerTimber.isAxe(mc.player.getMainHandItem())
                + " plano=" + PLAIN.contains(pos.asLong()) + " tronco=" + Trees.isLog(mc.level.getBlockState(pos)) + " bloque="
                + mc.level.getBlockState(pos) + " arbol=" + (Trees.find(mc.level, pos, 96, p -> false) != null);
    }

    // (para la prueba)
    static int notchStage(BlockPos pos) {
        Notch n = NOTCHES.get(pos.asLong());
        return n == null ? 0 : n.stage();
    }
}
