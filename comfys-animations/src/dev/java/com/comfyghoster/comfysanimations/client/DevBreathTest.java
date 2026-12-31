package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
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

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-respira.txt): la RESPIRACIÓN (Breathing). En calma, corriendo 5 segundos,
// jadeando al parar y su recuperación, con 3 de vida y en primera persona. Capturas: run/screenshots/comfysanimations-respira-*.png
public final class DevBreathTest {
    private static final String WORLD = "comfysanimations-respira";
    private static int ticks = -1;
    private static int ground;
    private static int sideStand = -1;
    private static int frontStand = -1;
    // Qué cámara sigue al jugador: 0 ninguna, 1 de lado, 2 de frente
    private static int follow;

    private DevBreathTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysanimations-respira.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    build(p.serverLevel(), ground);
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, -90.0f, 0.0f);
                    sideStand = spawnCamera(p.serverLevel(), 0.5, ground + 1.2, 4.5, 180.0f, 8.0f);
                });
            }
            case 40 -> camera(mc, sideStand, 1);
            // Herido: 3 de vida (sin regenerar: la comida a 10)
            case 330 -> onServer(server, id, p -> {
                p.getFoodData().setFoodLevel(10);
                p.setHealth(3.0f);
            });
            // Primera persona, curado y agotado
            case 440 -> {
                mc.setCameraEntity(player);
                follow = 0;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 470 -> {
                mc.options.hideGui = false;
                mc.stop();
            }
            default -> {
            }
        }
        // Corre 5 segundos hacia el este y se para
        boolean run = t >= 100 && t < 200;
        player.zza = run ? 1.0f : 0.0f;
        player.setSprinting(run);
        if (t >= 60 && t < 100 && t % 10 == 0) {
            shot(mc, String.format("calma-%03d", t));
        }
        if (t >= 200 && t <= 250 && t % 2 == 0) {
            shot(mc, String.format("jadeo-%03d", t));
        }
        if (t >= 390 && t <= 412 && t % 2 == 0) {
            shot(mc, String.format("herido-%03d", t));
        }
        if (t >= 446 && t <= 464 && t % 3 == 0) {
            shot(mc, String.format("fp-%03d", t));
        }
        if (t >= 60 && t % 15 == 0) {
            ComfysAnimations.LOGGER.info("[DevBreathTest] t={} x={} vida={} {}", t, String.format("%.1f", player.getX()), player.getHealth(), Breathing.devState);
        }
        // La cámara sigue al jugador (de lado: 4,5 bloques al sur mirando al norte; de frente: 3,5 bloques al este mirando al oeste) y el
        // jugador mira siempre al este
        if (t >= 40) {
            Entity cam = follow == 1 ? mc.level.getEntity(sideStand) : follow == 2 ? mc.level.getEntity(frontStand) : null;
            if (cam instanceof ArmorStand stand) {
                double x = follow == 1 ? player.getX() : player.getX() + 3.5;
                double z = follow == 1 ? player.getZ() + 3.0 : player.getZ();
                double y = ground - 0.85; // (los ojos del soporte quedan ~1,78 más arriba: a la altura de la cintura)
                float yaw = follow == 1 ? 180.0f : 90.0f;
                if (t >= 345) {
                    // (herido, desde atrás en diagonal: como en la cámara al hombro)
                    x = player.getX() - 2.0;
                    z = player.getZ() + 2.0;
                    yaw = -135.0f;
                }
                float pitch = 2.0f;
                stand.xo = stand.getX();
                stand.yo = stand.getY();
                stand.zo = stand.getZ();
                stand.setPos(x, y, z);
                stand.setYRot(yaw);
                stand.yRotO = yaw;
                stand.setYHeadRot(yaw);
                stand.yHeadRotO = yaw;
                stand.setXRot(pitch);
                stand.xRotO = pitch;
            }
            player.setYRot(-90.0f);
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                        player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
            }
        }
    }

    private static int spawnCamera(ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        ArmorStand stand = EntityType.ARMOR_STAND.create(level);
        if (stand == null) {
            return -1;
        }
        stand.moveTo(x, y, z, yaw, pitch);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        level.addFreshEntity(stand);
        return stand.getId();
    }

    private static void camera(Minecraft mc, int stand, int which) {
        if (mc.level.getEntity(stand) != null) {
            mc.setCameraEntity(mc.level.getEntity(stand));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            follow = which;
        }
    }

    // Un suelo llano y despejado hacia el este
    private static void build(ServerLevel level, int y) {
        for (int x = -6; x <= 60; x++) {
            for (int z = -8; z <= 8; z++) {
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlock(new BlockPos(x, y + dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(new BlockPos(x, y - 1, z), (x + z & 1) == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.MOSS_BLOCK.defaultBlockState(), 2);
            }
        }
        // El carril de los escalones (z=-4): una losa en x=5 y un bloque entero en x=10
        level.setBlock(new BlockPos(5, y, -4), Blocks.SMOOTH_STONE_SLAB.defaultBlockState(), 2);
        level.setBlock(new BlockPos(10, y, -4), Blocks.STONE.defaultBlockState(), 2);
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.EASY, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysanimations-respira-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.debug("[DevBreathTest] {}", message.getString()));
    }
}
