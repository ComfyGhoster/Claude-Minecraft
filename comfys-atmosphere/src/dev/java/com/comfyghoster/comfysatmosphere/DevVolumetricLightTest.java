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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "volumetrica" (run/comfysatmosphere-volumetrica.txt; ver DevTests)
final class DevVolumetricLightTest {
    private DevVolumetricLightTest() {
    }

    // LUZ VOLUMÉTRICA: en un bosque por la mañana (el sol bajo, al este), mirando hacia el sol entre los árboles: con ella, sin ella y en
    // calidad Máximo; luego de espaldas al sol y bajo tierra (la exposición automática)
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                GpuCost.enabled = true;
                Config.SHADOWS.set(true);
                Config.VOLUMETRIC_LIGHT.set(true);
                Config.VOLUMETRIC_STEPS.set(12);
                Config.AUTO_EXPOSURE.set(true);
                Config.OUTLINES.set(true);
                Config.VISUAL_STYLE.set(Config.VisualStyle.TURQUOISE);
                travel(server, id, net.minecraft.world.level.biome.Biomes.FOREST, 1000L);
            }
            // Mirando al este (hacia el sol), un poco hacia arriba
            case 60 -> turn(server, id, -90.0f, -8.0f);
            case 200 -> rimShot(mc, "vol-con");
            case 210 -> Config.VOLUMETRIC_LIGHT.set(false);
            case 260 -> rimShot(mc, "vol-sin");
            case 270 -> {
                Config.VOLUMETRIC_LIGHT.set(true);
                Config.VOLUMETRIC_STEPS.set(24);
            }
            case 330 -> rimShot(mc, "vol-maximo");
            case 340 -> turn(server, id, 90.0f, 0.0f);
            case 400 -> rimShot(mc, "vol-espaldas");
            case 402 -> turn(server, id, 0.0f, -12.0f);
            case 450 -> rimShot(mc, "vol-nubes-lejos");
            // Bajo tierra: 20 bloques más abajo, en la piedra, con un hueco (la exposición se va abriendo)
            case 460 -> onServer(server, id, p -> {
                var level = p.serverLevel();
                BlockPos base = BlockPos.containing(p.getX(), p.getY() - 20.0, p.getZ());
                for (BlockPos at : BlockPos.betweenClosed(base.offset(-2, 0, -2), base.offset(2, 2, 2))) {
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
                }
                level.setBlock(base.offset(2, 1, 0), Blocks.TORCH.defaultBlockState(), 3);
                p.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, -90.0f, 0.0f);
            });
            case 490 -> rimShot(mc, "vol-cueva-entrar");
            case 600 -> rimShot(mc, "vol-cueva-adaptado");
            case 610 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
