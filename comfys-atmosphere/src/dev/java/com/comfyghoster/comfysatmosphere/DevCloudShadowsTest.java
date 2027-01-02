package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;
import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "sombranubes" (run/comfysatmosphere-sombranubes.txt; ver DevTests)
final class DevCloudShadowsTest {
    private DevCloudShadowsTest() {
    }

    private static void insideReport(Minecraft mc, String name) {
        StringBuilder wool = new StringBuilder();
        var eye = mc.player.getEyePosition();
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(mc.player.blockPosition().offset(-20, -20, -20), mc.player.blockPosition().offset(20, 20, 20))) {
            if (mc.level.getBlockState(pos).is(net.minecraft.tags.BlockTags.WOOL)) {
                wool.append(String.format(" %s a (%.1f %.1f %.1f)", mc.level.getBlockState(pos).getBlock().getName().getString(), pos.getX() - eye.x, pos.getY() - eye.y, pos.getZ() - eye.z));
            }
        }
        ComfysAtmosphere.LOGGER.info("[DevTests] {}: dentro {}, {}, mirando {} {}, lana:{}", name, com.comfyghoster.comfysatmosphere.clouds.Clouds.inside(),
                com.comfyghoster.comfysatmosphere.fog.FogOnScreen.stats(), mc.player.getYRot(), mc.player.getXRot(), wool);
    }

    // DENTRO DE UNA NUBE: hasta dónde se ve (lana de colores a 4, 8, 12 y 16 bloques, en escalera hacia la derecha)
    static void inside(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                Config.CLOUD_AMOUNT.set(0.68);
                // (quietas: si no, el viento se lleva la nube antes de la foto)
                Config.CLOUD_WIND_SPEED.set(0.0);
                Config.CLOUD_DAILY_VARIETY.set(false);
                time(server, id, 6000L);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), Config.CLOUD_HEIGHT.get() + 4.0, p.getZ(), 0.0f, 0.0f));
            }
            case 60 -> {
                double[] spot = com.comfyghoster.comfysatmosphere.clouds.DevClouds.findInside(mc.level, mc.gameRenderer.getMainCamera().getPosition());
                if (spot == null) {
                    ComfysAtmosphere.LOGGER.info("[DevTests] ninguna nube para entrar");
                    return;
                }
                onServer(server, id, p -> {
                    p.teleportTo(p.serverLevel(), spot[0], spot[1] - 1.6, spot[2], 0.0f, 0.0f);
                    var wool = new net.minecraft.world.level.block.Block[] { net.minecraft.world.level.block.Blocks.RED_WOOL,
                            net.minecraft.world.level.block.Blocks.YELLOW_WOOL, net.minecraft.world.level.block.Blocks.GREEN_WOOL,
                            net.minecraft.world.level.block.Blocks.BLACK_WOOL };
                    for (int n = 0; n < 4; n++) {
                        p.serverLevel().setBlockAndUpdate(net.minecraft.core.BlockPos.containing(spot[0] + 2 - n * 2.5, spot[1], spot[2] + 4 * (n + 1)),
                                wool[n].defaultBlockState());
                    }
                });
            }
            case 190 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] dentro de la nube: {}", com.comfyghoster.comfysatmosphere.clouds.Clouds.inside());
                insideReport(mc, "con niebla");
                cloudShot(mc, "nubes-dentro");
                Config.CLOUD_INSIDE_FOG.set(false);
            }
            case 220 -> {
                insideReport(mc, "sin niebla");
                cloudShot(mc, "nubes-dentro-sin");
                Config.CLOUD_INSIDE_FOG.set(true);
            }
            case 230 -> mc.stop();
            default -> {
            }
        }
    }

    // LAS SOMBRAS DE LAS NUBES: a mediodía, por encima del terreno mirando abajo; dos fotos con 15 s de diferencia (las manchas se mueven), y
    // una de las nubes de cerca a mediodía
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        switch (s) {
            case 0 -> {
                com.comfyghoster.comfysatmosphere.clouds.CloudShadows.debugPattern = new File(mc.gameDirectory, "tablero.txt").exists();
                com.comfyghoster.comfysatmosphere.clouds.CloudShadows.maskView = new File(mc.gameDirectory, "mascara.txt").exists();
                // (más nubes que lo normal, para que se vean bien las formas y las sombras; no se guarda en el archivo)
                Config.CLOUD_AMOUNT.set(0.68);
                Config.CLOUD_DAILY_VARIETY.set(false);
                Config.CLOUD_SHADOW_STRENGTH.set(0.8);
                time(server, id, 6000L);
                server.execute(() -> server.overworld().setWeatherParameters(6000, 0, false, false));
                // (alto, por debajo de las nubes, mirando hacia abajo: se ven bien las manchas de sombra en el suelo)
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 150.0, p.getZ(), 200.0f, 50.0f));
            }
            case 199 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] {}", com.comfyghoster.comfysatmosphere.clouds.CloudShadows.debug());
                // (la cobertura en varios sitios lejanos, con la cantidad por defecto y con la de la prueba)
                for (int n = 0; n < 6; n++) {
                    double x = n * 5000.0 - 7000.0;
                    double z = n * 3100.0 + 900.0;
                    ComfysAtmosphere.LOGGER.info("[DevTests] cobertura en {},{}: normal {} prueba {}", x, z,
                            com.comfyghoster.comfysatmosphere.clouds.DevClouds.coverageAt(x, z, 0.38f),
                            com.comfyghoster.comfysatmosphere.clouds.DevClouds.coverageAt(x, z, 0.68f));
                }
            }
            case 200 -> cloudShot(mc, "nubes-sombra-suelo-a");
            case 500 -> cloudShot(mc, "nubes-sombra-suelo-b");
            case 505 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), Config.CLOUD_HEIGHT.get() + 4.0, p.getZ(), 0.0f, -8.0f));
            case 620 -> cloudShot(mc, "nubes-cerca-mediodia");
            // DENTRO DE UNA NUBE: la niebla espesa (y que no se vean los cubitos por dentro)
            case 625 -> {
                double[] spot = com.comfyghoster.comfysatmosphere.clouds.DevClouds.findInside(mc.level, mc.gameRenderer.getMainCamera().getPosition());
                ComfysAtmosphere.LOGGER.info("[DevTests] nube para entrar: {}", spot == null ? "ninguna" : spot[0] + "," + spot[1] + "," + spot[2]);
                if (spot != null) {
                    onServer(server, id, p -> p.teleportTo(p.serverLevel(), spot[0], spot[1] - 1.6, spot[2], 30.0f, 0.0f));
                }
            }
            case 680 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] dentro de la nube: {}", com.comfyghoster.comfysatmosphere.clouds.Clouds.inside());
                cloudShot(mc, "nubes-dentro");
            }
            case 690 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
