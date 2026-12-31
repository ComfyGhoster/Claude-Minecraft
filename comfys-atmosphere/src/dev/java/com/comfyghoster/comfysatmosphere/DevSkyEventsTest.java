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

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "cielo2" (run/comfysatmosphere-cielo2.txt; ver DevTests)
final class DevSkyEventsTest {
    private DevSkyEventsTest() {
    }

    // EL CIELO NUEVO: noche sin luna en una llanura nevada (frío: auroras). Cada evento forzado y fotografiado mirando arriba y al norte
    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        long newMoon = 4L * 24000L;
        switch (s) {
            case 0 -> {
                GpuCost.enabled = true;
                Config.NIGHT_SKY.set(true);
                Config.FANTASY_SKY.set(true);
                Config.AURORAS.set(true);
                // (sin nubes: que no tapen lo que se quiere ver)
                Config.CUSTOM_CLOUDS.set(false);
                com.comfyghoster.comfysatmosphere.sky.SkyEvents.forced = com.comfyghoster.comfysatmosphere.sky.SkyEvents.Event.NONE;
                com.comfyghoster.comfysatmosphere.sky.LunarEvents.forced = com.comfyghoster.comfysatmosphere.sky.LunarEvents.Event.NONE;
                travel(server, id, net.minecraft.world.level.biome.Biomes.SNOWY_PLAINS, newMoon + 18000L);
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
            }
            case 80 -> turn(server, id, 0.0f, -60.0f);
            case 140 -> skyShot(mc, "cielo2-normal-arriba");
            case 150 -> turn(server, id, 180.0f, -20.0f);
            case 210 -> skyShot(mc, "cielo2-normal-norte");
            case 220 -> com.comfyghoster.comfysatmosphere.sky.SkyEvents.forced = com.comfyghoster.comfysatmosphere.sky.SkyEvents.Event.INTENSE_AURORA;
            case 280 -> skyShot(mc, "cielo2-aurora");
            case 320 -> skyShot(mc, "cielo2-aurora-b");
            case 330 -> {
                com.comfyghoster.comfysatmosphere.sky.SkyEvents.forced = com.comfyghoster.comfysatmosphere.sky.SkyEvents.Event.METEOR_SHOWER;
                turn(server, id, 90.0f, -35.0f);
            }
            case 416 -> com.comfyghoster.comfysatmosphere.sky.DevSky.burst(12);
            case 420 -> skyShot(mc, "cielo2-meteoros");
            case 430 -> {
                com.comfyghoster.comfysatmosphere.sky.SkyEvents.forced = com.comfyghoster.comfysatmosphere.sky.SkyEvents.Event.PLANET_ALIGNMENT;
                turn(server, id, 0.0f, -35.0f);
            }
            case 490 -> skyShot(mc, "cielo2-alineacion-sur");
            case 500 -> turn(server, id, 180.0f, -35.0f);
            case 560 -> skyShot(mc, "cielo2-alineacion-norte");
            case 610 -> {
                com.comfyghoster.comfysatmosphere.sky.SkyEvents.forced = com.comfyghoster.comfysatmosphere.sky.SkyEvents.Event.NONE;
                com.comfyghoster.comfysatmosphere.sky.LunarEvents.forced = com.comfyghoster.comfysatmosphere.sky.LunarEvents.Event.BLOOD_MOON;
                turn(server, id, 0.0f, -70.0f);
            }
            case 640 -> skyShot(mc, "cielo2-sangre-arriba");
            case 650 -> turn(server, id, 90.0f, 2.0f);
            case 710 -> skyShot(mc, "cielo2-sangre-horizonte");
            case 720 -> onServer(server, id, p -> p.serverLevel().setWeatherParameters(0, 24000, true, false));
            case 820 -> skyShot(mc, "cielo2-sangre-lluvia");
            case 830 -> {
                com.comfyghoster.comfysatmosphere.sky.LunarEvents.forced = com.comfyghoster.comfysatmosphere.sky.LunarEvents.Event.NONE;
                turn(server, id, 180.0f, -30.0f);
            }
            case 900 -> skyShot(mc, "cielo2-lluvia");
            case 910 -> {
                onServer(server, id, p -> p.serverLevel().setWeatherParameters(24000, 0, false, false));
                time(server, id, newMoon + 24000L + 6000L);
                turn(server, id, 0.0f, -35.0f);
            }
            case 1000 -> skyShot(mc, "cielo2-dia-sur");
            case 1010 -> turn(server, id, 180.0f, -35.0f);
            case 1070 -> skyShot(mc, "cielo2-dia-norte");
            case 1075 -> {
                // La luna-cubo: llena (día 0), creciente (fase 5) y de sangre, mirando arriba a medianoche
                time(server, id, 18000L);
                turn(server, id, 0.0f, -80.0f);
            }
            case 1140 -> skyShot(mc, "cielo2-luna-llena");
            case 1145 -> time(server, id, 5L * 24000L + 18000L);
            case 1210 -> skyShot(mc, "cielo2-luna-creciente");
            case 1215 -> {
                time(server, id, 18000L);
                com.comfyghoster.comfysatmosphere.sky.LunarEvents.forced = com.comfyghoster.comfysatmosphere.sky.LunarEvents.Event.BLOOD_MOON;
            }
            case 1290 -> skyShot(mc, "cielo2-luna-sangre");
            case 1295 -> {
                // Las nebulosas que se mueven: dos fotos separadas 5 segundos, mismo sitio
                com.comfyghoster.comfysatmosphere.sky.LunarEvents.forced = com.comfyghoster.comfysatmosphere.sky.LunarEvents.Event.NONE;
                Config.FANTASY_SKY.set(false);
                time(server, id, 4L * 24000L + 18000L);
                turn(server, id, 0.0f, -60.0f);
            }
            case 1360 -> skyShot(mc, "cielo2-nebulosa-a");
            case 1460 -> skyShot(mc, "cielo2-nebulosa-b");
            // PLANETAS DE CADA NOCHE: dos noches distintas (otros planetas, otros tamaños) y luego con nubes delante
            case 1465 -> {
                Config.FANTASY_SKY.set(true);
                Config.CUSTOM_CLOUDS.set(false);
                time(server, id, 40L * 24000L + 18000L);
                turn(server, id, 0.0f, -45.0f);
            }
            case 1530 -> skyShot(mc, "cielo2-planetas-noche-a");
            case 1535 -> time(server, id, 43L * 24000L + 18000L);
            case 1600 -> skyShot(mc, "cielo2-planetas-noche-b");
            case 1605 -> Config.CUSTOM_CLOUDS.set(true);
            case 1680 -> skyShot(mc, "cielo2-planetas-tras-nubes");
            // La luna a medianoche, mirando arriba, con nubes delante (parcialmente tapada)
            case 1685 -> {
                Config.CUSTOM_CLOUDS.set(true);
                time(server, id, 44L * 24000L + 18000L);
                turn(server, id, 0.0f, -88.0f);
            }
            case 1760 -> skyShot(mc, "cielo2-luna-tras-nubes");
            case 1770 -> {
                Config.CUSTOM_CLOUDS.set(true);
                Config.FANTASY_SKY.set(true);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }
}
