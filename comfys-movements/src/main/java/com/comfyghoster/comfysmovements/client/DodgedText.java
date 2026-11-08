package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// El "¡Esquivado!" que flota en el aire tras un esquive perfecto, en el idioma de cada jugador. Mismo estilo que los
// subtítulos de los demás mods Comfy's: blanco, sin fondo, con la sombra de siempre y la fuente de Minecraft.
// Sale sobre la cabeza de quien esquivó; si eres tú y estás en primera persona (no verías tu propia cabeza), sale en el
// aire delante de ti, en la dirección en la que mirabas al esquivar
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class DodgedText {
    private static final String KEY = ComfysMovements.MODID + ".dodged";
    // Duración, entrada y salida (ticks), cuánto sube mientras dura (bloques) y tamaño del texto
    private static final float LIFE_TICKS = 24.0f;
    private static final float FADE_IN_TICKS = 3.0f;
    private static final float FADE_OUT_TICKS = 8.0f;
    private static final double RISE = 0.6;
    private static final float SCALE = 0.03f;
    // En primera persona: a qué distancia delante de los ojos y cuánto más alto
    private static final double FIRST_PERSON_DISTANCE = 2.5;
    private static final double FIRST_PERSON_LIFT = 0.3;
    // Sobre la cabeza: cuánto por encima
    private static final double OVER_HEAD = 0.5;

    // direction = solo para tu propio esquive en primera persona (null en el resto)
    private record Entry(int entityId, long startTick, Vec3 direction) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private DodgedText() {
    }

    public static void add(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.SHOW_DODGED_TEXT.get() || mc.level == null || mc.player == null) {
            return;
        }
        Vec3 direction = null;
        if (entityId == mc.player.getId() && mc.options.getCameraType().isFirstPerson()) {
            float yaw = mc.player.getYRot() * Mth.DEG_TO_RAD;
            direction = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        }
        ENTRIES.add(new Entry(entityId, mc.level.getGameTime(), direction));
    }

    static void clear() {
        ENTRIES.clear();
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ENTRIES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = level.getGameTime() + partialTick;
        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Font font = mc.font;
        Component text = Component.translatable(KEY);
        float halfWidth = font.width(text) / 2.0f;

        Iterator<Entry> iterator = ENTRIES.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            double age = now - entry.startTick();
            if (age >= LIFE_TICKS || age < -1.0) {
                iterator.remove();
                continue;
            }
            Entity entity = level.getEntity(entry.entityId());
            if (entity == null) {
                continue;
            }
            Vec3 position;
            if (entry.direction() != null) {
                // Sigue al jugador (si esquiva hacia delante no se lo come), pero no gira con la cámara
                position = entity.getEyePosition(partialTick).add(entry.direction().scale(FIRST_PERSON_DISTANCE))
                        .add(0.0, FIRST_PERSON_LIFT, 0.0);
            } else {
                position = entity.getPosition(partialTick).add(0.0, entity.getBbHeight() + OVER_HEAD, 0.0);
            }
            position = position.add(0.0, RISE * age / LIFE_TICKS, 0.0);

            float alpha = (float) Math.min(1.0, Math.min(age / FADE_IN_TICKS, (LIFE_TICKS - age) / FADE_OUT_TICKS));
            // Minecraft trata las opacidades casi nulas como "opaco del todo": por debajo de esto no se dibuja
            int alphaByte = Mth.clamp((int) (alpha * 255.0f), 0, 255);
            if (alphaByte < 8) {
                continue;
            }

            poseStack.pushPose();
            poseStack.translate(position.x - cameraPos.x, position.y - cameraPos.y, position.z - cameraPos.z);
            // Siempre de cara a la cámara, como los nombres de los jugadores
            poseStack.mulPose(camera.rotation());
            poseStack.scale(SCALE, -SCALE, SCALE);
            font.drawInBatch(text, -halfWidth, 0.0f, (alphaByte << 24) | 0xFFFFFF, true, poseStack.last().pose(), buffers,
                    Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }
        buffers.endBatch();
    }
}
