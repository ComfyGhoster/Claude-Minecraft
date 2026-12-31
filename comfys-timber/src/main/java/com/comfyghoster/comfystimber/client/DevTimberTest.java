package com.comfyghoster.comfystimber.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfystimber.ChopStatePayload;
import com.comfyghoster.comfystimber.ComfysTimber;
import com.comfyghoster.comfystimber.FallingTreeEntity;
import com.comfyghoster.comfystimber.StumpBlock;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con run/comfystimber-test.txt): mundo plano en supervivencia con un roble y un abeto
// gigante (2x2). El jugador, con hacha de hierro, mantiene el botón de atacar mirando el tronco: capturas de la muesca (etapas 2 y 4), del
// árbol a mitad de la caída, tras caer (botines y tocón); luego lo mismo con el abeto. En el log: hachazos, etapas, botines y tocón
@EventBusSubscriber(modid = ComfysTimber.MODID, value = Dist.CLIENT)
public final class DevTimberTest {
    private static final String WORLD = "comfystimber-test";
    private static int ticks = -1;
    private static int hits;
    private static int felledAt = -1;
    private static int landedAt = -1;
    private static int tree = 0;
    private static boolean shot2;
    private static boolean shot4;
    private static int doneAt = -1;

    private DevTimberTest() {
    }

    static void onState(ChopStatePayload p) {
        if (ticks < 0) {
            return;
        }
        if (p.stage() > 0) {
            hits++;
        }
        ComfysTimber.LOGGER.info("[DevTimberTest] árbol {} tick {} estado {} etapa {} cara {}", tree, ticks, p.pos().toShortString(), p.stage(),
                p.face());
        Minecraft mc = Minecraft.getInstance();
        if (p.stage() == 2 && !shot2) {
            shot2 = true;
            shot(mc, "muesca-2-" + tree);
        } else if (p.stage() == 4 && !shot4) {
            shot4 = true;
            shot(mc, "muesca-4-" + tree);
        } else if (p.stage() == 0) {
            felledAt = ticks;
            mc.options.keyAttack.setDown(false);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (p.stage() < 0) {
            ComfysTimber.LOGGER.info("[DevTimberTest] el servidor dijo que NO es un árbol talable");
        }
    }

    static void onLanded() {
        if (ticks >= 0) {
            landedAt = ticks;
            ComfysTimber.LOGGER.info("[DevTimberTest] árbol {} golpea el suelo en el tick {} ({} ticks de caída)", tree, ticks, ticks - felledAt);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfystimber-test.txt").exists()) {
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
        if (t == 5) {
            onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                p.setGameMode(GameType.SURVIVAL);
                level.setDayTime(6000L);
                for (int x = -8; x <= 24; x++) {
                    for (int z = -6; z <= 20; z++) {
                        for (int y = -60; y <= -20; y++) {
                            level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
                for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(-30, -70, -30, 50, 20, 50))) {
                    if (e instanceof ItemEntity || e instanceof FallingTreeEntity) {
                        e.discard();
                    }
                }
                place(level, TreeFeatures.OAK, new BlockPos(0, -60, 5));
                place(level, TreeFeatures.MEGA_SPRUCE, new BlockPos(14, -60, 5));
                p.getInventory().clearContent();
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                p.setHealth(p.getMaxHealth());
                p.teleportTo(level, 0.5, -60.0, 1.0, 0.0f, 18.0f);
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 30) {
            shot(mc, "antes-0");
            mc.options.keyAttack.setDown(true);
        }
        if (t > 30 && t % 40 == 0 && felledAt < 0) {
            net.minecraft.world.phys.HitResult hr = mc.hitResult;
            ComfysTimber.LOGGER.info("[DevTimberTest] t{} ataque={} mira={} intercepta={}", t, mc.options.keyAttack.isDown(), hr,
                    hr instanceof net.minecraft.world.phys.BlockHitResult b ? ChopClient.intercepts(b.getBlockPos()) + " " + ChopClient.why(b.getBlockPos()) : "-");
        }
        if (t > 30 && felledAt < 0 && tree == 0 && t % 20 == 0) {
            mc.options.keyAttack.setDown(true);
        }
        if (felledAt > 0 && t == felledAt + 24) {
            shot(mc, "cayendo-" + tree);
        }
        if (landedAt > 0 && t == landedAt + 2) {
            shot(mc, "golpe-" + tree);
        }
        if (landedAt > 0 && t == landedAt + 40) {
            shot(mc, "despues-" + tree);
            int items = mc.level.getEntitiesOfClass(ItemEntity.class, mc.player.getBoundingBox().inflate(30)).size();
            BlockPos base = tree == 0 ? new BlockPos(0, -60, 5) : new BlockPos(14, -60, 5);
            ComfysTimber.LOGGER.info("[DevTimberTest] árbol {}: {} hachazos con muesca; {} montones de objetos en el suelo; base={} (tocón={})", tree,
                    hits, items, mc.level.getBlockState(base).getBlock().getName().getString(),
                    mc.level.getBlockState(base).getBlock() instanceof StumpBlock);
            if (tree == 0) {
                // Ahora el abeto gigante
                tree = 1;
                hits = 0;
                felledAt = -1;
                landedAt = -1;
                shot2 = false;
                shot4 = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 15.0, -60.0, 1.0, 0.0f, 18.0f));
                doneAt = t + 15;
            } else {
                doneAt = -2;
            }
        }
        if (tree == 1 && doneAt > 0 && t == doneAt) {
            shot(mc, "antes-1");
            mc.options.keyAttack.setDown(true);
        }
        if (tree == 1 && felledAt < 0 && doneAt > 0 && t > doneAt && t % 20 == 0) {
            mc.options.keyAttack.setDown(true);
        }
        if ((doneAt == -2 || t > 1600) && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            ComfysTimber.LOGGER.info("[DevTimberTest] fin (tick {})", t);
            mc.stop();
        }
    }

    private static void place(ServerLevel level, ResourceKey<ConfiguredFeature<?, ?>> key, BlockPos pos) {
        boolean ok = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolderOrThrow(key).value()
                .place(level, level.getChunkSource().getGenerator(), level.random, pos);
        ComfysTimber.LOGGER.info("[DevTimberTest] árbol {} en {}: {}", key.location(), pos.toShortString(), ok);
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystimber-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysTimber.LOGGER.info("[DevTimberTest] {}", message.getString()));
    }
}
