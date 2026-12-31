package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysanimations-pasos.txt. Prueba los PASOS PROCEDURALES (StepAnimator): en
// un mundo plano nuevo construye un recorrido hacia el este (una losa, escaleras de subida, una plataforma y escaleras de bajada) y el
// jugador lo recorre andando. Una cámara de lado saca capturas paso a paso (run/screenshots/comfysanimations-pasos-*.png); luego se queda
// parado en un escalón (un pie más alto que el otro) y se repite un tramo con el caminar de siempre para comparar
public final class DevStepTest {
    private static final String WORLD = "comfysanimations-pasos";
    private static int ticks = -1;
    private static int ground;
    private static int standId = -1;
    private static boolean animOnly;
    private static boolean slabOnly;
    private static boolean actionsOnly;
    private static int actionStand = -1;
    private static int ladderStand = -1;
    private static int runStand = -1;
    private static double lastX;
    private static final int[] SLAB_STANDS = { -1, -1, -1 };

    private DevStepTest() {
    }

    private static boolean stealthOnly;

    // "sigilo": agachado quieto (de frente y de lado) y andando agachado hacia delante y de lado (ver StealthCrouch)
    private static void stealthTest(Minecraft mc, MinecraftServer server, UUID id, LocalPlayer player, int t) {
        if (t == 5) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
            });
            mc.options.hideGui = true;
        }
        mc.options.keyShift.setDown(t >= 20 && t < 150);
        mc.options.keyUp.setDown(t >= 70 && t < 100);
        mc.options.keyLeft.setDown(t >= 110 && t < 140);
        if (t == 20) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        } else if (t == 45) {
            shot(mc, "sigilo-quieto-frente");
        } else if (t == 50) {
            player.setYRot(90.0f);
            player.setYBodyRot(90.0f);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (t == 62) {
            shot(mc, "sigilo-quieto-lado");
        } else if (t == 84 || t == 90) {
            shot(mc, "sigilo-andar-" + t);
        } else if (t == 66) {
            player.setYRot(0.0f);
            player.setYBodyRot(0.0f);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        } else if (t == 125 || t == 131) {
            shot(mc, "sigilo-lado-" + t);
        } else if (t == 160 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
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
            File marker = new File(mc.gameDirectory, "comfysanimations-pasos.txt");
            if (mc.screen instanceof TitleScreen && mc.level == null && marker.exists()) {
                ticks = 0;
                // (si el archivo dice "anim": solo la animación de andar y correr en llano, vista de lado, fotograma a fotograma)
                try {
                    String mode = java.nio.file.Files.readString(marker.toPath()).trim();
                    animOnly = mode.equals("anim");
                    // ("losas": suelos lisos de bloques y losas, para ver si el cuerpo se hunde; ver slabTest)
                    slabOnly = mode.equals("losas");
                    // ("acciones": comer, beber, escaleras de mano, correr y correr rápido; ver actionsTest)
                    actionsOnly = mode.equals("acciones");
                    // ("hundir": quieto junto a un borde, girando el cuerpo como al mover la cámara; ver sinkTest)
                    sinkOnly = mode.equals("hundir") || mode.equals("ballesta");
                    crossbowTest = mode.equals("ballesta");
                    stealthOnly = mode.equals("sigilo");
                } catch (java.io.IOException e) {
                    animOnly = false;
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
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (animOnly) {
            animTest(mc, server, id, player, t);
            return;
        }
        if (slabOnly) {
            slabTest(mc, server, id, player, t);
            return;
        }
        if (stealthOnly) {
            stealthTest(mc, server, id, player, t);
            return;
        }
        if (sinkOnly) {
            sinkTest(mc, server, id, player, t);
            return;
        }
        if (actionsOnly) {
            actionsTest(mc, server, id, player, t);
            return;
        }
        if (t >= 60 && t <= 140 && t % 2 == 0) {
            ComfysAnimations.LOGGER.info("[DevStepTest] t={} x={} y={} suelo={} pasos={} {}", t, String.format("%.2f", player.getX()),
                    String.format("%.2f", player.getY() - ground), player.onGround(), StepAnimator.isAnimating(player), StepAnimator.debug(player));
        }
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, -90.0f, 0.0f);
                    build(p.serverLevel());
                    ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                    if (stand != null) {
                        stand.moveTo(6.5, ground + 1.6, 5.0, 180.0f, 12.0f);
                        stand.setInvisible(true);
                        stand.setNoGravity(true);
                        p.serverLevel().addFreshEntity(stand);
                        standId = stand.getId();
                    }
                });
            }
            case 40 -> {
                player.setYRot(-90.0f);
                player.setXRot(0.0f);
                if (mc.level.getEntity(standId) != null) {
                    mc.setCameraEntity(mc.level.getEntity(standId));
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
            // Recorre el camino andando (ver "walking" abajo)
            // Parado en un escalón: un pie arriba y otro abajo
            case 140 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 6.75, ground + 0.5, 0.5, -90.0f, 0.0f));
            case 160 -> shot(mc, "escalon");
            // El caminar de siempre, para comparar: el mismo tramo
            case 165 -> {
                Config.PROCEDURAL_WALK.set(false);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, -90.0f, 0.0f));
            }
            case 230 -> Config.PROCEDURAL_WALK.set(true);
            // Parado al borde de la plataforma, con el pie derecho sobre el vacío (antes el cuerpo se hundía en el bloque)
            case 232 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 8.5, ground + 2, 0.97, -90.0f, 0.0f));
            case 238 -> shot(mc, "borde");
            case 239 -> ComfysAnimations.LOGGER.info("[DevStepTest] borde: y={} suelo={} pasos={}", String.format("%.2f", player.getY() - ground),
                    player.onGround(), StepAnimator.isAnimating(player));
            case 240 -> {
                mc.setCameraEntity(player);
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        // Andando hacia delante (como con la tecla W: con la cámara en otra entidad, Minecraft no lee las teclas de movimiento)
        if (t >= 60 && t < 130 || t >= 185 && t < 230) {
            player.zza = 1.0f;
            player.xxa = 0.0f;
        }
        if (t >= 62 && t <= 128 && t % 3 == 0) {
            shot(mc, String.format("pasos-%03d", t));
        }
        if (t >= 187 && t <= 205 && t % 3 == 0) {
            shot(mc, String.format("normal-%03d", t));
        }
        // La cámara de lado no conserva su giro: se le pone en cada tick (y el jugador mira siempre al este)
        if (t >= 40 && mc.level.getEntity(standId) instanceof ArmorStand stand) {
            stand.setYRot(180.0f);
            stand.yRotO = 180.0f;
            stand.setYHeadRot(180.0f);
            stand.yHeadRotO = 180.0f;
            stand.setXRot(12.0f);
            stand.xRotO = 12.0f;
            player.setYRot(-90.0f);
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                        player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
            }
        }
    }

    // ACCIONES (ActionAnimator y, si está Movements, su FastSprint), con una cámara de lado: comer parado y andando, beber, trepar por una escalera de mano (subir y
    // bajar), correr y correr rápido (fotograma a fotograma, y la velocidad en el log para ver que de verdad va más rápido)
    private static void actionsTest(Minecraft mc, MinecraftServer server, UUID id, LocalPlayer player, int t) {
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    p.getFoodData().setFoodLevel(8);
                    ground = p.getBlockY();
                    p.teleportTo(p.serverLevel(), 0.5, ground, 3.5, -90.0f, 0.0f);
                    // La escalera de mano: una columna de piedra (x 12) con la escalera en su cara oeste (x 11)
                    for (int y = 0; y < 9; y++) {
                        p.serverLevel().setBlockAndUpdate(new BlockPos(12, ground + y, 3), Blocks.STONE_BRICKS.defaultBlockState());
                        p.serverLevel().setBlockAndUpdate(new BlockPos(11, ground + y, 3),
                                Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.WEST));
                    }
                    actionStand = spawnCamera(p.serverLevel(), 0.5, ground + 1.1, 6.8, 6.0f);
                    ladderStand = spawnCamera(p.serverLevel(), 11.5, ground + 2.6, 7.6, 4.0f);
                    runStand = spawnCamera(p.serverLevel(), 2.0, ground + 1.0, 8.0, 4.0f);
                });
            }
            case 40 -> {
                camera(mc, actionStand);
                onServer(server, id, p -> p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 16)));
            }
            // 1) Comer parado
            case 54, 57, 60, 63, 66 -> shot(mc, "comer-" + (t - 50));
            // 2) Comer andando (la cámara sigue mirando el mismo sitio: anda despacio, comiendo)
            case 92, 98 -> shot(mc, "comer-andando-" + t);
            // 3) Beber una poción
            case 115 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, ground, 3.5, -90.0f, 0.0f);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                        net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.POTION,
                                net.minecraft.world.item.alchemy.Potions.WATER));
            });
            case 126, 134, 144, 152 -> shot(mc, "beber-" + (t - 122));
            // 4) La escalera de mano: subir (andando contra ella) y luego bajar (sin pulsar nada, se baja solo)
            case 160 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 11.5, ground, 3.5, -90.0f, 0.0f));
            case 165 -> camera(mc, ladderStand);
            case 178, 180, 182, 184, 186 -> shot(mc, "escalera-sube-" + t);
            case 205, 211 -> shot(mc, "escalera-baja-" + t);
            // 5) Correr (normal) por delante de la cámara de lado
            case 225 -> {
                camera(mc, runStand);
                onServer(server, id, p -> {
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    p.teleportTo(p.serverLevel(), -10.0, ground, 3.5, -90.0f, 0.0f);
                });
            }
            // 6) Correr rápido: corre, "suelta" la tecla y la vuelve a mantener
            case 285 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), -14.0, ground, 3.5, -90.0f, 0.0f));
            case 360 -> {
                setFastSprintHeld(null);
                mc.options.keyUp.setDown(false);
                mc.options.keyUse.setDown(false);
                mc.setCameraEntity(player);
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        // Andando (comiendo), subiendo la escalera, corriendo y corriendo rápido (W "pulsada": la usa FastSprint para saber que avanza)
        boolean walkEat = t >= 80 && t < 108;
        boolean climbUp = t >= 168 && t < 190;
        boolean sprint = t >= 230 && t < 280;
        boolean fastRun = t >= 290 && t < 350;
        boolean forward = walkEat || climbUp || sprint || fastRun;
        mc.options.keyUp.setDown(forward);
        if (forward) {
            player.zza = 1.0f;
            player.xxa = 0.0f;
            player.setSprinting(sprint || fastRun);
        }
        // La tecla de usar, mantenida mientras come y bebe (si no, Minecraft lo deja al momento)
        mc.options.keyUse.setDown(t >= 50 && t < 76 || t >= 82 && t < 108 || t >= 122 && t < 158);
        // La tecla de correr: soltada al principio de cada carrera y, en la rápida, mantenida después
        setFastSprintHeld(fastRun && t >= 296);
        if (sprint && t >= 268 && t < 280 || fastRun && t >= 330 && t < 342) {
            shot(mc, String.format("%s-%02d", sprint ? "correr" : "correr-rapido", t - (sprint ? 268 : 330)));
        }
        if ((sprint || fastRun) && t % 4 == 0) {
            ComfysAnimations.LOGGER.info("[DevStepTest] {} t={} velocidad={} bloques/tick", sprint ? "correr" : "correr-rapido", t,
                    String.format("%.3f", Math.abs(player.getX() - lastX) / 4.0));
            lastX = player.getX();
        }
        if (t == 56 || t == 128 || t == 182 || t == 208) {
            ComfysAnimations.LOGGER.info("[DevStepTest] acciones t={} usando={} {}", t, player.isUsingItem(), ActionAnimator.debug(player));
        }
        // Las cámaras de lado no conservan su giro: se les pone en cada tick (y el jugador mira siempre al este)
        if (t >= 40) {
            for (int stand : new int[] { actionStand, ladderStand, runStand }) {
                if (mc.level.getEntity(stand) instanceof ArmorStand s) {
                    s.setYRot(180.0f);
                    s.yRotO = 180.0f;
                    s.setYHeadRot(180.0f);
                    s.yHeadRotO = 180.0f;
                }
            }
            player.setYRot(-90.0f);
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                        player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
            }
        }
    }

    private static int spawnCamera(ServerLevel level, double x, double y, double z, float pitch) {
        ArmorStand stand = EntityType.ARMOR_STAND.create(level);
        if (stand == null) {
            return -1;
        }
        stand.moveTo(x, y, z, 180.0f, pitch);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        level.addFreshEntity(stand);
        return stand.getId();
    }

    private static void camera(Minecraft mc, int stand) {
        if (mc.level.getEntity(stand) != null) {
            mc.setCameraEntity(mc.level.getEntity(stand));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
    }

    // SUELOS LISOS DE LOSAS: tres pasillos elevados de 15 bloques (z 10, 14 y 18): bloques y losas de arriba alternados; todo losas de
    // abajo; baldosas de pizarra profunda con sus losas de arriba. En cada uno anda 3 s hacia el este y se queda quieto 1 s, con una
    // cámara de lado. En el log, lo que calcula cada pie y cuánto baja la cadera (no debería bajar nada: el suelo es liso)
    private static final int[] SLAB_Z = { 10, 14, 18 };
    private static final String[] SLAB_NAMES = { "bloques-losas", "losas-abajo", "baldosas" };

    private static boolean sinkOnly;
    // ("ballesta": la misma prueba, con una ballesta cargada en la mano: los brazos deben quedarse hacia delante sosteniéndola)
    private static boolean crossbowTest;
    private static int sinkStand = -1;

    // HUNDIRSE: un suelo con un borde de 1 bloque; el jugador quieto con los pies junto al borde y el cuerpo girando (como al mover la
    // cámara): la cadera no debe bajar. Luego anda por el llano y se para. Registra lo que baja la cadera (drop) y saca capturas de lado
    private static void sinkTest(Minecraft mc, MinecraftServer server, UUID id, LocalPlayer player, int t) {
        int z = 200;
        if (t == 5) {
            mc.options.hideGui = true;
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                ground = p.getBlockY();
                if (crossbowTest) {
                    net.minecraft.world.item.ItemStack bow = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CROSSBOW);
                    bow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles
                            .of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW)));
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bow);
                }
                for (int x = -2; x <= 16; x++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        p.serverLevel().setBlockAndUpdate(new BlockPos(x, ground - 1, z + dz), Blocks.STONE.defaultBlockState());
                        p.serverLevel().setBlockAndUpdate(new BlockPos(x, ground, z + dz), x <= 5 ? Blocks.GRASS_BLOCK.defaultBlockState()
                                : Blocks.AIR.defaultBlockState());
                        for (int up = 1; up <= 4; up++) {
                            p.serverLevel().setBlockAndUpdate(new BlockPos(x, ground + up, z + dz), Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                if (stand != null) {
                    stand.moveTo(6.0, ground + 1.9, z + 3.5, 180.0f, 8.0f);
                    stand.setInvisible(true);
                    stand.setNoGravity(true);
                    p.serverLevel().addFreshEntity(stand);
                    sinkStand = stand.getId();
                }
                p.teleportTo(p.serverLevel(), 6.2, ground + 1.0, z + 0.5, -90.0f, 0.0f);
            });
        }
        if (t >= 30 && mc.level.getEntity(sinkStand) instanceof ArmorStand stand) {
            if (mc.getCameraEntity() != stand) {
                mc.setCameraEntity(stand);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            stand.setYRot(180.0f);
            stand.yRotO = 180.0f;
            stand.setYHeadRot(180.0f);
            stand.yHeadRotO = 180.0f;
            stand.setXRot(8.0f);
            stand.xRotO = 8.0f;
        }
        // 40-160: quieto en el borde, girando el cuerpo 3 grados por tick (una vuelta entera en 120 ticks)
        if (t >= 40 && t < 160) {
            float yaw = -90.0f + (t - 40) * 3.0f;
            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.setYBodyRot(yaw);
            player.yBodyRotO = yaw - 3.0f;
        }
        // 170-230: anda hacia el llano (-X) y se para
        if (t == 165) {
            player.setYRot(90.0f);
            player.setYBodyRot(90.0f);
        }
        if (t >= 170 && t < 215) {
            player.zza = 1.0f;
        }
        if (t >= 40 && t < 240 && t % 3 == 0) {
            ComfysAnimations.LOGGER.info("[DevStepTest] hundir t={} x={} y-suelo={} {}", t, String.format("%.2f", player.getX()),
                    String.format("%.3f", player.getY() - (ground + 1.0)), StepAnimator.debug(player));
        }
        if (t >= 40 && t < 240 && t % 10 == 0) {
            shot(mc, "hundir-" + t);
        }
        if (t == 245) {
            mc.setCameraEntity(player);
            mc.options.hideGui = false;
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    private static void slabTest(Minecraft mc, MinecraftServer server, UUID id, LocalPlayer player, int t) {
        if (t == 5) {
            mc.options.hideGui = true;
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                ground = p.getBlockY();
                buildSlabFloors(p.serverLevel());
                for (int i = 0; i < SLAB_Z.length; i++) {
                    ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                    if (stand != null) {
                        stand.moveTo(6.0, ground + 2.4, SLAB_Z[i] + 4.5, 180.0f, 12.0f);
                        stand.setInvisible(true);
                        stand.setNoGravity(true);
                        p.serverLevel().addFreshEntity(stand);
                        SLAB_STANDS[i] = stand.getId();
                    }
                }
            });
        }
        for (int i = 0; i < SLAB_Z.length; i++) {
            int start = 40 + i * 95;
            int strip = i;
            double top = i == 1 ? ground + 0.5 : ground + 1.0;
            if (t == start) {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, top, SLAB_Z[strip] + 0.5, -90.0f, 0.0f));
                if (mc.level.getEntity(SLAB_STANDS[i]) != null) {
                    mc.setCameraEntity(mc.level.getEntity(SLAB_STANDS[i]));
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
            boolean walking = t >= start + 10 && t < start + 70;
            if (walking) {
                player.zza = 1.0f;
                player.xxa = 0.0f;
            }
            if (t >= start + 10 && t < start + 90 && t % 2 == 0) {
                ComfysAnimations.LOGGER.info("[DevStepTest] {} t={} {} x={} y-suelo={} {}", SLAB_NAMES[i], t - start, walking ? "andando" : "quieto",
                        String.format("%.2f", player.getX()), String.format("%.3f", player.getY() - top), StepAnimator.debug(player));
            }
            if (t >= start + 20 && t < start + 90 && (t - start) % 10 == 0) {
                shot(mc, "losas-" + SLAB_NAMES[i] + "-" + (t - start));
            }
            if (t >= start && t < start + 95 && mc.level.getEntity(SLAB_STANDS[i]) instanceof ArmorStand stand) {
                stand.setYRot(180.0f);
                stand.yRotO = 180.0f;
                stand.setYHeadRot(180.0f);
                stand.yHeadRotO = 180.0f;
                stand.setXRot(12.0f);
                stand.xRotO = 12.0f;
                player.setYRot(-90.0f);
                if (mc.getConnection() != null) {
                    mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                            player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
                }
            }
        }
        if (t == 40 + SLAB_Z.length * 95) {
            mc.setCameraEntity(player);
            mc.options.hideGui = false;
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    private static void buildSlabFloors(ServerLevel level) {
        BlockState topSlab = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        BlockState bottomSlab = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState tiles = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState tileSlab = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        for (int x = -1; x <= 15; x++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean even = (x + dz) % 2 == 0;
                level.setBlockAndUpdate(new BlockPos(x, ground, SLAB_Z[0] + dz), even ? Blocks.STONE_BRICKS.defaultBlockState() : topSlab);
                level.setBlockAndUpdate(new BlockPos(x, ground, SLAB_Z[1] + dz), bottomSlab);
                level.setBlockAndUpdate(new BlockPos(x, ground, SLAB_Z[2] + dz), even ? tiles : tileSlab);
            }
        }
    }

    // Solo la animación: en llano (z 3,5, lejos del recorrido), andando y luego corriendo hacia el este por delante de una cámara de lado.
    // Una captura por tick durante un ciclo de pasos de cada uno ("anim-andar-NN" y "anim-correr-NN")
    private static void animTest(Minecraft mc, MinecraftServer server, UUID id, LocalPlayer player, int t) {
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    p.teleportTo(p.serverLevel(), -6.0, ground, 3.5, -90.0f, 0.0f);
                    ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                    if (stand != null) {
                        stand.moveTo(2.0, ground + 1.0, 7.5, 180.0f, 4.0f);
                        stand.setInvisible(true);
                        stand.setNoGravity(true);
                        p.serverLevel().addFreshEntity(stand);
                        standId = stand.getId();
                    }
                });
            }
            case 40 -> {
                if (mc.level.getEntity(standId) != null) {
                    mc.setCameraEntity(mc.level.getEntity(standId));
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
            case 100 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), -9.0, ground, 3.5, -90.0f, 0.0f));
            case 160 -> {
                mc.setCameraEntity(player);
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        boolean walking = t >= 45 && t < 95;
        boolean sprinting = t >= 105 && t < 155;
        if (walking || sprinting) {
            player.zza = 1.0f;
            player.xxa = 0.0f;
            player.setSprinting(sprinting);
        }
        // (pasa por delante de la cámara a mitad de cada tramo)
        if (t >= 70 && t < 82) {
            shot(mc, String.format("anim-andar-%02d", t - 70));
        }
        if (t >= 128 && t < 140) {
            shot(mc, String.format("anim-correr-%02d", t - 128));
        }
        if (t >= 40 && mc.level.getEntity(standId) instanceof ArmorStand stand) {
            stand.setYRot(180.0f);
            stand.yRotO = 180.0f;
            stand.setYHeadRot(180.0f);
            stand.yHeadRotO = 180.0f;
            stand.setXRot(4.0f);
            stand.xRotO = 4.0f;
            player.setYRot(-90.0f);
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                        player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
            }
        }
    }

    // El recorrido hacia el este: una losa (x 3), escaleras de subida (x 6 y 7), plataforma (x 8 y 9), escaleras de bajada (x 10 y 11)
    private static void build(ServerLevel level) {
        BlockState block = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState up = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
        BlockState down = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
        for (int z = -1; z <= 0; z++) {
            level.setBlockAndUpdate(new BlockPos(3, ground, z), Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            level.setBlockAndUpdate(new BlockPos(6, ground, z), up);
            level.setBlockAndUpdate(new BlockPos(7, ground, z), block);
            level.setBlockAndUpdate(new BlockPos(7, ground + 1, z), up);
            for (int x = 8; x <= 9; x++) {
                level.setBlockAndUpdate(new BlockPos(x, ground, z), block);
                level.setBlockAndUpdate(new BlockPos(x, ground + 1, z), block);
            }
            level.setBlockAndUpdate(new BlockPos(10, ground, z), block);
            level.setBlockAndUpdate(new BlockPos(10, ground + 1, z), down);
            level.setBlockAndUpdate(new BlockPos(11, ground, z), down);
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

    // La tecla de correr "mantenida" para el correr rápido de Comfy's Movements (FastSprint.devHeld), si está: por reflexión, porque
    // Animations no depende de Movements
    private static void setFastSprintHeld(Boolean held) {
        try {
            java.lang.reflect.Field field = Class.forName("com.comfyghoster.comfysmovements.client.FastSprint").getDeclaredField("devHeld");
            field.setAccessible(true);
            field.set(null, held);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            // (sin Movements: no hay correr rápido)
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysanimations-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.debug("[DevStepTest] {}", message.getString()));
    }
}
