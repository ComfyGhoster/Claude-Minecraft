package com.comfyghoster.comfysanimations.client;

import java.util.Locale;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.phys.Vec3;

// MEDIDA PARA LAS PRUEBAS: dibuja al jugador en un lienzo invisible y apunta el punto más bajo de cada parte del cuerpo (bloques sobre sus pies:
// negativo = bajo el suelo). Sabe qué parte es por el trozo de la skin que usa
public final class DevFloor {
    private static final String[] NAMES = { "cabeza", "torso", "brazoD", "brazoI", "piernaD", "piernaI" };

    private DevFloor() {
    }

    public static float[] measure(AbstractClientPlayer player, float delta) {
        float[] low = new float[NAMES.length];
        java.util.Arrays.fill(low, 9.0f);
        EntityRenderer<? super AbstractClientPlayer> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        Vec3 offset = renderer.getRenderOffset(player, delta);
        PoseStack stack = new PoseStack();
        stack.translate(offset.x, offset.y, offset.z);
        net.minecraft.resources.ResourceLocation skin = player.getSkin().texture();
        renderer.render(player, player.getYRot(), delta, stack, type -> new Probe(type.toString().contains(skin.getPath()) ? low : null), 0xF000F0);
        return low;
    }

    public static String text(float[] low) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < low.length; i++) {
            out.append(NAMES[i]).append('=').append(String.format(Locale.ROOT, "%.2f ", low[i]));
        }
        return out.toString();
    }

    private static int part(float u, float v) {
        if (v < 0.25f) {
            return 0;
        }
        if (v < 0.75f) {
            return u < 0.25f ? 4 : u < 0.625f ? 1 : 2;
        }
        return u < 0.5f ? 5 : 3;
    }

    private static final class Probe implements VertexConsumer {
        private final float[] low;
        private float y;

        Probe(float[] low) {
            this.low = low;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.y = y;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (low != null) {
                // (un pelín hacia dentro: los bordes de la skin son compartidos)
                int part = part(u, v == 0.25f ? 0.26f : v);
                low[part] = Math.min(low[part], y);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
