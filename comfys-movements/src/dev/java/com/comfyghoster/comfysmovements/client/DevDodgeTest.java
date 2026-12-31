package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Move;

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
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfysmovements-esquive.txt. En el jar del modpack no hace nada. Prueba:
// 1) el esquive hacia la izquierda (la voltereta en plancha girada hacia ese lado), visto desde detrás, tick a tick
// 2) el mismo esquive en primera persona (la cámara gira de lado: a mitad de la vuelta el cielo tiene que quedar a la derecha)
// 3) el mortal hacia atrás tras un salto de pared (S + saltar en el aire), de perfil y en primera persona
// Capturas en run/screenshots/comfysmovements-esq-*.png
public final class DevDodgeTest {
    private static final String WORLD = "comfysmovements-esquive";
    private static int ticks = -1;
    private static boolean sideView;
    private static boolean backOnly;

    private DevDodgeTest() {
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
            File marker = new File(mc.gameDirectory, "comfysmovements-esquive.txt");
            if (mc.screen instanceof TitleScreen && marker.exists()) {
                ticks = 0;
                // (si el archivo dice "atras": solo el esquive hacia atrás, de perfil)
                try {
                    backOnly = java.nio.file.Files.readString(marker.toPath()).trim().equals("atras");
                } catch (java.io.IOException e) {
                    backOnly = false;
                }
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
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        if (backOnly && t > 5) {
            // Esquive hacia atrás (S + esquivar) en el suelo, de perfil: debe verse como el dash hacia atrás (la voltereta)
            switch (t) {
                case 20 -> {
                    sideView = true;
                    player.setXRot(5.0f);
                }
                case 30 -> mc.options.keyDown.setDown(true);
                case 32 -> clickDodge();
                case 34 -> ComfysMovements.LOGGER.info("[DevDodgeTest] esquive atrás: movimiento={}", MoveAnimator.current(player));
                case 48 -> mc.options.keyDown.setDown(false);
                case 55 -> {
                    mc.options.hideGui = false;
                    if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                        mc.stop();
                    }
                }
                default -> {
                }
            }
            if (t >= 33 && t <= 46) {
                shot(mc, "esq-atras-" + (t - 32));
            }
            return;
        }
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    // En supervivencia: en creativo, saltar dos veces echa a volar
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
                player.setYRot(0.0f);
                player.setXRot(15.0f);
            }
            // 1) Esquive a la izquierda, visto desde detrás
            case 30 -> mc.options.keyLeft.setDown(true);
            case 32 -> clickDodge();
            case 33, 34, 35, 36, 37, 38, 39, 40, 41, 43, 45, 47 -> shot(mc, "esq-lado-" + (t - 32));
            case 48 -> mc.options.keyLeft.setDown(false);
            // 2) El mismo en primera persona (pasada la espera del esquive)
            case 90 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                player.setXRot(0.0f);
                mc.options.keyLeft.setDown(true);
            }
            case 92 -> clickDodge();
            case 93, 94, 95, 96, 97, 98, 99, 100, 101, 102 -> shot(mc, "esq-camara-" + (t - 92));
            case 104 -> mc.options.keyLeft.setDown(false);
            // 3) Mortal hacia atrás: salta, cuenta como salto de pared, y con S pulsada salta otra vez en el aire. De perfil
            case 130 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                sideView = true;
                player.setXRot(5.0f);
                mc.options.keyJump.setDown(true);
            }
            case 131 -> mc.options.keyJump.setDown(false);
            case 134 -> {
                // (el doble salto normal con S: sin salto de pared)
                mc.options.keyDown.setDown(true);
            }
            case 138 -> mc.options.keyJump.setDown(true);
            case 139, 140, 141, 142, 143, 144, 145, 146, 147, 148, 149, 150 -> {
                if (t == 139) {
                    mc.options.keyJump.setDown(false);
                }
                shot(mc, "esq-mortal-" + (t - 138));
            }
            case 152 -> mc.options.keyDown.setDown(false);
            // El mismo en primera persona
            case 180 -> {
                sideView = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                player.setXRot(0.0f);
                mc.options.keyJump.setDown(true);
            }
            case 181 -> mc.options.keyJump.setDown(false);
            case 184 -> {
                // (el doble salto normal con S: sin salto de pared)
                mc.options.keyDown.setDown(true);
            }
            case 188 -> mc.options.keyJump.setDown(true);
            case 189, 190, 191, 192, 193, 194, 195, 196 -> {
                if (t == 189) {
                    mc.options.keyJump.setDown(false);
                }
                shot(mc, "esq-mortal-camara-" + (t - 188));
            }
            case 198 -> mc.options.keyDown.setDown(false);
            case 205 -> {
                mc.options.hideGui = false;
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            }
            default -> {
            }
        }
    }

    // Un "clic" en la tecla de esquivar (se lee contando clics). La E también abre el inventario: por eso no se simula la tecla
    private static void clickDodge() {
        try {
            java.lang.reflect.Field clicks = net.minecraft.client.KeyMapping.class.getDeclaredField("clickCount");
            clicks.setAccessible(true);
            clicks.setInt(MovementController.DODGE_KEY, clicks.getInt(MovementController.DODGE_KEY) + 1);
        } catch (ReflectiveOperationException e) {
            ComfysMovements.LOGGER.warn("[DevDodgeTest] no se pudo pulsar esquivar", e);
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
        Screenshot.grab(mc.gameDirectory, "comfysmovements-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysMovements.LOGGER.info("[DevDodgeTest] {}", message.getString()));
    }
}
