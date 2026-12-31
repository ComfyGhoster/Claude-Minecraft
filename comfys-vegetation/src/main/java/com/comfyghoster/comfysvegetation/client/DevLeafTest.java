package com.comfyghoster.comfysvegetation.client;

import java.io.File;

import com.comfyghoster.comfysvegetation.ComfysVegetation;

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

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfysvegetation-hojas.txt. Construye un árbol (tronco y copa de
// hojas), y prueba en supervivencia: entrar andando por el lado de las hojas, escalar dentro con Espacio hasta la copa, quedarse
// de pie encima y bajar agachado. Posiciones en logs/latest.log ("[DevLeafTest]") y capturas en run/screenshots
public final class DevLeafTest {
    private static int ticks = -1;
    private static int ground;
    private static int zombieId = -1;

    private DevLeafTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysvegetation-hojas.txt").exists()) {
                ticks = 0;
                open(mc);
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
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    // Árbol en (0, 0, 5): tronco de 6 y copa de hojas (y 1 a 7)
                    for (int y = 0; y < 6; y++) {
                        p.serverLevel().setBlockAndUpdate(new BlockPos(0, ground + y, 5), Blocks.OAK_LOG.defaultBlockState());
                    }
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            for (int y = 1; y <= 7; y++) {
                                BlockPos pos = new BlockPos(dx, ground + y, 5 + dz);
                                if (p.serverLevel().getBlockState(pos).isAir()
                                        && Math.abs(dx) + Math.abs(dz) + Math.max(0, y - 4) <= 4) {
                                    p.serverLevel().setBlockAndUpdate(pos, Blocks.OAK_LEAVES.defaultBlockState()
                                            .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                                }
                            }
                        }
                    }
                    p.teleportTo(p.serverLevel(), 1.5, ground, 1.5, 0.0f, 10.0f);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
            }
            // Andar hacia las hojas (a la altura de la copa): tiene que atravesarlas
            case 20 -> mc.options.keyUp.setDown(true);
            case 24, 34 -> log(player, "andando hacia las hojas");
            case 38 -> mc.options.keyUp.setDown(false);
            case 50 -> {
                log(player, "parado dentro de la copa");
                shot(mc, "hojas-dentro");
            }
            // Dentro: subir con Espacio
            case 62 -> mc.options.keyJump.setDown(true);
            case 80, 100, 120 -> log(player, "subiendo con Espacio");
            case 130 -> shot(mc, "hojas-subiendo");
            case 150 -> {
                mc.options.keyJump.setDown(false);
                log(player, "soltó Espacio (¿encima de la copa?)");
            }
            case 170 -> log(player, "esperando encima: no tiene que hundirse");
            case 172 -> shot(mc, "hojas-encima");
            // Agachado: se hunde y baja por dentro
            case 175 -> mc.options.keyShift.setDown(true);
            case 195, 215 -> log(player, "agachado: tiene que estar bajando");
            case 235 -> {
                mc.options.keyShift.setDown(false);
                log(player, "fin (¿vida intacta?)");
                shot(mc, "hojas-bajando");
            }
            case 240 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 1.5, ground + 30, 5.5, 0.0f, 20.0f);
                net.minecraft.world.entity.monster.Zombie z = net.minecraft.world.entity.EntityType.ZOMBIE.create(p.serverLevel());
                z.moveTo(-1.5, ground + 30, 5.5, 0.0f, 0.0f);
                z.setNoAi(true);
                z.setPersistenceRequired();
                p.serverLevel().addFreshEntity(z);
                zombieId = z.getId();
            });
            case 262, 272, 285, 300, 330 -> {
                log(player, "cayendo 30 bloques sobre las hojas");
                if (mc.level.getEntity(zombieId) != null) {
                    ComfysVegetation.LOGGER.info("[DevLeafTest] zombi: y={} vida={}", mc.level.getEntity(zombieId).getY(), ((net.minecraft.world.entity.LivingEntity) mc.level.getEntity(zombieId)).getHealth());
                }
            }
            // Los 7 arbolitos, en fila delante
            case 335 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 15.5, ground, -4.5, 0.0f, 0.0f);
                int i = 0;
                for (com.comfyghoster.comfysvegetation.TreeTypes type : com.comfyghoster.comfysvegetation.TreeTypes.values()) {
                    String where = (i * 5) + " " + ground + " 12";
                    p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack().withSuppressedOutput(), "place feature comfysvegetation:" + type.id + "_small_tree " + where);
                    p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack(), "place feature comfysvegetation:" + type.id + "_bush " + (i * 5 + 2) + " " + ground + " 9");
                    i++;
                }
            });
            case 345 -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                player.setYRot(0.0f);
                player.setXRot(10.0f);
            }
            case 352 -> shot(mc, "arbolitos");
            case 354 -> {
                player.setYRot(0.0f);
            }
            case 275 -> shot(mc, "hojas-caida");
            case 356 -> {
                mc.options.hideGui = false;
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            }
            default -> {
            }
        }
    }

    private static void log(LocalPlayer player, String what) {
        ComfysVegetation.LOGGER.info("[DevLeafTest] {}: y={} (suelo {}) z={} vida={}", what, String.format("%.2f", player.getY()), ground,
                String.format("%.2f", player.getZ()), player.getHealth());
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

    private static void open(Minecraft mc) {
        if (mc.getLevelSource().levelExists("comfysvegetation-hojas")) {
            mc.createWorldOpenFlows().openWorld("comfysvegetation-hojas", () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings("comfysvegetation-hojas", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("comfysvegetation-hojas", settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysvegetation-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysVegetation.LOGGER.info("[DevLeafTest] {}", message.getString()));
    }
}
