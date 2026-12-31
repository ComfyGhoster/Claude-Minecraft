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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "nubesestilos" (run/comfysatmosphere-nubesestilos.txt; ver DevTests)
final class DevCloudStylesTest {
    private DevCloudStylesTest() {
    }

    // Los TRES ESTILOS DE NUBES (s: ticks desde que empiezan): en cada escena se saca una foto con cada estilo
    private static final com.comfyghoster.comfysatmosphere.Config.CloudStyle[] CLOUD_STYLES = com.comfyghoster.comfysatmosphere.Config.CloudStyle.values();

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        // Escenas: 0 de día mirando arriba, 1 atardecer mirando al sol, 2 desde encima de las nubes. Cada una dura 200 ticks
        String[] names = { "dia", "atardecer", "arriba" };
        int scene = s / 200;
        int k = s % 200;
        if (scene >= names.length) {
            if (k == 10 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                Config.CLOUD_STYLE.set(com.comfyghoster.comfysatmosphere.Config.CloudStyle.CUBES);
                mc.stop();
            }
            return;
        }
        if (k == 0) {
            if (scene == 0) {
                Config.CLOUD_AMOUNT.set(0.55);
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
                travel(server, id, Biomes.PLAINS, 6000L);
            }
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                if (scene == 0) {
                    p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 2.0, p.getZ(), 30.0f, -28.0f);
                } else if (scene == 1) {
                    p.serverLevel().setDayTime(12200L);
                    p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 90.0f, -12.0f);
                } else {
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), p.getX(), Config.CLOUD_HEIGHT.get() + 140.0, p.getZ(), 30.0f, 35.0f);
                }
            });
        }
        for (int i = 0; i < CLOUD_STYLES.length; i++) {
            int at = 70 + i * 60;
            if (k == at - 50) {
                Config.CLOUD_STYLE.set(CLOUD_STYLES[i]);
            } else if (k == at) {
                ComfysAtmosphere.LOGGER.info("[DevTests] nubes {} {}", names[scene], CLOUD_STYLES[i]);
                shot(mc, "nubes-" + names[scene] + "-" + CLOUD_STYLES[i].name().toLowerCase(java.util.Locale.ROOT));
            }
        }
    }
}
