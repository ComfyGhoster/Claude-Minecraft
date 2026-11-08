package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Matrix4f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// La "sombra" que deja el giro en el suelo, como si el barrido hubiera aplastado la hierba o removido la arena (al estilo de
// las huellas de Soft Imprints). Es un anillo negro y translúcido, del cuerpo al radio del golpe, que solo se pinta sobre
// bloques blandos: hierba, tierra, arena, grava, nieve, barro, arcilla... (en piedra o madera no queda marca).
// Se calcula una vez al girar (qué bloques y a qué altura está su cara de arriba) y luego solo se dibuja, desvaneciéndose
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class SweepMarks {
    // Opacidad máxima (0,3 = una sombra suave), de dónde a dónde va el anillo (desde el centro) y cuánto se difuminan sus bordes
    private static final float MAX_ALPHA = 0.3f;
    private static final double INNER_RADIUS = 0.6;
    private static final double EDGE_SOFTNESS = 0.7;
    // Ticks: lo que tarda en aparecer (mientras gira), lo que se queda y lo que tarda en irse
    private static final float APPEAR_TICKS = 8.0f;
    private static final float STAY_TICKS = 120.0f;
    private static final float FADE_TICKS = 60.0f;
    // Hasta cuántos bloques por encima y por debajo de los pies se busca el suelo, y cuántas marcas a la vez como mucho
    private static final int SEARCH_UP = 1;
    private static final int SEARCH_DOWN = 3;
    private static final int MAX_MARKS = 8;
    // Un poco por encima de la cara del bloque, para que no parpadee con ella
    private static final double LIFT = 0.004;

    // La cara de arriba de un bloque blando (esquina mínima y altura) y la opacidad de sus cuatro esquinas
    private record Tile(int x, double top, int z, float a00, float a10, float a11, float a01) {
    }

    private record Mark(List<Tile> tiles, long startTick) {
    }

    private static final List<Mark> MARKS = new ArrayList<>();

    private SweepMarks() {
    }

    // Un giro acaba de empezar en "feet" con ese radio: busca el suelo blando alrededor
    public static void add(ClientLevel level, Vec3 feet, double radius) {
        List<Tile> tiles = new ArrayList<>();
        int reach = Mth.ceil(radius + EDGE_SOFTNESS);
        int baseY = Mth.floor(feet.y);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int x = Mth.floor(feet.x) + dx;
                int z = Mth.floor(feet.z) + dz;
                // Opacidad en cada esquina de la casilla según su distancia al centro: así el anillo sale redondo y suave,
                // y no a cuadros
                float a00 = alphaAt(x, z, feet, radius);
                float a10 = alphaAt(x + 1, z, feet, radius);
                float a11 = alphaAt(x + 1, z + 1, feet, radius);
                float a01 = alphaAt(x, z + 1, feet, radius);
                if (a00 + a10 + a11 + a01 <= 0.0f) {
                    continue;
                }
                Double top = softGroundTop(level, x, baseY, z);
                if (top != null) {
                    tiles.add(new Tile(x, top, z, a00, a10, a11, a01));
                }
            }
        }
        if (tiles.isEmpty()) {
            return;
        }
        if (MARKS.size() >= MAX_MARKS) {
            MARKS.remove(0);
        }
        MARKS.add(new Mark(tiles, level.getGameTime()));
    }

    public static void clear() {
        MARKS.clear();
    }

    // 1 en la banda del anillo, bajando suavemente a 0 hacia dentro (cerca del cuerpo) y hacia fuera (pasado el radio)
    private static float alphaAt(double x, double z, Vec3 center, double radius) {
        double distance = Math.sqrt((x - center.x) * (x - center.x) + (z - center.z) * (z - center.z));
        double inside = Mth.clamp((distance - INNER_RADIUS) / EDGE_SOFTNESS, 0.0, 1.0);
        double outside = Mth.clamp((radius + EDGE_SOFTNESS * 0.5 - distance) / EDGE_SOFTNESS, 0.0, 1.0);
        return (float) (inside * outside);
    }

    // La altura de la cara de arriba del suelo en esa columna, si es un bloque blando con aire (o una planta) encima; si no, null
    private static Double softGroundTop(ClientLevel level, int x, int baseY, int z) {
        for (int y = baseY + SEARCH_UP; y >= baseY - SEARCH_DOWN; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            // El primer bloque con forma desde arriba es el suelo: si no es blando, aquí no hay marca
            BlockPos above = pos.above();
            if (!isSoft(state) || !level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                return null;
            }
            return y + shape.max(Direction.Axis.Y);
        }
        return null;
    }

    private static boolean isSoft(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Tags.Blocks.SANDS) || state.is(Tags.Blocks.GRAVELS)
                || state.is(BlockTags.SNOW) || state.is(Blocks.SNOW) || state.is(Blocks.CLAY) || state.is(Blocks.FARMLAND)
                || state.is(Blocks.DIRT_PATH) || state.is(Blocks.MUD) || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL);
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || MARKS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer buffer = buffers.getBuffer(RenderType.debugQuads());
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = poseStack.last().pose();

        Iterator<Mark> iterator = MARKS.iterator();
        while (iterator.hasNext()) {
            Mark mark = iterator.next();
            double age = now - mark.startTick();
            if (age > APPEAR_TICKS + STAY_TICKS + FADE_TICKS || age < -1.0) {
                iterator.remove();
                continue;
            }
            float strength;
            if (age < APPEAR_TICKS) {
                strength = (float) Math.max(0.0, age / APPEAR_TICKS);
            } else if (age < APPEAR_TICKS + STAY_TICKS) {
                strength = 1.0f;
            } else {
                strength = 1.0f - (float) ((age - APPEAR_TICKS - STAY_TICKS) / FADE_TICKS);
            }
            float alpha = MAX_ALPHA * strength;
            for (Tile tile : mark.tiles()) {
                float y = (float) (tile.top() + LIFT);
                // De arriba abajo da igual el orden: este tipo de dibujo no descarta caras traseras
                buffer.addVertex(matrix, tile.x(), y, tile.z()).setColor(0, 0, 0, toByte(tile.a00() * alpha));
                buffer.addVertex(matrix, tile.x(), y, tile.z() + 1).setColor(0, 0, 0, toByte(tile.a01() * alpha));
                buffer.addVertex(matrix, tile.x() + 1, y, tile.z() + 1).setColor(0, 0, 0, toByte(tile.a11() * alpha));
                buffer.addVertex(matrix, tile.x() + 1, y, tile.z()).setColor(0, 0, 0, toByte(tile.a10() * alpha));
            }
        }
        poseStack.popPose();
        buffers.endBatch(RenderType.debugQuads());
    }

    private static int toByte(float alpha) {
        return Mth.clamp((int) (alpha * 255.0f), 0, 255);
    }
}
