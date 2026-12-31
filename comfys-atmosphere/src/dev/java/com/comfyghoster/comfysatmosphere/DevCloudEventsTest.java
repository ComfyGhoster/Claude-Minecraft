package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;

import com.comfyghoster.comfysatmosphere.clouds.CloudEvents;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "eventosnubes" (run/comfysatmosphere-eventosnubes.txt; ver DevTests)
final class DevCloudEventsTest {
    private DevCloudEventsTest() {
    }

    // Los EVENTOS DE NUBES con sus comandos, en una llanura con bastantes nubes por la mañana: cada evento (círculo, cielo despejado,
    // camino hacia el sol) con fotos desde el suelo y desde muy por encima de las nubes, antes, a mitad de la entrada, lleno (con los
    // tres estilos), mientras vuelven las nubes y al final. Bloques de 1500 ticks
    private static final String[] NAMES = { "circulo", "cielo", "camino" };
    private static final String[] IDS = { "clear_circle", "clear_sky", "clear_path" };
    private static final float[] YAW = { 0.0f, 30.0f, -90.0f };
    private static final float[] PITCH = { -22.0f, -35.0f, -24.0f };

    private static void command(Minecraft mc, String cmd) {
        ComfysAtmosphere.LOGGER.info("[DevTests] eventos: /{}", cmd);
        if (mc.player != null) {
            mc.player.connection.sendCommand(cmd);
        }
    }

    // Al suelo (mirando según el evento) o muy por encima de las nubes, mirando abajo
    private static void ground(MinecraftServer server, UUID id, int b) {
        onServer(server, id, p -> {
            if (spot != null) {
                p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY() + 1.0, spot.getZ() + 0.5, YAW[b], PITCH[b]);
            }
        });
    }

    private static void above(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            if (spot != null) {
                p.teleportTo(p.serverLevel(), spot.getX() + 0.5, Config.CLOUD_HEIGHT.get() + 450.0, spot.getZ() + 0.5, 0.0f, 90.0f);
            }
        });
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.CLOUD_EVENT_CHANCE.set(0.0);
            Config.CLOUD_AMOUNT.set(0.55);
            Config.CLOUD_DAILY_VARIETY.set(false);
            Config.CLOUD_STYLE.set(Config.CloudStyle.CUBES);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            onServer(server, id, p -> {
                p.serverLevel().setWeatherParameters(999999, 0, false, false);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            travel(server, id, Biomes.PLAINS, 2500L);
            return;
        }
        if (s < 100) {
            return;
        }
        int b = (s - 100) / 1500;
        int k = (s - 100) % 1500;
        if (b >= NAMES.length) {
            if (k == 10) {
                command(mc, "atmosphere clouds event status");
            } else if (k == 20) {
                // (se dejan las opciones de nubes como estaban por defecto)
                Config.CLOUD_AMOUNT.set(0.38);
                Config.CLOUD_DAILY_VARIETY.set(true);
                Config.CLOUD_EVENT_CHANCE.set(0.15);
            } else if (k == 40 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            return;
        }
        String n = NAMES[b];
        switch (k) {
            case 0 -> {
                time(server, id, 2500L);
                ground(server, id, b);
            }
            case 60 -> shot(mc, "cev-" + n + "-1antes-suelo");
            case 62 -> above(server, id);
            case 110 -> shot(mc, "cev-" + n + "-1antes-arriba");
            case 112 -> ground(server, id, b);
            case 140 -> command(mc, "atmosphere clouds event " + IDS[b] + " 160");
            case 150 -> command(mc, "atmosphere clouds event status");
            case 440 -> {
                shot(mc, "cev-" + n + "-2medio-suelo");
                ComfysAtmosphere.LOGGER.info("[DevTests] eventos {} medio: fuerza {} fps {}", n, CloudEvents.strength(), mc.getFps());
            }
            case 442 -> above(server, id);
            case 480 -> shot(mc, "cev-" + n + "-2medio-arriba");
            case 482 -> ground(server, id, b);
            case 780 -> {
                shot(mc, "cev-" + n + "-3lleno-suelo");
                ComfysAtmosphere.LOGGER.info("[DevTests] eventos {} lleno: fuerza {} fps {}", n, CloudEvents.strength(), mc.getFps());
            }
            case 782 -> above(server, id);
            case 820 -> shot(mc, "cev-" + n + "-3lleno-arriba");
            case 822 -> {
                ground(server, id, b);
                Config.CLOUD_STYLE.set(Config.CloudStyle.PIXEL_ART);
            }
            case 870 -> shot(mc, "cev-" + n + "-4pixel-suelo");
            case 872 -> above(server, id);
            case 910 -> shot(mc, "cev-" + n + "-4pixel-arriba");
            case 912 -> {
                ground(server, id, b);
                Config.CLOUD_STYLE.set(Config.CloudStyle.REALISTIC);
            }
            case 960 -> {
                shot(mc, "cev-" + n + "-5realista-suelo");
                ComfysAtmosphere.LOGGER.info("[DevTests] eventos {} realista: fps {}", n, mc.getFps());
            }
            case 962 -> above(server, id);
            case 1000 -> shot(mc, "cev-" + n + "-5realista-arriba");
            case 1002 -> {
                ground(server, id, b);
                Config.CLOUD_STYLE.set(Config.CloudStyle.CUBES);
            }
            case 1040 -> command(mc, "atmosphere clouds event status");
            case 1050 -> command(mc, "atmosphere clouds event stop");
            case 1350 -> shot(mc, "cev-" + n + "-6vuelven-suelo");
            case 1480 -> {
                shot(mc, "cev-" + n + "-7despues-suelo");
                ComfysAtmosphere.LOGGER.info("[DevTests] eventos {} despues: activo {} fuerza {}", n, CloudEvents.active(), CloudEvents.strength());
            }
            default -> {
            }
        }
    }
}
