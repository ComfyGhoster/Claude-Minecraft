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

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-correr.txt): CORRER de dibujo animado (StepAnimator): desde atrás, de lado y
// en primera persona. Capturas: run/screenshots/comfysanimations-correr-*.png
public final class DevRunTest {
    private static final String WORLD = "comfysanimations-correr";
    private static int ticks = -1;
    private static int ground;
    private static int sideStand = -1;
    private static int frontStand = -1;
    // Qué cámara sigue al jugador: 0 ninguna, 1 de lado, 2 de frente
    private static int follow;

    private DevRunTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysanimations-correr.txt").exists()) {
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
                // (con run/comfysanimations-realista.txt además: el otro estilo al correr)
                ComfysAnimations.LOGGER.info("[estilo] en el archivo: {}", com.comfyghoster.comfysanimations.Config.RUN_STYLE.get());
                com.comfyghoster.comfysanimations.Config.RUN_STYLE.set(new File(mc.gameDirectory, "comfysanimations-realista.txt").exists()
                        ? com.comfyghoster.comfysanimations.Config.RunStyle.REALISTIC : com.comfyghoster.comfysanimations.Config.RunStyle.CARTOON);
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
            // Agachado en sigilo: quieto (185-200) y andando (205-235), de lado
            case 165 -> camera(mc, sideStand, 2);
            case 240 -> mc.stop();
            default -> {
            }
        }
        // Corre sin parar: 1 desde atrás en diagonal, 2 de lado, 3 de frente, y primera persona
        mc.options.keyUp.setDown(t >= 60 && t < 162);
        mc.options.keyShift.setDown(t >= 166 && t < 238);
        if (t >= 55) {
            FeetGuard.devOff = true;
            String before = DevFloor.text(DevFloor.measure(player, 1.0f));
            FeetGuard.devOff = false;
            ComfysAnimations.LOGGER.info("[pies] t={} ANTES {} AHORA {}", t, before, DevFloor.text(DevFloor.measure(player, 1.0f)));
        }
        // (con run/comfysanimations-rapido.txt además: CORRER RÁPIDO, como si se mantuviera la tecla)
        if (t == 72 && new File(mc.gameDirectory, "comfysanimations-rapido.txt").exists()) {
            try {
                java.lang.reflect.Field held = Class.forName("com.comfyghoster.comfysmovements.client.FastSprint").getDeclaredField("devHeld");
                held.setAccessible(true);
                held.set(null, true);
            } catch (ReflectiveOperationException e) {
                com.comfyghoster.comfysanimations.ComfysAnimations.LOGGER.error("[correr] sin correr rápido", e);
            }
        }
        if (t >= 85) {
            float[] toon = StepAnimator.cartoonRun(player, 1.0f);
            com.comfyghoster.comfysanimations.ComfysAnimations.LOGGER.info("[correr] t={} toon={} der={} izq={} rapido={} v={}", t, toon[0], toon[1], toon[2], MovementsBridge.fastSprint(player),
                    player.position().distanceTo(new net.minecraft.world.phys.Vec3(player.xo, player.yo, player.zo)));
        }
        player.zza = t >= 60 && t < 162 ? 1.0f : t >= 205 ? 0.3f : 0.0f;
        // (con run/comfysanimations-andar.txt además: ANDANDO y visto desde arriba, por detrás)
        boolean walk = new File(mc.gameDirectory, "comfysanimations-andar.txt").exists();
        player.setSprinting(t >= 60 && t < 162 && !walk);
        follow = t < 100 ? 1 : t < 120 || t >= 165 ? 2 : 3;
        if (t == 140) {
            mc.setCameraEntity(player);
        }
        if (t >= 85 && t < 95 || t >= 107 && t < 117 || t >= 127 && t < 137 || t >= 150 && t < 160 || t == 190 || t == 200
                || t >= 215 && t < 235 && t % 2 == 1) {
            shot(mc, String.format("%03d", t));
        }
        // La cámara sigue al jugador (de lado: 4,5 bloques al sur mirando al norte; de frente: 3,5 bloques al este mirando al oeste) y el
        // jugador mira siempre al este
        if (t >= 40) {
            Entity cam = mc.level.getEntity(sideStand);
            if (cam instanceof ArmorStand stand) {
                double x = player.getX() + (follow == 1 ? -2.4 : follow == 2 ? 0.0 : 2.4) + player.getDeltaMovement().x;
                double z = player.getZ() + (follow == 2 ? 2.8 : 1.2);
                double y = ground - 0.85; // (los ojos del soporte quedan ~1,78 más arriba: a la altura de la cintura)
                float yaw = follow == 1 ? -117.0f : follow == 2 ? 180.0f : 117.0f;
                float pitch = walk ? 52.0f : 2.0f;
                if (walk) {
                    x = player.getX() - 1.5 + player.getDeltaMovement().x;
                    z = player.getZ();
                    y = ground + 1.6;
                    yaw = -90.0f;
                }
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
        Screenshot.grab(mc.gameDirectory, "comfysanimations-correr-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.debug("[DevRunTest] {}", message.getString()));
    }
}
