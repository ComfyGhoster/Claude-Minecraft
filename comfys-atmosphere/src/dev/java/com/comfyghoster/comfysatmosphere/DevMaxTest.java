package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "maximo" (run/comfysatmosphere-maximo.txt; ver DevTests)
final class DevMaxTest {
    private DevMaxTest() {
    }

    // EL PREAJUSTE MAXIMO EN 6 ESCENAS (2026-12-25, "si juego en maximo, debe verse bonito"): mediodia en una pradera, atardecer en un
    // bosque con montanas al fondo, noche de luna, una cueva con antorchas, la playa y la lluvia. Al final, lo que cuestan las sombras de
    // las nubes (con y sin ellas, quieto en el mismo sitio)
    private static void log(Minecraft mc, String what) {
        ComfysAtmosphere.LOGGER.info("[DevTests] maximo {} fps={}", what, mc.getFps());
    }

    // Una cueva de piedra de 9 x 5 x 9 bajo el jugador (a 30 bloques bajo el suelo), con 4 antorchas en las paredes
    private static void cave(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            ServerLevel level = p.serverLevel();
            int x = (int) Math.floor(p.getX());
            int z = (int) Math.floor(p.getZ());
            int top = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
            int y = top - 30;
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) {
                    for (int dy = -1; dy <= 6; dy++) {
                        boolean wall = Math.abs(dx) == 6 || Math.abs(dz) == 6 || dy == -1 || dy == 6;
                        level.setBlockAndUpdate(new BlockPos(x + dx, y + dy, z + dz),
                                wall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    }
                }
            }
            level.setBlockAndUpdate(new BlockPos(x + 5, y + 2, z), Blocks.WALL_TORCH.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, net.minecraft.core.Direction.WEST));
            level.setBlockAndUpdate(new BlockPos(x - 5, y + 2, z), Blocks.WALL_TORCH.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, net.minecraft.core.Direction.EAST));
            level.setBlockAndUpdate(new BlockPos(x, y + 2, z - 5), Blocks.WALL_TORCH.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, net.minecraft.core.Direction.SOUTH));
            level.setBlockAndUpdate(new BlockPos(x + 2, y, z - 3), Blocks.TORCH.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x - 3, y, z - 2), Blocks.IRON_ORE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x - 3, y + 1, z - 2), Blocks.COPPER_ORE.defaultBlockState());
            p.teleportTo(level, x + 0.5, y, z + 4.5, 180.0f, 8.0f);
        });
    }

    private static void ground(MinecraftServer server, UUID id, float yaw, float pitch) {
        onServer(server, id, p -> {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            ServerLevel level = p.serverLevel();
            int x = (int) Math.floor(p.getX());
            int z = (int) Math.floor(p.getZ());
            int y = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
            p.teleportTo(level, x + 0.5, y, z + 0.5, yaw, pitch);
        });
    }

    private static void up(MinecraftServer server, UUID id, double up, float yaw, float pitch) {
        onServer(server, id, p -> {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            ServerLevel level = p.serverLevel();
            int x = (int) Math.floor(p.getX());
            int z = (int) Math.floor(p.getZ());
            int y = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
            p.teleportTo(level, x + 0.5, y + up, z + 0.5, yaw, pitch);
        });
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MAXIMUM);
            Config.CLOUD_AMOUNT.set(0.5);
            Config.CLOUD_DAILY_VARIETY.set(false);
            Config.CLOUD_EVENT_CHANCE.set(0.0);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            travel(server, id, Biomes.PLAINS, 6000L);
        } else if (s == 80) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            up(server, id, 6.0, 30.0f, 10.0f);
        } else if (s == 200) {
            shot(mc, "mx-1-mediodia");
            log(mc, "mediodia");
        } else if (s == 205) {
            travel(server, id, Biomes.FOREST, 12650L);
        } else if (s == 285) {
            up(server, id, 14.0, 270.0f, 6.0f);
        } else if (s == 400) {
            shot(mc, "mx-2-atardecer");
            log(mc, "atardecer");
        } else if (s == 405) {
            travel(server, id, Biomes.PLAINS, 18000L);
        } else if (s == 485) {
            up(server, id, 4.0, 0.0f, 4.0f);
        } else if (s == 600) {
            shot(mc, "mx-3-noche");
            log(mc, "noche");
        } else if (s == 605) {
            time(server, id, 6000L);
            cave(server, id);
        } else if (s == 720) {
            shot(mc, "mx-4-cueva");
            log(mc, "cueva");
        } else if (s == 725) {
            travel(server, id, Biomes.BEACH, 7000L);
        } else if (s == 805) {
            up(server, id, 3.0, 90.0f, 12.0f);
        } else if (s == 900) {
            shot(mc, "mx-5-playa");
            log(mc, "playa");
        } else if (s == 905) {
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(0, 999999, true, false));
            travel(server, id, Biomes.PLAINS, 6000L);
        } else if (s == 985) {
            ground(server, id, 30.0f, 6.0f);
        } else if (s == 1100) {
            shot(mc, "mx-6-lluvia");
            log(mc, "lluvia");
        } else if (s == 1105) {
            // Lo que cuestan las sombras de las nubes: quieto a mediodia, con y sin ellas (dos veces cada una)
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            time(server, id, 6000L);
        } else if (s == 1200 || s == 1320) {
            log(mc, "con sombras de nubes");
            Config.CLOUD_SHADOWS.set(false);
        } else if (s == 1260 || s == 1380) {
            log(mc, "sin sombras de nubes");
            Config.CLOUD_SHADOWS.set(true);
        } else if (s == 1440) {
            log(mc, "con sombras de nubes");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
            Config.CLOUD_AMOUNT.set(0.38);
            Config.CLOUD_DAILY_VARIETY.set(true);
            Config.CLOUD_EVENT_CHANCE.set(0.15);
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }
}
