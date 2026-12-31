package com.comfyghoster.comfyscinematics;

import java.io.File;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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

// Herramienta de desarrollo (run/comfyscinematics-prueba.txt): entra a un mundo, abre a propósito una ventana "ajena" nada más
// entrar (como hace Fantasy Mounts) y fotografía la carga, la cinemática y el momento en que la ventana ajena por fin aparece.
// Registro en logs/latest.log ("[DevCinematicTest]")
public final class DevCinematicTest {
    private static int ticks = -1;
    // Modo caída (run/comfyscinematics-caida.txt): mundo nuevo, sin ventana ajena; fotografía la caída, el aterrizaje y la llegada a la cabeza
    private static boolean fallMode;
    private static boolean seenFall;
    private static int fallTicks;
    private static int after;
    private static final int[] SHOTS = { 192, 200, 212, 224, 236, 250, 262, 274, 286, 300, 330, 360 };

    private DevCinematicTest() {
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
            // (la prueba del teletransporte tiene su propia clase y su propio mundo: si está activa, esta no hace nada)
            if (DevTeleportTest.active(mc)) {
                return;
            }
            boolean fall = new File(mc.gameDirectory, "comfyscinematics-caida.txt").exists();
            if (mc.screen instanceof TitleScreen && (fall || new File(mc.gameDirectory, "comfyscinematics-prueba.txt").exists())) {
                ticks = 0;
                fallMode = fall;
                String name = fall ? "comfyscinematics-caida" : "comfyscinematics-prueba";
                if (mc.getLevelSource().levelExists(name)) {
                    mc.createWorldOpenFlows().openWorld(name, () -> mc.setScreen(new TitleScreen()));
                } else {
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                            WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(7L, false, false),
                            registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                                    .createWorldDimensions(),
                            new TitleScreen());
                }
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (fallMode) {
            fallTest(mc, t);
            return;
        }
        if (t == 2) {
            // La ventana ajena: tiene que quedar guardada hasta que acabe la cinemática
            mc.setScreen(new AlertScreen(() -> mc.setScreen(null), Component.literal("VENTANA AJENA (Fantasy Mounts)"),
                    Component.literal("Esta ventana no debe verse hasta que acabe la cinemática")));
        }
        for (int shot : SHOTS) {
            if (t == shot) {
                ComfysCinematics.LOGGER.info("[DevCinematicTest] t={} estado={} pantalla={}", t, CinematicDirector.state(),
                        mc.screen == null ? "ninguna" : mc.screen.getClass().getSimpleName());
                ComfysCinematics.LOGGER.info("[DevCinematicTest]   vida={} muerto={} gui={}", mc.player.getHealth(), mc.player.isDeadOrDying(), mc.options.hideGui);
                var cam = mc.gameRenderer.getMainCamera();
                ComfysCinematics.LOGGER.info("[DevCinematicTest]   camara={} yaw={} pitch={} jugador={} yaw={} entidadCamara={} tiempo={}", cam.getPosition(), cam.getYRot(), cam.getXRot(), mc.player.position(), mc.player.getYRot(), mc.getCameraEntity() == mc.player ? "jugador" : "otra", CinematicDirector.time(0.0f));
                Screenshot.grab(mc.gameDirectory, "comfyscinematics-" + t + ".png", mc.getMainRenderTarget(), m -> {
                });
            }
        }
        if (t == 185) {
            mc.setScreen(null);
        }
        if (t == 190 && mc.getSingleplayerServer() != null) {
            var server = mc.getSingleplayerServer();
            server.execute(() -> server.getPlayerList().getPlayers().get(0).kill());
        }
        if (t == 400 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    private static void fallTest(Minecraft mc, int t) {
        CinematicDirector.State state = CinematicDirector.state();
        boolean falling = state == CinematicDirector.State.FALLING || state == CinematicDirector.State.LANDED
                || state == CinematicDirector.State.GETUP || state == CinematicDirector.State.RUSH;
        if (falling) {
            seenFall = true;
            fallTicks++;
            if (fallTicks % 20 == 0) {
                var cam = mc.gameRenderer.getMainCamera();
                ComfysCinematics.LOGGER.info("[DevCinematicTest] caida t={} estado={} jugadorY={} camaraY={} suelo={}", fallTicks, state,
                        mc.player.getY(), cam.getPosition().y, mc.player.onGround());
                Screenshot.grab(mc.gameDirectory, "comfyscinematics-caida-" + fallTicks + ".png", mc.getMainRenderTarget(), m -> {
                });
            }
        } else if (seenFall) {
            after++;
            if (after == 30) {
                ComfysCinematics.LOGGER.info("[DevCinematicTest] caida terminada: camara jugador={} vida={}", mc.getCameraEntity() == mc.player,
                        mc.player.getHealth());
                Screenshot.grab(mc.gameDirectory, "comfyscinematics-caida-final.png", mc.getMainRenderTarget(), m -> {
                });
            }
            if (after > 45 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
        if (t > 3000 && !seenFall && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            ComfysCinematics.LOGGER.info("[DevCinematicTest] la cinematica de caida nunca empezo");
            mc.stop();
        }
    }
}