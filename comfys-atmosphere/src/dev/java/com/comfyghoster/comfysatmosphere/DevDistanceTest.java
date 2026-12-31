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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "lejania" (run/comfysatmosphere-lejania.txt; ver DevTests)
final class DevDistanceTest {
    private DevDistanceTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MAXIMUM);
                Config.VISUAL_STYLE.set(Config.VisualStyle.TURQUOISE);
                Config.DEPTH_OF_FIELD.set(true);
                Config.CLOUD_STYLE.set(com.comfyghoster.comfysatmosphere.Config.CloudStyle.REALISTIC);
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
                travel(server, id, Biomes.PLAINS, 6000L);
            }
            case 60 -> onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 12.0, p.getZ(), 30.0f, 4.0f);
            });
            case 70 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 160 -> shot(mc, "lejania-max-3p");
            case 165 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 210 -> shot(mc, "lejania-max-1p");
            case 215 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 30.0f, -22.0f));
            case 260 -> shot(mc, "lejania-nubes-realistas");
            case 265 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(12300L);
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 90.0f, -10.0f);
            });
            case 330 -> shot(mc, "lejania-nubes-atardecer");
            case 340 -> {
                Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
                Config.DEPTH_OF_FIELD.set(false);
                Config.CLOUD_STYLE.set(com.comfyghoster.comfysatmosphere.Config.CloudStyle.CUBES);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
