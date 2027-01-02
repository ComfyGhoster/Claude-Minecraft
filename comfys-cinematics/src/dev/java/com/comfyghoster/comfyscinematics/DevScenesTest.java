package com.comfyghoster.comfyscinematics;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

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

// PRUEBA (run/comfyscinematics-escenas.txt con "primera" o "tercera"; y "caida" para empezar cayendo del cielo): entra a un mundo, muere, reaparece y se
// teletransporta lejos, jugando en esa vista. Una captura de cada escena cada 8 ticks: escena-<vista>-<escena>-<tick>.png. Al acabar cada una, apunta si la cámara
// ha quedado donde toca (sin salto)
public final class DevScenesTest {
    private static int ticks = -1;
    private static int idle;
    private static int step;
    private static String view = "";
    private static String last = "";
    private static int lastShot = -100;

    private DevScenesTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File marker = new File(mc.gameDirectory, "comfyscinematics-escenas.txt");
            if (mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && marker.exists()) {
                ticks = 0;
                String text = "";
                try {
                    text = Files.readString(marker.toPath());
                } catch (IOException e) {
                    ComfysCinematics.LOGGER.warn("[DevScenesTest]", e);
                }
                view = text.contains("tercera") ? "tercera" : "primera";
                boolean fall = text.contains("caida");
                step = fall ? 9 : 0;
                Config.FIRST_FALL.set(fall);
                // (pocos chunks y sin esperas: que la prueba no tarde)
                mc.options.renderDistance().set(3);
                Config.MIN_LOADING_TICKS.set(10);
                mc.options.setCameraType(view.equals("tercera") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
                String world = "comfyscinematics-escenas";
                for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
                    world = "comfyscinematics-escenas-" + n;
                }
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel(world, new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                        WorldDataConfiguration.DEFAULT), new WorldOptions(7L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
            }
            return;
        }
        var server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) {
            return;
        }
        ticks++;
        // (con Comfy's Tales: el creador de personaje se acepta tal cual)
        if (ticks % 20 == 0 && mc.screen != null && mc.screen.getClass().getSimpleName().equals("CharacterScreen")) {
            try {
                var confirm = mc.screen.getClass().getDeclaredMethod("devConfirm");
                confirm.setAccessible(true);
                confirm.invoke(mc.screen);
            } catch (ReflectiveOperationException e) {
                ComfysCinematics.LOGGER.warn("[DevScenesTest]", e);
            }
        }
        mc.options.pauseOnLostFocus = false;
        var state = CinematicDirector.state();
        if (CinematicDirector.blocking()) {
            idle = 0;
            Cinematic c = CinematicDirector.current();
            double t = CinematicDirector.time(0.0f);
            if (c == null || t < 0.0) {
                return;
            }
            String name = CinematicDirector.isFallState() ? "caida_" + state.name().toLowerCase(java.util.Locale.ROOT) : c.id();
            if (!name.equals(last)) {
                last = name;
                lastShot = -100;
            }
            if (t - lastShot >= (name.equals("caida_falling") ? 16 : 8)) {
                lastShot = (int) t;
                shot(mc, name + "-" + String.format("%03d", (int) t));
            }
            return;
        }
        idle++;
        if (idle == 1 && !last.isEmpty()) {
            var cam = mc.gameRenderer.getMainCamera();
            ComfysCinematics.LOGGER.info("[DevScenesTest] {} {} acabada: vista={} cámara a {} de los ojos, giro {} (jugador {})", view, last, mc.options.getCameraType(),
                    String.format("%.2f", cam.getPosition().distanceTo(mc.player.getEyePosition())), (int) cam.getYRot(), (int) mc.player.getYRot());
        }
        if (idle == 3 && !last.isEmpty()) {
            shot(mc, last + "-fin");
        }
        if (idle == 25) {
            step++;
            if (step == 1) {
                server.execute(() -> server.getPlayerList().getPlayers().get(0).kill());
            } else if (step == 2) {
                server.execute(() -> {
                    var p = server.getPlayerList().getPlayers().get(0);
                    p.teleportTo(p.serverLevel(), p.getX() + 300.0, p.getY(), p.getZ() + 40.0, p.getYRot(), p.getXRot());
                });
            } else {
                mc.stop();
            }
        }
        if (ticks > 1500) {
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "escena-" + view + "-" + name + ".png", mc.getMainRenderTarget(), m -> {
        });
    }
}
