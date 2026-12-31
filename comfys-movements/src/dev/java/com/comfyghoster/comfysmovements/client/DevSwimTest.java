package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfysmovements-swim-test.txt. En el jar del modpack no hace nada. Prueba el nado: construye una piscina de cristal, se mete
// en ella y hace capturas de perfil del nado normal, el nado rápido (midiendo la velocidad con y sin el multiplicador), el dash y el
// salto de delfín. Las capturas quedan en run/screenshots/ y las medidas en el registro (log)
public final class DevSwimTest {
    private static final String WORLD = "comfysmovements-test";
    private static int ticks = -1;
    // De perfil: el cuerpo mira 90° a la izquierda de la cámara
    private static boolean sideView;
    private static int baseY;
    private static double lastX;
    private static double lastY;
    private static double lastZ;

    private DevSwimTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysmovements-swim-test.txt").exists()) {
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
        MinecraftServer server = mc.getSingleplayerServer();
        java.util.UUID id = player.getUUID();
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        // Velocidad de este tick (bloques por tick) para el registro
        double speed = Math.sqrt(Math.pow(player.getX() - lastX, 2) + Math.pow(player.getY() - lastY, 2) + Math.pow(player.getZ() - lastZ, 2));
        lastX = player.getX();
        lastY = player.getY();
        lastZ = player.getZ();
        if (t >= 40 && t % 4 == 0 && t < 200) {
            ComfysMovements.LOGGER.info("[DevSwimTest] t={} vel={} nadando={} pose={} agua={} y={} mult={}", t, String.format("%.3f", speed),
                    player.isSwimming(), player.getPose(), player.isInWater(), String.format("%.2f", player.getY()),
                    Config.SWIM_FAST_MULTIPLIER.get());
        }
        switch (t) {
            case 5 -> {
                // La superficie del mundo plano: los pies a y = -60 (si el mundo guardado dejó al jugador en otro sitio, no importa)
                baseY = -60;
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p == null) {
                            return;
                        }
                        p.setGameMode(GameType.SURVIVAL);
                        p.serverLevel().setDayTime(6000L);
                        int base = baseY;
                        // Piscina de 9x9 con cristal alrededor, 7 de agua de hondo
                        for (int x = -13; x <= 13; x++) {
                            for (int z = -13; z <= 13; z++) {
                                for (int y = base - 3; y <= base + 6; y++) {
                                    boolean wall = Math.abs(x) == 13 || Math.abs(z) == 13;
                                    p.serverLevel().setBlock(new BlockPos(x, y, z),
                                            wall ? Blocks.GLASS.defaultBlockState() : y <= base + 3 ? Blocks.WATER.defaultBlockState()
                                                    : Blocks.AIR.defaultBlockState(), 18);
                                }
                            }
                        }
                        p.teleportTo(p.serverLevel(), 0.5, base + 1, -7.5, 0.0f, 10.0f);
                    });
                }
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = false;
            }
            case 20 -> {
                player.setYRot(0.0f);
                player.setXRot(5.0f);
                sideView = true;
            }
            case 24, 28 -> shot(mc, "quieto-" + t);
            // Nado normal (andando hacia delante en el agua)
            case 30 -> mc.options.keyUp.setDown(true);
            case 36, 38, 40, 42, 44, 46 -> shot(mc, "lento-" + t);
            // Nado rápido SIN multiplicador (el de Minecraft), pulsando una vez correr
            case 48 -> {
                Config.SWIM_FAST_MULTIPLIER.set(1.0);
                mc.options.keySprint.setDown(true);
            }
            case 49 -> mc.options.keySprint.setDown(false);
            case 56, 58, 60, 62, 64, 66, 68, 70 -> shot(mc, "rapido-" + t);
            // ... y CON el multiplicador por defecto
            case 74 -> Config.SWIM_FAST_MULTIPLIER.set(1.6);
            case 100 -> {
                mc.options.keyUp.setDown(false);
            }
            // Dash con Espacio mirando un poco hacia abajo, de perfil
            case 106 -> {
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 107 -> mc.options.keySprint.setDown(false);
            case 116 -> {
                mc.options.keyJump.setDown(true);
                ComfysMovements.LOGGER.info("[DevSwimTest] dash pulsado: cooldown listo={}", SwimController.cooldown().isReady(MovementController.now()));
            }
            case 117 -> mc.options.keyJump.setDown(false);
            case 118, 119, 120, 121, 122, 124, 126, 128 -> shot(mc, "dash-" + t);
            // Salto de delfín: mirando hacia arriba cerca de la superficie
            case 140 -> {
                mc.options.keyUp.setDown(false);
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p != null) {
                            p.teleportTo(p.serverLevel(), 0.5, baseY + 1.2, -6.0, 0.0f, -50.0f);
                        }
                    });
                }
            }
            case 146 -> {
                player.setXRot(-50.0f);
                player.setDeltaMovement(Vec3.ZERO);
            }
            case 156 -> {
                mc.options.keyJump.setDown(true);
                ComfysMovements.LOGGER.info("[DevSwimTest] salto de delfín: cooldown listo={}", SwimController.cooldown().isReady(MovementController.now()));
            }
            case 157 -> mc.options.keyJump.setDown(false);
            case 158, 160, 162, 164, 166, 168, 170, 172, 174, 176, 178, 180, 182 -> shot(mc, "delfin-" + t);
            case 190 -> ComfysMovements.LOGGER.info("[DevSwimTest] tras el salto: cooldown listo={}", SwimController.cooldown().isReady(MovementController.now()));
            case 205 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysmovements-swim-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysMovements.LOGGER.info("[DevSwimTest] {}", message.getString()));
    }
}
