package com.comfyghoster.comfysatmosphere.post;

import com.comfyghoster.comfysatmosphere.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

// EL CONTORNO DEL BLOQUE QUE MIRAS, con el color que elijas (y, si quieres, latiendo suavemente). Minecraft lo dibuja en negro; aquí se
// cancela ese dibujo y se hace el mismo con otro color: las aristas de la forma del bloque, en el mismo sitio
public final class BlockOutline {
    private BlockOutline() {
    }

    // Un color escrito como "#RRGGBB" (o "RRGGBB"): devuelve sus tres canales de 0 a 1, o el valor de reserva si está mal escrito
    public static float[] parse(String text, float[] fallback) {
        try {
            String hex = text.trim();
            if (hex.startsWith("#")) {
                hex = hex.substring(1);
            }
            int rgb = Integer.parseInt(hex, 16);
            return new float[] { (rgb >> 16 & 255) / 255.0f, (rgb >> 8 & 255) / 255.0f, (rgb & 255) / 255.0f };
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public static void onHighlight(RenderHighlightEvent.Block event) {
        // (con un shaderpack de Iris puesto, Atmosphere se aparta y queda el contorno de Minecraft o el del shaderpack)
        if (!Config.BLOCK_OUTLINE.get() || com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        BlockPos pos = event.getTarget().getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir() || !mc.level.getWorldBorder().isWithinBounds(pos)) {
            return;
        }
        VoxelShape shape = state.getShape(mc.level, pos, CollisionContext.of(event.getCamera().getEntity()));
        float[] color = parse(Config.BLOCK_OUTLINE_COLOR.get(), new float[] { 1.0f, 1.0f, 1.0f });
        float alpha = Config.BLOCK_OUTLINE_ALPHA.get().floatValue();
        if (Config.BLOCK_OUTLINE_PULSE.get()) {
            // Late despacio entre el 55 % y el 100 % de su fuerza
            double seconds = (System.currentTimeMillis() % 100_000L) / 1000.0;
            alpha *= 0.775f + 0.225f * (float) Math.sin(seconds * 3.0);
        }
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose pose = event.getPoseStack().last();
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        double ox = pos.getX() - cam.x;
        double oy = pos.getY() - cam.y;
        double oz = pos.getZ() - cam.z;
        float r = color[0];
        float g = color[1];
        float b = color[2];
        float a = Mth.clamp(alpha, 0.0f, 1.0f);
        shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> {
            float dx = (float) (x2 - x1);
            float dy = (float) (y2 - y1);
            float dz = (float) (z2 - z1);
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1.0e-6f) {
                return;
            }
            dx /= len;
            dy /= len;
            dz /= len;
            lines.addVertex(pose, (float) (x1 + ox), (float) (y1 + oy), (float) (z1 + oz)).setColor(r, g, b, a).setNormal(pose, dx, dy, dz);
            lines.addVertex(pose, (float) (x2 + ox), (float) (y2 + oy), (float) (z2 + oz)).setColor(r, g, b, a).setNormal(pose, dx, dy, dz);
        });
        event.setCanceled(true);
    }
}
