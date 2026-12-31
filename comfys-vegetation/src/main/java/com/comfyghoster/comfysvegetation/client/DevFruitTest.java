package com.comfyghoster.comfysvegetation.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysvegetation.ComfysVegetation;
import com.comfyghoster.comfysvegetation.Fruits;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// PRUEBA AUTOMÁTICA de los frutos (solo en el Minecraft de pruebas, con el archivo run/comfysvegetation-frutos.txt): un roble con manzanas
// rojas y verdes colgando, manzanas caídas, un montón y arbustos de bayas; capturas; una manzana se cae; se cosecha un arbusto y se come
// una baya (resultados en el log)
@EventBusSubscriber(modid = ComfysVegetation.MODID, value = Dist.CLIENT)
public final class DevFruitTest {
    private static final String WORLD = "comfysvegetation-frutos";
    private static int ticks = -1;

    private DevFruitTest() {
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysvegetation-frutos.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = player.getUUID();
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    p.setGameMode(GameType.CREATIVE);
                    level.setDayTime(6000L);
                    for (int dx = -8; dx <= 8; dx++) {
                        for (int dz = -8; dz <= 8; dz++) {
                            for (int up = 0; up <= 10; up++) {
                                level.setBlock(new BlockPos(dx, -60 + up, dz), Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                    // Un roble: tronco y copa
                    for (int y = -60; y <= -56; y++) {
                        level.setBlock(new BlockPos(0, y, 0), Blocks.OAK_LOG.defaultBlockState(), 2);
                    }
                    BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            for (int y = -57; y <= -55; y++) {
                                if (Math.abs(dx) + Math.abs(dz) <= 3 && !(dx == 0 && dz == 0 && y < -55)) {
                                    level.setBlock(new BlockPos(dx, y, dz), leaves, 2);
                                }
                            }
                        }
                    }
                    int[][] apples = { { -2, 0 }, { 2, 1 }, { 1, -2 }, { -1, 2 }, { 2, -1 }, { -2, -1 } };
                    for (int i = 0; i < apples.length; i++) {
                        level.setBlock(new BlockPos(apples[i][0], -58, apples[i][1]),
                                Fruits.HANGING_APPLE.get().defaultBlockState().setValue(Fruits.HangingApple.GREEN, i % 3 == 2), 3);
                    }
                    level.setBlock(new BlockPos(-3, -60, 3), Fruits.FALLEN_APPLE.get().defaultBlockState(), 3);
                    level.setBlock(new BlockPos(3, -60, 3), Fruits.FALLEN_APPLE.get().defaultBlockState().setValue(Fruits.FallenApple.GREEN, true), 3);
                    level.setBlock(new BlockPos(0, -60, 4), Fruits.APPLE_PILE.get().defaultBlockState(), 3);
                    level.setBlock(new BlockPos(-4, -60, -1), Fruits.PURPLE_BERRY_BUSH.get().defaultBlockState().setValue(Fruits.WildBerryBush.AGE, 3), 3);
                    level.setBlock(new BlockPos(-4, -60, 1), Fruits.BLUE_BERRY_BUSH.get().defaultBlockState().setValue(Fruits.WildBerryBush.AGE, 3), 3);
                    level.setBlock(new BlockPos(4, -60, -1), Fruits.PURPLE_BERRY_BUSH.get().defaultBlockState().setValue(Fruits.WildBerryBush.AGE, 2), 3);
                    level.setBlock(new BlockPos(4, -60, 1), Fruits.BLUE_BERRY_BUSH.get().defaultBlockState().setValue(Fruits.WildBerryBush.AGE, 1), 3);
                    p.teleportTo(level, 0.5, -59.0, 8.5, 180.0f, 8.0f);
                });
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 40 -> shot(mc, "frutos-arbol");
            case 45 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, -59.0, 2.3, 180.0f, 30.0f));
            case 70 -> shot(mc, "frutos-cerca");
            case 75 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), -6.5, -59.0, 0.5, -90.0f, 35.0f));
            case 100 -> shot(mc, "frutos-bayas");
            case 105 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, -58.0, 7.0, 180.0f, 45.0f));
            case 130 -> shot(mc, "frutos-suelo");
            case 135 -> onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                // Una manzana se cae (se fuerzan ticks aleatorios)
                BlockPos pos = new BlockPos(-2, -58, 0);
                int n = 0;
                while (level.getBlockState(pos).is(Fruits.HANGING_APPLE.get()) && n < 2000) {
                    level.getBlockState(pos).randomTick(level, pos, level.random);
                    n++;
                }
                ComfysVegetation.LOGGER.info("[DevFruitTest] manzana caída tras {} ticks aleatorios; en el suelo: {}", n,
                        level.getBlockState(new BlockPos(-2, -60, 0)).getBlock());
                // Cosechar el arbusto de bayas moradas maduro
                BlockPos bush = new BlockPos(-4, -60, -1);
                level.getBlockState(bush).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(bush), Direction.UP, bush, false));
                int berries = 0;
                for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(bush).inflate(2.0))) {
                    if (e.getItem().is(Fruits.PURPLE_BERRIES.get())) {
                        berries += e.getItem().getCount();
                    }
                }
                ComfysVegetation.LOGGER.info("[DevFruitTest] cosecha: {} bayas moradas; arbusto ahora {}", berries, level.getBlockState(bush));
                // Comer una baya
                p.setGameMode(GameType.SURVIVAL);
                p.getFoodData().setFoodLevel(10);
                ItemStack food = new ItemStack(Fruits.BLUE_BERRIES.get());
                food.finishUsingItem(level, p);
                ItemStack apple = new ItemStack(Fruits.GREEN_APPLE.get());
                apple.finishUsingItem(level, p);
                ComfysVegetation.LOGGER.info("[DevFruitTest] comida tras baya azul y manzana verde: {}", p.getFoodData().getFoodLevel());
            });
            case 150 -> shot(mc, "frutos-tras-caer");
            case 170 -> mc.stop();
            default -> {
            }
        }
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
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
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysvegetation-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysVegetation.LOGGER.info("[DevFruitTest] {}", message.getString()));
    }
}
