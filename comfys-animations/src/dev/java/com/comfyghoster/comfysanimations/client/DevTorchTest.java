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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.decoration.ArmorStand;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysanimations-antorcha.txt. Prueba ALUMBRAR CON LA ANTORCHA
// (TorchLight): en un mundo plano, cámara en un soporte de 3/4 por delante: sin antorcha, al sacarla a la segunda mano (fotograma a
// fotograma), quieto, mirando arriba y abajo; de lado andando y corriendo junto a una pared (la otra mano se apoya en ella: HandReach);
// mirando un cofre de cerca (las dos manos van al cofre: la antorcha cede); de noche, zurdo y en primera persona.
// Capturas en run/screenshots/comfysanimations-antorcha-*.png; el estado de la capa en el log ("[DevTorchTest]")
public final class DevTorchTest {
    private static final String WORLD = "comfysanimations-antorcha";
    private static int ticks = -1;
    private static int ground;
    private static int frontId = -1;
    private static int sideId = -1;
    private static int topId = -1;

    // Archivo con "principal": todo lo mismo con la antorcha en la mano principal (y al final, un golpe y una antorcha en cada mano)
    private static boolean mainHand;

    private DevTorchTest() {
    }

    private static EquipmentSlot lightSlot() {
        return mainHand ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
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
            if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysanimations-antorcha.txt").exists()) {
                try {
                    mainHand = java.nio.file.Files.readString(new File(mc.gameDirectory, "comfysanimations-antorcha.txt").toPath()).contains("principal");
                } catch (java.io.IOException e) {
                    mainHand = false;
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
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null && t < 300) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t % 5 == 0) {
            ComfysAnimations.LOGGER.info("[DevTorchTest] t={} {} mano={}", t, TorchLight.debug(player), player.getItemBySlot(lightSlot()).getItem());
        }
        // Por defecto: quieto, mirando al frente (sur)
        float yaw = 0.0f;
        float pitch = 0.0f;
        boolean walk = false;
        boolean run = false;
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 0.0f);
                    p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                    p.setItemSlot(EquipmentSlot.MAINHAND, mainHand ? ItemStack.EMPTY : new ItemStack(Items.IRON_SWORD));
                    build(p.serverLevel());
                    // Cámara 1: de 3/4 por delante y a la izquierda del jugador (se ve el brazo de la antorcha)
                    frontId = stand(p.serverLevel(), 3.1, ground + 1.15, 3.9, 146.0f, 8.0f);
                    // Cámara 2: de lado, al norte del camino (el jugador anda hacia el este con la antorcha de este lado)
                    sideId = stand(p.serverLevel(), 0.5, ground + 1.1, 4.6, 0.0f, 6.0f);
                    // Cámara 3: delante y en alto, mirando hacia abajo
                    topId = stand(p.serverLevel(), 0.5, ground + 2.4, 2.9, 180.0f, 38.0f);
                });
            }
            case 30 -> camera(mc, frontId);
            case 50 -> shot(mc, "0-sin");
            // Saca la antorcha a la segunda mano
            case 60 -> onServer(server, id, p -> p.setItemSlot(lightSlot(), new ItemStack(Items.TORCH)));
            case 62, 64, 66, 68, 71, 75 -> shot(mc, "1-sacar-" + (t - 60));
            case 90 -> shot(mc, "2-quieto");
            case 120 -> shot(mc, "3-arriba");
            case 150 -> shot(mc, "4-abajo");
            case 165 -> shot(mc, "5-mira-lado");
            // Desde arriba y delante: se ve dónde queda la mano respecto al cuerpo
            case 170 -> camera(mc, topId);
            case 177 -> shot(mc, "5b-desde-arriba");
            // Andando y corriendo hacia el este, de lado, junto a la pared
            case 180 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), -6.0, ground, 8.5, -90.0f, 0.0f));
                camera(mc, sideId);
            }
            case 300 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), -9.0, ground, 8.5, -90.0f, 0.0f));
            // Un farol en vez de la antorcha (quieto, de lado)
            case 370 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, ground, 8.5, -90.0f, 0.0f);
                p.setItemSlot(lightSlot(), new ItemStack(Items.LANTERN));
            });
            case 390 -> shot(mc, "8-farol");
            // De noche, con la antorcha y quieto (de 3/4)
            case 400 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 0.0f);
                p.setItemSlot(lightSlot(), new ItemStack(Items.TORCH));
                p.serverLevel().setDayTime(18000L);
            });
            case 405 -> camera(mc, frontId);
            case 425 -> shot(mc, "9-noche");
            // Zurdo: la antorcha en la mano derecha
            case 430 -> {
                onServer(server, id, p -> p.serverLevel().setDayTime(6000L));
                mc.options.mainHand().set(HumanoidArm.LEFT);
                mc.options.broadcastOptions();
            }
            case 455 -> shot(mc, "10-zurdo");
            case 460 -> {
                mc.options.mainHand().set(HumanoidArm.RIGHT);
                mc.options.broadcastOptions();
            }
            // Mirando un cofre de cerca (con la cámara del jugador, para que "mire" el cofre de verdad): las dos manos van a él
            case 480 -> {
                onServer(server, id, p -> {
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 35.0f);
                    p.serverLevel().setBlockAndUpdate(new BlockPos(0, ground, 2), Blocks.CHEST.defaultBlockState());
                });
                mc.setCameraEntity(player);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 505 -> shot(mc, "11-cofre");
            // Primera persona
            case 510 -> {
                onServer(server, id, p -> {
                    p.serverLevel().setBlockAndUpdate(new BlockPos(0, ground, 2), Blocks.AIR.defaultBlockState());
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 0.0f);
                });
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
            }
            case 530 -> shot(mc, "12-primera");
            // (lo mismo sin la capa de la antorcha, para comparar: en primera persona no debe cambiar nada)
            case 532 -> com.comfyghoster.comfysanimations.Config.TORCH_LIGHT.set(false);
            case 550 -> shot(mc, "13-primera-sin-capa");
            case 552 -> com.comfyghoster.comfysanimations.Config.TORCH_LIGHT.set(true);
            case 575 -> {
                if (mainHand) {
                    player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                }
            }
            case 577 -> shot(mc, "14-golpe");
            case 595 -> {
                shot(mc, "15-tras-golpe");
                onServer(server, id, p -> {
                    p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TORCH));
                    p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
                });
            }
            case 625 -> shot(mc, "16-dos");
            case 630 -> {
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        // Las poses de cada tramo
        if (t >= 95 && t < 125) {
            pitch = -45.0f;
        } else if (t >= 125 && t < 155) {
            pitch = 50.0f;
        } else if (t >= 155 && t < 170) {
            // (la cabeza gira a un lado: la luz la sigue un poco)
            yaw = 35.0f;
        }
        if (t >= 180 && t < 370) {
            yaw = -90.0f;
            walk = (t >= 190 && t < 260) || (t >= 305 && t < 360);
            run = t >= 305 && t < 360;
        }
        if (t >= 370 && t < 400) {
            yaw = -90.0f;
        }
        if (t >= 480 && t < 510) {
            pitch = 35.0f;
        }
        // (el jugador pasa por delante de la cámara de lado: andando hacia x 0 en el tick ~218, corriendo hacia el ~322)
        if (t >= 214 && t < 226 && t % 2 == 0) {
            shot(mc, "6-andar-" + (t - 214));
        }
        if (t >= 330 && t < 346 && t % 2 == 0) {
            shot(mc, "7-correr-" + (t - 330));
        }
        if (t >= 30 && t < 480) {
            player.setYRot(yaw);
            player.yHeadRot = yaw + (t >= 155 && t < 170 ? 0.0f : 0.0f);
            if (!(t >= 155 && t < 170)) {
                player.yBodyRot = yaw;
            } else {
                player.yBodyRot = 0.0f;
            }
            player.setXRot(pitch);
            player.zza = walk ? 1.0f : 0.0f;
            player.xxa = 0.0f;
            mc.options.keyUp.setDown(walk);
            player.setSprinting(run);
            mc.options.keySprint.setDown(run);
            for (int standId : new int[] { frontId, sideId, topId }) {
                if (mc.level.getEntity(standId) instanceof ArmorStand stand) {
                    stand.yRotO = stand.getYRot();
                    stand.setYHeadRot(stand.getYRot());
                    stand.yHeadRotO = stand.getYRot();
                    stand.xRotO = stand.getXRot();
                }
            }
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                        player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
            }
        } else if (t >= 480 && t < 560) {
            player.setXRot(pitch);
            player.zza = 0.0f;
        }
    }

    // Una pared de piedra al sur del camino de lado (z 9: pegada al costado derecho del jugador, el de la mano libre; la cámara de lado
    // está al norte y ve el brazo de la antorcha)
    private static void build(ServerLevel level) {
        for (int x = -12; x <= 10; x++) {
            for (int y = 0; y < 2; y++) {
                level.setBlockAndUpdate(new BlockPos(x, ground + y, 9), Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
    }

    private static int stand(ServerLevel level, double x, double y, double z, float yaw, float pitch) {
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

    private static void camera(Minecraft mc, int standId) {
        if (mc.level != null && mc.level.getEntity(standId) != null) {
            mc.setCameraEntity(mc.level.getEntity(standId));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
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
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysanimations-antorcha-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.debug("[DevTorchTest] {}", message.getString()));
    }
}
