package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS. Prueba "recorte" (run/comfysatmosphere-recorte.txt): los FPS y lo que tarda la gráfica con el recorte apagado y encendido, por
// turnos en la misma partida (así lo que haga el resto del ordenador afecta igual a los dos), en cuatro sitios, con la configuración que haya
final class DevCullTest {
    private static final String[] PLACES = { "bosque con 40 vacas", "de espaldas a las vacas", "mar mirando abajo", "cueva de noche" };
    private static final int TURN = 50;
    private static final int TURNS = 4;
    private static final int PLACE = 130 + TURN * TURNS + 12;
    private static long frames;
    private static long startedAt;
    private static final double[] SUM = new double[2];
    private static final int[] TIMES = new int[2];
    private static boolean listening;
    private static int first = -1;

    private DevCullTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (!listening) {
            listening = true;
            GpuCost.enabled = true;
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, event -> frames++);
        }
        // (en el archivo, el primer sitio que se prueba: 0 a 3; así la prueba se puede hacer por partes)
        if (first < 0) {
            try {
                String text = java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("comfysatmosphere-recorte.txt")).trim();
                first = text.isEmpty() ? 0 : Integer.parseInt(text);
            } catch (java.io.IOException e) {
                first = 0;
            }
        }
        int place = first + s / PLACE;
        int in = s % PLACE;
        if (place >= PLACES.length) {
            mc.stop();
            return;
        }
        if (in == 0) {
            java.util.Arrays.fill(SUM, 0.0);
            java.util.Arrays.fill(TIMES, 0);
            switch (place) {
                case 0 -> {
                    onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
                    travel(server, id, Biomes.FOREST, 3000L);
                    onServer(server, id, p -> {
                        for (int i = 0; i < 40; i++) {
                            var cow = EntityType.COW.create(p.serverLevel());
                            cow.moveTo(spot.getX() - 8 + i % 8 * 2, spot.getY() + 2, spot.getZ() + 6 + i / 8 * 2, i * 40.0f, 0.0f);
                            p.serverLevel().addFreshEntity(cow);
                        }
                    });
                }
                case 1 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 180.0f, 10.0f));
                case 2 -> {
                    onServer(server, id, p -> {
                        p.getAbilities().mayfly = true;
                        p.getAbilities().flying = true;
                        p.onUpdateAbilities();
                    });
                    travel(server, id, Biomes.DEEP_OCEAN, 3000L);
                }
                default -> onServer(server, id, p -> {
                    var level = p.serverLevel();
                    level.setDayTime(18000L);
                    BlockPos at = BlockPos.containing(p.getX(), 20, p.getZ());
                    for (BlockPos b : BlockPos.betweenClosed(at.offset(-7, -1, -7), at.offset(7, 6, 7))) {
                        boolean wall = b.getY() == at.getY() - 1 || b.getY() == at.getY() + 6 || Math.abs(b.getX() - at.getX()) == 7 || Math.abs(b.getZ() - at.getZ()) == 7;
                        level.setBlock(b, (wall ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                    }
                    level.setBlock(at.offset(3, 0, 5), Blocks.TORCH.defaultBlockState(), 3);
                    p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0f, 5.0f);
                });
            }
        }
        if (in == 60 && place == 2) {
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 68.0, p.getZ(), 30.0f, 55.0f));
        }
        int turn = (in - 130) / TURN;
        int end = in - (130 + TURN * TURNS);
        if (end >= 0) {
            // Tres fotos casi seguidas (sin, con, sin): lo que cambie entre la primera y la tercera es solo el paso del tiempo
            if (end % 3 == 0 && end < 9) {
                Config.SMART_CULLING.set(end == 3);
            } else if (end % 3 == 2 && end < 9) {
                shot(mc, "recorte-" + place + "-" + end / 3);
            }
            return;
        }
        if (in < 130) {
            return;
        }
        int k = (in - 130) % TURN;
        boolean on = turn % 2 == 1;
        if (k == 0) {
            Config.SMART_CULLING.set(on);
        } else if (k == 12) {
            GpuCost.takeReport();
            frames = 0;
            startedAt = System.nanoTime();
        } else if (k == TURN - 1) {
            double fps = frames * 1.0e9 / (System.nanoTime() - startedAt);
            SUM[on ? 1 : 0] += fps;
            TIMES[on ? 1 : 0]++;
            ComfysAtmosphere.LOGGER.info("[DevCullTest] {} · recorte {}: {} fps · {} · {} · {}", PLACES[place], on ? "SI" : "no", Math.round(fps), ShadowMap.stats(),
                    Culling.stats(), GpuCost.takeReport());
            if (turn == TURNS - 1) {
                ComfysAtmosphere.LOGGER.info("[DevCullTest] ===== {}: sin recorte {} fps, con recorte {} fps", PLACES[place], Math.round(SUM[0] / TIMES[0]),
                        Math.round(SUM[1] / TIMES[1]));
            }
        }
    }
}
