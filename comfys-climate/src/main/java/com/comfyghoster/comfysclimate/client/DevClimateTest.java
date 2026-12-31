package com.comfyghoster.comfysclimate.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysclimate.Climate;
import com.comfyghoster.comfysclimate.ClimateCommand;
import com.comfyghoster.comfysclimate.ComfysClimate;
import com.mojang.datafixers.util.Pair;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysclimate-prueba.txt. En un mundo normal nuevo (sin borrar los de
// antes), en supervivencia y pacífico, va a varios sitios y apunta en el registro (logs/latest.log, "[DevClimateTest]") lo que diría
// /clima en cada uno: prado a mediodía, desierto a mediodía y de noche, desierto metido en el agua, nieve de noche (sola, con una hoguera
// y con antorchas) y picos helados. Luego saca capturas con mucho frío y con mucho calor (run/screenshots/comfysclimate-*.png)
public final class DevClimateTest {
    private static final String WORLD = "comfysclimate-prueba";
    private static int ticks = -1;
    private static BlockPos spot;

    private DevClimateTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            boolean menu = mc.screen instanceof TitleScreen
                    || (mc.screen != null && mc.screen.getClass().getSimpleName().equals("StoryTitleScreen"));
            if (menu && mc.level == null && new File(mc.gameDirectory, "comfysclimate-prueba.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = mc.player.getUUID();
        switch (t) {
            case 10 -> onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.serverLevel().setWeatherParameters(999999, 0, false, false);
            });
            case 40 -> log(server, id, "prado a mediodia");
            case 45 -> travel(server, id, Biomes.DESERT, 6000L);
            case 70, 170, 270, 425 -> settle(server, id);
            case 80 -> log(server, id, "desierto a mediodia");
            case 85 -> onServer(server, id, p -> p.serverLevel().setDayTime(18000L));
            case 110 -> log(server, id, "desierto a medianoche");
            case 115 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(6000L);
                // Un pozo de agua de 2 de hondo donde está, y se le mete dentro
                BlockPos at = spot != null ? spot : p.blockPosition();
                p.serverLevel().setBlockAndUpdate(at.below(), Blocks.WATER.defaultBlockState());
                p.serverLevel().setBlockAndUpdate(at, Blocks.WATER.defaultBlockState());
                p.teleportTo(p.serverLevel(), at.getX() + 0.5, at.getY() - 1, at.getZ() + 0.5, p.getYRot(), 0.0f);
            });
            case 140 -> log(server, id, "desierto a mediodia, metido en el agua");
            case 145 -> travel(server, id, Biomes.SNOWY_PLAINS, 18000L);
            case 180 -> log(server, id, "llanura nevada a medianoche");
            case 185 -> onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(p.blockPosition().offset(2, 0, 0),
                    Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)));
            case 210 -> log(server, id, "llanura nevada a medianoche, hoguera a 2 bloques");
            case 215 -> onServer(server, id, p -> {
                p.serverLevel().setBlockAndUpdate(p.blockPosition().offset(2, 0, 0), Blocks.AIR.defaultBlockState());
                p.serverLevel().setBlockAndUpdate(p.blockPosition().offset(1, 0, 1), Blocks.TORCH.defaultBlockState());
                p.serverLevel().setBlockAndUpdate(p.blockPosition().offset(-1, 0, 1), Blocks.TORCH.defaultBlockState());
            });
            case 240 -> log(server, id, "llanura nevada a medianoche, 2 antorchas al lado");
            case 245 -> travel(server, id, Biomes.FROZEN_PEAKS, 6000L);
            case 280 -> log(server, id, "picos helados a mediodia");
            case 285 -> onServer(server, id, p -> p.serverLevel().setDayTime(18000L));
            case 310 -> log(server, id, "picos helados a medianoche");
            // Las capturas: mucho frío (escarcha, vaho, el orbe de frío) y mucho calor (brillo, sudor, el orbe de calor)
            case 315 -> {
                Climate.devHold = true;
                onServer(server, id, p -> {
                    Climate.setBody(p, -82.0f);
                    Climate.resync(p);
                });
            }
            case 380 -> shot(mc, "frio");
            case 382 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.player.setXRot(0.0f);
            }
            case 396 -> ClimateClientEvents.breathe(mc.level, mc.player);
            case 399 -> shot(mc, "frio-vaho");
            case 402 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                travel(server, id, Biomes.DESERT, 6000L);
            }
            case 430 -> onServer(server, id, p -> {
                Climate.setBody(p, 80.0f);
                Climate.resync(p);
            });
            case 490 -> shot(mc, "calor");
            case 500 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Lleva al jugador al bioma más cercano de ese tipo (en la superficie) a esa hora
    private static void travel(MinecraftServer server, UUID id, ResourceKey<Biome> biome, long time) {
        onServer(server, id, p -> {
            ServerLevel level = p.serverLevel();
            Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(holder -> holder.is(biome), p.blockPosition(), 6400, 32, 64);
            if (found == null) {
                ComfysClimate.LOGGER.info("[DevClimateTest] no se encontró {}", biome.location());
                return;
            }
            BlockPos at = found.getFirst();
            int y = level.getChunk(at).getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX() & 15, at.getZ() & 15) + 1;
            spot = new BlockPos(at.getX(), y, at.getZ());
            p.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, p.getYRot(), 0.0f);
            level.setDayTime(time);
        });
    }

    // Lo vuelve a poner en su sitio (al viajar lejos, su cliente aún no tenía el terreno cargado y puede haber caído)
    private static void settle(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            if (spot != null) {
                p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, p.getYRot(), 0.0f);
                p.resetFallDistance();
            }
        });
    }

    private static void log(MinecraftServer server, UUID id, String title) {
        onServer(server, id, p -> {
            ComfysClimate.LOGGER.info("[DevClimateTest] ---- {} (y={}, en agua {}, bioma {})", title, p.getBlockY(), Climate.inWater(p),
                    p.serverLevel().getBiome(p.blockPosition()).unwrapKey().map(k -> k.location().getPath()).orElse("?"));
            for (Component line : ClimateCommand.describe(p)) {
                ComfysClimate.LOGGER.info("[DevClimateTest]   {}", line.getString());
            }
        });
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(20261119L, true, false),
                registry -> registry.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysclimate-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysClimate.LOGGER.info("[DevClimateTest] {}", message.getString()));
    }
}
