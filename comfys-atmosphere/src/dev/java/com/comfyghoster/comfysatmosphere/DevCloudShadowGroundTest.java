package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biomes;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "sombrasuelo" (run/comfysatmosphere-sombrasuelo.txt; ver DevTests)
final class DevCloudShadowGroundTest {
    private DevCloudShadowGroundTest() {
    }

    // LAS SOMBRAS DE LAS NUBES VISTAS DESDE EL SUELO, a la altura del jugador (no desde arriba, entre niebla): en una llanura a mediodía
    // (en tercera persona, con el jugador, y una ráfaga de fotos seguidas para ver saltos al refrescar el mapa), con los tres estilos de
    // nubes, por la tarde, en primera persona (la mano) y en un bosque
    private static void stand(MinecraftServer server, UUID id, float yaw, float pitch) {
        onServer(server, id, p -> {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            if (spot == null) {
                return;
            }
            // (en tierra firme: se busca alrededor una columna cuya cima no sea agua)
            net.minecraft.server.level.ServerLevel level = p.serverLevel();
            for (int r = 0; r < 64; r += 2) {
                for (int a = 0; a < 16; a++) {
                    int x = spot.getX() + (int) Math.round(Math.cos(a * Math.PI / 8.0) * r);
                    int z = spot.getZ() + (int) Math.round(Math.sin(a * Math.PI / 8.0) * r);
                    int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    net.minecraft.core.BlockPos below = new net.minecraft.core.BlockPos(x, y - 1, z);
                    boolean open = true;
                    for (int dx = -2; dx <= 2 && open; dx++) {
                        for (int dz = -2; dz <= 2 && open; dz++) {
                            for (int dy = 0; dy <= 2 && open; dy++) {
                                open = level.isEmptyBlock(new net.minecraft.core.BlockPos(x + dx, y + dy, z + dz));
                            }
                        }
                    }
                    if (open && level.getFluidState(below).isEmpty() && level.getBlockState(below).isSolidRender(level, below)) {
                        p.teleportTo(level, x + 0.5, y, z + 0.5, yaw, pitch);
                        return;
                    }
                }
            }
            p.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, yaw, pitch);
        });
    }

    // El borde de una sombra de nube cerca: un punto del mapa ya calculado (CloudShadows, leido por reflexion: solo pruebas) con mucha
    // nube, cuyo vecino a 40 bloques al sur esta despejado. null si no hay
    static double[] shadowEdge(double camX, double camZ) {
        try {
            Class<?> c = com.comfyghoster.comfysatmosphere.clouds.CloudShadows.class;
            java.lang.reflect.Field f = c.getDeclaredField("prevCover");
            f.setAccessible(true);
            float[] cover = (float[]) f.get(null);
            java.lang.reflect.Field fx = c.getDeclaredField("prevX");
            fx.setAccessible(true);
            java.lang.reflect.Field fz = c.getDeclaredField("prevZ");
            fz.setAccessible(true);
            java.lang.reflect.Field fw = c.getDeclaredField("wind");
            fw.setAccessible(true);
            java.lang.reflect.Field fr = c.getDeclaredField("prevRes");
            fr.setAccessible(true);
            int res = fr.getInt(null);
            if (cover == null || res == 0) {
                return null;
            }
            float cell = 1024.0f / res;
            double ox = fx.getDouble(null) - fw.getDouble(null);
            double oz = fz.getDouble(null);
            int off = Math.round(40.0f / cell);
            double best = Double.MAX_VALUE;
            double[] out = null;
            for (int j = off; j < res - off; j++) {
                for (int i = 0; i < res; i++) {
                    // (una nube ancha: tambien hay nube 40 bloques mas al norte, para poder meterse dentro)
                    if (cover[j * res + i] > 0.7f && cover[(j - off) * res + i] > 0.6f && cover[(j + off) * res + i] < 0.08f) {
                        double x = ox + (i + 0.5) * cell;
                        double z = oz + (j + 0.5) * cell + 20.0;
                        double d = (x - camX) * (x - camX) + (z - camZ) * (z - camZ);
                        if (d < best) {
                            best = d;
                            out = new double[] { x, z };
                        }
                    }
                }
            }
            return out;
        } catch (ReflectiveOperationException e) {
            ComfysAtmosphere.LOGGER.warn("[DevTests] sombrasuelo: no se pudo leer el mapa", e);
            return null;
        }
    }

    static float coverAt(double x, double z) {
        try {
            Class<?> c = com.comfyghoster.comfysatmosphere.clouds.CloudShadows.class;
            java.lang.reflect.Field f = c.getDeclaredField("prevCover");
            f.setAccessible(true);
            float[] cover = (float[]) f.get(null);
            java.lang.reflect.Field fx = c.getDeclaredField("prevX");
            fx.setAccessible(true);
            java.lang.reflect.Field fz = c.getDeclaredField("prevZ");
            fz.setAccessible(true);
            java.lang.reflect.Field fw = c.getDeclaredField("wind");
            fw.setAccessible(true);
            java.lang.reflect.Field fr = c.getDeclaredField("prevRes");
            fr.setAccessible(true);
            int res = fr.getInt(null);
            float cell = 1024.0f / res;
            int i = (int) Math.floor((x + fw.getDouble(null) - fx.getDouble(null)) / cell);
            int j = (int) Math.floor((z - fz.getDouble(null)) / cell);
            if (cover == null || i < 0 || j < 0 || i >= res || j >= res) {
                return -1.0f;
            }
            return cover[j * res + i];
        } catch (ReflectiveOperationException e) {
            return -2.0f;
        }
    }

    // Pone al jugador en el borde de una sombra (sobre una plataforma de hierba si ahi hay agua), mirando al norte, hacia la sombra
    private static void toEdge(Minecraft mc, MinecraftServer server, UUID id, float pitch) {
        toEdge(mc, server, id, pitch, 0.0);
    }

    // shift: cuantos bloques mas al norte (dentro de la sombra)
    private static void toEdge(Minecraft mc, MinecraftServer server, UUID id, float pitch, double shift) {
        double[] e = shadowEdge(mc.player.getX(), mc.player.getZ() + shift);
        if (e != null) {
            e[1] -= shift;
        }
        ComfysAtmosphere.LOGGER.info("[DevTests] sombrasuelo borde: {}", e == null ? "ninguno" : (int) e[0] + "," + (int) e[1]);
        if (e == null) {
            return;
        }
        onServer(server, id, p -> {
            net.minecraft.server.level.ServerLevel level = p.serverLevel();
            int x = (int) Math.floor(e[0]);
            int z = (int) Math.floor(e[1]);
            // (la altura del propio chunk: level.getHeight da la minima si el chunk recien cargado aun no cuenta como cargado)
            int y = level.getChunk(x >> 4, z >> 4).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    net.minecraft.core.BlockPos b = new net.minecraft.core.BlockPos(x + dx, y - 1, z + dz);
                    if (!level.getFluidState(b).isEmpty()) {
                        level.setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
                    }
                }
            }
            clearAround(level, x, y, z);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(level, x + 0.5, y, z + 0.5, 180.0f, pitch);
        });
    }

    private static void log(Minecraft mc, String what) {
        ComfysAtmosphere.LOGGER.info("[DevTests] sombrasuelo {} fps={} | {}", what, mc.getFps(),
                com.comfyghoster.comfysatmosphere.clouds.CloudShadows.debug());
    }

    // Despeja alrededor del jugador y detras (donde va la camara en tercera persona): sin plantas ni bloques que tapen la vista
    private static void clearAround(net.minecraft.server.level.ServerLevel level, int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 8; dz++) {
                for (int dy = 0; dy <= 5; dy++) {
                    level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x + dx, y + dy, z + dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    // Mueve al jugador tantos bloques al norte (negativo: al sur), sobre una plataforma si hay agua
    private static void north(MinecraftServer server, UUID id, double blocks) {
        onServer(server, id, p -> {
            net.minecraft.server.level.ServerLevel level = p.serverLevel();
            int x = (int) Math.floor(p.getX());
            int z = (int) Math.floor(p.getZ() - blocks);
            int y = level.getChunk(x >> 4, z >> 4).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    net.minecraft.core.BlockPos b = new net.minecraft.core.BlockPos(x + dx, y - 1, z + dz);
                    if (!level.getFluidState(b).isEmpty()) {
                        level.setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
                    }
                }
            }
            clearAround(level, x, y, z);
            p.teleportTo(level, x + 0.5, y, z + 0.5, 180.0f, 12.0f);
        });
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Config.CLOUD_AMOUNT.set(0.8);
            Config.CLOUD_DAILY_VARIETY.set(false);
            Config.CLOUD_EVENT_CHANCE.set(0.0);
            Config.CLOUD_SHADOWS.set(true);
            Config.CLOUD_STYLE.set(Config.CloudStyle.CUBES);
            onServer(server, id, p -> p.serverLevel().setWeatherParameters(999999, 0, false, false));
            travel(server, id, Biomes.PLAINS, 6000L);
        } else if (s == 80) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            stand(server, id, 180.0f, 12.0f);
            onServer(server, id, p -> p.getInventory().setItem(p.getInventory().selected,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD)));
        } else if (s == 120) {
            // Al borde de una sombra de nube (mirando al norte, hacia ella), y ahi se queda: da tiempo a que carguen los chunks
            toEdge(mc, server, id, 12.0f);
        } else if (s == 200) {
            com.comfyghoster.comfysatmosphere.clouds.CloudShadows.maskView = true;
        } else if (s == 204) {
            shot(mc, "sn-borde-mascara");
            com.comfyghoster.comfysatmosphere.clouds.CloudShadows.maskView = false;
            ComfysAtmosphere.LOGGER.info("[DevTests] sombrasuelo cobertura java: aqui={} norte20={} sur20={}", coverAt(mc.player.getX(), mc.player.getZ()),
                    coverAt(mc.player.getX(), mc.player.getZ() - 20.0), coverAt(mc.player.getX(), mc.player.getZ() + 20.0));
        } else if (s >= 210 && s < 410 && (s - 210) % 20 == 0) {
            // Borde de la sombra a mediodia, las nubes moviendose (una foto por segundo)
            shot(mc, String.format("sn-llano-%02d", (s - 210) / 20));
            log(mc, "llano");
        } else if (s >= 410 && s < 470 && (s - 410) % 2 == 0) {
            // Rafaga: una foto cada 2 ticks durante 3 segundos (los saltos al refrescar el mapa se verian aqui)
            shot(mc, String.format("sn-rafaga-%02d", (s - 410) / 2));
        } else if (s == 472) {
            // Dentro de la sombra (el jugador mas oscuro que fuera)
            north(server, id, 34.0);
        } else if (s == 500) {
            shot(mc, "sn-dentro");
            ComfysAtmosphere.LOGGER.info("[DevTests] sombrasuelo dentro: cobertura java={}", coverAt(mc.player.getX(), mc.player.getZ()));
            north(server, id, -34.0);
        } else if (s == 505) {
            Config.CLOUD_STYLE.set(Config.CloudStyle.PIXEL_ART);
        } else if (s == 575) {
            shot(mc, "sn-llano-pixel");
        } else if (s == 580) {
            Config.CLOUD_STYLE.set(Config.CloudStyle.REALISTIC);
        } else if (s == 650) {
            shot(mc, "sn-llano-realista");
            log(mc, "realista");
        } else if (s == 655) {
            Config.CLOUD_STYLE.set(Config.CloudStyle.CUBES);
            time(server, id, 10000L);
        } else if (s == 735) {
            shot(mc, "sn-tarde");
            log(mc, "tarde");
        } else if (s == 737) {
            // Primera persona, con la espada a la vista (la interfaz encendida: con ella se dibuja la mano)
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            time(server, id, 6000L);
            mc.options.hideGui = false;
            north(server, id, 34.0);
        } else if (s == 790) {
            shot(mc, "sn-mano-dentro");
            north(server, id, -40.0);
        } else if (s == 830) {
            shot(mc, "sn-mano-fuera");
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            travel(server, id, Biomes.FOREST, 6000L);
        } else if (s == 910) {
            stand(server, id, 180.0f, 10.0f);
        } else if (s == 930) {
            toEdge(mc, server, id, 10.0f);
        } else if (s >= 1030 && s < 1150 && (s - 1030) % 30 == 0) {
            shot(mc, String.format("sn-bosque-%d", (s - 1030) / 30));
            log(mc, "bosque");
        } else if (s == 1155) {
            Config.CLOUD_SHADOWS.set(false);
        } else if (s == 1190) {
            log(mc, "bosque sin sombras de nubes");
            Config.CLOUD_SHADOWS.set(true);
        } else if (s == 1230) {
            log(mc, "bosque con sombras de nubes");
        } else if (s == 1240) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            Config.CLOUD_AMOUNT.set(0.38);
            Config.CLOUD_DAILY_VARIETY.set(true);
            Config.CLOUD_EVENT_CHANCE.set(0.15);
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }
}
