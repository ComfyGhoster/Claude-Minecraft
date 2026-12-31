package com.comfyghoster.comfyszoom.client;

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
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfyszoom-test.txt): abre un mundo plano con una torre lejos y
// saca capturas: sin zoom, x2 y x6 en primera persona, y en tercera persona a mitad de la entrada en la cabeza y al final
public final class DevZoomTest {
    private static final String WORLD = "comfyszoom-test";
    private static int ticks = -1;

    private DevZoomTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyszoom-test.txt").exists()) {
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
                    p.setGameMode(GameType.CREATIVE);
                    level.setDayTime(6000L);
                    // Una torre de oro y diamante a 40 bloques, para ver el zoom
                    for (int up = 0; up < 8; up++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            level.setBlock(new BlockPos(dx, -60 + up, 40), (up + dx) % 2 == 0 ? Blocks.GOLD_BLOCK.defaultBlockState()
                                    : Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
                        }
                    }
                    p.teleportTo(level, 0.5, -60.0, 0.5, 0.0f, -5.0f);
                });
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 30 -> shot(mc, "normal");
            case 32 -> {
                Zoom.forcedLevel = 2.0f;
                Zoom.forced = true;
            }
            case 60 -> shot(mc, "x2");
            case 62 -> Zoom.forcedLevel = 6.0f;
            case 90 -> shot(mc, "x6");
            case 92 -> Zoom.forced = false;
            case 110 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 130 -> shot(mc, "tercera");
            case 132 -> {
                Zoom.forcedLevel = 3.0f;
                Zoom.forced = true;
            }
            case 134 -> shot(mc, "tercera-entrando");
            case 160 -> shot(mc, "tercera-dentro");
            case 162 -> Zoom.forced = false;
            case 185 -> shot(mc, "tercera-fuera");
            case 195 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Zoom.log("captura " + name + ": zoom x" + String.format("%.2f", Zoom.currentZoom()) + ", dentro de la cabeza "
                + String.format("%.2f", Zoom.enterHead()));
        Screenshot.grab(mc.gameDirectory, "comfyszoom-" + name + ".png", mc.getMainRenderTarget(), message -> Zoom.log(message.getString()));
    }
}
