package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.joml.Matrix4f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Tide;
import com.comfyghoster.comfyscombat.TidePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Lo que se ve de LA MAREA del tridente (Tide). Todo es DIBUJO: no hay agua de verdad ni cambia ningún bloque.
// 1) La OLA del remate: una cresta con la textura del agua de Minecraft (del color del agua de ese bioma) que corre por el suelo, se riza y rompe
// 2) Las gotas: en los golpes del tridente y alrededor de quien lleva la marea alta (más cuanta más lleva)
// 3) El medidor: cinco gotas bajo la mira que se van llenando
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class TideFx {
    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final RenderType WATER_TYPE = FxRenderTypes.atlas("comfyscombat_tide", TextureAtlas.LOCATION_BLOCKS);

    // El perfil de la cresta visto de lado: {hacia delante, altura} en proporción a lo que mide la ola, y cuánta espuma (0 = agua, 1 = blanca)
    private static final double[][] PROFILE = { { -1.5, 0.02, 0.0 }, { -0.8, 0.3, 0.0 }, { -0.25, 0.78, 0.15 }, { 0.15, 1.0, 0.75 }, { 0.5, 0.92, 1.0 },
            { 0.62, 0.68, 0.7 }, { 0.38, 0.42, 0.1 }, { 0.3, 0.02, 0.35 } };
    // Lo que tarda en desinflarse al llegar al final (ticks)
    private static final double SINK_TICKS = 6.0;

    private record Wave(boolean ring, Vec3 from, Vec3 dir, double length, double half, int power, double start, int color, int rider) {
        double runTicks() {
            return rider >= 0 ? length : (length - first()) / Tide.WAVE_SPEED;
        }

        double first() {
            return ring ? 0.8 : 1.0;
        }

        // (la montada va con su jugador: "from" es donde está él ahora, y la cresta justo por delante)
        Wave with(Vec3 rider) {
            return new Wave(false, rider, dir, length, half, power, start, color, this.rider);
        }

        double at(double age) {
            return rider >= 0 ? 0.95 : Math.min(length, first() + age * Tide.WAVE_SPEED);
        }

        // Crece al salir, corre y al final se desinfla
        double height(double age) {
            double grow = Mth.clamp(age / 3.0, 0.0, 1.0);
            double sink = Mth.clamp((runTicks() + SINK_TICKS - age) / SINK_TICKS, 0.0, 1.0);
            return rider >= 0 ? (1.25 + 0.11 * power) * grow * sink : (0.55 + 0.2 * power) * (ring ? 0.75 : 1.0) * grow * sink;
        }

        int segments() {
            return ring ? 36 : Math.max(8, (int) Math.ceil(half * 2.0 / 0.3));
        }

        // El punto del suelo del frente en "u" (0 a 1, de un lado al otro) y hacia dónde va ahí
        Vec3 point(double at, double u) {
            return ring ? from.add(heading(u).scale(at)) : from.add(dir.scale(at - bow(u))).add(new Vec3(dir.z, 0.0, -dir.x).scale((u - 0.5) * 2.0 * half));
        }

        Vec3 heading(double u) {
            return ring ? new Vec3(Math.cos(u * Math.PI * 2.0), 0.0, Math.sin(u * Math.PI * 2.0)) : dir;
        }

        // (los lados van algo por detrás del centro: un frente curvo)
        private double bow(double u) {
            double side = (u - 0.5) * 2.0;
            return side * side * half * 0.35;
        }

        double taper(double u) {
            return ring ? 1.0 : Math.pow(Math.sin(Math.PI * Mth.clamp(u, 0.0, 1.0)), 0.6);
        }
    }

    private static final List<Wave> WAVES = new ArrayList<>();
    private static final Map<Integer, Integer> LEVELS = new HashMap<>();
    private static long ticks;
    // El medidor: lo que enseña (suavizado), cuándo subió por última vez y lo visible que está
    private static float shown;
    private static float visible;
    private static long risenAt;

    private TideFx() {
    }

    public static int level(int playerId) {
        return LEVELS.getOrDefault(playerId, 0);
    }

    // ¿Cuántas olas se están dibujando? (para las pruebas)
    static int waves() {
        return WAVES.size();
    }

    public static void onPayload(TidePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        if (payload.kind() == TidePayload.LEVEL) {
            int before = level(payload.playerId());
            if (payload.power() <= 0) {
                LEVELS.remove(payload.playerId());
            } else {
                LEVELS.put(payload.playerId(), payload.power());
            }
            if (mc.player != null && mc.player.getId() == payload.playerId() && payload.power() > before) {
                risenAt = System.currentTimeMillis();
                // (cada nivel suena un poco más agudo; con la marea llena, además, el rumor de la ola)
                level.playLocalSound(mc.player, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, SoundSource.PLAYERS, 0.7f, 0.8f + 0.14f * payload.power());
                if (payload.power() >= Tide.MAX) {
                    level.playLocalSound(mc.player, SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 0.35f, 1.5f);
                }
            }
            return;
        }
        Vec3 from = new Vec3(payload.x(), payload.y(), payload.z());
        int color = BiomeColors.getAverageWaterColor(level, BlockPos.containing(from));
        boolean ride = payload.kind() == TidePayload.RIDE;
        Wave wave = new Wave(payload.kind() == TidePayload.RING, from, new Vec3(payload.dx(), 0.0, payload.dz()), payload.length(), payload.half(),
                payload.power(), FxClock.now(), color, ride ? payload.playerId() : -1);
        WAVES.add(wave);
        if (payload.power() >= 2 && mc.player != null && mc.player.position().distanceTo(from) < 6.0) {
            CameraShake.kick(payload.power() >= 4 ? 2 : 1);
        }
        // El golpe contra el suelo: las gotas saltan en corona
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vec3 burst = wave.ring() ? from : from.add(wave.dir().scale(1.2));
        for (int i = 0; i < 14 + payload.power() * 8; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double speed = 0.1 + random.nextDouble() * 0.2;
            level.addParticle(ParticleTypes.SPLASH, burst.x + Math.cos(angle) * 0.4, burst.y + 0.15, burst.z + Math.sin(angle) * 0.4, Math.cos(angle) * speed,
                    0.2 + random.nextDouble() * 0.2, Math.sin(angle) * speed);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) {
            return;
        }
        ticks++;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        // Las gotas que arranca la ola por la cresta
        double now = FxClock.now();
        for (Wave stored : WAVES) {
            Wave wave = placed(level, stored, 1.0f);
            double age = now - wave.start();
            double at = wave.at(age);
            double height = wave.height(age);
            for (int i = 0; i < 3 + wave.power() * 2; i++) {
                double u = random.nextDouble();
                Vec3 p = wave.point(at, u);
                Vec3 f = wave.heading(u);
                double ground = ground(level, p);
                if (!Double.isNaN(ground)) {
                    level.addParticle(ParticleTypes.SPLASH, p.x + f.x * 0.3, ground + height * wave.taper(u), p.z + f.z * 0.3, f.x * 0.16, 0.08 + random.nextDouble() * 0.12,
                            f.z * 0.16);
                }
            }
        }
        for (AbstractClientPlayer player : level.players()) {
            int tide = level(player.getId());
            Strike strike = FistAnimator.strikeOf(player);
            // Las gotas que suelta el tridente al golpear
            if (strike != null && strike.isTide()) {
                double yaw = player.yBodyRot * Mth.DEG_TO_RAD;
                for (int i = 0; i < 2 + tide; i++) {
                    double angle = yaw + (random.nextDouble() - 0.5) * 2.2;
                    double reach = 1.4 + random.nextDouble() * 1.4;
                    level.addParticle(ParticleTypes.SPLASH, player.getX() - Math.sin(angle) * reach, player.getY() + 0.7 + random.nextDouble() * 0.9,
                            player.getZ() + Math.cos(angle) * reach, -Math.sin(angle) * 0.1, 0.05 + random.nextDouble() * 0.08, Math.cos(angle) * 0.1);
                }
            }
            // La marea alrededor del cuerpo: hilos de agua que giran cada vez más seguidos
            if (tide > 0 && (ticks + player.getId()) % Math.max(3, 15 - tide * 2) == 0) {
                SwingTrails.chargeWisp(player, SwingTrails.WATER, 0.35f + 0.1f * tide, 0.6 + 0.06 * tide, 0.25 + random.nextDouble() * (0.3 + 0.22 * tide), tide >= 4);
            }
        }
    }

    // La altura del suelo en ese punto (un escalón arriba o abajo); NaN si no hay suelo cerca
    private static double ground(ClientLevel level, Vec3 p) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int top = Mth.floor(p.y + 1.2);
        for (int y = top; y >= top - 3; y--) {
            pos.set(Mth.floor(p.x), y, Mth.floor(p.z));
            var state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
                return y + state.getFluidState().getHeight(level, pos);
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                return y + shape.max(net.minecraft.core.Direction.Axis.Y);
            }
        }
        return Double.NaN;
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || WAVES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            WAVES.clear();
            return;
        }
        double now = FxClock.now();
        WAVES.removeIf(wave -> now - wave.start() > wave.runTicks() + SINK_TICKS);
        if (WAVES.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer buffer = buffers.getBuffer(WATER_TYPE);
        TextureAtlasSprite sprite = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(WATER);
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = poseStack.last().pose();
        for (Wave wave : WAVES) {
            drawWave(buffer, matrix, level, placed(level, wave, event.getPartialTick().getGameTimeDeltaPartialTick(false)), now - wave.start(), sprite);
        }
        poseStack.popPose();
        buffers.endBatch(WATER_TYPE);
    }

    // La ola montada, donde está ahora su jugador; las demás, tal cual
    private static Wave placed(ClientLevel level, Wave wave, float partialTick) {
        var rider = wave.rider() >= 0 ? level.getEntity(wave.rider()) : null;
        return rider == null ? wave : wave.with(rider.getPosition(partialTick));
    }

    // El parry con el asta: una corona de gotas y una onda de agua delante del mango
    static void parry(AbstractClientPlayer player) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double x = player.getX() - Math.sin(yaw) * 0.7;
        double z = player.getZ() + Math.cos(yaw) * 0.7;
        for (int i = 0; i < 26; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double side = Math.cos(angle) * 0.18;
            player.level().addParticle(ParticleTypes.SPLASH, x + Math.cos(yaw) * side * 3.0, player.getY() + 1.45 + Math.sin(angle) * 0.4, z + Math.sin(yaw) * side * 3.0,
                    Math.cos(yaw) * side - Math.sin(yaw) * 0.08, 0.06 + Math.sin(angle) * 0.14, Math.sin(yaw) * side + Math.cos(yaw) * 0.08);
        }
        for (int i = 0; i < 3; i++) {
            SwingTrails.chargeWisp(player, SwingTrails.WATER, 0.9f, 0.9 + 0.15 * i, 1.1 + 0.25 * i, true);
        }
    }

    private static void drawWave(VertexConsumer buffer, Matrix4f matrix, ClientLevel level, Wave wave, double age, TextureAtlasSprite sprite) {
        double at = wave.at(age);
        double height = wave.height(age);
        if (height <= 0.01) {
            return;
        }
        int segments = wave.segments();
        int rows = PROFILE.length;
        double[][][] grid = new double[segments + 1][rows][];
        float[] light = new float[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double u = i / (double) segments;
            Vec3 p = wave.point(at, u);
            double ground = ground(level, p);
            if (Double.isNaN(ground)) {
                grid[i] = null;
                continue;
            }
            Vec3 f = wave.heading(u);
            // (la cresta ondula un poco a lo largo, para que no sea una tabla)
            double h = height * wave.taper(u) * (0.9 + 0.1 * Math.sin(u * (wave.ring() ? Math.PI * 12.0 : wave.half() * 4.0) + age * 0.7));
            double deep = Math.max(0.35, h) * (wave.rider() >= 0 ? 1.15 : 1.0);
            for (int k = 0; k < rows; k++) {
                grid[i][k] = new double[] { p.x + f.x * PROFILE[k][0] * deep, ground + 0.02 + PROFILE[k][1] * h, p.z + f.z * PROFILE[k][0] * deep };
            }
            BlockPos lit = BlockPos.containing(p.x, ground + 0.5, p.z);
            light[i] = brightness(level, lit);
        }
        for (int i = 0; i < segments; i++) {
            if (grid[i] == null || grid[i + 1] == null) {
                continue;
            }
            // (un trozo de textura por tramo: el agua se ve con sus píxeles, sin estirarse)
            float u0 = sprite.getU((i % 4) / 4.0f);
            float u1 = sprite.getU((i % 4 + 1) / 4.0f);
            for (int k = 0; k < rows - 1; k++) {
                float v0 = sprite.getV((k % 4) / 4.0f);
                float v1 = sprite.getV((k % 4 + 1) / 4.0f);
                point(buffer, matrix, grid[i][k], u0, v0, wave.color(), PROFILE[k][2], light[i], k);
                point(buffer, matrix, grid[i + 1][k], u1, v0, wave.color(), PROFILE[k][2], light[i + 1], k);
                point(buffer, matrix, grid[i + 1][k + 1], u1, v1, wave.color(), PROFILE[k + 1][2], light[i + 1], k + 1);
                point(buffer, matrix, grid[i][k + 1], u0, v1, wave.color(), PROFILE[k + 1][2], light[i], k + 1);
            }
        }
    }

    private static void point(VertexConsumer buffer, Matrix4f matrix, double[] p, float u, float v, int color, double foam, float light, int row) {
        int[] rgb = new int[3];
        for (int c = 0; c < 3; c++) {
            int base = color >> (16 - c * 8) & 0xFF;
            // (la textura del agua es gris: se aclara un poco para que el color no quede apagado)
            rgb[c] = (int) Mth.clamp((base * 1.25 + (255 - base * 1.25) * foam) * light, 0.0, 255.0);
        }
        float alpha = row == 0 ? 0.0f : 0.82f + 0.16f * (float) foam;
        FxRenderTypes.vertex(buffer, matrix, p[0], p[1], p[2], u, v, rgb, alpha);
    }

    // La luz de ese sitio (0,25 a 1): la ola no brilla de noche
    private static float brightness(ClientLevel level, BlockPos pos) {
        int packed = LevelRenderer.getLightColor(level, pos);
        float block = (packed >> 4 & 0xF) / 15.0f;
        float sky = (packed >> 20 & 0xF) / 15.0f * Mth.clamp(level.getSkyDarken(1.0f), 0.2f, 1.0f);
        return 0.25f + 0.75f * Math.max(block, sky);
    }

    // ---- El medidor
    private static final String[] DROP = { "..#..", "..#..", ".###.", "#####", "#####", ".###." };
    // Debajo de las cargas de parry (ParryChargesHud), para no taparlas
    private static final int Y_OFFSET = 30;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator() || mc.options.hideGui) {
            return;
        }
        int level = level(mc.player.getId());
        float step = delta.getRealtimeDeltaTicks();
        visible = Mth.clamp(visible + (level > 0 ? 0.25f : -0.12f) * step, 0.0f, 1.0f);
        shown += (level - shown) * Math.min(1.0f, 0.5f * step);
        if (visible <= 0.02f) {
            return;
        }
        int width = Tide.MAX * 7 - 2;
        int x = g.guiWidth() / 2 - width / 2;
        int y = g.guiHeight() / 2 + Y_OFFSET;
        float flash = Mth.clamp(1.0f - (System.currentTimeMillis() - risenAt) / 300.0f, 0.0f, 1.0f);
        for (int i = 0; i < Tide.MAX; i++) {
            float fill = Mth.clamp(shown - i, 0.0f, 1.0f);
            // (con la marea llena, las gotas suben y bajan como una ola)
            int bob = level >= Tide.MAX ? Math.round(Mth.sin(System.currentTimeMillis() / 130.0f + i * 0.9f)) : 0;
            boolean last = i == level - 1;
            drop(g, x + i * 7, y + bob, fill, last ? flash : 0.0f, visible);
        }
    }

    private static void drop(GuiGraphics g, int x, int y, float fill, float flash, float alpha) {
        int rows = DROP.length;
        int a = (int) (alpha * 255.0f) << 24;
        for (int r = 0; r < rows; r++) {
            int from = DROP[r].indexOf('#');
            int to = DROP[r].lastIndexOf('#') + 1;
            // (una sombra oscura alrededor, para que se vea sobre cualquier fondo)
            g.fill(x + from - 1, y + r, x + to + 1, y + r + 1, (int) (alpha * 110.0f) << 24);
            boolean wet = rows - r <= Math.round(fill * rows);
            int color = wet ? r >= 4 ? 0x3A8FE0 : 0x62BBF7 : 0x2A3644;
            g.fill(x + from, y + r, x + to, y + r + 1, a | mix(color, 0xFFFFFF, flash));
        }
        if (fill > 0.9f) {
            g.fill(x + 1, y + 3, x + 2, y + 4, a | 0xD9F2FF);
        }
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            out |= (int) Mth.lerp(t, a >> shift & 0xFF, b >> shift & 0xFF) << shift;
        }
        return out;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        WAVES.clear();
        LEVELS.clear();
        shown = 0.0f;
        visible = 0.0f;
    }
}
