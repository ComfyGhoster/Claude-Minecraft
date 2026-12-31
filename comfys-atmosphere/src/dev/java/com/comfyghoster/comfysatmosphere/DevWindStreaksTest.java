package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;

import com.comfyghoster.comfysatmosphere.wind.Wind;
import com.comfyghoster.comfysatmosphere.wind.WindParticles;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "estelas" (run/comfysatmosphere-estelas.txt; ver DevTests)
// LAS ESTELAS DE VIENTO Y EL POLVO: en una llanura de día con viento fuerte (mirando de lado al viento, para que crucen la vista), en
// un desierto mirando hacia el sol de la mañana (polvo a contraluz), con tormenta, y bajo tierra (no debe salir nada). Apunta en el
// registro cuántas hay y cuántas han nacido
final class DevWindStreaksTest {
    private DevWindStreaksTest() {
    }

    // Mira de lado al viento (perpendicular a su dirección), un poco hacia arriba
    private static float sideYaw(Minecraft mc) {
        Vec3 d = Wind.direction(mc.level, 1.0f);
        // En Minecraft, mirar con yaw y es mirar hacia (-sin y, cos y). Lo perpendicular al viento: (-dz, dx)
        return (float) Math.toDegrees(Math.atan2(d.z, d.x));
    }

    private static void log(Minecraft mc, String what) {
        ComfysAtmosphere.LOGGER.info("[DevTests] estelas {}: estelas={} polvo={} (nacidas {} / {}), viento={} fps={}", what,
                WindParticles.streakCount(), WindParticles.moteCount(), WindParticles.spawnedStreaks, WindParticles.spawnedMotes,
                mc.level == null ? "?" : String.format("%.2f", Wind.strength(mc.level, mc.gameRenderer.getMainCamera().getPosition(), 1.0f)),
                mc.getFps());
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.WIND_STREAKS.set(true);
            Config.WIND_DUST.set(true);
            Wind.forced = Wind.Event.GALE;
            travel(server, id, Biomes.PLAINS, 4000L);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        } else if (s == 60) {
            float yaw = sideYaw(mc);
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 1.5, p.getZ(), yaw, -4.0f);
            });
        } else if (s == 140) {
            log(mc, "llanura");
            shot(mc, "estelas-a");
        } else if (s == 147) {
            shot(mc, "estelas-b");
        } else if (s == 156) {
            shot(mc, "estelas-c");
        } else if (s == 166) {
            shot(mc, "estelas-d");
        } else if (s == 168) {
            turn(server, id, sideYaw(mc), 18.0f);
        } else if (s == 180) {
            shot(mc, "estelas-suelo");
        } else if (s == 186) {
            shot(mc, "estelas-suelo-b");
        } else if (s == 190) {
            // Brisa normal, sin evento (el viento de siempre)
            Wind.forced = Wind.Event.NONE;
            turn(server, id, sideYaw(mc), -4.0f);
        } else if (s == 260) {
            log(mc, "brisa");
            shot(mc, "estelas-brisa");
        } else if (s == 270) {
            // EL DESIERTO de día con viento fuerte: neblina de arena, granos de arena y estelas teñidas
            Wind.forced = Wind.Event.GALE;
            travel(server, id, Biomes.DESERT, 6000L);
        } else if (s == 330) {
            float yaw = sideYaw(mc);
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 7.0, p.getZ(), yaw, 9.0f);
            });
        } else if (s == 420) {
            log(mc, "desierto viento (arena " + String.format("%.2f", com.comfyghoster.comfysatmosphere.fog.AtmosphereFog.sandHaze()) + ")");
            shot(mc, "desierto-viento");
        } else if (s == 428) {
            shot(mc, "desierto-viento-b");
        } else if (s == 430) {
            // Sin la personalidad, desde el mismo sitio (para comparar)
            Config.BIOME_PERSONALITY.set(false);
        } else if (s == 500) {
            log(mc, "desierto sin personalidad (arena " + String.format("%.2f", com.comfyghoster.comfysatmosphere.fog.AtmosphereFog.sandHaze()) + ")");
            shot(mc, "desierto-sin");
            Config.BIOME_PERSONALITY.set(true);
            // Por la mañana mirando hacia el sol (sale por el este: +x, yaw -90): el polvo y la arena a contraluz, con brisa normal
            Wind.forced = Wind.Event.NONE;
            time(server, id, 1000L);
            turn(server, id, -90.0f, -8.0f);
        } else if (s == 580) {
            log(mc, "desierto contraluz (arena " + String.format("%.2f", com.comfyghoster.comfysatmosphere.fog.AtmosphereFog.sandHaze()) + ")");
            shot(mc, "polvo-contraluz");
        } else if (s == 600) {
            // Tormenta en la llanura
            Wind.forced = null;
            travel(server, id, Biomes.PLAINS, 6000L);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(0, 999999, true, true));
        } else if (s == 660) {
            float yaw = sideYaw(mc);
            onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 1.5, p.getZ(), yaw, -4.0f);
            });
        } else if (s == 800) {
            log(mc, "tormenta");
            shot(mc, "estelas-tormenta");
        } else if (s == 808) {
            shot(mc, "estelas-tormenta-b");
        } else if (s == 810) {
            // Bajo tierra: a 25 bloques por debajo, dentro de la piedra (con un hueco de aire)
            onServer(server, id, p -> {
                net.minecraft.core.BlockPos c = p.blockPosition().below(30);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dy = 0; dy <= 2; dy++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            p.serverLevel().setBlockAndUpdate(c.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                p.teleportTo(p.serverLevel(), c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0.0f, 0.0f);
            });
        } else if (s == 920) {
            // (las de fuera ya se han borrado solas; no nacen más)
            log(mc, "bajo tierra");
        } else if (s == 930) {
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }
}
