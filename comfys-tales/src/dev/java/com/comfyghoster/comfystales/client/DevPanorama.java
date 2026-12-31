package com.comfyghoster.comfystales.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

// Herramienta de desarrollo (solo con runClient y run/comfystales-preview.txt = "panorama"): crea un mundo normal, viaja a
// varios biomas al atardecer y saca con el propio Minecraft (grabPanoramixScreenshot) las 6 caras de un panorama en cada
// sitio, que guarda en run/screenshots/pan-<nombre>/panorama_0..5.png. De ahí se eligen los fondos de las pantallas.
final class DevPanorama {
    private static final String WORLD = "comfystales-panorama";

    // nombre, bioma, hora del día (12300 = atardecer), hacia dónde mira la cara 0 (grados), cuánto sube sobre el suelo
    private record Spot(String name, ResourceKey<Biome> biome, long time, float yaw, int up) {
    }

    private static final List<Spot> SPOTS = List.of(
            new Spot("flower", Biomes.FLOWER_FOREST, 12300L, 0.0f, 3),
            new Spot("cherry", Biomes.CHERRY_GROVE, 12300L, 0.0f, 3),
            new Spot("dark", Biomes.DARK_FOREST, 12300L, 0.0f, 3),
            new Spot("birch", Biomes.BIRCH_FOREST, 12300L, 0.0f, 3),
            new Spot("taiga", Biomes.OLD_GROWTH_PINE_TAIGA, 12300L, 0.0f, 3),
            new Spot("cherry_day", Biomes.CHERRY_GROVE, 1500L, 0.0f, 3));

    private static int spot;
    private static int t;

    private DevPanorama() {
    }

    static void open(Minecraft minecraft) {
        if (minecraft.getLevelSource().levelExists(WORLD)) {
            minecraft.createWorldOpenFlows().openWorld(WORLD, () -> minecraft.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        minecraft.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261104L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    static void tick(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        if (spot >= SPOTS.size()) {
            ComfysTales.LOGGER.info("[DevPanorama] terminado");
            minecraft.stop();
            return;
        }
        minecraft.options.pauseOnLostFocus = false;
        if (minecraft.screen != null) {
            minecraft.setScreen(null);
        }
        Spot current = SPOTS.get(spot);
        MinecraftServer server = minecraft.getSingleplayerServer();
        java.util.UUID id = minecraft.player.getUUID();
        t++;
        if (t == 5 && server != null) {
            server.execute(() -> teleport(server, id, current));
        }
        // Espera a que se genere y llegue el terreno, y entonces saca las 6 caras
        if (t == 420) {
            Component("grab " + current.name());
            minecraft.grabPanoramixScreenshot(minecraft.gameDirectory, 1024, 1024);
        }
        // Y guarda esas caras en su carpeta
        if (t == 480) {
            // Minecraft deja las 6 caras sueltas en la carpeta screenshots (panorama_0.png ... panorama_5.png)
            Path from = new File(minecraft.gameDirectory, "screenshots").toPath();
            Path to = new File(minecraft.gameDirectory, "screenshots/pan-" + current.name()).toPath();
            try {
                Files.createDirectories(to);
                for (int i = 0; i < 6; i++) {
                    Path file = from.resolve("panorama_" + i + ".png");
                    if (Files.exists(file)) {
                        Files.move(file, to.resolve("panorama_" + i + ".png"), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            } catch (IOException e) {
                ComfysTales.LOGGER.warn("[DevPanorama] no se pudieron mover las caras", e);
            }
            spot++;
            t = 0;
        }
    }

    private static void Component(String text) {
        ComfysTales.LOGGER.info("[DevPanorama] {}", text);
    }

    private static void teleport(MinecraftServer server, java.util.UUID id, Spot spot) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player == null) {
            return;
        }
        var level = player.serverLevel();
        var found = level.findClosestBiome3d(holder -> holder.is(spot.biome()), BlockPos.ZERO, 6400, 64, 64);
        if (found == null) {
            ComfysTales.LOGGER.warn("[DevPanorama] no hay {} cerca", spot.name());
            player.teleportTo(level, 0.5, 120.0, 0.5, spot.yaw(), 0.0f);
            return;
        }
        BlockPos pos = found.getFirst();
        // Se cargan sus chunks de golpe y se mide el suelo (sin contar las hojas)
        level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        player.setGameMode(GameType.SPECTATOR);
        level.setDayTime(spot.time());
        level.setWeatherParameters(6000, 0, false, false);
        player.teleportTo(level, pos.getX() + 0.5, y + spot.up(), pos.getZ() + 0.5, spot.yaw(), 0.0f);
        ComfysTales.LOGGER.info("[DevPanorama] {} en {} {} {}", spot.name(), pos.getX(), y, pos.getZ());
    }
}
