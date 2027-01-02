package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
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
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-contorno.txt. El CONTORNO BLANCO de los enemigos a tu alcance:
// de día, de noche, de noche junto a una luz, en primera persona, y con el efecto Brillo de verdad (ese no se atenúa).
// Capturas: run/screenshots/comfyscombat-contorno-*.png
public final class DevOutlineTest {
    private static final String WORLD = "comfyscombat-aviso";
    private static int ticks = -1;

    private DevOutlineTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-contorno.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        int t = ++ticks;
        UUID id = player.getUUID();
        player.setYRot(0.0f);
        player.setXRot(8.0f);
        switch (t) {
            case 40 -> onServer(server, id, p -> {
                p.setGameMode(GameType.CREATIVE);
                p.getInventory().clearContent();
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                for (net.minecraft.world.entity.Entity e : p.serverLevel().getAllEntities()) {
                    if (e instanceof Mob) {
                        e.discard();
                    }
                }
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.serverLevel().setDayTime(6000L);
                Mob mob = EntityType.HUSK.create(p.serverLevel());
                mob.moveTo(0.5, p.getY(), 2.8, 180.0f, 0.0f);
                mob.setNoAi(true);
                mob.setPersistenceRequired();
                p.serverLevel().addFreshEntity(mob);
            });
            case 100 -> shot(mc, "1-dia");
            case 101 -> onServer(server, id, p -> p.serverLevel().setDayTime(18000L));
            case 180 -> shot(mc, "2-noche");
            case 181 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 200 -> shot(mc, "3-noche-tercera");
            case 201 -> onServer(server, id, p -> p.serverLevel().getAllEntities().forEach(e -> {
                if (e instanceof Mob) {
                    e.setGlowingTag(true);
                }
            }));
            case 220 -> shot(mc, "4-noche-brillo-de-verdad");
            case 221 -> onServer(server, id, p -> {
                p.serverLevel().getAllEntities().forEach(e -> e.setGlowingTag(false));
                p.serverLevel().setBlockAndUpdate(p.blockPosition().west(2), net.minecraft.world.level.block.Blocks.GLOWSTONE.defaultBlockState());
            });
            case 290 -> shot(mc, "5-noche-con-luz");
            case 291 -> onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(p.blockPosition().west(2), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()));
            // LO QUE ESTÁ DELANTE TAPA EL CONTORNO: el Atlas en las manos (si está el mod), la espada, una valla y el agua (esta no lo tapa)
            case 296 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(server, id, p -> {
                    p.serverLevel().setDayTime(6000L);
                    p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"))));
                });
            }
            case 360 -> shot(mc, "6-atlas");
            // (y en tercera persona: la página del mapa cerraba el juego al borrar el contorno por detrás del cuerpo)
            case 361 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 385 -> shot(mc, "9-atlas-tercera");
            case 386 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 400 -> shot(mc, "9-atlas-frente");
            case 401 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 402 -> onServer(server, id, p -> {
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                p.serverLevel().setBlockAndUpdate(p.blockPosition().south(1), net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState());
            });
            case 430 -> shot(mc, "7-valla");
            case 431 -> onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(p.blockPosition().south(1), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState()));
            case 440 -> shot(mc, "8-agua");
            case 441 -> onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(p.blockPosition().south(1), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()));
            case 450 -> mc.stop();
            default -> {
            }
        }
    }

    private static void shot(Minecraft mc, String name) {
        ComfysCombat.LOGGER.info("[DevOutlineTest] {}: contorno {}", name, OutlineLight.outline());
        Screenshot.grab(mc.gameDirectory, "comfyscombat-contorno-" + name + ".png", mc.getMainRenderTarget(), m -> { });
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
