package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Move;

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
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfysmovements-saltos.txt. En el jar del modpack no hace nada. Prueba, a cámara lenta (10 ticks por segundo) y de perfil, los
// saltos y caídas de JumpController: salto parado, andando y corriendo (pulsando las teclas de verdad), la voltereta, una caída de 10
// bloques (agitando los brazos y aterrizando fuerte), una caída en una bala de heno y la bomba en el agua.
// Capturas en run/screenshots/comfysmovements-salto-*.png
public final class DevJumpTest {
    private static final String WORLD = "comfysmovements-saltos";
    private static int ticks = -1;
    private static boolean newOnes;
    // Archivo con "aterrizar": solo la pose de caer (V invertida) y los aterrizajes con rebote, desde 2,5 y 4,5 bloques y en un salto
    private static boolean landings;
    // Archivo con "bola": la bola de cañón que sale sola al caer de lugares altos
    private static boolean balls;
    private static BlockPos base;

    private DevJumpTest() {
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
            File marker = new File(mc.gameDirectory, "comfysmovements-saltos.txt");
            if (mc.screen instanceof TitleScreen && marker.exists()) {
                try {
                    newOnes = java.nio.file.Files.readString(marker.toPath()).trim().equals("nuevos");
                    balls = java.nio.file.Files.readString(marker.toPath()).trim().equals("bola");
                    landings = java.nio.file.Files.readString(marker.toPath()).trim().equals("aterrizar");
                } catch (java.io.IOException e) {
                    newOnes = false;
                }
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
        MinecraftServer server = mc.getSingleplayerServer();
        if (t == 2 && server != null) {
            server.execute(() -> server.tickRateManager().setTickRate(10.0f));
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        java.util.UUID id = player.getUUID();
        // De perfil: el cuerpo mira 90° a un lado de la cámara
        if (t > 5 && !newOnes && !landings && !(balls && mc.options.getCameraType().isFirstPerson())) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        if (balls && t > 15) {
            ballsTest(mc, player, server, id, t);
            return;
        }
        if (landings && t > 15) {
            landingsTest(mc, player, server, id, t);
            if (t != 5) {
                return;
            }
        }
        // Solo los saltos nuevos (archivo con "nuevos"): Mario, estrella y celebración, de perfil, cada uno en un salto de verdad
        if (newOnes && t == 16) {
            // (de frente: los brazos arriba y abiertos se ven mejor)
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (newOnes && t > 15) {
            Move[] list = { Move.JUMP_MARIO, Move.JUMP_STAR, Move.JUMP_CHEER };
            int index = (t - 20) / 20;
            int at = (t - 20) % 20;
            if (t >= 20 && index < list.length) {
                if (at == 0) {
                    mc.options.keyJump.setDown(true);
                } else if (at == 1) {
                    mc.options.keyJump.setDown(false);
                } else if (at == 3) {
                    MovementController.perform(player, list[index]);
                } else if (at == 5 || at == 7) {
                    shot(mc, "nuevo-" + list[index].name().toLowerCase() + "-" + at);
                }
            } else if (t == 90 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            if (t != 5) {
                return;
            }
        }
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    base = p.blockPosition();
                    // Una bala de heno a 6 bloques y una piscina de 3x3x3 a -6
                    p.serverLevel().setBlockAndUpdate(base.offset(6, 0, 0), Blocks.HAY_BLOCK.defaultBlockState());
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            for (int dy = 1; dy <= 3; dy++) {
                                p.serverLevel().setBlockAndUpdate(base.offset(-6 + dx, -dy, dz), Blocks.WATER.defaultBlockState());
                            }
                        }
                    }
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
                player.setYRot(0.0f);
                player.setXRot(10.0f);
            }
            // 1) Salto parado
            case 20 -> mc.options.keyJump.setDown(true);
            case 21 -> mc.options.keyJump.setDown(false);
            case 22, 24, 26, 28 -> shot(mc, "parado-" + (t - 20));
            // (un segundo salto parado: el pie de delante tiene que ser el otro)
            case 32 -> mc.options.keyJump.setDown(true);
            case 33 -> mc.options.keyJump.setDown(false);
            case 36 -> shot(mc, "parado2-" + (t - 32));
            // 2) Salto andando (hacia delante)
            case 40 -> mc.options.keyUp.setDown(true);
            case 46 -> mc.options.keyJump.setDown(true);
            case 47 -> mc.options.keyJump.setDown(false);
            case 48, 50, 52, 54 -> shot(mc, "andando-" + (t - 46));
            case 59 -> mc.options.keyJump.setDown(true);
            case 60 -> mc.options.keyJump.setDown(false);
            case 63 -> shot(mc, "andando2-" + (t - 59));
            case 67 -> mc.options.keyUp.setDown(false);
            // 3) Salto corriendo
            case 70 -> {
                mc.options.keyUp.setDown(true);
                player.setSprinting(true);
            }
            case 76 -> mc.options.keyJump.setDown(true);
            case 77 -> mc.options.keyJump.setDown(false);
            case 78, 80, 82, 84 -> shot(mc, "corriendo-" + (t - 76));
            case 88 -> {
                mc.options.keyUp.setDown(false);
                player.setSprinting(false);
            }
            // 4) La voltereta (se fuerza en un salto de verdad)
            case 100 -> mc.options.keyJump.setDown(true);
            case 101 -> mc.options.keyJump.setDown(false);
            // (después de que el detector haya puesto el salto normal, si no lo sustituiría)
            case 103 -> MovementController.perform(player, Move.JUMP_FLIP);
            case 104, 105, 106, 107, 108, 109, 110, 111 -> shot(mc, "voltereta-" + (t - 103));
            // 5) Caída de 10 bloques: agita los brazos y aterriza fuerte
            case 125 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), base.getX() + 0.5, base.getY() + 10.0, base.getZ() + 0.5, 0.0f, 10.0f));
            case 132, 134, 136, 138, 140, 141, 142, 144, 146, 148 -> shot(mc, "caida-" + (t - 125));
            // 6) Caída de 5 bloques en la bala de heno
            case 165 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), base.getX() + 6.5, base.getY() + 6.0, base.getZ() + 0.5, 0.0f, 10.0f));
            case 170, 172, 174, 177, 180, 185, 190, 195, 200 -> shot(mc, "heno-" + (t - 165));
            // 7) La bomba en el agua
            case 220 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), base.getX() - 5.5, base.getY() + 9.0, base.getZ() + 0.5, 0.0f, 10.0f));
            case 226 -> JumpController.tryCannonball(player);
            case 227, 229, 231, 232, 233, 234, 235, 236, 238 -> shot(mc, "bomba-" + (t - 226));
            case 250 -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    // Siempre un mundo nuevo (sin borrar los de antes: si ya existe, con otro número)
    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(4321L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    // Los aterrizajes: caída de 2,5 bloques (aterrizaje ligero), de 4,5 (con rebote más profundo) y un salto normal en llano. Capturas cada
    // tick desde el teletransporte: la pose de caer y cada fase del aterrizaje (impacto, rebote, asentarse, de pie)
    private static void landingsTest(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int t) {
        if (t == 16) {
            // (de frente: los brazos abiertos en V se ven mejor)
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        int[] starts = { 20, 70, 120, 180 };
        double[] heights = { 2.5, 4.5, 0.0, -1.0 };
        String[] names = { "ligero", "medio", "salto", "corriendo" };
        // (el salto corriendo: empieza a correr 12 ticks antes y sigue corriendo al aterrizar)
        if (t == 168) {
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        } else if (t == 215) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        }
        for (int i = 0; i < starts.length; i++) {
            int s = t - starts[i];
            if (s == 0) {
                if (heights[i] > 0.0) {
                    double h = heights[i];
                    onServer(server, id, p -> p.teleportTo(p.serverLevel(), base.getX() + 0.5, base.getY() + h, base.getZ() + 0.5, 0.0f, 10.0f));
                } else {
                    mc.options.keyJump.setDown(true);
                }
            } else if (s == 1) {
                mc.options.keyJump.setDown(false);
            }
            if (s >= 1 && s <= 40) {
                ComfysMovements.LOGGER.info("[DevJumpTest] {} tick {}: suelo={} anim={} lleva={} vy={}", names[i], s, player.onGround(),
                        MoveAnimator.current(player), MoveAnimator.elapsed(player), String.format(java.util.Locale.ROOT, "%.3f", player.getDeltaMovement().y));
                shot(mc, "aterrizar-" + names[i] + "-" + (s < 10 ? "0" : "") + s);
            }
        }
        if (t == 225 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    private static final String[] BALL_NAMES = { "10-bloques", "primera-persona", "4-bloques", "agua", "doble-salto", "20-bloques" };
    private static final double[] BALL_HEIGHTS = { 10, 10, 4, 10, 16, 20 };
    private static String ballLog = "";

    // Cada caída dura 80 ticks. Se apunta qué animaciones salen, sin tocar Espacio (menos en la del doble salto)
    private static void ballsTest(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int t) {
        int i = (t - 20) / 80, s = (t - 20) % 80;
        if (t < 20) {
            return;
        }
        if (i >= BALL_NAMES.length) {
            mc.stop();
            return;
        }
        if (s == 0) {
            ballLog = "";
            mc.options.setCameraType(i == 1 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            double dx = i == 3 ? -5.5 : 0.5;
            onServer(server, id, p -> {
                p.setHealth(p.getMaxHealth());
                p.teleportTo(p.serverLevel(), base.getX() + dx, base.getY() + BALL_HEIGHTS[i], base.getZ() + 0.5, 0.0f, 10.0f);
            });
        }
        if (i == 4 && (s == 14 || s == 15)) {
            mc.options.keyJump.setDown(s == 14);
        }
        Move now = MoveAnimator.current(player);
        String name = s + ":" + now + (player.onGround() ? "(suelo)" : player.isInWater() ? "(agua)" : "");
        if (s > 1 && !ballLog.endsWith(name.substring(name.indexOf(':')))) {
            ballLog += " " + name;
        }
        if (s >= 6 && s <= 34 && s % 3 == 0) {
            shot(mc, "bola-" + BALL_NAMES[i] + "-" + (s < 10 ? "0" : "") + s);
        }
        if (s == 79) {
            boolean ball = ballLog.contains("CANNONBALL");
            ComfysMovements.LOGGER.info("[DevJumpTest] {} bola {}: vida {}:{}", ball == (i != 2) ? "OK" : "FALLO", BALL_NAMES[i], player.getHealth(), ballLog);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysmovements-salto-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysMovements.LOGGER.info("[DevJumpTest] {}", message.getString()));
    }
}
