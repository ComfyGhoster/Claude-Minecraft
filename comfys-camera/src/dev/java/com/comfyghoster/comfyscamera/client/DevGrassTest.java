package com.comfyghoster.comfyscamera.client;

import java.io.File;

import com.comfyghoster.comfyscamera.ComfysCamera;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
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
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscamera-hierba.txt): quieto entre hierba (y luego ante un bloque suelto), mirando a distintas alturas sin mover el ratón. Con la cámara
// ya asentada no puede moverse: se cuenta cuánto se mueve y cuántas veces cambia de sentido, como antes del arreglo y con él
public final class DevGrassTest {
    private static final int EACH = 150;
    private static final int PITCHES = 1;
    private static int ticks = -1;
    private static boolean measuring;
    private static double last = Double.NaN;
    private static double lastStep;
    private static double moved;
    private static int turns;

    private DevGrassTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> frame());
        }
    }

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (!measuring || mc.player == null) {
            return;
        }
        double now = mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition());
        if (!Double.isNaN(last)) {
            double step = now - last;
            if (Math.abs(step) > 0.0015) {
                moved += Math.abs(step);
                if (step * lastStep < 0.0) {
                    turns++;
                }
                lastStep = step;
            }
        }
        last = now;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.level == null && mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscamera-hierba.txt").exists()) {
                ticks = 0;
                String world = "comfyscamera-hierba";
                for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
                    world = "comfyscamera-hierba-" + n;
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
        boolean block = run / PITCHES % 2 == 1;
        boolean old = run < PITCHES * 2;
        if (run >= PITCHES * 4) {
            mc.stop();
            return;
        }
        // (despacio: de 8 a 62 grados)
        float pitch = 8.0f + Math.max(0, in - 25) * 54.0f / (EACH - 26);
        if (in == 0) {
            Framing.devOld(old);
            // (los ajustes de quien lo encontró)
            com.comfyghoster.comfyscamera.Config.DISTANCE.set(1.56);
            com.comfyghoster.comfyscamera.Config.SIDE.set(0.67);
            com.comfyghoster.comfyscamera.Config.HEIGHT.set(0.24);
            com.comfyghoster.comfyscamera.Config.FADE_DISTANCE.set(1.3);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if (run % PITCHES == 0) {
                server.execute(() -> {
                    var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                    p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
                    for (int x = -3; x <= 3; x++) {
                        for (int z = -3; z <= 4; z++) {
                            boolean feet = x == 0 && z == 0;
                            p.serverLevel().setBlock(new BlockPos(x, -60, z), feet || block && !(x == 0 && z == 2) ? Blocks.AIR.defaultBlockState()
                                    : block ? Blocks.OAK_FENCE.defaultBlockState() : Blocks.SHORT_GRASS.defaultBlockState(), 2);
                        }
                    }
                });
            }
        }
        mc.player.setYRot(0.0f);
        mc.player.setXRot(pitch);
        ShoulderCamera.setView(0.0f, pitch);
        if (in == 25) {
            last = Double.NaN;
            lastStep = moved = 0.0;
            turns = 0;
            measuring = true;
        } else if (in == EACH - 1) {
            measuring = false;
            ComfysCamera.LOGGER.info("[DevGrassTest] {} {} ({}): se mueve {} bloques, cambia de sentido {} veces", old ? "ANTES" : "ahora", block ? "valla" : "hierba",
                    ShoulderCamera.view(), String.format("%.2f", moved), turns);
        }
    }
}
