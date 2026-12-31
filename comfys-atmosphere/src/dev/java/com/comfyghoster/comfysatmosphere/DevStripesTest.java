package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "rayas" (run/comfysatmosphere-rayas.txt; ver DevTests)
final class DevStripesTest {
    private DevStripesTest() {
    }

    // LAS RAYAS NEGRAS Y LA LEJANIA FEA (fotos del usuario, 2026-12-25): con sus opciones (preajuste Medio, desenfoque de movimiento,
    // AO, FXAA con enfoque 0.3, luz de borde 1.4, sombras de luna...). De noche en un pantano, desde lo alto mirando abajo (la raya y el
    // cuadrado oscuro bajo el jugador), y al atardecer en un bosque mirando lejos (lo lejano blanquecino y con granulado). En cada escena
    // se van apagando efectos de uno en uno para ver cual lo causa
    private static void fly(MinecraftServer server, UUID id, double up, float yaw, float pitch) {
        onServer(server, id, p -> {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            if (spot != null) {
                p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY() + up, spot.getZ() + 0.5, yaw, pitch);
            }
        });
    }

    private static void log(Minecraft mc, String what) {
        ComfysAtmosphere.LOGGER.info("[DevTests] rayas {} fps={}", what, mc.getFps());
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
            Config.SHARPEN.set(0.3);
            Config.RIM_LIGHT_STRENGTH.set(1.4);
            Config.CLOUD_AMOUNT.set(0.38);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            travel(server, id, Biomes.SWAMP, 18000L);
        } else if (s == 80) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            fly(server, id, 34.0, 45.0f, 90.0f);
        } else if (s == 170) {
            shot(mc, "rn-pantano-abajo");
            log(mc, "pantano todo");
        } else if (s == 172) {
            Config.ENTITY_SHADOWS.set(false);
        } else if (s == 200) {
            shot(mc, "rn-pantano-abajo-sin-entidades");
            Config.ENTITY_SHADOWS.set(true);
            Config.MOTION_BLUR.set(false);
        } else if (s == 230) {
            shot(mc, "rn-pantano-abajo-sin-desenfoque");
            Config.MOTION_BLUR.set(true);
            Config.AMBIENT_OCCLUSION.set(false);
        } else if (s == 260) {
            shot(mc, "rn-pantano-abajo-sin-ao");
            Config.AMBIENT_OCCLUSION.set(true);
            Config.SHADOWS.set(false);
        } else if (s == 290) {
            shot(mc, "rn-pantano-abajo-sin-sombras");
            Config.SHADOWS.set(true);
        } else if (s == 300) {
            // Girando la camara mientras mira abajo (las rayas salian al mover la camara)
            fly(server, id, 34.0, 120.0f, 88.0f);
        } else if (s == 330) {
            shot(mc, "rn-pantano-abajo-girado");
        } else if (s == 335) {
            fly(server, id, 34.0, 45.0f, 15.0f);
        } else if (s == 400) {
            shot(mc, "rn-pantano-horizonte");
            log(mc, "pantano horizonte");
        } else if (s == 405) {
            travel(server, id, Biomes.FOREST, 12650L);
        } else if (s == 485) {
            fly(server, id, 24.0, 250.0f, 6.0f);
        } else if (s == 580) {
            shot(mc, "rn-atardecer");
            log(mc, "atardecer todo");
            Config.RIM_LIGHT.set(false);
        } else if (s == 610) {
            shot(mc, "rn-atardecer-sin-borde");
            Config.RIM_LIGHT.set(true);
            Config.ANTIALIASING.set(Config.AntiAliasing.OFF);
        } else if (s == 640) {
            shot(mc, "rn-atardecer-sin-fxaa");
            Config.ANTIALIASING.set(Config.AntiAliasing.FXAA);
            Config.AMBIENT_OCCLUSION.set(false);
        } else if (s == 670) {
            shot(mc, "rn-atardecer-sin-ao");
            Config.AMBIENT_OCCLUSION.set(true);
            Config.FOG.set(false);
        } else if (s == 700) {
            shot(mc, "rn-atardecer-sin-niebla");
            Config.FOG.set(true);
            Config.MOTION_BLUR.set(false);
        } else if (s == 730) {
            shot(mc, "rn-atardecer-sin-desenfoque");
            Config.MOTION_BLUR.set(true);
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MAXIMUM);
        } else if (s == 800) {
            shot(mc, "rn-atardecer-maximo");
            log(mc, "atardecer maximo");
        } else if (s == 805) {
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MEDIUM);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }
}
