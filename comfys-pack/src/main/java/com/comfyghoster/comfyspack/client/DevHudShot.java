package com.comfyghoster.comfyspack.client;

import java.io.File;

import com.comfyghoster.comfyspack.ComfysPack;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfyspack-preview.txt. En el jar del modpack no hace nada. Abre un mundo plano de pruebas en supervivencia, saca capturas del
// HUD (el retrato con las barras) en reposo, mirando a los lados y dando un golpe, y cierra el juego. Sirve también para comprobar
// que los Mixins se cargan (si fallan, el juego ni arranca)
public final class DevHudShot {
    private static final String WORLD = "comfyspack-test";
    private static int ticks = -1;

    private DevHudShot() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyspack-preview.txt").exists()) {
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
        java.util.UUID id = mc.player.getUUID();
        if (t == 5 && server != null) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    player.setGameMode(GameType.SURVIVAL);
                    player.serverLevel().setDayTime(6000L);
                    player.teleportTo(player.serverLevel(), -40.5, -60.0, -40.5, 180.0f, 0.0f);
                }
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        // El HUD en reposo, luego mirando a un lado y luego al otro (la cabeza debe girar, el cuerpo no), y dando un golpe
        if (t == 50) {
            shot(mc, "reposo");
        } else if (t == 60) {
            mc.player.setYRot(mc.player.getYRot() + 60.0f);
        } else if (t == 75) {
            shot(mc, "mira-izquierda");
        } else if (t == 80) {
            mc.player.setYRot(mc.player.getYRot() - 120.0f);
        } else if (t == 95) {
            shot(mc, "mira-derecha");
        } else if (t == 100) {
            mc.player.setYRot(mc.player.getYRot() + 60.0f);
            mc.player.swing(InteractionHand.MAIN_HAND);
        } else if (t == 102) {
            shot(mc, "golpe");
        } else if (t > 110) {
            mc.stop();
        }
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyspack-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysPack.LOGGER.info("[DevHudShot] {}", message.getString()));
    }
}
