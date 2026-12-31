package com.comfyghoster.comfyscamera.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscamera.ComfysCamera;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfyscamera-test.txt): abre un mundo plano y saca capturas de la
// cámara al hombro (derecho, izquierdo, contra una pared) y comprueba que al atacar se rompe el bloque del centro de la pantalla
public final class DevCameraTest {
    private static final String WORLD = "comfyscamera-test";
    private static int ticks = -1;

    private DevCameraTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscamera-test.txt").exists()) {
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
        UUID id = mc.player.getUUID();
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    p.setGameMode(GameType.CREATIVE);
                    // (el mundo se reutiliza: con el tridente de la prueba anterior en la mano, en creativo no se rompen bloques)
                    p.getInventory().clearContent();
                    level.setDayTime(6000L);
                    // Un claro, una fila de bloques delante (oro en medio, piedra a los lados) y una pared lejos detrás
                    for (int dx = -6; dx <= 6; dx++) {
                        for (int dz = -6; dz <= 8; dz++) {
                            for (int up = 0; up <= 4; up++) {
                                level.setBlock(new BlockPos(dx, -60 + up, dz), Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                    for (int dx = -2; dx <= 2; dx++) {
                        level.setBlock(new BlockPos(dx, -59, 4), dx == 0 ? Blocks.GOLD_BLOCK.defaultBlockState()
                                : Blocks.STONE.defaultBlockState(), 2);
                    }
                    p.teleportTo(level, 0.5, -60.0, 0.5, 0.0f, 10.0f);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 25 -> ShoulderCamera.setView(0.0f, 10.0f);
            case 45 -> shot(mc, "hombro-derecho");
            case 47 -> ShoulderCamera.switchShoulder();
            case 65 -> shot(mc, "hombro-izquierdo");
            case 67 -> {
                ShoulderCamera.switchShoulder();
                // Contra una pared: muro de piedra justo detrás y a la derecha
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    for (int dx = -3; dx <= 3; dx++) {
                        for (int up = 0; up <= 3; up++) {
                            level.setBlock(new BlockPos(dx, -60 + up, -1), Blocks.STONE.defaultBlockState(), 2);
                        }
                    }
                });
            }
            case 90 -> {
                ComfysCamera.LOGGER.info("[DevCameraTest] pared: distancia de la camara a los ojos {}, visibilidad {}",
                        String.format("%.2f", mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition())),
                        String.format("%.2f", ShoulderCamera.alpha()));
                shot(mc, "pared");
            }
            case 92 -> onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                for (int dx = -3; dx <= 3; dx++) {
                    for (int up = 0; up <= 3; up++) {
                        level.setBlock(new BlockPos(dx, -60 + up, -1), Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            });
            case 110 -> {
                HitResult hit = mc.hitResult;
                ComfysCamera.LOGGER.info("[DevCameraTest] apuntando: {} en {}", hit == null ? "nada" : hit.getType(),
                        hit instanceof BlockHitResult block ? block.getBlockPos() + " (" + mc.level.getBlockState(block.getBlockPos()).getBlock() + ")"
                                : "-");
                shot(mc, "apuntar-antes");
            }
            case 112 -> {
                if (mc.hitResult instanceof BlockHitResult block) {
                    target = block.getBlockPos();
                }
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case 125 -> {
                ComfysCamera.LOGGER.info("[DevCameraTest] tras atacar: el bloque apuntado {} ahora es {}", target,
                        target == null ? "-" : mc.level.getBlockState(target).getBlock());
                shot(mc, "apuntar-despues");
            }
            // Un tirón de cámara hacia arriba (40 grados en un tick): la API de gestos debe verlo
            case 127 -> ShoulderCamera.setView(0.0f, 10.0f);
            case 129 -> ShoulderCamera.setView(0.0f, -30.0f);
            case 132 -> ComfysCamera.LOGGER.info("[DevCameraTest] gesto: peek={}, consume(UP)={}, consume(UP) otra vez={}",
                    CameraGestures.peek(), CameraGestures.consume("UP"), CameraGestures.consume("UP"));
            // Mirando hacia abajo: la cámara se centra y la mira debe caer en el bloque bajo los pies
            case 136 -> ShoulderCamera.setView(0.0f, 85.0f);
            case 160 -> {
                HitResult hit = mc.hitResult;
                ComfysCamera.LOGGER.info("[DevCameraTest] mirando abajo: pies en {}, apuntando a {}", mc.player.blockPosition().below(),
                        hit instanceof BlockHitResult block ? block.getBlockPos() : "nada");
                shot(mc, "mirar-abajo");
            }
            // ---- Encuadres según la situación
            case 165 -> {
                ShoulderCamera.setView(0.0f, 15.0f);
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    for (int dx = -3; dx <= 3; dx++) {
                        level.setBlock(new BlockPos(dx, -60, 0), Blocks.OAK_FENCE.defaultBlockState(), 3);
                    }
                    p.teleportTo(level, 0.5, -58.5, 0.5, 0.0f, 15.0f);
                });
            }
            case 200 -> {
                logFrame(mc, "valla");
                shot(mc, "valla");
            }
            case 202 -> onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                for (int dx = -3; dx <= 3; dx++) {
                    level.setBlock(new BlockPos(dx, -60, 0), Blocks.AIR.defaultBlockState(), 3);
                }
                for (int up = 0; up <= 6; up++) {
                    level.setBlock(new BlockPos(0, -60 + up, 3), Blocks.STONE.defaultBlockState(), 3);
                    level.setBlock(new BlockPos(0, -60 + up, 2), Blocks.LADDER.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
                }
                p.teleportTo(level, 0.5, -57.0, 2.5, 120.0f, 0.0f);
            });
            case 206 -> ShoulderCamera.setView(20.0f, -15.0f);
            case 214 -> {
                logFrame(mc, "escalera");
                ComfysCamera.LOGGER.info("[DevCameraTest] escalera: trepando={} cuerpo={} (pared al sur = 0)", mc.player.onClimbable(),
                        String.format("%.1f", net.minecraft.util.Mth.wrapDegrees(mc.player.yBodyRot)));
                shot(mc, "escalera");
            }
            case 216 -> onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                for (int up = 0; up <= 6; up++) {
                    level.setBlock(new BlockPos(0, -60 + up, 3), Blocks.AIR.defaultBlockState(), 3);
                    level.setBlock(new BlockPos(0, -60 + up, 2), Blocks.AIR.defaultBlockState(), 3);
                }
                p.teleportTo(level, 0.5, -60.0, 0.5, 0.0f, 0.0f);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FILLED_MAP));
            });
            case 220 -> ShoulderCamera.setView(0.0f, 45.0f);
            case 250 -> {
                logFrame(mc, "mapa");
                shot(mc, "mapa");
            }
            case 252 -> {
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int up = 0; up <= 3; up++) {
                            level.setBlock(new BlockPos(dx, -60 + up, 2), Blocks.STONE.defaultBlockState(), 3);
                        }
                    }
                    p.teleportTo(level, 0.5, -60.0, 0.6, 0.0f, 10.0f);
                });
                ShoulderCamera.setView(0.0f, 10.0f);
            }
            case 280 -> {
                logFrame(mc, "bloque-cerca");
                shot(mc, "bloque-cerca");
            }
            case 282 -> onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                for (int dx = -2; dx <= 2; dx++) {
                    for (int up = 0; up <= 3; up++) {
                        level.setBlock(new BlockPos(dx, -60 + up, 2), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TRIDENT));
            });
            case 286 -> {
                ShoulderCamera.setView(0.0f, 0.0f);
                mc.options.keyUse.setDown(true);
            }
            case 310 -> {
                logFrame(mc, "tridente (usando=" + mc.player.isUsingItem() + ")");
                shot(mc, "tridente");
                mc.options.keyUse.setDown(false);
            }
            case 320 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static BlockPos target;

    private static void logFrame(Minecraft mc, String what) {
        ComfysCamera.LOGGER.info("[DevCameraTest] encuadre {}: centro={} distancia+={} escala={} altura+={} camara-ojos={}", what,
                String.format("%.2f", Framing.center), String.format("%.2f", Framing.extraDistance), String.format("%.2f", Framing.distanceScale),
                String.format("%.2f", Framing.extraHeight),
                String.format("%.2f", mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition())));
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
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
        Screenshot.grab(mc.gameDirectory, "comfyscamera-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCamera.LOGGER.info("[DevCameraTest] {}", message.getString()));
    }
}
