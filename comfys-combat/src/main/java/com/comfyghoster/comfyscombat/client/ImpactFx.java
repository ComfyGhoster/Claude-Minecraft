package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

// Lo que se ve en el golpeado cuando un golpe acierta:
// - un destello de luz en el punto del golpe (del lado de quien golpea), más grande cuanto más fuerte; en los golpes muy
//   fuertes, además, una onda de aire que se abre
// - mientras dura la pausa de impacto, el golpeado tiembla un poco en su sitio (como en los juegos de lucha)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class ImpactFx {
    private static final ResourceLocation FLASH = FxRenderTypes.texture("impacto");
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final int[] WHITE = { 255, 255, 255 };
    // Lo que dura el destello y la onda (ticks), y su tamaño (bloques) según la fuerza del golpe (0 a 3)
    private static final double FLASH_TICKS = 5.0;
    private static final double RING_TICKS = 7.0;
    private static final float[] FLASH_SIZE = { 1.4f, 1.7f, 2.1f, 2.6f };
    // Temblor del golpeado: bloques de vaivén según la fuerza
    private static final double[] SHAKE = { 0.025, 0.035, 0.05, 0.065 };

    private record Flash(Vec3 position, double start, float size, float roll, boolean ring) {
    }

    // Golpeados temblando: hasta cuándo y con qué fuerza
    private record Shake(double until, double amount) {
    }

    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final Map<Integer, Shake> SHAKING = new HashMap<>();

    private ImpactFx() {
    }

    // Un destello suelto en un punto (los golpes a un bloque al picarlo a mano, MiningSwing): "size" como los de los golpes
    // (1,4 = el de un golpe normal) y con onda si "ring"
    static void flashAt(Vec3 at, float size, boolean ring) {
        if (!Config.IMPACT_FLASH.get()) {
            return;
        }
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        FLASHES.add(new Flash(at, FxClock.now(), size * (0.9f + 0.2f * random.nextFloat()), random.nextFloat() * Mth.TWO_PI, ring));
    }

    // Un golpe de "attacker" (puede ser null) acertó a "target"; "ticks" = lo que dura la pausa de impacto y "height" = altura del
    // golpe sobre los pies de quien golpea (el destello sale ahí, dentro del cuerpo del golpeado: en las piernas, en la cabeza...)
    static void hit(Entity target, Entity attacker, int strength, int ticks, double height) {
        int level = Mth.clamp(strength, 0, 3);
        // Si el golpe es tuyo: el impact frame en tu pantalla
        if (attacker != null && attacker == net.minecraft.client.Minecraft.getInstance().player) {
            HitImpactFrame.trigger(level);
        }
        double now = FxClock.now();
        if (ticks > 0) {
            SHAKING.put(target.getId(), new Shake(now + ticks, SHAKE[level]));
        }
        if (!Config.IMPACT_FLASH.get()) {
            return;
        }
        // En el borde del golpeado que da a quien golpea, a la altura del golpe (más o menos la del pecho de quien golpea)
        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter();
        double y = center.y;
        double x = center.x;
        double z = center.z;
        if (attacker != null) {
            y = Mth.clamp(attacker.getY() + height, box.minY + 0.15, box.maxY - 0.1);
            Vec3 toward = new Vec3(attacker.getX() - center.x, 0.0, attacker.getZ() - center.z);
            if (toward.lengthSqr() > 1.0E-4) {
                toward = toward.normalize().scale(target.getBbWidth() * 0.55);
                x += toward.x;
                z += toward.z;
            }
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        FLASHES.add(new Flash(new Vec3(x, y, z), now, FLASH_SIZE[level] * (0.9f + 0.2f * random.nextFloat()),
                random.nextFloat() * Mth.TWO_PI, level >= 2));
    }

    // El temblor: justo antes de dibujar al golpeado se le mueve un poquito, distinto en cada fotograma
    @SubscribeEvent
    static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (SHAKING.isEmpty()) {
            return;
        }
        Entity entity = event.getEntity();
        Shake shake = SHAKING.get(entity.getId());
        if (shake == null) {
            return;
        }
        double now = FxClock.now();
        if (now >= shake.until()) {
            SHAKING.remove(entity.getId());
            return;
        }
        double amount = shake.amount();
        double seed = entity.getId() * 1.37;
        event.getPoseStack().translate(Math.sin(now * 41.0 + seed) * amount, Math.sin(now * 29.0 + seed * 2.0) * amount * 0.3,
                Math.cos(now * 37.0 + seed * 3.0) * amount);
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || FLASHES.isEmpty()) {
            return;
        }
        double now = FxClock.now();
        Iterator<Flash> iterator = FLASHES.iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().start() > Math.max(FLASH_TICKS, RING_TICKS)) {
                iterator.remove();
            }
        }
        if (FLASHES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        Quaternionf rotation = event.getCamera().rotation();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        Matrix4f matrix = poseStack.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Los destellos: de cara a la cámara, entran de golpe y se apagan mientras crecen un poco. Dos pasadas: una translúcida
        // (que se ve bien de día) y otra que suma luz (que brilla de noche)
        for (boolean glow : new boolean[] { false, true }) {
            VertexConsumer buffer = buffers.getBuffer(glow ? FxRenderTypes.glow(FLASH) : FxRenderTypes.soft(FLASH));
            for (Flash flash : FLASHES) {
                double age = now - flash.start();
                if (age > FLASH_TICKS) {
                    continue;
                }
                double progress = age / FLASH_TICKS;
                float alpha = (float) (age < 0.6 ? age / 0.6 : Math.pow(1.0 - (age - 0.6) / (FLASH_TICKS - 0.6), 1.5));
                float size = flash.size() * (float) (0.75 + 0.45 * (1.0 - (1.0 - progress) * (1.0 - progress)));
                billboard(buffer, matrix, rotation, flash.position().subtract(camera), size, flash.roll(),
                        alpha * (glow ? 0.7f : 0.9f));
            }
            buffers.endBatch(glow ? FxRenderTypes.glow(FLASH) : FxRenderTypes.soft(FLASH));
        }

        // Las ondas de los golpes fuertes: también de cara a la cámara, abriéndose
        VertexConsumer ringBuffer = null;
        for (Flash flash : FLASHES) {
            double age = now - flash.start();
            if (!flash.ring() || age > RING_TICKS) {
                continue;
            }
            if (ringBuffer == null) {
                ringBuffer = buffers.getBuffer(FxRenderTypes.soft(RING));
            }
            double progress = age / RING_TICKS;
            float size = flash.size() * (float) (0.6 + 1.4 * (1.0 - (1.0 - progress) * (1.0 - progress)));
            float alpha = 0.6f * (float) Math.pow(1.0 - progress, 1.3);
            billboard(ringBuffer, matrix, rotation, flash.position().subtract(camera), size, flash.roll(), alpha);
        }
        if (ringBuffer != null) {
            buffers.endBatch(FxRenderTypes.soft(RING));
        }
    }

    // Un cuadrado de cara a la cámara en "at" (relativo a la cámara), girado "roll" radianes
    private static void billboard(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3 at, float size, float roll,
            float alpha) {
        float half = size * 0.5f;
        float cos = Mth.cos(roll);
        float sin = Mth.sin(roll);
        float[][] corners = { { -1, -1, 0, 1 }, { 1, -1, 1, 1 }, { 1, 1, 1, 0 }, { -1, 1, 0, 0 } };
        for (float[] corner : corners) {
            float cx = (corner[0] * cos - corner[1] * sin) * half;
            float cy = (corner[0] * sin + corner[1] * cos) * half;
            Vector3f offset = rotation.transform(new Vector3f(cx, cy, 0.0f));
            FxRenderTypes.vertex(buffer, matrix, at.x + offset.x(), at.y + offset.y(), at.z + offset.z(), corner[2], corner[3],
                    WHITE, alpha);
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        FLASHES.clear();
        SHAKING.clear();
    }
}
