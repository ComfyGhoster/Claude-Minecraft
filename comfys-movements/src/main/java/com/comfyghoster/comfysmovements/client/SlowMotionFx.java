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

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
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
// - efecto de pantalla: tinte azul (que hace de niebla) y viñeta oscura. Fuerte para quien esquivó, suave para los jugadores
//   frenados. Es una capa de la interfaz, no un shader, así que funciona igual con shaders puestos
// - un anillo de partículas azules que se abre por el suelo hasta el borde de la zona, y destellos sobre lo que está frenado
// - cámara lenta de los proyectiles: este ordenador también calcula su vuelo, así que hay que saltarles ticks aquí igual que
//   en el servidor (los mobs no: su posición la manda el servidor)
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class SlowMotionFx {
    // Imagen cuadrada (la misma de Comfy's Thoughts): transparente en el centro y negra en los bordes
    private static final ResourceLocation VIGNETTE = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "textures/gui/vignette.png");
    private static final int VIGNETTE_SIZE = 512;
    // Ticks que tarda el efecto de pantalla en entrar y en salir
    private static final float FADE_TICKS = 5.0f;
    // Fuerza del efecto para quien esquivó y para quien es frenado
    private static final float DODGER_STRENGTH = 1.0f;
    private static final float SLOWED_STRENGTH = 0.45f;
    // Color del tinte (azul) y opacidades máximas del tinte y de la viñeta
    private static final int TINT_RGB = 0x4A7FD6;
    private static final float TINT_ALPHA = 0.28f;
    private static final float VIGNETTE_ALPHA = 0.85f;
    // El anillo tarda estos ticks en llegar al borde de la zona
    private static final int RING_TICKS = 8;
    private static final DustParticleOptions RING_DUST = new DustParticleOptions(new Vector3f(0.55f, 0.8f, 1.0f), 1.3f);
    private static final DustParticleOptions SLOWED_DUST = new DustParticleOptions(new Vector3f(0.55f, 0.8f, 1.0f), 0.8f);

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
            double radius = ring.radius() * (age + 1) / RING_TICKS;
            int points = 12 + (int) (radius * 5.0);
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

    // Capa de la interfaz: tinte azul y viñeta, con entrada y salida suaves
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
        int tintAlpha = Mth.clamp((int) (alpha * TINT_ALPHA * 255.0f), 0, 255);
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (tintAlpha << 24) | TINT_RGB);
        graphics.setColor(1.0f, 1.0f, 1.0f, alpha * VIGNETTE_ALPHA);
        graphics.blit(VIGNETTE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0.0f, 0.0f,
                VIGNETTE_SIZE, VIGNETTE_SIZE, VIGNETTE_SIZE, VIGNETTE_SIZE);
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }
}
