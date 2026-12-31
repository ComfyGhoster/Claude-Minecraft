package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.PlayerStates;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysmovements-lento.txt. En el jar del modpack no hace nada. Prueba,
// en un mundo plano en supervivencia, CAMINAR LENTO (Bloq Mayús) y que gatear se corte al correr o saltar. Mide la velocidad (bloques por
// segundo) andando normal, en modo lento, corriendo en modo lento, al dejar de correr y después de saltar; luego se tumba y prueba que
// se levanta al saltar, al pulsar la tecla de correr y con doble toque de "adelante". Lo escribe todo en el registro y cierra el juego
public final class DevSlowWalkTest {
    private static final String WORLD = "comfysmovements-lento";
    private static int ticks = -1;
    private static Vec3 from;

    private DevSlowWalkTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysmovements-lento.txt").exists()) {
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
        var up = mc.options.keyUp;
        var sprint = mc.options.keySprint;
        var jump = mc.options.keyJump;
        switch (t) {
            case 40 -> {
                SlowWalk.setSlow(false);
                up.setDown(true);
            }
            case 60 -> start(player);
            case 100 -> {
                speed(player, "andando normal");
                // Bloq Mayús (como si se pulsara de verdad)
                KeyMapping.click(SlowWalk.SLOW_WALK_KEY.getKey());
            }
            case 120 -> start(player);
            case 160 -> {
                speed(player, "modo lento (" + SlowWalk.isSlow() + ")");
                sprint.setDown(true);
            }
            case 175 -> start(player);
            case 205 -> {
                speed(player, "corriendo en modo lento (corre: " + player.isSprinting() + ")");
                sprint.setDown(false);
                // Deja de correr soltando "adelante" un momento
                up.setDown(false);
            }
            case 210 -> up.setDown(true);
            case 220 -> start(player);
            case 250 -> {
                speed(player, "al dejar de correr (corre: " + player.isSprinting() + ")");
                jump.setDown(true);
            }
            case 252 -> jump.setDown(false);
            case 275 -> start(player);
            case 305 -> {
                speed(player, "después de saltar (lento: " + SlowWalk.isSlow() + ")");
                up.setDown(false);
            }
            // Gatear y levantarse saltando
            case 310, 340, 370 -> MovementController.CRAWL_KEY.setDown(true);
            case 312, 342, 372 -> MovementController.CRAWL_KEY.setDown(false);
            case 320 -> {
                log("tumbado: " + PlayerStates.isCrawling(player));
                jump.setDown(true);
            }
            case 322 -> jump.setDown(false);
            case 330 -> log("tras saltar, ¿sigue tumbado? " + PlayerStates.isCrawling(player));
            // ... pulsando la tecla de correr
            case 350 -> {
                log("tumbado: " + PlayerStates.isCrawling(player));
                sprint.setDown(true);
            }
            case 352 -> sprint.setDown(false);
            case 360 -> log("tras pulsar correr, ¿sigue tumbado? " + PlayerStates.isCrawling(player));
            // ... con doble toque de "adelante" (y uno solo no le levanta)
            case 380 -> {
                log("tumbado: " + PlayerStates.isCrawling(player));
                up.setDown(true);
            }
            case 382 -> up.setDown(false);
            case 386 -> log("tras un toque, ¿sigue tumbado? " + PlayerStates.isCrawling(player));
            case 395 -> up.setDown(true);
            case 397 -> up.setDown(false);
            case 399 -> up.setDown(true);
            case 405 -> {
                up.setDown(false);
                log("tras doble toque, ¿sigue tumbado? " + PlayerStates.isCrawling(player));
            }
            case 420 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void start(LocalPlayer player) {
        from = player.position();
    }

    private static void speed(LocalPlayer player, String what) {
        Vec3 now = player.position();
        int span = switch (ticks) {
            case 205, 250, 305 -> 30;
            default -> 40;
        };
        double blocks = Math.hypot(now.x - from.x, now.z - from.z);
        log(String.format("%s: %.2f bloques/s", what, blocks / span * 20.0));
    }

    private static void log(String message) {
        ComfysMovements.LOGGER.info("[DevSlowWalkTest] {}", message);
    }

    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
