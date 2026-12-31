package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO al lanzar el juego desde el proyecto (runClient) y si existe run/comfysmovements-dash.txt. En un
// mundo plano, a cámara lenta (10 ticks por segundo) y con la cámara detrás, hace un dash de lado, otro hacia delante y otro de lado
// visto de frente, con capturas tick a tick del viento y los fantasmas (run/screenshots/comfysmovements-dash-*.png). Luego cierra
public final class DevDashTest {
    private static final String WORLD = "comfysmovements-dash";
    private static int ticks = -1;

    private DevDashTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysmovements-dash.txt").exists()) {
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
        MinecraftServer server = mc.getSingleplayerServer();
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        switch (t) {
            case 2 -> {
                if (server != null) {
                    server.execute(() -> {
                        server.tickRateManager().setTickRate(10.0f);
                        server.overworld().setDayTime(6000L);
                    });
                }
            }
            case 5 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
                player.setYRot(0.0f);
                player.setXRot(18.0f);
            }
            // 1) Dash de lado (a la derecha), visto desde detrás
            case 29 -> mc.options.keyRight.setDown(true);
            case 30 -> dash(player);
            case 31 -> mc.options.keyRight.setDown(false);
            case 32, 33, 34, 35, 36, 38, 40 -> shot(mc, "lado-" + (t - 30));
            // 2) Dash hacia delante (se aleja de la cámara)
            case 69 -> mc.options.keyUp.setDown(true);
            case 70 -> dash(player);
            case 71 -> mc.options.keyUp.setDown(false);
            case 72, 73, 74, 75, 76, 78, 80 -> shot(mc, "delante-" + (t - 70));
            // 3) Dash de lado visto de frente
            case 100 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                player.setXRot(10.0f);
            }
            case 109 -> mc.options.keyLeft.setDown(true);
            case 110 -> dash(player);
            case 111 -> mc.options.keyLeft.setDown(false);
            case 112, 113, 114, 115, 117 -> shot(mc, "frente-" + (t - 110));
            case 130 -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // El dash de verdad (como al pulsar Q), con las teclas de movimiento que estén pulsadas
    private static void dash(LocalPlayer player) {
        DashMove.tryDash(player);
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
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(4321L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysmovements-dash-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysMovements.LOGGER.info("[DevDashTest] {}", message.getString()));
    }
}
