package com.comfyghoster.comfysfirstperson.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// LOS BRAZOS NO SE METEN EN LOS BLOQUES, DESDE LOS OJOS: lo último que se hace con cada brazo ya encuadrado. FirstPersonContact pone la mano sobre la
// pared que hay delante; esto mira, en cada fotograma, si el puño o el antebrazo (con su grosor y el tamaño con el que se dibujan) quedan dentro de
// algo, por delante, por los lados o por debajo, y los saca lo justo (ArmGuard)
final class WallHands {
    private static final float PX = 0.9375f / 16.0f;
    // Lo que tarda en soltarse una corrección que ya no hace falta (ticks)
    private static final float RELEASE = 2.5f;

    private static final ArmGuard[] guard = { new ArmGuard(), new ArmGuard() };
    private static final Vector3f[] shoulder = { new Vector3f(), new Vector3f() };
    private static final Vec3f[] size = { new Vec3f(1.0f, 1.0f, 1.0f), new Vec3f(1.0f, 1.0f, 1.0f) };
    private static final float[] bend = new float[2];
    private static final boolean[] solved = new boolean[2];
    private static final float[] last = new float[2];
    private static List<ArmGuard.Box> boxes = List.of();
    private static Vec3 origin = Vec3.ZERO;

    private WallHands() {
    }

    static void reset() {
        boxes = List.of();
        guard[0].clear();
        guard[1].clear();
    }

    // Cada tick, lo macizo que alcanzan los brazos (el suelo no)
    static void tick(AbstractClientPlayer player) {
        if (player.isSwimming() || player.isVisuallyCrawling() || player.isPassenger() || player.isSleeping() || player.isFallFlying() || player.isSpectator()) {
            boxes = List.of();
            return;
        }
        Level level = player.level();
        float scale = player.getScale();
        origin = Vec3.atLowerCornerOf(player.blockPosition());
        AABB area = player.getBoundingBox().inflate(0.75 * scale, 0.0, 0.75 * scale).expandTowards(0.0, 0.5 * scale, 0.0);
        CollisionContext context = CollisionContext.of(player);
        List<ArmGuard.Box> out = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(area.minX), Mth.floor(area.minY), Mth.floor(area.minZ), Mth.floor(area.maxX),
                Mth.floor(area.maxY), Mth.floor(area.maxZ))) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.is(BlockTags.CLIMBABLE)) {
                continue;
            }
            VoxelShape shape = state.getCollisionShape(level, pos, context);
            if (shape.isEmpty()) {
                continue;
            }
            for (AABB box : shape.toAabbs()) {
                AABB at = box.move(pos);
                if (at.maxY > player.getY() + 0.3 && at.intersects(area)) {
                    out.add(ArmGuard.Box.of(at.move(-origin.x, -origin.y, -origin.z)));
                }
            }
        }
        boxes = out;
    }

    // El tamaño con el que se dibuja el brazo (Player Animator lo pide después del giro: vale para el fotograma siguiente)
    static void size(boolean right, Vec3f drawn) {
        size[right ? 0 : 1] = drawn;
    }

    // Del modelo de primera persona (píxeles; x+ = izquierda, y+ = abajo, z- = delante de la cabeza) al mundo, respecto a "origin"
    private static void begin(AbstractClientPlayer player, ArmGuard arm, float tickDelta) {
        float scale = player.getScale();
        float yaw = Mth.rotLerp(tickDelta, player.yHeadRotO, player.yHeadRot) * Mth.DEG_TO_RAD;
        Vec3 at = player.getPosition(tickDelta).subtract(origin);
        float eyes = TouchHands.eyes(player, tickDelta);
        Matrix4f m = new Matrix4f().translate((float) at.x, (float) at.y + eyes, (float) at.z).rotateY(Mth.PI - yaw).scale(-PX * scale, -PX * scale, PX * scale)
                .translate(0.0f, -TouchHands.eyeY(player, eyes), 0.0f);
        double half = player.getBbWidth() * 0.5 - 0.01;
        Vector3f s = m.transformPosition(new Vector3f(arm == guard[0] ? -5.0f : 5.0f, 2.0f, 0.0f));
        arm.begin(boxes, m, Mth.clamp(s.x, at.x - half, at.x + half), Mth.clamp(s.y, at.y + 0.1, at.y + player.getBbHeight() - 0.05),
                Mth.clamp(s.z, at.z - half, at.z + half));
    }

    static Vec3f apply(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, Vec3f out, float busy) {
        if (out == null) {
            return null;
        }
        float cede = Math.max(busy, TouchHands.grip(player, right, tickDelta));
        int a = right ? 0 : 1;
        ArmGuard arm = guard[a];
        switch (type) {
            case POSITION -> {
                shoulder[a].set(out.getX(), out.getY(), out.getZ());
                return out;
            }
            case ROTATION -> {
                solved[a] = !(boxes.isEmpty() && arm.idle());
                if (!solved[a]) {
                    arm.clear();
                    return out;
                }
                float now = player.tickCount + tickDelta;
                arm.relax((float) Math.exp(-Mth.clamp(now - last[a], 0.0f, 4.0f) / RELEASE));
                last[a] = now;
                begin(player, arm, tickDelta);
                float width = Math.max(0.2f, size[a].getX());
                float side = right ? -1.0f : 1.0f;
                boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
                arm.length = Math.max(0.2f, size[a].getY());
                Quaternionf in = new Quaternionf().rotationZYX(out.getZ(), out.getY(), out.getX());
                arm.solve(side, (slim ? 2.0f : 3.0f) * width, 2.0f * Math.max(0.2f, size[a].getZ()), shoulder[a], in, bend[a], new Vector3f(),
                        TouchHands.straight(player, right, tickDelta));
                if (arm.moved < 0.01f || cede >= 1.0f) {
                    return out;
                }
                Matrix3f r = new Quaternionf(arm.turn).slerp(in, cede).get(new Matrix3f());
                return new Vec3f((float) Math.atan2(r.m12, r.m22), (float) Math.asin(Mth.clamp(-r.m02, -1.0f, 1.0f)), (float) Math.atan2(r.m01, r.m00));
            }
            case BEND -> {
                float before = bend[a];
                bend[a] = out.getY();
                return solved[a] ? new Vec3f(out.getX(), out.getY() + (arm.bend - before) * (1.0f - cede), out.getZ()) : out;
            }
            default -> {
                return out;
            }
        }
    }
}
