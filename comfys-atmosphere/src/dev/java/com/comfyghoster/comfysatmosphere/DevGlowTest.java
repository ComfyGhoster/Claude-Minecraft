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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "brillo" (run/comfysatmosphere-brillo.txt; ver DevTests)
final class DevGlowTest {
    private DevGlowTest() {
    }

    // EL BRILLO DE LAS FUENTES DE LUZ: de noche, una fila de fuentes de luz (y una antorcha en una pared), con brillo, sin brillo, con
    // brillo pero sin el bloom de la escena, y al anochecer
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                GpuCost.enabled = true;
                Config.LIGHT_GLOW.set(true);
                Config.BLOOM.set(true);
                travel(server, id, net.minecraft.world.level.biome.Biomes.PLAINS, 18000L);
            }
            case 40 -> onServer(server, id, p -> {
                if (spot == null) {
                    return;
                }
                var level = p.serverLevel();
                BlockState[] row = { Blocks.TORCH.defaultBlockState(), Blocks.LANTERN.defaultBlockState(), Blocks.GLOWSTONE.defaultBlockState(),
                        Blocks.SEA_LANTERN.defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState(), Blocks.SOUL_LANTERN.defaultBlockState(),
                        Blocks.REDSTONE_TORCH.defaultBlockState() };
                BlockState[] back = { Blocks.JACK_O_LANTERN.defaultBlockState(), Blocks.END_ROD.defaultBlockState(),
                        Blocks.AMETHYST_CLUSTER.defaultBlockState(), Blocks.SCULK.defaultBlockState(), Blocks.SHROOMLIGHT.defaultBlockState(),
                        Blocks.SOUL_TORCH.defaultBlockState(), Blocks.CRYING_OBSIDIAN.defaultBlockState() };
                for (int i = 0; i < row.length; i++) {
                    level.setBlock(spot.offset(-6 + i * 2, 0, 4), row[i], 3);
                    level.setBlock(spot.offset(-6 + i * 2, 0, 8), back[i], 3);
                }
                // Una pared con una antorcha colgada
                for (int y = 0; y < 3; y++) {
                    level.setBlock(spot.offset(-9, y, 6), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                }
                level.setBlock(spot.offset(-9, 1, 5), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH), 3);
                p.teleportTo(level, spot.getX() - 1.5, spot.getY() + 0.5, spot.getZ() - 2.5, 0.0f, 12.0f);
            });
            case 200 -> glowShot(mc, "brillo-noche");
            case 210 -> Config.LIGHT_GLOW.set(false);
            case 260 -> glowShot(mc, "brillo-sin");
            case 270 -> {
                Config.LIGHT_GLOW.set(true);
                Config.BLOOM.set(false);
            }
            case 330 -> glowShot(mc, "brillo-sin-bloom");
            case 340 -> {
                Config.BLOOM.set(true);
                time(server, id, 13200L);
            }
            case 400 -> glowShot(mc, "brillo-anochecer");
            case 410 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void glowShot(Minecraft mc, String name) {
        ComfysAtmosphere.LOGGER.info("[DevTests] {}: fps {} · {} bloques que brillan · {}", name, mc.getFps(),
                com.comfyghoster.comfysatmosphere.glow.Glow.blocks, GpuCost.takeReport());
        shot(mc, name);
    }
}
