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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "olas" (run/comfysatmosphere-olas.txt; ver DevTests)
final class DevWavesTest {
    private DevWavesTest() {
    }

    // (prueba de las olas) la costa más cercana al sitio de mar
    private static BlockPos shoreSpot;

    // Cada captura de las olas se saca con los DOS estilos del agua: primero PIXEL y, un tick después (mismo sitio y casi el mismo
    // instante), REALISTA. Así se comparan sin que cambie el sitio
    private static String pendingWaterShot;

    private static void waterShot(Minecraft mc, String name) {
        shot(mc, name + "-pixel");
        Config.WATER_STYLE.set(Config.WaterStyle.REALISTIC);
        pendingWaterShot = name;
    }

    // Las pruebas de las OLAS (s: ticks desde que empiezan), volando sobre el mar junto a una playa
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (pendingWaterShot != null) {
            shot(mc, pendingWaterShot + "-realista");
            Config.WATER_STYLE.set(Config.WaterStyle.PIXEL);
            pendingWaterShot = null;
        }
        if (s == 0) {
            Config.WATER_STYLE.set(Config.WaterStyle.PIXEL);
        }
        switch (s) {
            case 0 -> {
                Config.SHADOWS.set(true);
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
                travel(server, id, Biomes.BEACH, 1500L);
            }
            case 30 -> onServer(server, id, p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                // Mar adentro: se busca en espiral una columna con al menos 4 bloques de agua, a unos 10 bloques de la orilla
                ServerLevel level = p.serverLevel();
                BlockPos best = null;
                for (int r = 8; r < 96 && best == null; r += 4) {
                    for (int dx = -r; dx <= r && best == null; dx += 4) {
                        for (int dz = -r; dz <= r && best == null; dz += 4) {
                            BlockPos at = BlockPos.containing(p.getX() + dx, 62, p.getZ() + dz);
                            boolean deep = true;
                            for (int y = 0; y < 4; y++) {
                                deep &= level.getFluidState(at.below(y)).is(net.minecraft.tags.FluidTags.WATER);
                            }
                            if (deep && level.getBlockState(at.above()).isAir()) {
                                best = at;
                            }
                        }
                    }
                }
                if (best != null) {
                    ComfysAtmosphere.LOGGER.info("[DevTests] olas: mar en {}", best);
                    p.teleportTo(level, best.getX() + 0.5, 66.0, best.getZ() + 0.5, -90.0f, 18.0f);
                    // La costa más cercana desde ahí (una columna con arena o tierra por encima del agua), para mirar las olas romper
                    shoreSpot = null;
                    for (int r = 2; r < 40 && shoreSpot == null; r++) {
                        for (int dx = -r; dx <= r && shoreSpot == null; dx++) {
                            for (int dz = -r; dz <= r && shoreSpot == null; dz++) {
                                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                                    continue;
                                }
                                BlockPos at = best.offset(dx, 1, dz);
                                if (level.getBlockState(at).isSolid() && level.getFluidState(at).isEmpty()) {
                                    shoreSpot = at;
                                }
                            }
                        }
                    }
                    ComfysAtmosphere.LOGGER.info("[DevTests] olas: costa en {}", shoreSpot);
                } else {
                    p.teleportTo(level, p.getX(), 66.0, p.getZ(), -90.0f, 18.0f);
                }
            });
            case 140 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] olas: viento {}", com.comfyghoster.comfysatmosphere.wind.Wind.baseStrength(mc.level, 0.0f));
                waterShot(mc, "olas-sol");
            }
            case 142 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 66.0, p.getZ(), 30.0f, 50.0f));
            case 190 -> waterShot(mc, "olas-abajo");
            case 192 -> Config.SURFACE_WAVES.set(false);
            case 230 -> waterShot(mc, "olas-abajo-sin");
            case 232 -> {
                Config.SURFACE_WAVES.set(true);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 64.2, p.getZ(), -60.0f, 6.0f));
            }
            case 280 -> waterShot(mc, "olas-rasante");
            case 282 -> Config.WATER_REFLECTIONS.set(false);
            case 300 -> waterShot(mc, "olas-rasante-sin-reflejos");
            case 302 -> Config.WATER_REFLECTIONS.set(true);
            // Las olas rompiendo: a 6 bloques de la costa, 4 sobre el agua, mirándola (3 capturas seguidas: la ola avanza)
            case 304 -> onServer(server, id, p -> {
                if (shoreSpot == null) {
                    return;
                }
                double dx = shoreSpot.getX() + 0.5 - p.getX();
                double dz = shoreSpot.getZ() + 0.5 - p.getZ();
                double len = Math.max(Math.sqrt(dx * dx + dz * dz), 0.01);
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                p.teleportTo(p.serverLevel(), shoreSpot.getX() + 0.5 - dx / len * 6.0, 67.0, shoreSpot.getZ() + 0.5 - dz / len * 6.0, yaw, 38.0f);
            });
            case 350 -> waterShot(mc, "olas-costa-1");
            case 366 -> waterShot(mc, "olas-costa-2");
            case 382 -> waterShot(mc, "olas-costa-3");
            case 398 -> waterShot(mc, "olas-costa-4");
            case 410 -> onServer(server, id, p -> {
                p.serverLevel().setWeatherParameters(0, 6000, true, true);
                p.teleportTo(p.serverLevel(), p.getX(), 66.0, p.getZ(), 30.0f, 30.0f);
            });
            case 690 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] olas tormenta: viento {}", com.comfyghoster.comfysatmosphere.wind.Wind.baseStrength(mc.level, 0.0f));
                waterShot(mc, "olas-tormenta");
            }
            case 692 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), 65.0, p.getZ(), 30.0f, 70.0f));
            case 730 -> waterShot(mc, "olas-lluvia");
            case 732 -> onServer(server, id, p -> {
                p.serverLevel().setWeatherParameters(24000, 0, false, false);
                p.serverLevel().setDayTime(12300L);
                p.teleportTo(p.serverLevel(), p.getX(), 67.0, p.getZ(), 90.0f, 15.0f);
            });
            case 1030 -> waterShot(mc, "olas-atardecer");
            case 1040 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
