package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "rejilla" (run/comfysatmosphere-rejilla.txt; ver DevTests)
// LAS RAYAS DE TELEVISOR (foto del usuario, 2026-12-30): un barranco escalonado de piedra visto desde arriba, con el preajuste Maximo y
// quitando un efecto cada vez, para saber cual pinta las filas claras y oscuras
final class DevGridTest {
    private DevGridTest() {
    }

    private static final java.util.List<net.neoforged.neoforge.common.ModConfigSpec.BooleanValue> OFF = java.util.List.of(
            Config.AMBIENT_OCCLUSION, Config.CONTACT_SHADOWS, Config.VOLUMETRIC_LIGHT);

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        int shots = 200;
        if (s == 0) {
            GpuCost.enabled = true;
            // (altura par, como las pantallas de verdad: con altura impar las rayas casi no salian)
            org.lwjgl.glfw.GLFW.glfwRestoreWindow(mc.getWindow().getWindow());
            org.lwjgl.glfw.GLFW.glfwSetWindowAttrib(mc.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_DECORATED, 0);
            org.lwjgl.glfw.GLFW.glfwSetWindowPos(mc.getWindow().getWindow(), 0, 0);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1920, 1080);
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MAXIMUM);
            Config.WIND_EVENTS.set(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            travel(server, id, Biomes.PLAINS, 3500L);
        } else if (s == 60) {
            onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                for (int x = -22; x <= 22; x++) {
                    for (int z = 0; z <= 26; z++) {
                        int top = 24 - z + Math.floorMod(x * 7 + z * 3, 5) / 2;
                        for (int y = -3; y <= 28; y++) {
                            level.setBlock(new BlockPos(spot.getX() + x, spot.getY() + y, spot.getZ() + z),
                                    (y <= top ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                        }
                    }
                }
            });
        } else if (s == 70) {
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            look(server, id, 0.5, 26.0, 30.5, 155.0f, 48.0f);
        } else if (s >= shots) {
            int i = (s - shots) / 30;
            int k = (s - shots) % 30;
            if (i <= OFF.size()) {
                if (k == 0 && i > 0) {
                    OFF.get(i - 1).set(false);
                } else if (k == 28) {
                    ComfysAtmosphere.LOGGER.info("[DevTests] rejilla {}: {} fps, {}", i, mc.getFps(), GpuCost.takeReport());
                    shot(mc, "rejilla-" + (i == 0 ? "todo" : "sin-" + OFF.get(i - 1).getPath().getLast()));
                } else if (k == 29 && i > 0) {
                    OFF.get(i - 1).set(true);
                }
            } else if (i == OFF.size() + 1 && k == 0) {
                Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
            } else if (i == OFF.size() + 2 && k == 20) {
                shot(mc, "rejilla-medio");
            } else if (i == OFF.size() + 3 && k == 0) {
                Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.PERFORMANCE);
            } else if (i == OFF.size() + 4 && k == 20) {
                shot(mc, "rejilla-rendimiento");
            } else if (i > OFF.size() + 4) {
                mc.stop();
            }
        }
    }
}
