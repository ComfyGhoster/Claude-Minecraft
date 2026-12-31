package com.comfyghoster.comfysgore.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysgore.ComfysGore;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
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

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfysgore-test.txt): abre un mundo plano, pone unas
// criaturas quietas delante de un muro, las golpea, las mata y hace daño al jugador, sacando capturas de cada cosa:
// sangre al golpear, explosión al morir, manchas en el suelo y la pared, y sangre en la pantalla
public final class DevGoreTest {
    private static final String WORLD = "comfysgore-test";
    private static int ticks = -1;
    private static final List<UUID> MOBS = new ArrayList<>();

    private DevGoreTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysgore-test.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        switch (t) {
            case 5 -> {
                onServer(server, id, DevGoreTest::setUp);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            // Golpes (con la fuerza de un jugador) a la vaca, al zombi y a la araña
            case 60 -> hurt(server, id, 0, 5.0f);
            case 61 -> hurt(server, id, 1, 5.0f);
            case 62 -> hurt(server, id, 2, 6.0f);
            case 64 -> shot(mc, "1-golpe");
            case 67 -> shot(mc, "2-golpe-gotas-cayendo");
            // Muerte de la vaca
            case 90 -> hurt(server, id, 0, 100.0f);
            case 92 -> shot(mc, "3-muerte-estallido");
            case 96 -> shot(mc, "4-muerte-spray");
            case 104 -> shot(mc, "5-muerte-cayendo");
            // Mueren los demás: zombi, araña, cerdo, esqueleto (polvo de hueso), creeper (verde)
            case 130 -> {
                for (int i = 1; i < 6; i++) {
                    hurt(server, id, i, 100.0f);
                }
            }
            case 134 -> shot(mc, "6-muertes-varias");
            case 200 -> {
                mc.player.setXRot(38.0f);
            }
            case 206 -> shot(mc, "7-manchas-suelo");
            case 210 -> {
                mc.player.setXRot(10.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 216 -> shot(mc, "8-manchas-tercera");
            case 220 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(server, id, p -> p.setGameMode(GameType.SURVIVAL));
            }
            // Daño al jugador: sangre en la pantalla
            case 230 -> onServer(server, id, p -> p.hurt(p.damageSources().generic(), 4.0f));
            case 234 -> shot(mc, "9-pantalla");
            case 250 -> onServer(server, id, p -> p.hurt(p.damageSources().generic(), 11.0f));
            case 254 -> shot(mc, "10-pantalla-vida-baja");
            case 290 -> shot(mc, "11-pantalla-escurriendo");
            case 300 -> {
                ComfysGore.LOGGER.info("[GoreTest] fin: gotas={}, manchas={}, sangre en pantalla={}", GoreFx.dropCount(), Stains.count(),
                        ScreenBlood.count());
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Un mundo con un muro de piedra al fondo y las criaturas sin cerebro (no se mueven ni atacan) en fila
    private static void setUp(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        p.setGameMode(GameType.CREATIVE);
        p.setHealth(p.getMaxHealth());
        level.setDayTime(6000L);
        level.getServer().getWorldData().setDifficulty(Difficulty.NORMAL);
        for (int x = -7; x <= 7; x++) {
            for (int y = -60; y < -57; y++) {
                level.setBlock(new BlockPos(x, y, 7), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }
        // Un escalón de losa para ver que las manchas se recortan en los bordes
        for (int x = -2; x <= 0; x++) {
            level.setBlock(new BlockPos(x, -60, 5), Blocks.SMOOTH_STONE_SLAB.defaultBlockState(), 2);
        }
        MOBS.clear();
        spawn(level, EntityType.COW, -1.5, 4.5);
        spawn(level, EntityType.ZOMBIE, 1.5, 4.0);
        spawn(level, EntityType.SPIDER, 4.0, 5.0);
        spawn(level, EntityType.PIG, -4.0, 4.0);
        spawn(level, EntityType.SKELETON, 0.0, 6.0);
        spawn(level, EntityType.CREEPER, -3.0, 6.0);
        p.teleportTo(level, 0.5, -60.0, 0.5, 0.0f, 18.0f);
    }

    private static void spawn(ServerLevel level, EntityType<? extends Mob> type, double x, double z) {
        Mob mob = type.create(level);
        if (mob == null) {
            return;
        }
        mob.moveTo(x, -60.0, z, 180.0f, 0.0f);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        // Que el sol no queme a los no muertos
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        level.addFreshEntity(mob);
        MOBS.add(mob.getUUID());
    }

    private static void hurt(MinecraftServer server, UUID id, int index, float amount) {
        onServer(server, id, p -> {
            if (index < MOBS.size() && p.serverLevel().getEntity(MOBS.get(index)) instanceof Mob mob) {
                mob.invulnerableTime = 0;
                mob.hurt(p.damageSources().playerAttack(p), amount);
            }
        });
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        ComfysGore.LOGGER.info("[GoreTest] captura {}: fps={}, gotas={}, manchas={}, pantalla={}", name, mc.getFps(), GoreFx.dropCount(), Stains.count(), ScreenBlood.count());
        Screenshot.grab(mc.gameDirectory, "comfysgore-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
