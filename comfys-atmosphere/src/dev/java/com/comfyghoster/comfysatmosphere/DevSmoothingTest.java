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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "suavizado" (run/comfysatmosphere-suavizado.txt; ver DevTests)
final class DevSmoothingTest {
    private DevSmoothingTest() {
    }

    // EL SUAVIZADO DE BORDES (2026-12-21): en un bosque a mediodía, delante de un montón de bloques (aristas inclinadas en pantalla) con
    // árboles y cielo detrás (siluetas). Desde la misma vista, una captura por caso (comfysatmosphere-aa-*.png) y su coste en la gráfica
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            GpuCost.enabled = true;
            // (sin viento: que las hojas estén quietas, para comparar las capturas píxel a píxel)
            Config.WIND_SWAY.set(false);
            // (ni desenfoques: aquí solo se mira el suavizado)
            Config.MOTION_BLUR.set(false);
            Config.DEPTH_OF_FIELD.set(false);
            travel(server, id, Biomes.FOREST, 6000L);
        } else if (s == 40) {
            onServer(server, id, p -> {
                if (spot == null) {
                    return;
                }
                ServerLevel level = p.serverLevel();
                // Unos bloques a ~7 de distancia hacia donde se mira (al sur y un poco al oeste): un cubo de tablas, una escalera de
                // piedra y un pilar de troncos
                BlockPos base = spot.offset(-3, 11, 7);
                for (int x = 0; x < 3; x++) {
                    for (int z = 0; z < 3; z++) {
                        for (int y = 0; y < 3; y++) {
                            level.setBlock(base.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
                        }
                    }
                }
                for (int i = 0; i < 4; i++) {
                    for (int y = 0; y <= i; y++) {
                        level.setBlock(base.offset(3 + i, y, 1), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    }
                }
                for (int y = 0; y < 6; y++) {
                    level.setBlock(base.offset(-2, y, 2), Blocks.OAK_LOG.defaultBlockState(), 2);
                }
                // (lo que estorbe entre la cámara y los bloques)
                for (int x = -5; x <= 5; x++) {
                    for (int z = 1; z <= 6; z++) {
                        for (int y = 9; y < 18; y++) {
                            level.setBlock(spot.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            });
        } else if (s == 60) {
            onServer(server, id, p -> {
                if (spot != null) {
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY() + 10.5, spot.getZ() + 0.5, 25.0f, -4.0f);
                }
            });
            ComfysAtmosphere.LOGGER.info("[DevTests] suavizado: ventana {}x{}", mc.getWindow().getWidth(), mc.getWindow().getHeight());
        }
        // nombre, modo, enfoque, máscara
        String[] names = { "off", "fxaa", "smaa", "smaa-enfoque", "fxaa-enfoque", "mascara-fxaa", "mascara-smaa", "off-2" };
        Config.AntiAliasing[] modes = { Config.AntiAliasing.OFF, Config.AntiAliasing.FXAA, Config.AntiAliasing.SMAA, Config.AntiAliasing.SMAA,
                Config.AntiAliasing.FXAA, Config.AntiAliasing.FXAA, Config.AntiAliasing.SMAA, Config.AntiAliasing.OFF };
        double[] sharpen = { 0.0, 0.0, 0.0, 0.3, 0.3, 0.0, 0.0, 0.0 };
        for (int i = 0; i < names.length; i++) {
            int at = 260 + i * 120;
            if (s == at) {
                Config.ANTIALIASING.set(modes[i]);
                Config.SHARPEN.set(sharpen[i]);
                com.comfyghoster.comfysatmosphere.post.AntiAliasing.showMaskForTests = names[i].startsWith("mascara");
            } else if (s == at + 20) {
                GpuCost.takeReport();
            } else if (s >= at + 60 && s < at + 100) {
                // (la misma vista en cada captura, aunque algo mueva al jugador o la cámara)
                onServer(server, id, p -> {
                    if (spot != null) {
                        p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY() + 10.5, spot.getZ() + 0.5, 25.0f, -4.0f);
                    }
                });
            } else if (s == at + 100) {
                ComfysAtmosphere.LOGGER.info("[DevTests] suavizado {}: fps {} · {}", names[i], mc.getFps(), GpuCost.takeReport());
                shot(mc, "aa-" + names[i]);
            }
        }
        if (s == 260 + names.length * 120) {
            com.comfyghoster.comfysatmosphere.post.AntiAliasing.showMaskForTests = false;
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }
}
