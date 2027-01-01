package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.post.ColorStyle;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "neblinanubes" (run/comfysatmosphere-neblinanubes.txt; ver DevTests): las
// nubes del horizonte con el estilo turquesa, en una sabana y en una llanura, por la tarde y al anochecer, con el color de antes y el de ahora
final class DevCloudHazeTest {
    private DevCloudHazeTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MAXIMUM);
            Config.VISUAL_STYLE.set(Config.VisualStyle.TURQUOISE);
            Config.CLOUD_STYLE.set(Config.CloudStyle.CUBES);
            Config.CLOUD_DISTANCE.set(3072);
            travel(server, id, Biomes.SAVANNA, 9000L);
        }
        scene(mc, server, id, s, 0, "sabana-tarde", 9000L);
        scene(mc, server, id, s, 180, "sabana-anochecer", 11600L);
        if (s == 360) {
            travel(server, id, Biomes.PLAINS, 9000L);
        }
        scene(mc, server, id, s, 360, "llanura-tarde", 9000L);
        if (s == 545) {
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
            mc.stop();
        }
    }

    private static void scene(Minecraft mc, MinecraftServer server, UUID id, int s, int from, String name, long time) {
        switch (s - from) {
            case 40 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(time);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), 150.0, p.getZ(), 90.0f, 0.0f);
            });
            case 165 -> ColorStyle.fixedHazeForTests = true;
            case 168 -> shot(mc, "neblina-" + name + "-antes");
            case 170 -> ColorStyle.fixedHazeForTests = false;
            case 174 -> shot(mc, "neblina-" + name + "-ahora");
            default -> {
            }
        }
    }
}
