package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.PlayerStates;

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
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.WorldDataConfiguration;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfysmovements-test.txt. En el jar del modpack no hace nada. Prueba gatear a cuatro patas con V: se pone a gatas,
// hace capturas quieto (de espaldas, de frente y de perfil), avanza de lado para fotografiar el paso y se levanta. Después
// hace un doble salto (fotografiado tick a tick, de perfil) y cierra el juego. Las capturas quedan en run/screenshots/
public final class DevCrawlTest {
    private static final String WORLD = "comfysmovements-test";
    private static int ticks = -1;
    // De perfil: el cuerpo mira 90° a la izquierda de la cámara (y se anda hacia la izquierda, para que avance de frente)
    private static boolean sideView;
    // Dónde se puso la puerta de la prueba (lo escribe el servidor)
    private static volatile net.minecraft.core.BlockPos doorPos;
    // El soporte de armadura que hace de cámara lateral en la prueba de la puerta
    private static volatile int cameraStandId = -1;

    private DevCrawlTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysmovements-test.txt").exists()) {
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
        // Más lento para poder mirarlo: 10 ticks por segundo en vez de 20
        if (t == 2 && mc.getSingleplayerServer() != null) {
            net.minecraft.server.MinecraftServer slowServer = mc.getSingleplayerServer();
            slowServer.execute(() -> slowServer.tickRateManager().setTickRate(10.0f));
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        java.util.UUID id = player.getUUID();
        if (t == 5 && server != null) {
            server.execute(() -> {
                ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                if (serverPlayer != null) {
                    serverPlayer.setGameMode(GameType.CREATIVE);
                    serverPlayer.serverLevel().setDayTime(6000L);
                }
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.hideGui = true;
            player.setYRot(0.0f);
            player.setXRot(20.0f);
        }
        // Con la cámara en el soporte de armadura, Minecraft no mueve al jugador con las teclas (como en espectador): se le
        // empuja aquí a la velocidad de correr, hacia la puerta, hasta que la abre (desde ahí manda el golpe: el impact frame
        // y el empujón de MovementController)
        // El soporte de armadura que hace de cámara no conserva su giro: se le pone en cada tick mirando al camino (oeste)
        if (t >= 244 && t < 268 && mc.getCameraEntity() instanceof net.minecraft.world.entity.LivingEntity stand
                && stand != player) {
            stand.setYRot(90.0f);
            stand.yRotO = 90.0f;
            stand.setYHeadRot(90.0f);
            stand.yHeadRotO = 90.0f;
            stand.setYBodyRot(90.0f);
            stand.yBodyRotO = 90.0f;
            stand.setXRot(8.0f);
            stand.xRotO = 8.0f;
        }
        net.minecraft.core.BlockPos testDoor = doorPos;
        if (t >= 245 && t < 268 && testDoor != null
                && !mc.level.getBlockState(testDoor).getValue(net.minecraft.world.level.block.DoorBlock.OPEN)) {
            net.minecraft.world.phys.Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(0.0, motion.y, 0.28);
            player.setSprinting(true);
        }
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        // V para ponerse a gatas (y soltarla); otra vez al final para levantarse
        if (t == 20 || t == 90) {
            MovementController.CRAWL_KEY.setDown(true);
        } else if (t == 22 || t == 92) {
            MovementController.CRAWL_KEY.setDown(false);
        }
        // El servidor, leído desde su propio hilo: ¿se levantó también allí? (antes se quedaba gateando)
        if ((t == 100 || t == 108) && server != null) {
            int tick = t;
            server.execute(() -> {
                ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                if (serverPlayer != null) {
                    ComfysMovements.LOGGER.info("[DevCrawlTest] servidor tick {}: gateando={} pose={} forzada={} altura={}", tick,
                            PlayerStates.isCrawling(serverPlayer), serverPlayer.getPose(), serverPlayer.getForcedPose(),
                            serverPlayer.getBbHeight());
                }
            });
        }
        if (t == 35 || t == 105) {
            ServerPlayer serverPlayer = server != null ? server.getPlayerList().getPlayer(id) : null;
            ComfysMovements.LOGGER.info("[DevCrawlTest] tick {}: gateando={} pose={} altura={} a gatas={} | servidor: pose={} altura={}",
                    t, PlayerStates.isCrawling(player), player.getPose(), player.getBbHeight(), CrawlAnimator.isAnimating(player),
                    serverPlayer != null ? serverPlayer.getPose() : "?", serverPlayer != null ? serverPlayer.getBbHeight() : -1.0f);
        }
        switch (t) {
            case 36 -> shot(mc, "quieto-espalda");
            case 38 -> {
                // De frente la cámara se pone donde mira el jugador: mirando abajo chocaría con el suelo
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                player.setXRot(-15.0f);
            }
            case 42 -> shot(mc, "quieto-frente");
            case 44 -> {
                player.setXRot(20.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                sideView = true;
            }
            case 48 -> shot(mc, "quieto-perfil");
            case 50 -> mc.options.keyLeft.setDown(true);
            case 60, 62, 64, 66, 68, 70 -> shot(mc, "paso-" + (t - 58) / 2);
            case 72 -> {
                mc.options.keyLeft.setDown(false);
                sideView = false;
                mc.options.keyUp.setDown(true);
            }
            case 80 -> shot(mc, "avanza-espalda");
            case 82 -> mc.options.keyUp.setDown(false);
            case 86 -> sideView = true;
            case 89 -> shot(mc, "antes-de-levantarse");
            case 93 -> shot(mc, "levantandose-1");
            case 95 -> shot(mc, "levantandose-2");
            case 98 -> shot(mc, "levantandose-3");
            case 110 -> shot(mc, "de-pie");
            // Doble salto: en supervivencia (en creativo, pulsar dos veces el salto echa a volar), de perfil y mirando recto
            case 112 -> {
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                        if (serverPlayer != null) {
                            serverPlayer.setGameMode(GameType.SURVIVAL);
                        }
                    });
                }
                player.setXRot(5.0f);
            }
            case 118, 124, 152, 158 -> mc.options.keyJump.setDown(true);
            case 119, 125, 153, 159 -> mc.options.keyJump.setDown(false);
            case 126, 127, 128, 129, 131, 133, 136, 139 -> shot(mc, "doble-" + (t - 125));
            // El segundo, de frente (mirando un poco hacia arriba, para que la cámara no choque con el suelo)
            case 146 -> {
                sideView = false;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                player.setXRot(-10.0f);
            }
            case 160, 161, 162, 163, 165, 167, 170, 173 -> shot(mc, "frente-" + (t - 159));
            // Esquive hacia delante (adelante + E): la voltereta en plancha, de perfil y tick a tick
            case 178 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                sideView = true;
                player.setXRot(10.0f);
            }
            case 182 -> mc.options.keyUp.setDown(true);
            case 184 -> clickDodge();
            case 185, 186, 187, 188, 189, 190, 191, 192, 193, 194, 195, 196, 197, 198, 199, 200 -> shot(mc, "esquive-" + (t - 184));
            case 201 -> mc.options.keyUp.setDown(false);
            // Subirse a una orilla: un muro de 3 bloques justo delante; salta, se agarra a la orilla y sube con Espacio
            case 204 -> {
                sideView = false;
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p == null) {
                            return;
                        }
                        int ground = p.getBlockY();
                        for (int up = 0; up < 6; up++) {
                            net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(0, ground + up, 1);
                            p.serverLevel().setBlockAndUpdate(pos, (up < 3 ? net.minecraft.world.level.block.Blocks.STONE
                                    : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState());
                        }
                        p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 0.0f);
                    });
                }
            }
            case 208 -> {
                player.setYRot(0.0f);
                player.setXRot(0.0f);
            }
            case 212 -> mc.options.keyJump.setDown(true);
            case 213 -> mc.options.keyJump.setDown(false);
            case 217 -> ComfysMovements.LOGGER.info("[DevCrawlTest] agarrarse a la orilla: {} (y={})", ClimbController.tryLedgeGrab(player),
                    String.format("%.2f", player.getY()));
            case 222 -> shot(mc, "orilla-colgado");
            case 224 -> {
                ComfysMovements.LOGGER.info("[DevCrawlTest] subir a la orilla: {}", ClimbController.onJumpPressed(player));
                // De perfil: la cámara mira de lado y el cuerpo sigue de cara al muro
                player.setYRot(90.0f);
                sideView = true;
            }
            case 225, 226, 227, 228, 229, 230, 231, 232, 233, 234, 235, 236 -> shot(mc, "orilla-" + (t - 224));
            case 237 -> ComfysMovements.LOGGER.info("[DevCrawlTest] tras subir: y={} en el suelo={}",
                    String.format("%.2f", player.getY()), player.onGround());
            // Abrir una puerta de un golpe: una puerta de roble a 5 bloques; corre hacia ella (visto desde atrás)
            case 240 -> {
                sideView = false;
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p == null) {
                            return;
                        }
                        int ground = p.getBlockY() - 3;
                        net.minecraft.world.level.block.state.BlockState door = net.minecraft.world.level.block.Blocks.OAK_DOOR
                                .defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING,
                                        net.minecraft.core.Direction.SOUTH);
                        net.minecraft.core.BlockPos lower = new net.minecraft.core.BlockPos(0, ground, -2);
                        p.serverLevel().setBlock(lower, door, 18);
                        p.serverLevel().setBlock(lower.above(), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 18);
                        p.teleportTo(p.serverLevel(), 0.5, ground, -7.5, 0.0f, 10.0f);
                        doorPos = lower;
                        // Una cámara a un lado del camino: un soporte de armadura invisible mirando hacia la puerta
                        net.minecraft.world.entity.decoration.ArmorStand stand = net.minecraft.world.entity.EntityType.ARMOR_STAND
                                .create(p.serverLevel());
                        if (stand != null) {
                            stand.moveTo(5.0, ground, -3.0, 90.0f, 8.0f);
                            stand.setInvisible(true);
                            stand.setNoGravity(true);
                            p.serverLevel().addFreshEntity(stand);
                            cameraStandId = stand.getId();
                        }
                    });
                }
            }
            case 244 -> {
                player.setYRot(0.0f);
                player.setXRot(10.0f);
                net.minecraft.world.entity.Entity stand = mc.level.getEntity(cameraStandId);
                if (stand != null) {
                    stand.setYRot(90.0f);
                    stand.setXRot(8.0f);
                    mc.setCameraEntity(stand);
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 250, 251, 252, 253, 254, 255, 256, 257, 258, 259, 260, 261, 262, 263, 264, 265 -> {
                shot(mc, "puerta-" + (t - 249));
                if (t == 250) {
                    ComfysMovements.LOGGER.info("[DevCrawlTest] cámara={} soporte={} (id {}) jugador={} puerta={}",
                            mc.gameRenderer.getMainCamera().getPosition(), mc.getCameraEntity(), cameraStandId,
                            player.position(), doorPos);
                }
            }
            case 268 -> {
                mc.setCameraEntity(player);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                net.minecraft.core.BlockPos pos = doorPos;
                ComfysMovements.LOGGER.info("[DevCrawlTest] puerta: abierta (cliente)={} z del jugador={} corriendo={}",
                        pos != null ? mc.level.getBlockState(pos).getValue(net.minecraft.world.level.block.DoorBlock.OPEN) : "?",
                        String.format("%.2f", player.getZ()), player.isSprinting());
                if (server != null && pos != null) {
                    server.execute(() -> ComfysMovements.LOGGER.info("[DevCrawlTest] puerta: abierta (servidor)={}",
                            server.overworld().getBlockState(pos).getValue(net.minecraft.world.level.block.DoorBlock.OPEN)));
                }
            }
            case 275 -> {
                sideView = false;
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            }
            default -> {
            }
        }
    }

    // Un "clic" en la tecla de esquivar (se lee contando clics, no mirando si está pulsada). La E también abre el inventario
    // en Minecraft: por eso no se simula la tecla, sino solo el clic de esta acción
    private static void clickDodge() {
        try {
            java.lang.reflect.Field clicks = net.minecraft.client.KeyMapping.class.getDeclaredField("clickCount");
            clicks.setAccessible(true);
            clicks.setInt(MovementController.DODGE_KEY, clicks.getInt(MovementController.DODGE_KEY) + 1);
        } catch (ReflectiveOperationException e) {
            ComfysMovements.LOGGER.warn("[DevCrawlTest] no se pudo pulsar esquivar", e);
        }
    }

    // Siempre un mundo nuevo (sin borrar los de antes: si ya existe, con otro número), para que lo que dejaron otras pruebas (agua...)
    // no cambie esta
    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysmovements-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysMovements.LOGGER.info("[DevCrawlTest] {}", message.getString()));
    }
}
