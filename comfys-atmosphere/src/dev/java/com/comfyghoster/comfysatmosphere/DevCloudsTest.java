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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "nubes" (run/comfysatmosphere-nubes.txt; ver DevTests)
final class DevCloudsTest {
    private DevCloudsTest() {
    }

    // LAS NUBES DE VÓXELES: fotos a varias horas (mirando al este y al oeste), con lluvia, de noche y desde encima de las nubes, con lo que
    // cuestan en la gráfica y cuántas caras se dibujan
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                GpuCost.enabled = true;
                Config.CUSTOM_CLOUDS.set(true);
                travel(server, id, net.minecraft.world.level.biome.Biomes.PLAINS, 1500L);
            }
            case 60 -> turn(server, id, -90.0f, -12.0f);
            case 200 -> cloudShot(mc, "nubes-manana-este");
            case 210 -> turn(server, id, 90.0f, -12.0f);
            case 260 -> cloudShot(mc, "nubes-manana-oeste");
            case 270 -> {
                time(server, id, 6000L);
                turn(server, id, 0.0f, -32.0f);
            }
            case 330 -> cloudShot(mc, "nubes-mediodia");
            case 332 -> turn(server, id, 0.0f, -85.0f);
            case 338 -> cloudShot(mc, "nubes-abajo");
            case 340 -> {
                time(server, id, 12300L);
                turn(server, id, 90.0f, -8.0f);
            }
            case 400 -> cloudShot(mc, "nubes-atardecer");
            case 410 -> {
                time(server, id, 6000L);
                turn(server, id, 0.0f, -20.0f);
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(0, 6000, true, false));
            }
            case 560 -> cloudShot(mc, "nubes-lluvia");
            case 610 -> {
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(6000, 0, false, false));
                time(server, id, 18000L);
            }
            case 680 -> cloudShot(mc, "nubes-noche");
            case 690 -> {
                time(server, id, 7000L);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), Config.CLOUD_HEIGHT.get() + 90.0, p.getZ(), -60.0f, 8.0f));
            }
            case 790 -> cloudShot(mc, "nubes-encima");
            case 800 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), Config.CLOUD_HEIGHT.get() + 25.0, p.getZ(), 30.0f, 2.0f));
            case 900 -> cloudShot(mc, "nubes-lateral");
            // NUBES DINÁMICAS: la misma vista panorámica 2 minutos de juego después (nacen, crecen, se disipan, se juntan)
            case 905 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), Config.CLOUD_HEIGHT.get() + 90.0, p.getZ(), -60.0f, 8.0f));
                time(server, id, 7000L + 2400L);
            }
            case 960 -> cloudShot(mc, "nubes-encima-2min");
            // Figuras forzadas, mirando hacia arriba desde el suelo
            case 962 -> {
                com.comfyghoster.comfysatmosphere.clouds.DevClouds.debugFigures(true);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), Config.CLOUD_HEIGHT.get() + 70.0, p.getZ(), 0.0f, 80.0f));
            }
            case 994 -> {
                cloudShot(mc, "nubes-figuras");
                com.comfyghoster.comfysatmosphere.clouds.DevClouds.debugFigures(false);
            }
            case 997 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
