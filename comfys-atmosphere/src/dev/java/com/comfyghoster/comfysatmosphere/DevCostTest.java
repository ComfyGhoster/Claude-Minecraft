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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "coste" (run/comfysatmosphere-coste.txt; ver DevTests)
final class DevCostTest {
    private DevCostTest() {
    }

    // EL COSTE DE CADA EFECTO en la gráfica (con GpuCost), en un bosque por la mañana mirando hacia el sol (para que haya rayos), con
    // cada preset de gráficos y sin sombras. 10 s de medida en cada caso (los primeros segundos de cada cambio no cuentan)
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        // Con run/comfysatmosphere-costeyo.txt además: se mide la configuración TAL CUAL está (la del jugador), sin tocar los presets
        boolean mine = new File(mc.gameDirectory, "comfysatmosphere-costeyo.txt").exists();
        if (s == 0 && mine) {
            GpuCost.enabled = true;
            travel(server, id, net.minecraft.world.level.biome.Biomes.FOREST, 3000L);
        } else if (s == 0) {
            GpuCost.enabled = true;
            Config.SHADOWS.set(true);
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.HIGH);
            travel(server, id, net.minecraft.world.level.biome.Biomes.FOREST, 3000L);
        } else if (s == 60) {
            // Mirando al este (por donde sale el sol), un poco hacia arriba
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), -90.0f, -35.0f));
            ComfysAtmosphere.LOGGER.info("[DevTests] coste: ventana {}x{}", mc.getWindow().getWidth(), mc.getWindow().getHeight());
        }
        String[] names = { "ALTO mirando al sol", "ALTO girando la cámara", "MEDIO", "RENDIMIENTO", "SIN SOMBRAS NI EFECTOS" };
        if (mine) {
            names = new String[] { "TU CONFIG mirando al sol", "TU CONFIG girando la cámara" };
        }
        for (int i = 0; i < names.length; i++) {
            int at = 200 + i * 260;
            if (s == at) {
                switch (i) {
                    case 1 -> spinning = true;
                    case 2 -> {
                        spinning = false;
                        Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
                    }
                    case 3 -> Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.PERFORMANCE);
                    case 4 -> {
                        Config.SHADOWS.set(false);
                        Config.BLOOM.set(false);
                        Config.CINEMATIC_COLOR.set(false);
                        Config.VIGNETTE.set(0.0);
                    }
                    default -> {
                    }
                }
            } else if (s == at + 60) {
                // (lo de los primeros 3 s tras el cambio no cuenta: las sombras se están rehaciendo)
                GpuCost.takeReport();
            } else if (s == at + 260 - 1) {
                ComfysAtmosphere.LOGGER.info("[DevTests] coste {}: fps {} · {}", names[i], mc.getFps(), GpuCost.takeReport());
            }
        }
        if (s == 200 + names.length * 260 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
