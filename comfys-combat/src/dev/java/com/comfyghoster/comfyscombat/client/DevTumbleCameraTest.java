package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Tumble;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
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
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-tumbocam.txt): derribado de espaldas y de bruces, en primera y en tercera persona. Capturas tumbocam-<vista>-<caída>-<fase>-<tick>.png
// y, en el registro, la altura y la inclinación de la cámara ([DevTumbleCameraTest])
public final class DevTumbleCameraTest {
    private static final int EACH = 85;
    private static int ticks = -1;
    private static Tumble.Phase last = Tumble.Phase.NONE;
    private static int since;

    private DevTumbleCameraTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-tumbocam.txt").exists()) {
                ticks = 0;
                String world = "comfyscombat-tumbocam";
                for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
                    world = "comfyscombat-tumbocam-" + n;
                }
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel(world, new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                        WorldDataConfiguration.DEFAULT), new WorldOptions(5L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
            }
            return;
        }
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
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
        if (run >= 4) {
            mc.stop();
            return;
        }
        boolean eyes = run < 2;
        boolean front = run % 2 == 1;
        String name = (eyes ? "ojos" : "fuera") + (front ? "-bruces" : "-espaldas");
        if (in == 0) {
            mc.options.setCameraType(eyes ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            player.setYRot(0.0f);
            player.setXRot(5.0f);
            last = Tumble.Phase.NONE;
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.setHealth(p.getMaxHealth());
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 5.0f);
            });
        } else if (in == 12) {
            // (el golpe viene de delante: cae de espaldas; de detrás: de bruces)
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                Tumble.devLaunch(p, p.position().add(0.0, 1.0, front ? -2.0 : 2.0), 8.0f);
            });
        }
        Tumble.Phase phase = Tumble.phaseOf(player);
        if (phase != last) {
            last = phase;
            since = 0;
        } else {
            since++;
        }
        boolean after = phase == Tumble.Phase.NONE && in > 20 && since <= 8;
        if ((phase != Tumble.Phase.NONE || after) && since % 4 == 0) {
            var cam = mc.gameRenderer.getMainCamera();
            ComfysCombat.LOGGER.info("[DevTumbleCameraTest] {} {} +{}: cámara a {} del suelo, inclinación {} | {}", name, phase, since,
                    String.format("%.2f", cam.getPosition().y + 60.0), (int) cam.getXRot(), TumbleCamera.debug());
            Screenshot.grab(mc.gameDirectory, "tumbocam-" + run + "-" + name + "-" + String.format("%02d", in) + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
    }
}
