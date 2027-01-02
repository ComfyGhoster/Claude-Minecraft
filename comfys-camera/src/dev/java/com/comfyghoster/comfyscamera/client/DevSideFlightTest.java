package com.comfyghoster.comfyscamera.client;

import java.io.File;

import com.comfyghoster.comfyscamera.ComfysCamera;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscamera-lado.txt): volando en creativo de lado, subiendo y de frente, a tres velocidades, a cuánto queda el personaje de la mira
// (hacia los lados y en vertical), y a cuánto quedaría con el retraso sin corregir. Capturas lado-*.png
public final class DevSideFlightTest {
    private static final int EACH = 60;
    private static int ticks = -1;
    private static boolean measuring;

    private DevSideFlightTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> frame());
        }
    }

    private static double side;
    private static double raw;
    private static double up;

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (!measuring || mc.player == null) {
            return;
        }
        var camera = mc.gameRenderer.getMainCamera();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        var to = mc.player.getEyePosition(partial).subtract(camera.getPosition());
        var left = new net.minecraft.world.phys.Vec3(camera.getLeftVector());
        side = Math.max(side, Math.abs(to.dot(left)));
        up = Math.max(up, Math.abs(to.dot(new net.minecraft.world.phys.Vec3(camera.getUpVector()))));
        raw = Math.max(raw, Math.abs(ShoulderCamera.devLag().dot(left)));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.level == null && mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscamera-lado.txt").exists()) {
                ticks = 0;
                String world = "comfyscamera-lado";
                for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
                    world = "comfyscamera-lado-" + n;
                }
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel(world, new LevelSettings(world, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                        WorldDataConfiguration.DEFAULT), new WorldOptions(5L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
            }
            return;
        }
        var server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks - 40;
        mc.options.pauseOnLostFocus = false;
        if (ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t < 0) {
            return;
        }
        int run = t / EACH;
        int in = t % EACH;
        if (run >= 9) {
            mc.options.keyLeft.setDown(false);
            mc.stop();
            return;
        }
        String[] ways = { "de lado", "subiendo", "de frente" };
        int way = run % 3;
        float speed = new float[] { 0.05f, 0.11f, 0.3f }[run / 3];
        if (in == 0) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            com.comfyghoster.comfyscamera.Config.DISTANCE.set(1.56);
            com.comfyghoster.comfyscamera.Config.SIDE.set(0.67);
            com.comfyghoster.comfyscamera.Config.HEIGHT.set(0.24);
            com.comfyghoster.comfyscamera.Config.FADE_DISTANCE.set(1.3);
            mc.player.setPos(0.5, -20.0, 0.5);
            mc.player.getAbilities().flying = true;
            mc.player.onUpdateAbilities();
        }
        mc.player.getAbilities().setFlyingSpeed(speed);
        ShoulderCamera.setView(0.0f, 5.0f);
        mc.options.keyLeft.setDown(way == 0);
        mc.options.keyJump.setDown(way == 1 && in > 3);
        mc.options.keyUp.setDown(way == 2);
        if (in == 30) {
            side = raw = up = 0.0;
            measuring = true;
        } else if (in == 45 && run >= 3) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "lado-" + run + ".png", mc.getMainRenderTarget(), m -> {
            });
        } else if (in == EACH - 1) {
            measuring = false;
            ComfysCamera.LOGGER.info("[DevSideFlightTest] {} a {}: a un lado de la mira {} (antes se quedaba atrás {}), en vertical {}", ways[way], speed,
                    String.format("%.2f", side), String.format("%.2f", raw), String.format("%.2f", up));
        }
    }
}
