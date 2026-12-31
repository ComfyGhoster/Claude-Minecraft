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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "niebla" (run/comfysatmosphere-niebla.txt; ver DevTests)
final class DevFogTest {
    private DevFogTest() {
    }

    // LA NIEBLA: en cada bioma, a media mañana mirando al horizonte, con la niebla propia y sin ella
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        var biomes = java.util.List.of(net.minecraft.world.level.biome.Biomes.SWAMP, net.minecraft.world.level.biome.Biomes.DESERT,
                net.minecraft.world.level.biome.Biomes.SNOWY_TAIGA);
        String[] names = { "pantano", "desierto", "taiga" };
        if (s == 0) {
            Config.FOG.set(true);
        }
        for (int i = 0; i < biomes.size(); i++) {
            int at = 10 + i * 240;
            if (s == at) {
                Config.FOG.set(true);
                travel(server, id, biomes.get(i), 3000L);
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
            } else if (s == at + 100) {
                turn(server, id, 0.0f, 3.0f);
            } else if (s == at + 160) {
                shot(mc, "niebla-" + names[i]);
            } else if (s == at + 170) {
                Config.FOG.set(false);
            } else if (s == at + 220) {
                shot(mc, "niebla-" + names[i] + "-sin");
            }
        }
        // Desde altura (60 bloques más arriba), mirando al horizonte: no debe verse el corte cuadrado de los chunks
        if (s == 735) {
            Config.FOG.set(true);
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 60.0, p.getZ(), 45.0f, 8.0f));
        } else if (s == 800) {
            shot(mc, "niebla-altura");
        } else if (s == 805) {
            turn(server, id, 0.0f, 0.0f);
        } else if (s == 860) {
            shot(mc, "niebla-horizonte");
        }
        if (s == 870 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
