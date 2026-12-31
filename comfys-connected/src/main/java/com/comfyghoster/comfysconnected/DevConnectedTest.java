package com.comfyghoster.comfysconnected;

import java.io.File;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con run/comfysconnected-test.txt): construye paredes de 3x3 de vidrio, vidrio teñido,
// librerías, ladrillos de piedra, piedra lisa y bloque de cuarzo (con un bloque suelto al lado para comparar) y hace capturas con el mod y,
// tras apagarlo y recargar los recursos, sin él (run/screenshots/comfysconnected-*.png)
final class DevConnectedTest {
    private static final String WORLD = "comfysconnected-test";
    private static final Block[] WALLS = { Blocks.GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.BOOKSHELF, Blocks.STONE_BRICKS,
            Blocks.SMOOTH_STONE, Blocks.QUARTZ_BLOCK };
    private static int ticks = -1;

    private DevConnectedTest() {
    }

    static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysconnected-test.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (t == 5 && server != null) {
            java.util.UUID id = mc.player.getUUID();
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    build(player);
                }
            });
        }
        switch (t) {
            case 80 -> shot(mc, "con");
            case 82 -> look(server, mc, 36.5, -57.0, 15.5, 180.0f, 50.0f);
            case 105 -> shot(mc, "parches-con");
            case 107 -> look(server, mc, 25.5, -58.5, 3.5, -90.0f, 18.0f);
            case 130 -> shot(mc, "ladera-con");
            case 132 -> look(server, mc, 47.5, -57.0, 15.5, 180.0f, 50.0f);
            case 155 -> shot(mc, "playa-con");
            case 157 -> look(server, mc, 66.5, -57.5, 16.0, 180.0f, 35.0f);
            case 180 -> shot(mc, "grounded-bordes");
            case 182 -> look(server, mc, 60.0, -58.5, 3.5, -90.0f, 15.0f);
            case 205 -> shot(mc, "grounded-ladera");
            case 207 -> look(server, mc, 0.5, -59.0, 32.5, 180.0f, 0.0f);
            case 230 -> shot(mc, "mods-paredes");
            case 232 -> look(server, mc, 36.5, -57.0, 15.5, 180.0f, 50.0f);
            case 234 -> {
                Config.ENABLED.set(false);
                Config.BETTER_GRASS.set(false);
                Config.GRASS_EDGES.set(false);
                Config.SAND_EDGES.set(false);
                mc.reloadResourcePacks();
            }
            case 380 -> shot(mc, "parches-sin");
            case 382 -> look(server, mc, 25.5, -58.5, 3.5, -90.0f, 18.0f);
            case 405 -> shot(mc, "ladera-sin");
            case 407 -> look(server, mc, 47.5, -57.0, 15.5, 180.0f, 50.0f);
            case 430 -> shot(mc, "playa-sin");
            case 432 -> look(server, mc, 0.5, -59.0, 12.5, 180.0f, 0.0f);
            case 455 -> shot(mc, "sin");
            case 457 -> {
                Config.ENABLED.set(true);
                Config.BETTER_GRASS.set(true);
                Config.GRASS_EDGES.set(true);
                Config.SAND_EDGES.set(true);
                mc.reloadResourcePacks();
            }
            case 620 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Las paredes en fila (de 3x3, separadas) y un bloque suelto a la derecha de cada una; el jugador delante, mirándolas
    private static void build(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        player.setGameMode(GameType.CREATIVE);
        level.setDayTime(6000L);
        int y = -60;
        for (int x = -16; x <= 16; x++) {
            for (int z = -4; z <= 34; z++) {
                for (int up = 0; up < 6; up++) {
                    level.setBlock(new BlockPos(x, y + up, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        int x0 = -15;
        for (Block block : WALLS) {
            for (int dx = 0; dx < 3; dx++) {
                for (int dy = 0; dy < 3; dy++) {
                    level.setBlock(new BlockPos(x0 + dx, y + dy, 0), block.defaultBlockState(), 2);
                }
            }
            level.setBlock(new BlockPos(x0 + 3, y + 1, 0), block.defaultBlockState(), 2);
            x0 += 5;
        }
        buildTerrain(level);
        buildGrounded(level);
        buildModWalls(level);
        player.teleportTo(level, 0.5, y + 1.0, 12.5, 180.0f, 0.0f);
    }

    // El terreno: una ladera escalonada de hierba, parches de tierra, piedra y grava en la hierba, y una playa de arena con agua y grava
    private static void buildTerrain(ServerLevel level) {
        int ground = -61;
        for (int x = 28; x <= 54; x++) {
            for (int z = -2; z <= 16; z++) {
                for (int up = 1; up < 10; up++) {
                    level.setBlock(new BlockPos(x, ground + up, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(new BlockPos(x, ground, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            }
        }
        // La ladera: sube un bloque cada dos columnas
        for (int x = 30; x <= 40; x++) {
            int height = Math.min(4, (x - 30) / 2);
            for (int z = 0; z <= 6; z++) {
                for (int up = 1; up <= height; up++) {
                    level.setBlock(new BlockPos(x, ground + up, z), (up == height ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
                }
            }
        }
        // Parches en la hierba
        fill(level, 31, 33, ground, 9, 11, Blocks.DIRT);
        fill(level, 35, 37, ground, 9, 11, Blocks.STONE);
        fill(level, 39, 40, ground, 9, 10, Blocks.GRAVEL);
        // La playa: arena, una mancha de grava y de piedra en ella, y agua al fondo
        fill(level, 43, 52, ground, 0, 14, Blocks.SAND);
        fill(level, 45, 46, ground, 9, 10, Blocks.GRAVEL);
        fill(level, 48, 49, ground, 4, 5, Blocks.STONE);
        fill(level, 50, 52, ground, 0, 14, Blocks.WATER);
    }

    // Grounded (u otros mods de suelos): su hierba con parches de su tierra, de permafrost y de tierra de Minecraft, y una ladera
    private static void buildGrounded(ServerLevel level) {
        Block grass = byId("grounded:grassy_silt", Blocks.GRASS_BLOCK);
        Block silt = byId("grounded:silt", Blocks.DIRT);
        Block perm = byId("grounded:permafrost", Blocks.COARSE_DIRT);
        int ground = -61;
        for (int x = 58; x <= 76; x++) {
            for (int z = -2; z <= 16; z++) {
                for (int up = 1; up < 10; up++) {
                    level.setBlock(new BlockPos(x, ground + up, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(new BlockPos(x, ground, z), grass.defaultBlockState(), 2);
            }
        }
        for (int x = 62; x <= 70; x++) {
            int height = Math.min(4, (x - 62) / 2);
            for (int z = 0; z <= 6; z++) {
                for (int up = 1; up <= height; up++) {
                    level.setBlock(new BlockPos(x, ground + up, z), (up == height ? grass : silt).defaultBlockState(), 2);
                }
            }
        }
        fill(level, 61, 63, ground, 9, 11, silt);
        fill(level, 65, 67, ground, 9, 11, Blocks.DIRT);
        fill(level, 69, 71, ground, 9, 11, perm);
    }

    // Paredes de 3x3 con bloques de otros mods que se conectan (los primeros que encontró ModelWrapping)
    private static void buildModWalls(ServerLevel level) {
        int x0 = -15;
        for (Block block : ModelWrapping.MOD_SAMPLES) {
            ComfysConnected.LOGGER.info("[DevConnectedTest] pared de otro mod: {}", net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block));
            for (int dx = 0; dx < 3; dx++) {
                for (int dy = 0; dy < 3; dy++) {
                    level.setBlock(new BlockPos(x0 + dx, -60 + dy, 20), block.defaultBlockState(), 2);
                }
            }
            level.setBlock(new BlockPos(x0 + 3, -59, 20), block.defaultBlockState(), 2);
            x0 += 5;
        }
    }

    private static Block byId(String id, Block fallback) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.parse(id)).orElse(fallback);
    }

    private static void fill(ServerLevel level, int x0, int x1, int y, int z0, int z1, Block block) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 2);
            }
        }
    }

    private static void look(MinecraftServer server, Minecraft mc, double x, double y, double z, float yaw, float pitch) {
        if (server == null || mc.player == null) {
            return;
        }
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                player.teleportTo(player.serverLevel(), x, y, z, yaw, pitch);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysconnected-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysConnected.LOGGER.info("[DevConnectedTest] {}", message.getString()));
    }
}
