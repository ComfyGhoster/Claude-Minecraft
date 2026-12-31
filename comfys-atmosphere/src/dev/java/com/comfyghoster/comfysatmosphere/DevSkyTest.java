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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "cielo" (run/comfysatmosphere-cielo.txt; ver DevTests)
final class DevSkyTest {
    private DevSkyTest() {
    }

    // EL CIELO NOCTURNO: noche sin luna y despejada en una llanura; mirando arriba y a los cuatro puntos cardinales; luego el cielo
    // normal de Minecraft (para comparar), con luna llena y al anochecer
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        // (la luna nueva es la fase 4: el día 4 de cada 8)
        long newMoon = 4L * 24000L;
        switch (s) {
            case 0 -> {
                GpuCost.enabled = true;
                Config.NIGHT_SKY.set(true);
                travel(server, id, net.minecraft.world.level.biome.Biomes.PLAINS, newMoon + 18000L);
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
            }
            case 60 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] cielo listo: {}", com.comfyghoster.comfysatmosphere.sky.NightSky.ready());
                turn(server, id, 0.0f, -89.0f);
            }
            case 130 -> skyShot(mc, "cielo-cenit");
            case 140 -> turn(server, id, 0.0f, -25.0f);
            case 200 -> skyShot(mc, "cielo-sur");
            case 210 -> turn(server, id, 90.0f, -25.0f);
            case 270 -> skyShot(mc, "cielo-oeste");
            case 280 -> turn(server, id, 180.0f, -25.0f);
            case 340 -> skyShot(mc, "cielo-norte");
            case 350 -> turn(server, id, -90.0f, -25.0f);
            case 410 -> skyShot(mc, "cielo-este");
            case 420 -> Config.NIGHT_SKY.set(false);
            case 470 -> skyShot(mc, "cielo-normal");
            case 480 -> {
                Config.NIGHT_SKY.set(true);
                time(server, id, 18000L);
            }
            case 540 -> skyShot(mc, "cielo-luna-llena");
            case 550 -> time(server, id, newMoon + 13000L);
            case 610 -> skyShot(mc, "cielo-anochecer");
            case 620 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
