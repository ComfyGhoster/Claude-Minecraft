package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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

// PRUEBA (run/comfysmovements-desliza.txt): el deslizamiento con su frenado final, con W pulsada, de perfil y en primera persona. Velocidad
// tick a tick en el registro y capturas comfysmovements-desliza-*.png
public final class DevSlideTest {
    private static final String WORLD = "comfysmovements-desliza";
    private static int ticks = -1;

    private DevSlideTest() {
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
            File marker = new File(mc.gameDirectory, "comfysmovements-desliza.txt");
            if (mc.screen instanceof TitleScreen && marker.exists()) {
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
        if (t == 5) {
            onServer(mc.getSingleplayerServer(), player.getUUID(), p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
            });
            mc.options.hideGui = true;
        }
        int round = t / 100;
        int s = t % 100;
        // (sin humo ni partículas: lo tapan todo)
        mc.particleEngine.setLevel(mc.level);
        if (round == 0 || t > 265) {
            if (t > 265) {
                mc.stop();
            }
            return;
        }
        // 1 = de perfil con W; 2 = primera persona con W; 3 = se salta durante el frenado
        if (s == 0) {
            mc.options.setCameraType(round == 2 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            player.setYRot(round == 2 ? 0.0f : 0.0f);
            player.setXRot(10.0f);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        }
        if (s == 25) {
            SlideMove.trySlide(player, true);
        }
        if (s >= 24 && s < 60) {
            ComfysMovements.LOGGER.info("[DevSlideTest] r{} s={} v={} desliza={} anima={} pose={}", round, s,
                    String.format("%.3f", Math.hypot(player.getX() - player.xo, player.getZ() - player.zo)), SlideMove.isSliding(),
                    MoveAnimator.current(player), player.getPose() + " " + DevFloor.text(DevFloor.measure(player, 1.0f)));
            if (s % 2 == 0 || s > 40) {
                shot(mc, "desliza-" + round + "-" + s);
            }
        }
        if (round == 3) {
            mc.options.keyJump.setDown(s == 39);
        }
        if (s == 75) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        }
        if (round == 1) {
            // (la cámara de lado, sin tocar hacia dónde va el cuerpo)
            player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = -90.0f;
        }
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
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
        Screenshot.grab(mc.gameDirectory, "comfysmovements-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysMovements.LOGGER.info("[DevSlideTest] {}", message.getString()));
    }
}
