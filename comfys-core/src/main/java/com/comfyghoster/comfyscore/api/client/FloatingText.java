package com.comfyghoster.comfyscore.api.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfyscore.ComfysCore;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// TEXTOS QUE FLOTAN EN EL AIRE (en el mundo, no en la interfaz) sobre la cabeza de alguien: el "¡Esquivado!" de Comfy's Movements, el
// "¡Bloqueado!" de Comfy's Combat... Mismo estilo que los subtítulos de los mods Comfy's: sin fondo, con la sombra de siempre y la fuente de
// Minecraft. Suben un poco y se desvanecen. Si son tuyos y estás en primera persona (no verías tu propia cabeza), salen en el aire delante de ti,
// hacia donde mirabas en ese momento
@EventBusSubscriber(modid = ComfysCore.MODID, value = Dist.CLIENT)
public final class FloatingText {
    // Duración, entrada y salida (ticks), cuánto sube mientras dura (bloques) y tamaño del texto
    private static final float LIFE_TICKS = 24.0f;
    private static final float FADE_IN_TICKS = 3.0f;
    private static final float FADE_OUT_TICKS = 8.0f;
    private static final double RISE = 0.6;
    private static final float SCALE = 0.03f;
    private static final double LINE = 0.34;
    // En primera persona: a qué distancia delante de los ojos y cuánto más alto
    private static final double FIRST_PERSON_DISTANCE = 2.5;
    private static final double FIRST_PERSON_LIFT = 0.3;
    // Sobre la cabeza: cuánto por encima
    private static final double OVER_HEAD = 0.5;
    // Los sueltos (pop): cuántos a la vez, y el número de entidad que llevan (ninguna)
    private static final int MAX_POPS = 40;
    // Lo más oscuro que se ponen los que cuentan la luz
    private static final float DARKEST = 0.34f;
    private static final int NOBODY = Integer.MIN_VALUE;

    // direction = solo para los tuyos en primera persona (null en el resto)
    // at = en un punto fijo del mundo en vez de sobre alguien (null en el resto); scale = tamaño, 1 = el normal
    // light = la luz de ese punto (0 a 1); menos de 0 = la de quien lo lleva, que se va mirando (los que tienen dibujo); 1 = sin contarla (los avisos)
    private record Entry(int entityId, Component text, int color, long startTick, Vec3 direction, Icon icon, Vec3 at, float scale, float light) {
    }

    // Un dibujo delante del texto: su textura y el trozo (de 0 a 1), y lo que mide al lado de las letras (que miden 8)
    public record Icon(ResourceLocation texture, float u0, float v0, float u1, float v1, float size) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private FloatingText() {
    }

    // color: RGB. Si esa entidad ya tenía ese mismo texto en el aire, empieza de nuevo (varios golpes seguidos no amontonan letras)
    public static void add(int entityId, Component text, int color) {
        add(entityId, text, color, null);
    }

    // Lo mismo con un dibujo delante (icon = null: sin él)
    public static void add(int entityId, Component text, int color, Icon icon) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        Vec3 direction = null;
        if (entityId == mc.player.getId() && mc.options.getCameraType().isFirstPerson()) {
            float yaw = mc.player.getYRot() * Mth.DEG_TO_RAD;
            direction = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        }
        ENTRIES.removeIf(e -> e.entityId() == entityId && e.text().equals(text));
        ENTRIES.add(new Entry(entityId, text, color, mc.level.getGameTime(), direction, icon, null, 1.0f, icon == null ? 1.0f : -1.0f));
    }

    // Uno suelto en un punto del mundo (el daño de un golpe): no sigue a nadie, no espera turno con los demás y puede ser más grande. Entra con un
    // pequeño salto de tamaño
    public static void pop(Vec3 at, Component text, int color, float scale) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // (con muchos golpes a la vez, los más viejos se van: que no llenen la pantalla)
        while (ENTRIES.stream().filter(e -> e.at() != null).count() >= MAX_POPS) {
            ENTRIES.remove(ENTRIES.stream().filter(e -> e.at() != null).findFirst().orElseThrow());
        }
        ENTRIES.add(new Entry(NOBODY, text, color, mc.level.getGameTime(), null, null, at, scale, WorldLight.at(mc.level, at)));
    }

    private static int shade(int rgb, float light) {
        return (int) ((rgb >> 16 & 255) * light) << 16 | (int) ((rgb >> 8 & 255) * light) << 8 | (int) ((rgb & 255) * light);
    }

    // Al salir del mundo se olvidan (los números de entidad y la hora serán otros)
    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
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

        Iterator<Entry> iterator = ENTRIES.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            double age = now - entry.startTick();
            if (age >= LIFE_TICKS || age < -1.0) {
                iterator.remove();
                continue;
            }
            Entity entity = level.getEntity(entry.entityId());
            if (entity == null && entry.at() == null) {
                continue;
            }
            Vec3 position;
            if (entry.at() != null) {
                position = entry.at();
            } else if (entry.direction() != null) {
                // Sigue al jugador (si va hacia delante no se lo come), pero no gira con la cámara
                position = entity.getEyePosition(partialTick).add(entry.direction().scale(FIRST_PERSON_DISTANCE))
                        .add(0.0, FIRST_PERSON_LIFT, 0.0);
            } else {
                position = entity.getPosition(partialTick).add(0.0, entity.getBbHeight() + OVER_HEAD, 0.0);
            }
            if (entry.icon() != null) {
                // (los que llevan dibujo van a un lado, a la altura de la cara: encima de la cabeza taparían la brújula y los otros textos)
                Vector3f left = camera.getLeftVector();
                double side = entry.direction() != null ? 0.95 : 0.85;
                position = position.add(-left.x() * side, entry.direction() != null ? -0.55 : -0.95, -left.z() * side);
            }
            position = position.add(0.0, RISE * age / LIFE_TICKS, 0.0);
            // Dos textos a la vez sobre el mismo (parar y esquivar casi juntos): cada uno en su renglón, el más nuevo abajo
            for (Entry newer : ENTRIES.subList(ENTRIES.indexOf(entry) + 1, ENTRIES.size())) {
                position = entry.at() == null && newer.entityId() == entry.entityId() ? position.add(0.0, LINE, 0.0) : position;
            }

            float alpha = (float) Math.min(1.0, Math.min(age / FADE_IN_TICKS, (LIFE_TICKS - age) / FADE_OUT_TICKS));
            // Minecraft trata las opacidades casi nulas como "opaco del todo": por debajo de esto no se dibuja
            int alphaByte = Mth.clamp((int) (alpha * 255.0f), 0, 255);
            if (alphaByte < 8) {
                continue;
            }

            // De noche, en una cueva o a la sombra se oscurece, como todo lo que hay alrededor; nunca tanto que no se lea
            float light = Math.max(DARKEST, entry.light() < 0.0f ? WorldLight.of(level, entity) : entry.light());
            int color = shade(entry.color(), light);
            poseStack.pushPose();
            poseStack.translate(position.x - cameraPos.x, position.y - cameraPos.y, position.z - cameraPos.z);
            // Siempre de cara a la cámara, como los nombres de los jugadores
            poseStack.mulPose(camera.rotation());
            float scale = SCALE * entry.scale();
            if (entry.at() != null) {
                scale *= 1.0f + 0.45f * (float) Math.max(0.0, 1.0 - age / 4.0);
            }
            poseStack.scale(scale, -scale, scale);
            Icon icon = entry.icon();
            float wide = font.width(entry.text()) + (icon == null ? 0.0f : icon.size() + 2.0f);
            float x = -wide / 2.0f;
            if (icon != null) {
                float y = (8.0f - icon.size()) / 2.0f;
                VertexConsumer quad = buffers.getBuffer(RenderType.text(icon.texture()));
                Matrix4f matrix = poseStack.last().pose();
                int white = alphaByte << 24 | shade(0xFFFFFF, light);
                quad.addVertex(matrix, x, y, 0.0f).setColor(white).setUv(icon.u0(), icon.v0()).setLight(LightTexture.FULL_BRIGHT);
                quad.addVertex(matrix, x, y + icon.size(), 0.0f).setColor(white).setUv(icon.u0(), icon.v1()).setLight(LightTexture.FULL_BRIGHT);
                quad.addVertex(matrix, x + icon.size(), y + icon.size(), 0.0f).setColor(white).setUv(icon.u1(), icon.v1()).setLight(LightTexture.FULL_BRIGHT);
                quad.addVertex(matrix, x + icon.size(), y, 0.0f).setColor(white).setUv(icon.u1(), icon.v0()).setLight(LightTexture.FULL_BRIGHT);
                x += icon.size() + 2.0f;
            }
            font.drawInBatch(entry.text(), x, 0.0f, (alphaByte << 24) | color, true, poseStack.last().pose(), buffers,
                    Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }
        buffers.endBatch();
    }
}
