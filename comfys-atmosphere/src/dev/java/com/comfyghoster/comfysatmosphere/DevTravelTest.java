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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "viaje" (run/comfysatmosphere-viaje.txt; ver DevTests)
final class DevTravelTest {
    private DevTravelTest() {
    }

    // Lleva al jugador al bioma más cercano de ese tipo (en la superficie) a esa hora
    // VIAJE: 6 saltos de 600 bloques volando (llegan muchos trozos de mundo nuevos a la vez). Tras cada salto, durante 5 s, lo que más
    // tardó en un fotograma hacer y rehacer las mallas de sombra (ShadowCasters.update) y en cuántos fotogramas pasó de 10 ms
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.SHADOWS.set(true);
            // (como en el modpack del usuario: calidad alta, 96 bloques alrededor)
            Config.SHADOW_DISTANCE.set(96);
            Config.SHADOW_RESOLUTION.set(3072);
            time(server, id, 6000L);
        }
        for (int i = 0; i < 6; i++) {
            int at = 20 + i * 110;
            int jump = i + 1;
            if (s == at) {
                com.comfyghoster.comfysatmosphere.shadow.DevShadowStats.takeStats();
                onServer(server, id, p -> {
                    // A ras de suelo (donde están los árboles y el terreno que hace sombra)
                    int gx = 600 * jump;
                    int gy = p.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, gx, 0);
                    p.teleportTo(p.serverLevel(), gx + 0.5, gy + 1.0, 0.5, 90.0f, 10.0f);
                });
            } else if (s == at + 100) {
                ComfysAtmosphere.LOGGER.info("[DevTests] viaje salto {}: {} · fps {}", jump, com.comfyghoster.comfysatmosphere.shadow.DevShadowStats.takeStats(), mc.getFps());
            }
        }
        if (s == 20 + 6 * 110 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
