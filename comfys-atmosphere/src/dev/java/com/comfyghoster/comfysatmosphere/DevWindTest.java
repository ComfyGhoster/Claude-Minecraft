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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "viento" (run/comfysatmosphere-viento.txt; ver DevTests)
final class DevWindTest {
    private DevWindTest() {
    }

    // EL VIENTO: en una pradera con hierba alta, viento fuerte forzado: dos fotos seguidas (la hierba se ha movido), el jugador cruzando
    // la hierba (se aparta) y tres fotos justo después (rebote), un vendaval con hojas y un remolino
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.WIND_SWAY.set(true);
            Config.PLANT_INTERACTION.set(true);
            Config.WIND_EVENTS.set(true);
            com.comfyghoster.comfysatmosphere.wind.Wind.forced = com.comfyghoster.comfysatmosphere.wind.Wind.Event.GALE;
            travel(server, id, Biomes.PLAINS, 5000L);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
        } else if (s == 80) {
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                ServerLevel level = p.serverLevel();
                BlockPos c = p.blockPosition();
                for (int dx = -7; dx <= 7; dx++) {
                    for (int dz = -7; dz <= 7; dz++) {
                        BlockPos g = c.offset(dx, -1, dz);
                        level.setBlockAndUpdate(g, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
                        for (int up = 0; up < 3; up++) {
                            level.setBlockAndUpdate(c.offset(dx, up, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                        }
                        boolean tall = ((dx * 7 + dz * 3) & 3) == 0;
                        if (tall) {
                            net.minecraft.world.level.block.DoublePlantBlock.placeAt(level, net.minecraft.world.level.block.Blocks.TALL_GRASS.defaultBlockState(), c.offset(dx, 0, dz), 3);
                        } else {
                            level.setBlockAndUpdate(c.offset(dx, 0, dz), net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState());
                        }
                    }
                }
                p.teleportTo(level, c.getX() - 5.5, c.getY(), c.getZ() + 0.5, -90.0f, 30.0f);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (s == 200) {
            shot(mc, "viento-a");
            ComfysAtmosphere.LOGGER.info("[DevTests] viento: plantas en la mascara {}, subidas {}, saltadas {}", com.comfyghoster.comfysatmosphere.wind.WindShader.plantSprites, com.comfyghoster.comfysatmosphere.wind.WindShader.uploads, com.comfyghoster.comfysatmosphere.wind.WindShader.skipped);
        } else if (s == 190) {
            com.comfyghoster.comfysatmosphere.wind.WindShader.debugAll = true;
        } else if (s == 194) {
            shot(mc, "viento-debug");

            com.comfyghoster.comfysatmosphere.wind.WindShader.debugAll = false;
        } else if (s == 205) {
            Config.WIND_SWAY.set(false);
        } else if (s == 209) {
            shot(mc, "viento-sin");
            Config.WIND_SWAY.set(true);
        } else if (s == 212) {
            shot(mc, "viento-b");
            com.comfyghoster.comfysatmosphere.wind.Wind.forced = com.comfyghoster.comfysatmosphere.wind.Wind.Event.NONE;
        } else if (s >= 230 && s < 262) {
            // Cruza la hierba andando hacia el este (+x), un cuarto de bloque por tick
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX() + 0.25, p.getY(), p.getZ(), -90.0f, 30.0f));
            if (s == 250) {
                shot(mc, "viento-tocar");
            }
        } else if (s == 266) {
            shot(mc, "viento-rebote-1");
        } else if (s == 270) {
            shot(mc, "viento-rebote-2");
        } else if (s == 275) {
            shot(mc, "viento-rebote-3");
        } else if (s == 300) {
            com.comfyghoster.comfysatmosphere.wind.Wind.forced = com.comfyghoster.comfysatmosphere.wind.Wind.Event.GALE;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 4.0, p.getZ(), 90.0f, 12.0f);
            });
        } else if (s == 380) {
            shot(mc, "viento-vendaval");
        } else if (s == 385) {
            com.comfyghoster.comfysatmosphere.wind.Wind.forced = com.comfyghoster.comfysatmosphere.wind.Wind.Event.NONE;
            net.minecraft.world.phys.Vec3 eye = mc.player.position();
            com.comfyghoster.comfysatmosphere.wind.Wind.forcedWhirl = new net.minecraft.world.phys.Vec3(eye.x - 8.0, eye.y, eye.z);
        } else if (s == 470) {
            shot(mc, "viento-remolino");
            com.comfyghoster.comfysatmosphere.wind.Wind.forcedWhirl = null;
            com.comfyghoster.comfysatmosphere.wind.Wind.forced = null;
        } else if (s == 480 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
