package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;
import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "hojas" (run/comfysatmosphere-hojas.txt; ver DevTests)
final class DevLeavesTest {
    private DevLeavesTest() {
    }

    // Un cubo de 7x7x7 hojas de roble (persistentes) en el aire, mirado de lado con el cielo detrás: si las hojas de dentro dejaran de
    // dibujarse sin volverse opacas, se vería el cielo A TRAVÉS del cubo. Fotos de cerca y de lejos
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            time(server, id, 6000L);
            onServer(server, id, p -> {
                net.minecraft.server.level.ServerLevel level = p.serverLevel();
                BlockPos c = p.blockPosition().offset(0, 14, 10);
                net.minecraft.world.level.block.state.BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
                for (BlockPos pos : BlockPos.betweenClosed(c.offset(-3, -3, -3), c.offset(3, 3, 3))) {
                    level.setBlock(pos, leaf, 2);
                }
                p.teleportTo(level, c.getX() + 0.5, c.getY() - 1.1, c.getZ() - 5.5, 0.0f, 0.0f);
            });
        } else if (s == 80) {
            shot(mc, "hojas-cerca");
        } else if (s == 90) {
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX() + 1.7, p.getY() + 1.3, p.getZ() - 2.0, -15.0f, 8.0f));
        } else if (s == 150) {
            shot(mc, "hojas-esquina");
        } else if (s == 160) {
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX() - 1.7, p.getY() - 1.3, p.getZ() - 10.0, 0.0f, 0.0f));
        } else if (s == 220) {
            shot(mc, "hojas-lejos");
        } else if (s == 240 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
