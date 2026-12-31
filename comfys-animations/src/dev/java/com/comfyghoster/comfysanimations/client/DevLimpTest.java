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

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-cojera.txt): la COJERA POR HAMBRE (HungerLimp). En un mundo plano, en
// supervivencia y con la comida a 4, el jugador se queda quieto y luego anda en línea recta hacia el este. Una cámara (un soporte de
// armadura invisible que le sigue) saca capturas de LADO y de FRENTE durante un par de ciclos de paso, y quieto; al final, en primera
// persona. Capturas: run/screenshots/comfysanimations-cojera-*.png
public final class DevLimpTest {
    private static final String WORLD = "comfysanimations-cojera";
    private static int ticks = -1;
    private static int ground;
    private static int sideStand = -1;
    private static int frontStand = -1;
    // Qué cámara sigue al jugador: 0 ninguna, 1 de lado, 2 de frente
    private static int follow;

    private DevLimpTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysanimations-cojera.txt").exists()) {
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
        // Con hambre (4 muslos: cojea y no puede correr); al final, comido (20), para comparar con el andar normal
        int food = t >= 312 ? 20 : 4;
        onServer(server, id, p -> {
            p.getFoodData().setFoodLevel(food);
            p.getFoodData().setSaturation(0.0f);
        });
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
                    frontStand = spawnCamera(p.serverLevel(), 4.0, ground + 1.3, 0.5, 90.0f, 10.0f);
                });
            }
            case 40 -> camera(mc, sideStand, 1);
            case 50 -> shot(mc, "quieto-lado");
            case 150 -> shot(mc, "parado-lado");
            case 155 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, -90.0f, 0.0f));
                camera(mc, frontStand, 2);
            }
            case 170 -> shot(mc, "quieto-frente");
            case 250 -> {
                mc.setCameraEntity(player);
                follow = 0;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, -90.0f, 10.0f));
            }
            case 262 -> shot(mc, "fp-quieto");
            case 312 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, -90.0f, 0.0f));
                mc.options.hideGui = true;
                camera(mc, sideStand, 1);
            }
            // Los pasos ante una losa (se anticipan) y un bloque entero (no: el jugador no lo sube), en el carril z=-4
            case 378 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, ground, -3.5, -90.0f, 0.0f));
            case 470 -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        // Andar hacia delante (como con la tecla W: con la cámara en otra entidad, Minecraft no lee las teclas de movimiento)
        boolean walking = t >= 60 && t < 135 || t >= 175 && t < 245 || t >= 266 && t < 310 || t >= 325 && t < 375 || t >= 390 && t < 460;
        player.zza = walking ? 1.0f : 0.0f;
        player.xxa = 0.0f;
        if (t >= 95 && t <= 106) {
            shot(mc, String.format("lado-%03d", t));
        }
        if (t >= 210 && t <= 221) {
            shot(mc, String.format("frente-%03d", t));
        }
        if (t >= 280 && t <= 304 && t % 3 == 0) {
            shot(mc, String.format("fp-%03d", t));
        }
        if (t >= 350 && t <= 361) {
            shot(mc, String.format("normal-%03d", t));
        }
        if (t >= 392 && t <= 458 && t % 3 == 0) {
            shot(mc, String.format("escalon-%03d", t));
        }
        if ((t % 5 == 0 || t >= 95 && t <= 106) && t >= 60 && t < 460) {
            StepAnimator.Gait g = StepAnimator.gait(player, 1.0f);
            ComfysAnimations.LOGGER.info("[DevLimpTest] t={} x={} comida={} pasos={}", t, String.format("%.2f", player.getX()),
                    player.getFoodData().getFoodLevel(), g == null ? "-" : String.format("u=%.2f peso=%.2f anda=%.2f", g.uRight(), g.weight(), g.amount()) + " " + HungerLimp.debug(player, 1.0f));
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
        Screenshot.grab(mc.gameDirectory, "comfysanimations-cojera-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.debug("[DevLimpTest] {}", message.getString()));
    }
}
