package com.comfyghoster.comfyscombat.client;

import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistTargets;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Fijar objetivo al estilo Ocarina of Time, con UNA sola tecla (Tab por defecto):
// - pulsarla fija al enemigo más cercano; volver a pulsarla lo suelta
// - con un objetivo fijado, apuntar con la mira hacia OTRO enemigo cambia el objetivo a ese (sin más teclas)
// - tus golpes van al objetivo fijado (el servidor lo comprueba) y al golpear el personaje se gira hacia él (FistController)
// - se suelta solo si muere, se aleja demasiado, o pasa un rato sin verse
// Solo se fijan enemigos: monstruos, mobs que te atacan y jugadores a los que se puede hacer daño. Nunca aldeanos, animales,
// tus mascotas ni lo que lleve la etiqueta de tipos de entidad "comfyscombat:no_lock_on" (ahí va Asha, la compañera)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class LockOn {
    public static final KeyMapping KEY = new KeyMapping("key." + ComfysCombat.MODID + ".lock_on",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_TAB, "key.categories." + ComfysCombat.MODID);

    private static final TagKey<EntityType<?>> NO_LOCK = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "no_lock_on"));

    // Para cambiar de objetivo con la mira: el otro enemigo tiene que estar a menos de estos grados de la mira, y al menos esos
    // otros grados más cerca de ella que el actual; y entre un cambio y otro pasan unos ticks
    private static final double SWITCH_AIM_DEGREES = 16.0;
    private static final double SWITCH_ADVANTAGE_DEGREES = 12.0;
    private static final int SWITCH_COOLDOWN_TICKS = 12;
    // Ticks seguidos sin verse (tras un muro) antes de soltarlo, y bloques de más sobre el alcance antes de soltarlo
    private static final int MAX_BLOCKED_TICKS = 60;
    private static final double RELEASE_EXTRA_RANGE = 6.0;

    private static LivingEntity target;
    private static int blockedTicks;
    private static int switchCooldown;

    private LockOn() {
    }

    // El enemigo fijado, o null
    public static LivingEntity target() {
        return target;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            target = null;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        boolean enabled = Config.LOCK_ON.get();
        // Siempre se vacían los clics de la tecla (con una pantalla abierta o desactivado no hacen nada)
        while (KEY.consumeClick()) {
            if (enabled && mc.screen == null) {
                toggle(player);
            }
        }
        if (!enabled || !player.isAlive()) {
            target = null;
            return;
        }
        if (target == null) {
            return;
        }
        if (!stillValid(player, target)) {
            target = null;
            return;
        }
        if (!player.hasLineOfSight(target)) {
            if (++blockedTicks > MAX_BLOCKED_TICKS) {
                target = null;
                return;
            }
        } else {
            blockedTicks = 0;
        }
        if (switchCooldown > 0) {
            switchCooldown--;
        } else {
            switchWithAim(player);
        }
    }

    private static void toggle(LocalPlayer player) {
        if (target != null) {
            target = null;
            player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.4f, 0.8f);
            return;
        }
        LivingEntity nearest = nearest(player);
        if (nearest != null) {
            target = nearest;
            blockedTicks = 0;
            switchCooldown = SWITCH_COOLDOWN_TICKS;
            player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.5f, 1.5f);
        }
    }

    // El enemigo fijable más cercano (al que se ve)
    private static LivingEntity nearest(LocalPlayer player) {
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates(player)) {
            double distance = candidate.distanceToSqr(player);
            if (distance < bestDistance && player.hasLineOfSight(candidate)) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    // Si la mira apunta claramente a otro enemigo mejor que al fijado, el objetivo pasa a ser ese
    private static void switchWithAim(LocalPlayer player) {
        double current = aimAngle(player, target);
        LivingEntity best = null;
        double bestAngle = current - SWITCH_ADVANTAGE_DEGREES;
        for (LivingEntity candidate : candidates(player)) {
            if (candidate == target) {
                continue;
            }
            double angle = aimAngle(player, candidate);
            if (angle < SWITCH_AIM_DEGREES && angle < bestAngle && player.hasLineOfSight(candidate)) {
                bestAngle = angle;
                best = candidate;
            }
        }
        if (best != null) {
            target = best;
            blockedTicks = 0;
            switchCooldown = SWITCH_COOLDOWN_TICKS;
            player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.3f);
        }
    }

    // Grados entre hacia dónde mira la cámara y la dirección al centro del enemigo
    private static double aimAngle(LocalPlayer player, LivingEntity entity) {
        Vec3 toTarget = entity.getBoundingBox().getCenter().subtract(player.getEyePosition());
        if (toTarget.lengthSqr() < 1.0E-6) {
            return 0.0;
        }
        double dot = Mth.clamp(toTarget.normalize().dot(player.getViewVector(1.0f)), -1.0, 1.0);
        return Math.toDegrees(Math.acos(dot));
    }

    private static List<LivingEntity> candidates(LocalPlayer player) {
        double range = Config.LOCK_RANGE.get();
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                entity -> lockable(player, entity) && entity.distanceToSqr(player) <= range * range);
    }

    private static boolean stillValid(LocalPlayer player, LivingEntity entity) {
        double range = Config.LOCK_RANGE.get() + RELEASE_EXTRA_RANGE;
        return !entity.isRemoved() && lockable(player, entity) && entity.level() == player.level()
                && entity.distanceToSqr(player) <= range * range;
    }

    // ¿Se puede fijar a esto? Solo enemigos (ver arriba). Asha y lo de la etiqueta "no_lock_on" nunca
    private static boolean lockable(LocalPlayer player, LivingEntity entity) {
        if (entity == player || !entity.isAlive() || entity.getType().is(NO_LOCK) || entity instanceof OwnableEntity
                || !FistTargets.canHit(player, entity)) {
            return false;
        }
        return entity instanceof Enemy || entity instanceof Player || (entity instanceof Mob mob && mob.getTarget() == player);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        target = null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Marcador en el mundo: un anillo en el suelo bajo el enemigo y una flecha que flota sobre su cabeza

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (target == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || target.isRemoved()) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = level.getGameTime() + partialTick;
        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        Vec3 base = target.getPosition(partialTick);
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());

        poseStack.pushPose();
        poseStack.translate(base.x - cameraPos.x, base.y - cameraPos.y, base.z - cameraPos.z);
        Matrix4f matrix = poseStack.last().pose();

        // Anillo en el suelo (late un poco)
        double radius = Math.max(0.6, target.getBbWidth() * 0.75) + 0.05 * Math.sin(time * 0.3);
        for (double angle = 0.0; angle < 360.0; angle += 10.0) {
            double a0 = Math.toRadians(angle);
            double a1 = Math.toRadians(angle + 10.0);
            double inner = radius - 0.07;
            ringQuad(buffer, matrix, a0, a1, inner, radius, 0.05f, 0.7f);
        }

        // Flecha hacia abajo sobre la cabeza, que sube y baja y siempre mira a la cámara
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        float height = target.getBbHeight() + 0.55f + 0.06f * (float) Math.sin(time * 0.25);
        float size = 0.17f;
        // (el vector "izquierda" de la cámara apunta a su izquierda: se resta para ir a la derecha)
        float rx = -left.x;
        float ry = -left.y;
        float rz = -left.z;
        float[] right = { rx, ry, rz };
        // Parte de arriba, ancha...
        arrowQuad(buffer, matrix, height, right, up, -size, size * 0.9f, size, size * 0.9f, size * 0.35f, -size * 0.4f,
                -size * 0.35f, -size * 0.4f);
        // ...y la punta (un triángulo hacia abajo, como un cuadrado con dos vértices juntos)
        arrowQuad(buffer, matrix, height, right, up, -size * 0.35f, -size * 0.4f, size * 0.35f, -size * 0.4f, 0.0f,
                -size * 1.5f, 0.0f, -size * 1.5f);

        poseStack.popPose();
        buffers.endBatch(RenderType.lightning());
    }

    // Un trozo plano del anillo en el suelo (se dibuja por las dos caras)
    private static void ringQuad(VertexConsumer buffer, Matrix4f matrix, double a0, double a1, double inner, double outer,
            float y, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        float x0 = (float) Math.cos(a0);
        float z0 = (float) Math.sin(a0);
        float x1 = (float) Math.cos(a1);
        float z1 = (float) Math.sin(a1);
        float in = (float) inner;
        float out = (float) outer;
        buffer.addVertex(matrix, x0 * in, y, z0 * in).setColor(255, 230, 140, a / 3);
        buffer.addVertex(matrix, x0 * out, y, z0 * out).setColor(255, 230, 140, a);
        buffer.addVertex(matrix, x1 * out, y, z1 * out).setColor(255, 230, 140, a);
        buffer.addVertex(matrix, x1 * in, y, z1 * in).setColor(255, 230, 140, a / 3);
        buffer.addVertex(matrix, x1 * in, y, z1 * in).setColor(255, 230, 140, a / 3);
        buffer.addVertex(matrix, x1 * out, y, z1 * out).setColor(255, 230, 140, a);
        buffer.addVertex(matrix, x0 * out, y, z0 * out).setColor(255, 230, 140, a);
        buffer.addVertex(matrix, x0 * in, y, z0 * in).setColor(255, 230, 140, a / 3);
    }

    // Un cuadrilátero de la flecha en el plano de la pantalla, sobre la cabeza (altura "height"): cada punto es
    // derecha·x + arriba·y. Se dibuja dos veces, con el orden al revés, para que se vea desde cualquier lado
    private static void arrowQuad(VertexConsumer buffer, Matrix4f matrix, float height, float[] right, Vector3f up, float x0,
            float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        float[][] points = { { x0, y0 }, { x1, y1 }, { x2, y2 }, { x3, y3 } };
        for (int i = 0; i < 4; i++) {
            arrowVertex(buffer, matrix, height, right, up, points[i][0], points[i][1]);
        }
        for (int i = 3; i >= 0; i--) {
            arrowVertex(buffer, matrix, height, right, up, points[i][0], points[i][1]);
        }
    }

    private static void arrowVertex(VertexConsumer buffer, Matrix4f matrix, float height, float[] right, Vector3f up, float x,
            float y) {
        buffer.addVertex(matrix, right[0] * x + up.x * y, height + right[1] * x + up.y * y, right[2] * x + up.z * y)
                .setColor(255, 230, 140, 235);
    }
}
