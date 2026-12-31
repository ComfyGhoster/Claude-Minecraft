package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.lang.reflect.Field;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.ServerRush;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-embestida.txt. LA EMBESTIDA CARGADA:
// cada escena corre rápido (Comfy's Movements: FastSprint.devHeld), mantiene el clic (carga), suelta delante de un zombi que tiene una pared
// detrás (golpe, empujón, estampado y aturdido) y hace capturas. Escenas: espada en 3ª persona (de espaldas), espada en 1ª persona,
// espada de frente, hacha, escudo y pala. Luego: un CLIC CORTO corriendo rápido (debe salir el combo normal) y PICAR con pala sin correr
// (el bloque debe romperse). Capturas en run/screenshots/comfyscombat-embestida-*.png y resultados en el registro ("[DevRushTest]")
public final class DevRushTest {
    private static final String WORLD = "comfyscombat-embestida";
    private static final int SCENE = 90;
    private static int ticks = -1;
    private static int sceneIndex;
    private static int base;
    private static UUID zombieId;
    private static int groundY;

    // (side = de perfil: el cuerpo girado 90° respecto a la cámara, para ver bien la pose)
    private record Scene(String name, Item item, Item offhand, CameraType camera, boolean side) {
    }

    private static final Scene[] SCENES = {
            new Scene("espada", Items.DIAMOND_SWORD, Items.AIR, CameraType.THIRD_PERSON_BACK, false),
            new Scene("espada-perfil", Items.DIAMOND_SWORD, Items.AIR, CameraType.THIRD_PERSON_BACK, true),
            new Scene("espada-1p", Items.DIAMOND_SWORD, Items.AIR, CameraType.FIRST_PERSON, false),
            new Scene("hacha-perfil", Items.DIAMOND_AXE, Items.AIR, CameraType.THIRD_PERSON_BACK, true),
            new Scene("hacha-1p", Items.DIAMOND_AXE, Items.AIR, CameraType.FIRST_PERSON, false),
            new Scene("escudo-perfil", Items.AIR, Items.SHIELD, CameraType.THIRD_PERSON_BACK, true),
            new Scene("escudo-1p", Items.AIR, Items.SHIELD, CameraType.FIRST_PERSON, false),
            new Scene("pala-perfil", Items.DIAMOND_SHOVEL, Items.AIR, CameraType.THIRD_PERSON_BACK, true),
            new Scene("pala-1p", Items.DIAMOND_SHOVEL, Items.AIR, CameraType.FIRST_PERSON, false) };

    private DevRushTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-embestida.txt").exists()) {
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
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t == 5) {
            onServer(server, id, p -> {
                server.setDifficulty(Difficulty.EASY, true);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 600, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 20 * 600, 1, false, false));
                p.serverLevel().setDayTime(6000L);
                groundY = (int) Math.floor(p.getY());
            });
            return;
        }
        if (t < 30) {
            return;
        }
        if (sceneIndex < SCENES.length) {
            scene(mc, server, player, id, t);
            return;
        }
        extras(mc, server, player, id, t);
    }

    private static void scene(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int t) {
        if (base == 0) {
            base = t;
        }
        int s = t - base;
        Scene scene = SCENES[sceneIndex];
        String name = scene.name();
        if (s == 0) {
            setFast(null);
            mc.options.keyUp.setDown(false);
            mc.options.keyAttack.setDown(false);
            onServer(server, id, p -> {
                clearArea(p);
                p.teleportTo(p.serverLevel(), 0.5, groundY, -40.5, 0.0f, 0.0f);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(scene.item()));
                p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(scene.offhand()));
                p.getFoodData().setFoodLevel(20);
            });
            mc.options.setCameraType(scene.camera());
        }
        if (s >= 1 && s < 70) {
            player.setYRot(0.0f);
            player.setXRot(scene.camera() == CameraType.FIRST_PERSON ? 8.0f : 12.0f);
            if (scene.side()) {
                player.yBodyRot = -90.0f;
                player.yBodyRotO = -90.0f;
                player.yHeadRot = -90.0f;
                player.yHeadRotO = -90.0f;
            }
        }
        switch (s) {
            case 5 -> {
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 7 -> {
                mc.options.keySprint.setDown(false);
                setFast(false);
            }
            case 9 -> setFast(true);
            case 14 -> {
                ComfysCombat.LOGGER.info("[DevRushTest] {}: corriendo={} rapido={}", name, player.isSprinting(),
                        MovementsCompat.isFastSprinting(player));
                mc.options.keyAttack.setDown(true);
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case 26 -> {
                ComfysCombat.LOGGER.info("[DevRushTest] {}: estado al cargar = {}", name, RushController.debugState());
                shot(mc, name + "-1-carga");
            }
            case 40 -> shot(mc, name + "-2-carga-llena");
            case 41 -> {
                // El zombi delante (a ~4 bloques de donde se suelta) con una pared detrás
                double z = player.getZ();
                onServer(server, id, p -> placeTarget(p, z + 4.6, z + 7.4));
            }
            case 43 -> mc.options.keyAttack.setDown(false);
            case 45 -> shot(mc, name + "-3-embestida");
            case 48 -> shot(mc, name + "-4-golpe");
            case 53 -> {
                mc.options.keyUp.setDown(false);
                setFast(null);
                shot(mc, name + "-5-pared");
            }
            case 64 -> shot(mc, name + "-6-aturdido");
            case 75 -> ComfysCombat.LOGGER.info("[DevRushTest] {}: embestidas={} golpes={} estampados={}", name, ServerRush.STATS[0],
                    ServerRush.STATS[1], ServerRush.STATS[2]);
            default -> {
            }
        }
        if (s >= SCENE) {
            sceneIndex++;
            base = 0;
        }
    }

    // Después de las escenas: el clic corto corriendo rápido y picar sin correr
    private static void extras(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int t) {
        if (base == 0) {
            base = t;
        }
        int s = t - base;
        switch (s) {
            case 0 -> {
                onServer(server, id, p -> {
                    clearArea(p);
                    p.teleportTo(p.serverLevel(), 0.5, groundY, -40.5, 0.0f, 0.0f);
                    p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                    p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 5 -> {
                player.setYRot(0.0f);
                player.setXRot(10.0f);
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 7 -> {
                mc.options.keySprint.setDown(false);
                setFast(false);
            }
            case 9 -> setFast(true);
            case 14 -> {
                mc.options.keyAttack.setDown(true);
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case 16 -> mc.options.keyAttack.setDown(false);
            case 17, 18, 19, 20 -> ComfysCombat.LOGGER.info("[DevRushTest] clic corto: tick {} embestida={} combo ocupado={} brazo={}", s,
                    RushController.debugState(), FistController.isBusy(), player.swinging);
            case 26 -> {
                mc.options.keyUp.setDown(false);
                setFast(null);
            }
            // Para comparar: el mismo clic corto quieto y sin correr
            case 32 -> {
                mc.options.keyAttack.setDown(true);
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case 34 -> mc.options.keyAttack.setDown(false);
            case 33, 35, 36 -> ComfysCombat.LOGGER.info("[DevRushTest] clic corto SIN correr: tick {} embestida={} combo ocupado={} brazo={}",
                    s, RushController.debugState(), FistController.isBusy(), player.swinging);
            case 40 -> {
                // Picar con pala, quieto y sin correr, el bloque de delante
                onServer(server, id, p -> {
                    p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 60.0f);
                    p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SHOVEL));
                });
            }
            case 45 -> {
                player.setYRot(0.0f);
                player.setXRot(60.0f);
                mc.mouseHandler.grabMouse();
                ComfysCombat.LOGGER.info("[DevRushTest] picar: mira={} raton atrapado={}", mc.hitResult, mc.mouseHandler.isMouseGrabbed());
                mc.options.keyAttack.setDown(true);
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case 75 -> {
                mc.options.keyAttack.setDown(false);
                onServer(server, id, p -> {
                    BlockPos below = BlockPos.containing(0.5, groundY - 1, 1.5);
                    ComfysCombat.LOGGER.info("[DevRushTest] picar: bloque delante ahora = {} / {}", p.level().getBlockState(below),
                            p.level().getBlockState(below.north()));
                });
                ComfysCombat.LOGGER.info("[DevRushTest] picar: estado embestida = {}", RushController.debugState());
            }
            case 90 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // El zombi (quieto, sin atacar) y la pared de piedra detrás
    private static void placeTarget(ServerPlayer p, double zombieZ, double wallZ) {
        var level = p.serverLevel();
        int wz = (int) Math.floor(wallZ);
        for (int x = -3; x <= 3; x++) {
            for (int y = 0; y < 3; y++) {
                level.setBlockAndUpdate(new BlockPos(x, groundY + y, wz), Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        Zombie zombie = EntityType.HUSK.create(level); // (un husk: no se quema al sol)
        if (zombie != null) {
            zombie.moveTo(0.5, groundY, zombieZ, 180.0f, 0.0f);
            zombie.setYHeadRot(180.0f);
            zombie.setYBodyRot(180.0f);
            zombie.setSilent(true);
            zombie.setPersistenceRequired();
            zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200.0);
            zombie.setHealth(200.0f);
            zombie.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 30, 5, false, false));
            level.addFreshEntity(zombie);
            zombieId = zombie.getUUID();
        }
    }

    private static void clearArea(ServerPlayer p) {
        var level = p.serverLevel();
        if (zombieId != null && level.getEntity(zombieId) != null) {
            level.getEntity(zombieId).discard();
        }
        for (int z = -45; z <= 30; z++) {
            for (int x = -3; x <= 3; x++) {
                for (int y = 0; y < 3; y++) {
                    BlockPos pos = new BlockPos(x, groundY + y, z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    // FastSprint.devHeld de Comfy's Movements (la tecla de correr "sostenida"), por reflexión
    private static void setFast(Boolean held) {
        try {
            Field field = Class.forName("com.comfyghoster.comfysmovements.client.FastSprint").getDeclaredField("devHeld");
            field.setAccessible(true);
            field.set(null, held);
        } catch (ReflectiveOperationException e) {
            ComfysCombat.LOGGER.info("[DevRushTest] sin Movements: {}", e.toString());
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
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-embestida-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevRushTest] {}", message.getString()));
    }
}
