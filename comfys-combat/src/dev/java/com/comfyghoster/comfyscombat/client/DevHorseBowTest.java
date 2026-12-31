package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.CombatFx;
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
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-arcocaballo.txt. En un mundo plano, de día y a cámara lenta, un
// zombi quieto con espada delante del jugador; entre los dos salen un parry, un choque de armas, un bloqueo con espada, uno a puño y una
// guardia rota (CombatFx), con capturas de cada uno en run/screenshots/comfyscombat-choque-*.png
public final class DevHorseBowTest {
    private static final String WORLD = "comfyscombat-arcocaballo";
    private static int ticks = -1;
    private static UUID zombieId;

    private DevHorseBowTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfyscombat-arcocaballo.txt").exists()) {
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
        if (t >= 40 && t < 100) {
            mc.options.keyUp.setDown(true);
        }
        if (t >= 60 && t < 95) {
            mc.options.keyUse.setDown(true);
        }
        if (t == 100) {
            mc.options.keyUp.setDown(false);
            mc.options.keyUse.setDown(false);
        }
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(6000L);
                p.setGameMode(GameType.SURVIVAL);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                p.getInventory().add(new ItemStack(Items.ARROW, 64));
                net.minecraft.world.entity.animal.horse.Horse horse = EntityType.HORSE.create(p.serverLevel());
                if (horse != null) {
                    horse.moveTo(p.getX(), p.getY(), p.getZ(), 0.0f, 0.0f);
                    horse.setTamed(true);
                    horse.setOwnerUUID(p.getUUID());
                    horse.equipSaddle(new ItemStack(Items.SADDLE), null);
                    p.serverLevel().addFreshEntity(horse);
                    p.startRiding(horse, true);
                }
            });
            case 15 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setYRot(0.0f);
            }
            case 55, 70, 80, 90, 110 -> {
                if (player.getVehicle() != null) {
                    net.minecraft.world.entity.Entity h = player.getVehicle();
                    ComfysCombat.LOGGER.info("[DevHorseBowTest] t={} tensando={} mirada={} caballo={} vel={}", t, player.isUsingItem(), String.format("%.0f", player.getYRot()),
                            String.format("%.0f", h.getYRot()), String.format("%.2f", h.getDeltaMovement().horizontalDistance()));
                }
                shot(mc, "arco-" + t);
            }
            case 65 -> player.setYRot(player.getYRot() + 90.0f);
            case 97 -> player.setYRot(player.getYRot() - 60.0f);
            case 130 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-arcocaballo-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevHorseBowTest] {}", message.getString()));
    }
}
