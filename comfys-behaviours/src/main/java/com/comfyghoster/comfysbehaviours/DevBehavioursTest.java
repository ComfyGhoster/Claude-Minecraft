package com.comfyghoster.comfysbehaviours;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.WorldDataConfiguration;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfysbehaviours-test.txt): mundo plano con una valla, un muro
// y un corral con una vaca. Comprueba (en el log y con capturas): de pie sobre la valla y el muro sin flotar; que la valla no se atraviesa
// andando; que se salta con un salto normal; y que la vaca no sale del corral aunque intente ir fuera
@EventBusSubscriber(modid = ComfysBehaviours.MODID, value = Dist.CLIENT)
public final class DevBehavioursTest {
    private static final String WORLD = "comfysbehaviours-test";
    // El suelo del mundo plano: se está de pie en y = -60
    private static final int Y = -60;
    private static int ticks = -1;
    private static UUID cowId;

    private DevBehavioursTest() {
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysbehaviours-test.txt").exists()) {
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
        UUID id = mc.player.getUUID();
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    p.setGameMode(GameType.SURVIVAL);
                    level.setDayTime(6000L);
                    for (int dx = -8; dx <= 14; dx++) {
                        for (int dz = -8; dz <= 14; dz++) {
                            for (int up = 0; up <= 5; up++) {
                                level.setBlock(new BlockPos(dx, Y + up, dz), Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                    // Una valla de roble a lo largo de x = 3 y un muro de piedra a lo largo de x = -3
                    for (int dz = -3; dz <= 3; dz++) {
                        level.setBlock(new BlockPos(3, Y, dz), Blocks.OAK_FENCE.defaultBlockState(), 3);
                        level.setBlock(new BlockPos(-3, Y, dz), Blocks.COBBLESTONE_WALL.defaultBlockState(), 3);
                    }
                    // El corral: un anillo de vallas de 6 a 10 en x y z, con una vaca dentro
                    for (int a = 6; a <= 10; a++) {
                        level.setBlock(new BlockPos(a, Y, 6), Blocks.OAK_FENCE.defaultBlockState(), 3);
                        level.setBlock(new BlockPos(a, Y, 10), Blocks.OAK_FENCE.defaultBlockState(), 3);
                        level.setBlock(new BlockPos(6, Y, a), Blocks.OAK_FENCE.defaultBlockState(), 3);
                        level.setBlock(new BlockPos(10, Y, a), Blocks.OAK_FENCE.defaultBlockState(), 3);
                    }
                    for (Entity e : level.getAllEntities()) {
                        if (e instanceof Cow) {
                            e.discard();
                        }
                    }
                    Cow cow = EntityType.COW.create(level);
                    if (cow != null) {
                        cow.moveTo(8.5, Y, 8.5, 0.0f, 0.0f);
                        cow.finalizeSpawn(level, level.getCurrentDifficultyAt(cow.blockPosition()), MobSpawnType.COMMAND, null);
                        level.addFreshEntity(cow);
                        cowId = cow.getUUID();
                    }
                    // Encima de la valla (cae desde medio bloque)
                    p.teleportTo(level, 3.5, Y + 1.6, 0.5, 90.0f, 20.0f);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 40 -> {
                ComfysBehaviours.LOGGER.info("[DevBehavioursTest] sobre la valla: pies y={} (la valla se ve hasta {}), en el suelo={}",
                        String.format("%.3f", mc.player.getY()), Y + 1, mc.player.onGround());
                shot(mc, "valla-encima");
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), -2.5, Y + 1.6, 0.5, 90.0f, 20.0f));
            }
            case 70 -> {
                ComfysBehaviours.LOGGER.info("[DevBehavioursTest] sobre el muro: pies y={} (el muro se ve hasta {}), en el suelo={}",
                        String.format("%.3f", mc.player.getY()), Y + 1, mc.player.onGround());
                shot(mc, "muro-encima");
                // Delante de la valla, mirando hacia ella (+X), para andar contra ella sin saltar
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 1.5, Y, 0.5, -90.0f, 10.0f));
            }
            case 80 -> mc.options.keyUp.setDown(true);
            case 105 -> {
                mc.options.keyUp.setDown(false);
                ComfysBehaviours.LOGGER.info("[DevBehavioursTest] andando contra la valla: x={} (no debe pasar de ~3,07)",
                        String.format("%.3f", mc.player.getX()));
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 1.5, Y, 0.5, -90.0f, 10.0f));
            }
            case 115 -> {
                mc.options.keyUp.setDown(true);
                mc.options.keyJump.setDown(true);
            }
            case 121 -> shot(mc, "saltando");
            case 140 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyJump.setDown(false);
                ComfysBehaviours.LOGGER.info("[DevBehavioursTest] salto con espacio: x={} (más de ~3,9 = la ha saltado)",
                        String.format("%.3f", mc.player.getX()));
            }
            default -> {
            }
        }
        // La vaca intenta ir fuera del corral un rato
        if (t > 20 && t < 300 && t % 10 == 0) {
            onServer(server, id, p -> {
                if (p.serverLevel().getEntity(cowId) instanceof Cow cow) {
                    cow.getNavigation().moveTo(14.5, Y, 8.5, 1.3);
                    if (t % 40 == 0) {
                        // Un empujón hacia la valla con saltito (como si saltara): no debe pasar
                        cow.setDeltaMovement(0.25, 0.45, 0.0);
                    }
                }
            });
        }
        if (t == 300) {
            onServer(server, id, p -> {
                if (p.serverLevel().getEntity(cowId) instanceof Cow cow) {
                    boolean inside = cow.getX() > 6.0 && cow.getX() < 11.0 && cow.getZ() > 6.0 && cow.getZ() < 11.0;
                    ComfysBehaviours.LOGGER.info("[DevBehavioursTest] vaca en x={} z={}: dentro del corral={}", String.format("%.2f", cow.getX()),
                            String.format("%.2f", cow.getZ()), inside);
                }
                p.teleportTo(p.serverLevel(), 8.5, Y + 4.0, 3.0, 0.0f, 45.0f);
            });
        }
        if (t == 320) {
            shot(mc, "corral");
        }
        if (t == 340 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysbehaviours-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysBehaviours.LOGGER.info("[DevBehavioursTest] {}", message.getString()));
    }
}
