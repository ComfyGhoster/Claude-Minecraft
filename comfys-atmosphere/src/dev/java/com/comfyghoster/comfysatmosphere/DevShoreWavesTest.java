package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;

import com.comfyghoster.comfysatmosphere.water.ShoreWaves;
import com.comfyghoster.comfysatmosphere.wind.Wind;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "olasorilla" (run/comfysatmosphere-olasorilla.txt; ver DevTests)
// LAS OLAS DE LA COSTA (simulación de píxeles de agua, 2026-12-25): SECUENCIAS de capturas (5 por segundo) durante más de una ola
// entera: en una playa de día, contra una roca (se construye una en el agua) y con tormenta. Apunta en el registro, cada segundo, las
// partículas y el tiempo de física por tick, y los FPS con el efecto y sin él desde la misma vista
final class DevShoreWavesTest {
    private static int[] shore;

    private DevShoreWavesTest() {
    }

    private static void log(Minecraft mc, String what) {
        ComfysAtmosphere.LOGGER.info("[DevTests] olas {} fps={}: {}", what, mc.getFps(), ShoreWaves.stats());
    }

    // Desde tierra adentro, algo elevado, mirando al mar girado 35 grados (la orilla cruza la imagen en diagonal)
    private static void view(MinecraftServer server, UUID id, double along, double back, double up, float turn, float pitch) {
        if (shore == null) {
            return;
        }
        double nx = shore[3] / 100.0;
        double nz = shore[4] / 100.0;
        double px = shore[0] + 0.5 - nx * back - nz * along;
        double pz = shore[2] + 0.5 - nz * back + nx * along;
        float yaw = (float) Math.toDegrees(Math.atan2(-nx, nz)) + turn;
        onServer(server, id, p -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(p.serverLevel(), px, shore[1] + up, pz, yaw, pitch);
        });
    }

    // Una roca en el agua, 9 bloques a lo largo de la costa: 3 de ancho, de 2 a 5 bloques mar adentro, asomando 1 o 2 bloques
    private static void buildRock(MinecraftServer server, UUID id) {
        double nx = shore[3] / 100.0;
        double nz = shore[4] / 100.0;
        onServer(server, id, p -> {
            for (int a = -1; a <= 1; a++) {
                for (int b = 2; b <= 4; b++) {
                    int x = (int) Math.floor(shore[0] + 0.5 - nz * (9 + a) + nx * (b + 0.5));
                    int z = (int) Math.floor(shore[2] + 0.5 + nx * (9 + a) + nz * (b + 0.5));
                    for (int y = shore[1] - 3; y <= shore[1] + (b == 4 ? 0 : 1); y++) {
                        p.serverLevel().setBlockAndUpdate(new BlockPos(x, y, z), (a + b) % 2 == 0 ? Blocks.STONE.defaultBlockState()
                                : Blocks.ANDESITE.defaultBlockState());
                    }
                }
            }
        });
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.SHORE_WAVES.set(true);
            Config.SHORE_WAVE_PIXELS.set(1600);
            Wind.forced = null;
            travel(server, id, Biomes.BEACH, 6000L);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        } else if (s >= 80 && s <= 130 && s % 10 == 0 && shore == null) {
            // (se reintenta: la costa se busca cuando ya han llegado los trozos de mundo)
            net.minecraft.world.phys.Vec3 c = mc.gameRenderer.getMainCamera().getPosition();
            shore = ShoreWaves.nearestShore(c.x, c.z);
            ComfysAtmosphere.LOGGER.info("[DevTests] olas: orilla {}", shore == null ? "ninguna" : java.util.Arrays.toString(shore));
            view(server, id, 0.0, 3.5, 2.9, 30.0f, 30.0f);
        } else if (s > 80 && s % 20 == 0 && s < 900) {
            log(mc, "s=" + s);
        }
        // 1) La playa de día: 9 segundos, 5 capturas por segundo
        if (s >= 140 && s < 320 && (s - 140) % 4 == 0) {
            shot(mc, String.format("olas-a-%02d", (s - 140) / 4));
        } else if (s == 324) {
            log(mc, "con efecto");
            Config.SHORE_WAVES.set(false);
        } else if (s == 350) {
            log(mc, "sin efecto a");
        } else if (s == 370) {
            log(mc, "sin efecto");
            shot(mc, "olas-sin");
            Config.SHORE_WAVES.set(true);
        } else if (s == 372) {
            // 2) La roca: se construye y se mira de lado
            if (shore != null) {
                buildRock(server, id);
            }
            Config.SHORE_WAVE_STRENGTH.set(1.6);
            view(server, id, 9.0, 2.0, 3.4, 18.0f, 32.0f);
        } else if (s >= 440 && s < 560 && (s - 440) % 4 == 0) {
            shot(mc, String.format("olas-roca-%02d", (s - 440) / 4));
        } else if (s == 562) {
            Config.SHORE_WAVE_STRENGTH.set(1.0);
            // 3) La tormenta (vendaval): se espera a que el mar se encrespe
            Wind.forced = Wind.Event.GALE;
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(0, 999999, true, true));
            view(server, id, 0.0, 3.5, 2.9, 30.0f, 30.0f);
        } else if (s >= 700 && s < 860 && (s - 700) % 4 == 0) {
            shot(mc, String.format("olas-t-%02d", (s - 700) / 4));
        } else if (s == 870) {
            log(mc, "tormenta con efecto");
            Config.SHORE_WAVES.set(false);
        } else if (s == 910) {
            log(mc, "tormenta sin efecto");
            Config.SHORE_WAVES.set(true);
            Wind.forced = null;
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
        } else if (s == 920 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
