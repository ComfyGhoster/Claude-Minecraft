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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "borde" (run/comfysatmosphere-borde.txt; ver DevTests)
final class DevRimLightTest {
    private DevRimLightTest() {
    }

    // LA LUZ DE BORDE: en un bosque al atardecer, mirando hacia el sol (al oeste), con una vaca y un soporte de armadura delante. Con
    // ella, sin ella y fuerte; y de noche con una hoguera detrás de ellos
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                GpuCost.enabled = true;
                Config.RIM_LIGHT.set(true);
                Config.RIM_LIGHT_STRENGTH.set(1.0);
                travel(server, id, net.minecraft.world.level.biome.Biomes.FOREST, 12350L);
            }
            case 60 -> onServer(server, id, p -> {
                var level = p.serverLevel();
                double x = p.getX();
                double y = p.getY();
                double z = p.getZ();
                var cow = net.minecraft.world.entity.EntityType.COW.create(level);
                if (cow != null) {
                    cow.setNoAi(true);
                    cow.moveTo(x - 5.0, y, z + 1.5, 0.0f, 0.0f);
                    level.addFreshEntity(cow);
                }
                var stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(level);
                if (stand != null) {
                    stand.moveTo(x - 4.0, y, z - 1.5, 90.0f, 0.0f);
                    level.addFreshEntity(stand);
                }
                // Mirando al oeste (donde se pone el sol), casi horizontal
                p.teleportTo(level, x, y, z, 90.0f, 2.0f);
            });
            case 200 -> rimShot(mc, "borde-atardecer");
            case 210 -> Config.RIM_LIGHT.set(false);
            case 260 -> rimShot(mc, "borde-sin");
            case 270 -> {
                Config.RIM_LIGHT.set(true);
                Config.RIM_LIGHT_STRENGTH.set(2.0);
            }
            case 330 -> rimShot(mc, "borde-fuerte");
            case 340 -> {
                Config.RIM_LIGHT_STRENGTH.set(1.0);
                onServer(server, id, p -> {
                    var level = p.serverLevel();
                    BlockPos at = BlockPos.containing(p.getX() - 7.0, p.getY(), p.getZ());
                    level.setBlock(at, Blocks.CAMPFIRE.defaultBlockState(), 3);
                    level.setDayTime(18000L);
                });
            }
            case 420 -> rimShot(mc, "borde-noche-fuego");
            // De noche sin fuego y, después, de día en el mismo sitio (se ve cuánto se suaviza a oscuras)
            case 422 -> onServer(server, id, p -> p.serverLevel().setBlock(BlockPos.containing(p.getX() - 7.0, p.getY(), p.getZ()), Blocks.AIR.defaultBlockState(), 3));
            case 480 -> {
                rimShot(mc, "borde-noche");
                onServer(server, id, p -> p.serverLevel().setDayTime(6000L));
            }
            case 550 -> rimShot(mc, "borde-dia");
            case 560 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
