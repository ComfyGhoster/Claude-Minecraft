package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.wind.Wind;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS. Prueba "aguas" (run/comfysatmosphere-aguas.txt): las OLAS DE AGUA en el mar con cuatro vientos, en un río y en una cascada.
// De cada sitio, dos fotos separadas medio segundo (con las demás cosas quietas, lo que cambia entre ellas es lo que se mueven las olas)
final class DevWaterKindsTest {
    private static final float[] WINDS = { 0.22f, 0.45f, 0.8f, 1.3f };

    private DevWaterKindsTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.WATER_STYLE.set(Config.WaterStyle.PIXEL);
            Config.SHORE_WAVES.set(false);
            Wind.forced = Wind.Event.NONE;
            Wind.forcedAngle = 0.5;
            Wind.forcedStrength = WINDS[0];
            onServer(server, id, p -> {
                p.serverLevel().setWeatherParameters(24000, 0, false, false);
                p.getAbilities().mayfly = true;
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            travel(server, id, Biomes.DEEP_OCEAN, 3000L);
        }
        if (s == 50) {
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 66.0, p.getZ(), 30.0f, 28.0f));
        }
        for (int w = 0; w < 4; w++) {
            int from = 50 + w * 60;
            if (s == from) {
                Wind.forcedStrength = WINDS[w];
            } else if (s == from + 42) {
                shot(mc, "aguas-mar" + w + "-a");
            } else if (s == from + 52) {
                shot(mc, "aguas-mar" + w + "-b");
                Config.WATER_STYLE.set(Config.WaterStyle.REALISTIC);
            } else if (s == from + 55) {
                shot(mc, "aguas-mar" + w + "-real");
                Config.WATER_STYLE.set(Config.WaterStyle.PIXEL);
            }
        }
        switch (s) {
            case 292 -> {
                Wind.forcedStrength = 0.22f;
                travel(server, id, Biomes.RIVER, 3000L);
            }
            case 340 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 68.0, p.getZ(), 30.0f, 45.0f));
            case 400 -> shot(mc, "aguas-rio-a");
            case 410 -> shot(mc, "aguas-rio-b");
            case 412 -> onServer(server, id, p -> {
                // Una cascada: un muro con agua cayendo por delante, a un canal por el que corre
                var level = p.serverLevel();
                BlockPos at = BlockPos.containing(p.getX(), 90, p.getZ());
                for (int x = -4; x <= 4; x++) {
                    for (int z = 0; z <= 12; z++) {
                        level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                        if (x == -4 || x == 4) {
                            level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.STONE.defaultBlockState());
                        }
                    }
                    for (int y = 0; y < 7; y++) {
                        level.setBlockAndUpdate(at.offset(x, y, 12), Blocks.STONE.defaultBlockState());
                    }
                    if (x > -3 && x < 3) {
                        level.setBlockAndUpdate(at.offset(x, 6, 11), Blocks.WATER.defaultBlockState());
                    }
                }
                p.teleportTo(level, at.getX() + 0.5, 93.0, at.getZ() + 2.5, 0.0f, 15.0f);
            });
            case 560 -> shot(mc, "aguas-cascada-a");
            case 562 -> shot(mc, "aguas-cascada-b");
            case 564 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 92.5, p.getZ() + 1.5, 0.0f, 50.0f));
            case 590 -> shot(mc, "aguas-corriente-a");
            case 600 -> shot(mc, "aguas-corriente-b");
            case 606 -> mc.stop();
            default -> {
            }
        }
    }
}
