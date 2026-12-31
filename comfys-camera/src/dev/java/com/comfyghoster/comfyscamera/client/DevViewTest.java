package com.comfyghoster.comfyscamera.client;

import java.io.File;

import com.comfyghoster.comfyscamera.ComfysCamera;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfyscamera-vistas.txt): pulsa F5 y comprueba el orden de las vistas;
// en la cenital anda, rompe un bloque y se mete bajo un techo
public final class DevViewTest {
    private static final String WORLD = "comfyscamera-vistas";
    private static int t = -1;
    private static Vec3 from = Vec3.ZERO;
    private static BlockPos aimed;

    private DevViewTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (t < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscamera-vistas.txt").exists()) {
                t = 0;
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel(WORLD + System.currentTimeMillis() % 100000,
                        new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(12345L, false, false), registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                        new TitleScreen());
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        t++;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 5) {
            server(mc, level -> {
                level.setDayTime(6000L);
                for (int y = 0; y < 4; y++) {
                    level.setBlock(new BlockPos(4, -60 + y, 5), Blocks.OAK_LOG.defaultBlockState(), 3);
                }
                level.setBlock(new BlockPos(0, -60, 3), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
                level.getServer().getPlayerList().getPlayers().get(0).teleportTo(level, 0.5, -60.0, 0.5, 0.0f, 10.0f);
            });
        }
        // Dos vueltas completas de F5: 5 pulsaciones cada 25 ticks (la última deja la de detrás)
        if (t >= 30 && t <= 130 && (t - 30) % 25 == 0) {
            KeyMapping.click(mc.options.keyTogglePerspective.getKey());
        }
        // La transición: varias fotos por cambio, y la cámara en cada una
        if (t >= 30 && t < 165 && (t - 30) % 25 < 9) {
            log(mc, "paso " + t);
            shot(mc, "paso-" + String.format("%03d", t));
        }
        if (t >= 32 && t <= 36) {
            log(mc, "giro inicial");
        }
        if (t >= 50 && t <= 150 && (t - 50) % 25 == 0) {
            int n = (t - 50) / 25 + 1;
            log(mc, "F5 x" + n);
            shot(mc, "f5-" + n);
        }
        if (t >= 56 && t <= 68 && t % 3 == 2) {
            shot(mc, "subida-" + t);
        }
        switch (t) {
            // (la quinta pulsación deja la cenital) un poco más lejos con el ratón: la mira cae en el bloque de oro
            case 155 -> mc.player.turn(0.0, -50.0);
            case 175 -> {
                log(mc, "cenital");
                aimed = mc.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : null;
                ComfysCamera.LOGGER.info("[DevViewTest] apunta a {} {}", aimed, aimed == null ? "" : mc.level.getBlockState(aimed));
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case 177 -> log(mc, "atacando");
            case 185 -> ComfysCamera.LOGGER.info("[DevViewTest] tras romper: {}", aimed == null ? "-" : mc.level.getBlockState(aimed));
            // Gira la cámara a la derecha (90 grados) con el ratón y anda con W: tiene que ir hacia arriba de la pantalla
            case 195 -> {
                mc.player.turn(600.0, 0.0);
                from = mc.player.position();
                mc.options.keyUp.setDown(true);
            }
            case 215 -> {
                mc.options.keyUp.setDown(false);
                Vec3 d = mc.player.position().subtract(from);
                ComfysCamera.LOGGER.info("[DevViewTest] W: camara mira a {} y anduvo x={} z={}", f(ShoulderCamera.yaw()), f(d.x), f(d.z));
                shot(mc, "andar");
            }
            // Los topes del ratón
            case 220 -> mc.player.turn(0.0, -2000.0);
            case 230 -> {
                log(mc, "raton arriba");
                shot(mc, "lejos");
                mc.player.turn(0.0, 4000.0);
            }
            case 240 -> {
                log(mc, "raton abajo");
                shot(mc, "pies");
                mc.player.turn(0.0, -150.0);
                BlockPos p = mc.player.blockPosition();
                server(mc, level -> {
                    for (int x = -5; x <= 5; x++) {
                        for (int z = -5; z <= 5; z++) {
                            level.setBlock(p.offset(x, 5, z), Blocks.OAK_PLANKS.defaultBlockState(), 3);
                        }
                    }
                });
            }
            case 260 -> {
                log(mc, "bajo techo");
                shot(mc, "techo");
                KeyMapping.click(mc.options.keyTogglePerspective.getKey());
                mc.player.setXRot(90.0f);
            }
            case 275 -> {
                log(mc, "frontal mirando a los pies");
                shot(mc, "frontal-pies");
            }
            // Apagar la cenital en los ajustes estando en ella: pasa a la de detrás, y F5 se la salta
            case 280, 285, 290 -> KeyMapping.click(mc.options.keyTogglePerspective.getKey());
            case 306 -> {
                log(mc, "cenital antes de apagarla");
                com.comfyghoster.comfyscamera.Config.TOP_VIEW.set(false);
            }
            case 310 -> {
                log(mc, "cenital apagada");
                KeyMapping.click(mc.options.keyTogglePerspective.getKey());
            }
            case 314 -> {
                log(mc, "F5 con la cenital apagada");
                com.comfyghoster.comfyscamera.Config.TOP_VIEW.set(true);
                mc.stop();
            }
            default -> {
            }
        }
    }

    private static String f(double v) {
        return String.format("%.2f", v);
    }

    private static void log(Minecraft mc, String what) {
        var c = mc.gameRenderer.getMainCamera();
        Vec3 d = c.getPosition().subtract(mc.player.getEyePosition());
        ComfysCamera.LOGGER.info("[DevViewTest] {}: vista={} tipo={} camara-ojos=({}, {}, {}) yaw={} pitch={} jugador yaw={} pitch={} visible={}", what,
                ShoulderCamera.view(), mc.options.getCameraType(), f(d.x), f(d.y), f(d.z), f(c.getYRot()), f(c.getXRot()), f(mc.player.getYRot()),
                f(mc.player.getXRot()), f(ShoulderCamera.alpha()));
    }

    private static void server(Minecraft mc, java.util.function.Consumer<ServerLevel> action) {
        var server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> action.accept(server.overworld()));
        }
    }

    private static void shot(Minecraft mc, String name) {
        File file = new File(mc.gameDirectory, "screenshots/comfyscamera-vistas-" + name + ".png");
        if (file.exists()) {
            file.delete();
        }
        Screenshot.grab(mc.gameDirectory, file.getName(), mc.getMainRenderTarget(), message -> {
        });
    }
}
