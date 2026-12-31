package com.comfyghoster.comfysvegetation.client;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfysvegetation.ComfysVegetation;
import com.comfyghoster.comfysvegetation.Config;
import com.comfyghoster.comfysvegetation.LeafFall;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Que la cámara no se vea rara dentro de las hojas: cuando la cámara (en primera o tercera persona) está dentro de un bloque de
// hojas, las hojas que la rodean (a CARVE_RADIUS bloques) se "vacían" en TU pantalla: se cambian por aire solo en el cliente
// (el servidor no lo sabe) y se devuelven cuando la cámara sale. Así se ve el interior del follaje y las hojas de más lejos, sin
// caras de hojas pegadas a la cámara. LeafFall las sigue contando como hojas (CARVED) para que la escalada no se corte.
// No se vacían los bloques que están justo debajo de los pies del jugador (para no hundirlo si está de pie encima de la copa)
@EventBusSubscriber(modid = ComfysVegetation.MODID, value = Dist.CLIENT)
public final class CameraCarve {
    private static final int CARVE_RADIUS = 1;
    // Flags: avisar al cliente para volver a dibujar el trozo, sin tocar a los vecinos
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Map<BlockPos, BlockState> ORIGINAL = new HashMap<>();

    private CameraCarve() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            clear();
            return;
        }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        BlockPos center = BlockPos.containing(camera);
        boolean inside = Config.PASSABLE_LEAVES.get() && Config.CLEAR_CAMERA.get()
                && (level.getBlockState(center).is(BlockTags.LEAVES) || LeafFall.CARVED.contains(center));
        int feetY = (int) Math.floor(mc.player.getY());
        // Devolver las que ya no hacen falta
        for (BlockPos pos : new java.util.ArrayList<>(ORIGINAL.keySet())) {
            if (!inside || Math.abs(pos.getX() - center.getX()) > CARVE_RADIUS || Math.abs(pos.getY() - center.getY()) > CARVE_RADIUS
                    || Math.abs(pos.getZ() - center.getZ()) > CARVE_RADIUS) {
                restore(level, pos);
            }
        }
        if (!inside) {
            return;
        }
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-CARVE_RADIUS, -CARVE_RADIUS, -CARVE_RADIUS),
                center.offset(CARVE_RADIUS, CARVE_RADIUS, CARVE_RADIUS))) {
            if (pos.getY() < feetY || ORIGINAL.containsKey(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LEAVES)) {
                BlockPos fixed = pos.immutable();
                ORIGINAL.put(fixed, state);
                LeafFall.CARVED.add(fixed);
                level.setBlock(fixed, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
    }

    private static void restore(ClientLevel level, BlockPos pos) {
        BlockState state = ORIGINAL.remove(pos);
        LeafFall.CARVED.remove(pos);
        if (state != null && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, state, FLAGS);
        }
    }

    private static void clear() {
        ORIGINAL.clear();
        LeafFall.CARVED.clear();
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }
}
