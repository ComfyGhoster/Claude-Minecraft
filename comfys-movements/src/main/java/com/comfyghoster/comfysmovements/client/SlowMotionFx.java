package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.PerfectDodgePayload;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// Lo que se ve de la zona lenta en cada ordenador:
// - efecto de pantalla: un velo frío muy ligero, bordes azulados que laten, ondas y motas de luz. Fuerte para quien esquivó, suave para los jugadores
//   frenados. Es una capa de la interfaz, no un shader, así que funciona igual con shaders puestos
// - un anillo de partículas azules que se abre por el suelo hasta el borde de la zona, y destellos sobre lo que está frenado
// - cámara lenta de los proyectiles: este ordenador también calcula su vuelo, así que hay que saltarles ticks aquí igual que
//   en el servidor (los mobs no: su posición la manda el servidor)
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class SlowMotionFx {
    // Ticks que tarda el efecto de pantalla en entrar y en salir
    private static final float FADE_TICKS = 5.0f;
    // Fuerza del efecto para quien esquivó y para quien es frenado
    private static final float DODGER_STRENGTH = 1.0f;
    private static final float SLOWED_STRENGTH = 0.45f;
    // El anillo tarda estos ticks en llegar al borde de la zona
    private static final int RING_TICKS = 8;
    private static final DustParticleOptions RING_DUST = new DustParticleOptions(new Vector3f(0.55f, 0.8f, 1.0f), 0.4f);
    private static final DustParticleOptions SLOWED_DUST = new DustParticleOptions(new Vector3f(0.55f, 0.8f, 1.0f), 0.35f);

    private record Slowed(long startTick, long endTick, int tickRate, boolean projectile) {
    }

    private record Ring(double x, double y, double z, float radius, long startTick) {
    }

    // Entidades frenadas (por su número de entidad) y anillos en curso. Los ticks son la hora del mundo en este ordenador
    private static final Map<Integer, Slowed> SLOWED = new HashMap<>();
    private static final List<Ring> RINGS = new ArrayList<>();
    private static long fxStart;
    private static long fxEnd;
    private static float fxStrength;

    private SlowMotionFx() {
    }

    public static void onPerfectDodge(PerfectDodgePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && payload.dodgerId() == mc.player.getId()) {
            MovementController.refreshDodge();
        }
        if (mc.level == null || mc.player == null || !payload.zone()) {
            return;
        }
        long now = mc.level.getGameTime();
        RINGS.add(new Ring(payload.x(), payload.y(), payload.z(), payload.radius(), now));
        addSlowed(mc.level, payload.slowedIds(), now, payload.ticks(), payload.tickRate());
        addSlowed(mc.level, payload.bossIds(), now, Math.max(1, payload.ticks() / 2), payload.tickRate());
        if (payload.dodgerId() == mc.player.getId()) {
            startScreenEffect(now, payload.ticks(), DODGER_STRENGTH);
        } else if (payload.slowedIds().contains(mc.player.getId())) {
            startScreenEffect(now, payload.ticks(), SLOWED_STRENGTH);
        }
    }

    private static void addSlowed(ClientLevel level, List<Integer> ids, long now, int ticks, int tickRate) {
        for (int id : ids) {
            Entity entity = level.getEntity(id);
            SLOWED.put(id, new Slowed(now, now + ticks, tickRate, entity instanceof Projectile));
        }
    }

    private static void startScreenEffect(long now, int ticks, float strength) {
        // Si ya había uno (otra zona), se queda el más fuerte
        if (now < fxEnd && strength < fxStrength) {
            fxEnd = Math.max(fxEnd, now + ticks);
            return;
        }
        fxStart = now;
        fxEnd = now + ticks;
        fxStrength = strength;
    }

    // Cámara lenta de los proyectiles en este ordenador
    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (SLOWED.isEmpty() || !entity.level().isClientSide()) {
            return;
        }
        Slowed slowed = SLOWED.get(entity.getId());
        if (slowed == null || !slowed.projectile()) {
            return;
        }
        long now = entity.level().getGameTime();
        if (now < slowed.endTick() && (now - slowed.startTick()) % slowed.tickRate() != 0) {
            event.setCanceled(true);
        }
    }

    // Partículas del anillo y de lo que está frenado; limpia lo que ya terminó
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused() || (RINGS.isEmpty() && SLOWED.isEmpty())) {
            return;
        }
        long now = level.getGameTime();
        Iterator<Ring> rings = RINGS.iterator();
        while (rings.hasNext()) {
            Ring ring = rings.next();
            long age = now - ring.startTick();
            if (age >= RING_TICKS || age < 0) {
                rings.remove();
                continue;
            }
            // El anillo del suelo, sutil: pocas motas y solo la mitad de los ticks (antes se veía un círculo muy marcado)
            if (age % 2 == 1) {
                continue;
            }
            double radius = ring.radius() * (age + 1) / RING_TICKS;
            int points = 8 + (int) (radius * 1.5);
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0 * i / points;
                level.addParticle(RING_DUST, ring.x() + Math.cos(angle) * radius, ring.y() + 0.2, ring.z() + Math.sin(angle) * radius,
                        0.0, 0.0, 0.0);
            }
        }
        Iterator<Map.Entry<Integer, Slowed>> slowed = SLOWED.entrySet().iterator();
        while (slowed.hasNext()) {
            Map.Entry<Integer, Slowed> entry = slowed.next();
            if (now >= entry.getValue().endTick() || now < entry.getValue().startTick()) {
                slowed.remove();
                continue;
            }
            // Cada pocos ticks, un destello azul sobre la cabeza de cada mob o jugador frenado
            Entity entity = level.getEntity(entry.getKey());
            if (entity instanceof LivingEntity && (now + entry.getKey()) % 4 == 0) {
                level.addParticle(SLOWED_DUST, entity.getX() + (level.random.nextDouble() - 0.5) * entity.getBbWidth(),
                        entity.getY() + entity.getBbHeight() + 0.2, entity.getZ() + (level.random.nextDouble() - 0.5) * entity.getBbWidth(),
                        0.0, 0.0, 0.0);
            }
        }
    }

    // Al salir del mundo se olvida todo (los números de entidad y la hora del mundo serán otros)
    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SLOWED.clear();
        RINGS.clear();
        fxEnd = 0;
        DodgedText.clear();
    }

    // Capa de la interfaz: velo, bordes, ondas y motas, con entrada y salida suaves
    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        float setting = Config.SLOW_MOTION_SCREEN_EFFECT.get().floatValue();
        if (mc.level == null || setting <= 0.0f) {
            return;
        }
        float now = mc.level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(false);
        if (now < fxStart || now > fxEnd) {
            return;
        }
        float envelope = Math.min(1.0f, Math.min((now - fxStart) / FADE_TICKS, (fxEnd - now) / FADE_TICKS));
        float alpha = Mth.clamp(envelope, 0.0f, 1.0f) * fxStrength * setting;
        if (alpha < 0.004f) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        float seconds = (Util.getMillis() % 100000L) / 1000.0f;
        float elapsed = now - fxStart;
        // 1. Un velo muy ligero y frío sobre todo (casi imperceptible: da "aire" de cámara lenta, no un óvalo azul)
        graphics.fill(0, 0, w, h, (Mth.clamp((int) (alpha * 22.0f), 0, 255) << 24) | 0xBFE4FF);
        // 2. Un fogonazo claro al empezar, que se apaga en un instante
        float flash = Mth.clamp(1.0f - elapsed / 4.0f, 0.0f, 1.0f);
        if (flash > 0.0f) {
            graphics.fill(0, 0, w, h, (Mth.clamp((int) (flash * alpha * 90.0f), 0, 255) << 24) | 0xFFFFFF);
        }
        // 3. El brillo de los bordes: cian en el borde que se vuelve blanco hacia dentro, latiendo despacio
        float pulse = 0.85f + 0.15f * Mth.sin(seconds * 3.0f);
        int steps = 16;
        int depthX = Math.round(w * 0.14f);
        int depthY = Math.round(h * 0.2f);
        for (int i = 0; i < steps; i++) {
            float t = 1.0f - i / (float) steps;
            int a = Mth.clamp((int) (255.0f * 0.5f * alpha * pulse * t * t * t), 0, 255);
            if (a <= 0) {
                continue;
            }
            int rgb = i < 4 ? 0x4FC3FF : i < 9 ? 0x8FDCFF : 0xDDF4FF;
            int color = (a << 24) | rgb;
            int x0 = depthX * i / steps;
            int x1 = depthX * (i + 1) / steps;
            int y0 = depthY * i / steps;
            int y1 = depthY * (i + 1) / steps;
            graphics.fill(x0, 0, x1, h, color);
            graphics.fill(w - x1, 0, w - x0, h, color);
            graphics.fill(x1, y0, w - x1, y1, color);
            graphics.fill(x1, h - y1, w - x1, h - y0, color);
        }
        // 4. Ondas de tiempo: aros finos que se abren desde el centro, uno tras otro, y se desvanecen
        PoseStack pose = graphics.pose();
        float cx = w / 2.0f;
        float cy = h / 2.0f;
        float reach = (float) Math.sqrt(cx * cx + cy * cy);
        int segments = 56;
        for (int ring = 0; ring < 3; ring++) {
            float phase = ((elapsed + ring * 7.0f) % 21.0f) / 21.0f;
            float radius = reach * (0.12f + 0.95f * phase);
            int a = Mth.clamp((int) (255.0f * 0.38f * alpha * (1.0f - phase) * (1.0f - phase)), 0, 255);
            if (a <= 2) {
                continue;
            }
            float arc = (float) (Math.PI * 2.0 * radius / segments);
            for (int s = 0; s < segments; s++) {
                pose.pushPose();
                pose.translate(cx, cy, 0.0f);
                pose.mulPose(Axis.ZP.rotation(Mth.TWO_PI * s / segments));
                graphics.fill(Math.round(radius), 0, Math.round(radius) + 1, Math.max(1, Math.round(arc)), (a << 24) | 0xCFEFFF);
                pose.popPose();
            }
        }
        // 5. Motas de luz que suben flotando despacio y titilan
        for (int i = 0; i < 26; i++) {
            float sx = noise01(i, 1) * w;
            float speed = 0.04f + noise01(i, 2) * 0.05f;
            float sy = h - ((seconds * speed + noise01(i, 3)) % 1.0f) * h;
            float twinkle = 0.5f + 0.5f * Mth.sin(seconds * (2.0f + noise01(i, 4) * 3.0f) + i);
            int a = Mth.clamp((int) (255.0f * 0.75f * alpha * twinkle), 0, 255);
            int size = noise01(i, 5) > 0.7f ? 3 : 2;
            graphics.fill(Math.round(sx), Math.round(sy), Math.round(sx) + size, Math.round(sy) + size, (a << 24) | 0xE8F8FF);
        }
        RenderSystem.disableBlend();
    }

    // Azar fijo entre 0 y 1 para cada (índice, uso): las motas siempre en los mismos sitios sin guardar nada
    private static float noise01(int i, int use) {
        int hash = i * 374761393 + use * 668265263;
        hash = (hash ^ (hash >>> 13)) * 1274126177;
        hash ^= hash >>> 16;
        return (hash & 0xFFFFFF) / (float) 0x1000000;
    }
}