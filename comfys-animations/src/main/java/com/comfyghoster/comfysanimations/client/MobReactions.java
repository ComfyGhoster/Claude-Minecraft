package com.comfyghoster.comfysanimations.client;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

// MOBS MÁS VIVOS (solo se ve en tu pantalla; su IA del servidor no cambia):
//  - animales y aldeanos GIRAN LA CABEZA hacia ti cuando estás cerca (un rato sí, un rato no)
//  - se SACUDEN al salir del agua (los lobos ya lo hacen solos: a ellos no se les toca)
//  - dan un RESPINGO con explosiones y truenos cercanos y miran hacia el ruido unos segundos
//  - con LLUVIA encima se encogen un poco y bajan la cabeza
// Cómo: justo antes de dibujar el mob (RenderLivingEvent.Pre) se cambia un momento hacia dónde mira la cabeza y se inclina/desplaza
// el modelo entero; justo después (Post) se deja todo como estaba. Así sirve para casi cualquier modelo sin tocar sus clases
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class MobReactions {
    private static final RandomSource RANDOM = RandomSource.create();
    // Por id de entidad (se vacía al cambiar de mundo y se quitan los que hace rato que no están cerca)
    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final int FORGET_TICKS = 200;
    private static ClientLevel level;
    private static int ticks;

    // Lo que lleva cada mob
    private static final class State {
        // Último tick en que estuvo cerca (o en que lo asustó un ruido)
        int seen;
        boolean wasInWater;
        // Sacudida tras salir del agua (ticks que quedan), respingo (ticks que quedan)
        int shake;
        int flinch;
        // Mirar al jugador: peso actual/anterior, ticks del turno y si ahora toca mirar
        float look;
        float lookO;
        int lookTimer;
        boolean looking;
        // Mirar hacia un ruido: posición y ticks que quedan
        Vec3 noise;
        int noiseTimer;
        // Encogido por la lluvia (peso actual/anterior)
        float rain;
        float rainO;
        // Lo que se cambió en el Pre para devolverlo en el Post
        boolean applied;
        float savedHead;
        float savedHeadO;
        float savedXRot;
        float savedXRotO;
    }

    private MobReactions() {
    }

    // ¿A qué mobs se les ponen estas reacciones? Animales y aldeanos (los monstruos ya tienen su propia mirada de caza)
    private static boolean eligible(Entity e) {
        return (e instanceof Animal || e instanceof AbstractVillager) && !(e instanceof Enemy) && !(e instanceof Player);
    }

    // Una explosión o un trueno: respingo y mirar hacia allí (llamado desde Reactions al oír el sonido)
    static void onLoudNoise(Minecraft mc, Vec3 pos, double range, boolean thunder) {
        if (!Config.MOB_REACTIONS.get() || mc.level == null) {
            return;
        }
        for (Mob mob : mc.level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(pos, pos).inflate(range),
                e -> eligible(e) && e.isAlive())) {
            State s = STATES.computeIfAbsent(mob.getId(), id -> new State());
            s.seen = ticks;
            // Cada uno con una duración algo distinta: no reaccionan todos igual, como robots
            s.flinch = 12 + RANDOM.nextInt(3);
            if (!thunder || mob.position().distanceToSqr(pos) < 24.0 * 24.0) {
                s.noise = pos;
                s.noiseTimer = 50 + RANDOM.nextInt(30);
            }
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            level = mc.level;
            STATES.clear();
        }
        if (mc.level == null || mc.isPaused() || mc.player == null) {
            return;
        }
        if (!Config.MOB_REACTIONS.get()) {
            STATES.clear();
            return;
        }
        ticks++;
        boolean lookAt = Config.MOB_LOOK_AT_PLAYER.get();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        for (Mob mob : mc.level.getEntitiesOfClass(Mob.class, mc.player.getBoundingBox().inflate(32.0), e -> eligible(e))) {
            if (mob.position().distanceToSqr(cam) > 32.0 * 32.0) {
                continue;
            }
            State s = STATES.computeIfAbsent(mob.getId(), id -> new State());
            s.seen = ticks;
            // Salir del agua -> sacudirse (si no es un lobo, que ya lo hace)
            boolean inWater = mob.isInWater();
            if (s.wasInWater && !inWater && !(mob instanceof Wolf) && mob.onGround()) {
                s.shake = 24;
            } else if (s.wasInWater && !inWater) {
                s.shake = 0;
            }
            if (!inWater && s.shake > 0) {
                s.shake--;
            }
            s.wasInWater = inWater || (s.wasInWater && !mob.onGround());
            if (s.flinch > 0) {
                s.flinch--;
            }
            if (s.noiseTimer > 0 && --s.noiseTimer <= 0) {
                s.noise = null;
            }
            // Mirar al jugador por turnos (2-5 s sí, 2-6 s no) si está cerca y lo ve
            if (--s.lookTimer <= 0) {
                s.looking = !s.looking && RANDOM.nextFloat() < 0.7f;
                s.lookTimer = s.looking ? 40 + RANDOM.nextInt(60) : 40 + RANDOM.nextInt(80);
            }
            boolean wantLook = lookAt && s.looking && mob.distanceToSqr(mc.player) < 6.0 * 6.0 && !mob.isVehicle()
                    && !mc.player.isInvisible() && mob.hasLineOfSight(mc.player);
            s.lookO = s.look;
            s.look += ((wantLook || s.noise != null ? 1.0f : 0.0f) - s.look) * 0.15f;
            // Lluvia encima -> encogido
            s.rainO = s.rain;
            boolean raining = mc.level.isRainingAt(mob.blockPosition().above());
            s.rain += ((raining ? 1.0f : 0.0f) - s.rain) * 0.05f;
        }
        // Los que están más lejos (un trueno asusta hasta a 48 bloques): lo que tuvieran a medias se acaba, sin quedarse congelados
        STATES.values().removeIf(s -> {
            if (s.seen != ticks) {
                settle(s);
            }
            return ticks - s.seen > FORGET_TICKS;
        });
    }

    private static void settle(State s) {
        s.shake = Math.max(0, s.shake - 1);
        s.flinch = Math.max(0, s.flinch - 1);
        if (s.noiseTimer > 0 && --s.noiseTimer <= 0) {
            s.noise = null;
        }
        s.lookO = s.look;
        s.look += ((s.noise != null ? 1.0f : 0.0f) - s.look) * 0.15f;
        s.rainO = s.rain;
        s.rain -= s.rain * 0.05f;
    }

    // ANTES DE DIBUJAR: cabeza hacia el objetivo y el cuerpo sacudiéndose/encogido/dando el respingo.
    // Prioridad LOWEST: si otro mod cancela el dibujado, este no llega a ejecutarse (y así el Post siempre empareja con el Pre)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRenderPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity e = event.getEntity();
        if (!eligible(e) || !Config.MOB_REACTIONS.get()) {
            return;
        }
        State s = STATES.get(e.getId());
        if (s == null) {
            return;
        }
        s.applied = false;
        float pt = event.getPartialTick();
        float look = Mth.lerp(pt, s.lookO, s.look);
        float rain = Mth.lerp(pt, s.rainO, s.rain);
        if (look < 0.01f && rain < 0.01f && s.shake <= 0 && s.flinch <= 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // 1) La CABEZA: se guarda lo que había y se pone el giro mezclado
        s.savedHead = e.yHeadRot;
        s.savedHeadO = e.yHeadRotO;
        s.savedXRot = e.getXRot();
        s.savedXRotO = e.xRotO;
        float bodyYaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot);
        float headYaw = Mth.rotLerp(pt, e.yHeadRotO, e.yHeadRot);
        float headPitch = Mth.lerp(pt, e.xRotO, e.getXRot());
        Vec3 target = s.noise != null ? s.noise : (mc.player != null ? mc.player.getEyePosition(pt) : null);
        if (target != null && look > 0.01f) {
            Vec3 eye = e.getEyePosition(pt);
            Vec3 to = target.subtract(eye);
            float wantYaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0f;
            float wantPitch = (float) (-Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG);
            // Sin torcer el cuello: como mucho 75° respecto al cuerpo
            float rel = Mth.clamp(Mth.wrapDegrees(wantYaw - bodyYaw), -75.0f, 75.0f);
            headYaw = headYaw + Mth.wrapDegrees(bodyYaw + rel - headYaw) * look;
            headPitch = Mth.lerp(look, headPitch, Mth.clamp(wantPitch, -40.0f, 40.0f));
        }
        // Con lluvia, cabeza algo gacha
        headPitch = Mth.clamp(headPitch + 18.0f * rain, -60.0f, 60.0f);
        e.yHeadRot = headYaw;
        e.yHeadRotO = headYaw;
        e.setXRot(headPitch);
        e.xRotO = headPitch;
        // 2) El CUERPO entero (se deshace en el Post con popPose)
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        s.applied = true;
        float time = e.tickCount + pt;
        if (s.flinch > 0) {
            // Respingo: brinco corto y se aplasta un poco al caer
            float f = (s.flinch - pt) / 14.0f;
            float hop = Mth.sin(Mth.clamp(1.0f - f, 0.0f, 1.0f) * Mth.PI);
            ps.translate(0.0, 0.22 * hop, 0.0);
            ps.scale(1.0f + 0.04f * (1.0f - hop) * f, 1.0f - 0.05f * (1.0f - hop) * f + 0.04f * hop, 1.0f + 0.04f * (1.0f - hop) * f);
        }
        if (s.shake > 0) {
            // Sacudida rápida de lado a lado alrededor de su eje, cada vez más suave
            float amount = (s.shake - pt) / 24.0f;
            float angle = Mth.sin(time * 2.4f) * 14.0f * amount;
            float h = e.getBbHeight() * 0.5f;
            ps.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
            ps.translate(0.0, h, 0.0);
            ps.mulPose(Axis.ZP.rotationDegrees(angle));
            ps.translate(0.0, -h, 0.0);
            ps.mulPose(Axis.YP.rotationDegrees(bodyYaw));
        }
        if (rain > 0.01f) {
            // Encogido: un poco más bajo y ancho
            ps.scale(1.0f + 0.03f * rain, 1.0f - 0.05f * rain, 1.0f + 0.03f * rain);
        }
    }

    // DESPUÉS DE DIBUJAR: se deja todo como estaba
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRenderPost(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity e = event.getEntity();
        State s = STATES.get(e.getId());
        if (s == null || !s.applied) {
            return;
        }
        s.applied = false;
        event.getPoseStack().popPose();
        e.yHeadRot = s.savedHead;
        e.yHeadRotO = s.savedHeadO;
        e.setXRot(s.savedXRot);
        e.xRotO = s.savedXRotO;
    }
}
