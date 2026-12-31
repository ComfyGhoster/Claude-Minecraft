package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Combo;
import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;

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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
// run/comfyscombat-direccional.txt. En el jar del modpack no hace nada. Prueba los golpes según hacia dónde se mira y los del
// aire: tajo al cielo, tajo al suelo, tajo en diagonal, estocada en picado, uppercut al cielo y martillo al suelo. Los
// fotografía de perfil tick a tick (run/screenshots/comfyscombat-dir-*.png) y comprueba a quién alcanzan: un husk subido a un
// pilar de 2 bloques (el tajo al cielo tiene que llegarle) y un husk cría (el tajo al suelo, con daño extra). Datos en
// logs/latest.log ("[DevDirectionalTest]")
public final class DevDirectionalTest {
    private static final String WORLD = "comfyscombat-direccional";
    private static int ticks = -1;
    private static boolean sideView;
    private static volatile int highId = -1;
    private static volatile int babyId = -1;

    private DevDirectionalTest() {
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
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && new File(mc.gameDirectory, "comfyscombat-direccional.txt").exists()) {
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
        if (server == null) {
            return;
        }
        java.util.UUID id = player.getUUID();
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                });
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
                player.setYRot(0.0f);
                player.setXRot(10.0f);
            }
            // Un husk subido a un pilar de 2 bloques, a 2 bloques delante, y una cría a 1,5 bloques (quietos, con mucha vida)
            case 10 -> onServer(server, id, p -> {
                int ground = p.getBlockY();
                for (int up = 0; up < 2; up++) {
                    p.serverLevel().setBlockAndUpdate(new BlockPos(0, ground + up, 3), Blocks.STONE.defaultBlockState());
                }
                highId = spawn(p, 0.5, ground + 2, 3.5, false);
                babyId = spawn(p, -1.5, ground, 2.0, true);
            });
            case 20 -> {
                sideView = true;
                log(mc, server, "antes");
                FistController.devStrike(player, Combo.SWORD_UP.id, 0);
            }
            case 21, 22, 23, 24, 25, 26, 28, 30 -> shot(mc, "dir-cielo-" + (t - 20));
            case 36 -> log(mc, server, "tras el tajo al cielo (el del pilar tiene que haber perdido vida)");
            case 40 -> FistController.devStrike(player, Combo.SWORD_DOWN.id, 0);
            case 41, 42, 43, 44, 45, 46, 48, 50 -> shot(mc, "dir-suelo-" + (t - 40));
            case 56 -> log(mc, server, "tras el tajo al suelo (la cría tiene que haber perdido vida)");
            case 60 -> FistController.devStrike(player, Combo.SWORD_AIR.id, 0);
            case 61, 62, 63, 64, 65, 66, 68 -> shot(mc, "dir-aire-" + (t - 60));
            // Estocada en picado: desde 5 bloques de altura, delante de la cría
            case 74 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), -1.5, p.getY() + 5.0, 1.0, 0.0f, 10.0f));
            case 78 -> PlungeController.start(player);
            case 79, 80, 81, 82, 83, 84, 85, 86, 87, 88, 90, 92 -> shot(mc, "dir-picado-" + (t - 78));
            case 98 -> {
                log(mc, server, "tras la estocada en picado");
                onServer(server, id, p -> {
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                });
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            case 105 -> FistController.devStrike(player, Combo.FIST_UP.id, 0);
            case 106, 107, 108, 109, 110, 111, 113 -> shot(mc, "dir-uppercut-" + (t - 105));
            case 125 -> FistController.devStrike(player, Combo.FIST_DOWN.id, 0);
            case 126, 127, 128, 129, 130, 131, 133 -> shot(mc, "dir-martillo-" + (t - 125));
            case 140 -> log(mc, server, "al final");
            case 145 -> {
                sideView = false;
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            }
            default -> {
            }
        }
    }

    private static int spawn(ServerPlayer p, double x, double y, double z, boolean baby) {
        Husk husk = EntityType.HUSK.create(p.serverLevel());
        if (husk == null) {
            return -1;
        }
        husk.moveTo(x, y, z, 180.0f, 0.0f);
        husk.setNoAi(true);
        husk.setBaby(baby);
        husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
        husk.setHealth(1000.0f);
        husk.setPersistenceRequired();
        p.serverLevel().addFreshEntity(husk);
        return husk.getId();
    }

    private static void log(Minecraft mc, MinecraftServer server, String when) {
        server.execute(() -> {
            var level = server.overworld();
            ComfysCombat.LOGGER.info("[DevDirectionalTest] {}: husk del pilar vida={} | cría vida={}", when,
                    level.getEntity(highId) instanceof LivingEntity high ? high.getHealth() : -1.0f,
                    level.getEntity(babyId) instanceof LivingEntity baby ? baby.getHealth() : -1.0f);
        });
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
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
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevDirectionalTest] {}", message.getString()));
    }
}
