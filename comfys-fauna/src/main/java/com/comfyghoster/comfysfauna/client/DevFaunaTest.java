package com.comfyghoster.comfysfauna.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysfauna.ComfysFauna;
import com.comfyghoster.comfysfauna.Standable;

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
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfysfauna-test.txt): un mundo plano en supervivencia, un
// cerdo quieto y el jugador cayendo encima desde 5 bloques. Capturas: el aplastamiento (justo al caer), de pie encima, y el cerdo andando
// con el jugador encima. En el log: la vida (no debe bajar), la altura de los pies respecto al lomo y cuánto se ha movido con el cerdo
@EventBusSubscriber(modid = ComfysFauna.MODID, value = Dist.CLIENT)
public final class DevFaunaTest {
    private static final String WORLD = "comfysfauna-test";
    private static int ticks = -1;
    private static int shotAt = -1;
    private static UUID pigId;
    private static double startX;

    private DevFaunaTest() {
    }

    // Lo llama ClientFauna al llegar el bote: la captura del aplastamiento, un par de fotogramas después
    static void bounced(float strength) {
        if (ticks >= 0) {
            ComfysFauna.LOGGER.info("[DevFaunaTest] bote recibido, fuerza {}", String.format("%.2f", strength));
            if (shotAt < 0) {
                shotAt = ticks + 1;
            }
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysfauna-test.txt").exists()) {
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
        if (t == shotAt) {
            shot(mc, "aplastado");
        }
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    p.setGameMode(GameType.SURVIVAL);
                    level.setDayTime(6000L);
                    for (int dx = -8; dx <= 12; dx++) {
                        for (int dz = -8; dz <= 8; dz++) {
                            for (int up = 0; up <= 6; up++) {
                                level.setBlock(new BlockPos(dx, -60 + up, dz), Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                    for (Entity e : level.getAllEntities()) {
                        if (e instanceof Pig) {
                            e.discard();
                        }
                    }
                    Pig pig = EntityType.PIG.create(level);
                    if (pig != null) {
                        pig.moveTo(0.5, -60.0, 0.5, 90.0f, 0.0f);
                        pig.setNoAi(true);
                        pig.finalizeSpawn(level, level.getCurrentDifficultyAt(pig.blockPosition()), MobSpawnType.COMMAND, null);
                        level.addFreshEntity(pig);
                        pigId = pig.getUUID();
                    }
                    p.setHealth(p.getMaxHealth());
                    p.teleportTo(level, 0.5, -54.5, 0.5, 0.0f, 35.0f);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 60 -> {
                Entity under = Standable.below(mc.player);
                ComfysFauna.LOGGER.info("[DevFaunaTest] de pie: en el suelo={}, debajo={}, pies={} lomo={}, vida={}", mc.player.onGround(),
                        under == null ? "nada" : under.getType().toShortString(), String.format("%.3f", mc.player.getY()),
                        under == null ? "-" : String.format("%.3f", under.getBoundingBox().maxY), mc.player.getHealth());
                shot(mc, "encima");
            }
            case 62 -> {
                startX = mc.player.getX();
                onServer(server, id, p -> {
                    if (p.serverLevel().getEntity(pigId) instanceof Pig pig) {
                        pig.setNoAi(false);
                    }
                });
            }
            default -> {
            }
        }
        // El cerdo anda hacia +X (con el jugador encima)
        if (t > 62 && t < 120 && t % 5 == 0) {
            onServer(server, id, p -> {
                if (p.serverLevel().getEntity(pigId) instanceof Pig pig) {
                    pig.getNavigation().moveTo(9.5, -60.0, 0.5, 1.0);
                }
            });
        }
        if (t == 105) {
            Entity under = Standable.below(mc.player);
            ComfysFauna.LOGGER.info("[DevFaunaTest] andando: el jugador se ha movido {} bloques en X; sigue encima={}; cerdo en x={}",
                    String.format("%.2f", mc.player.getX() - startX), under != null,
                    under == null ? "-" : String.format("%.2f", under.getX()));
            shot(mc, "andando");
        }
        if (t == 125 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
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
        Screenshot.grab(mc.gameDirectory, "comfysfauna-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysFauna.LOGGER.info("[DevFaunaTest] {}", message.getString()));
    }
}
