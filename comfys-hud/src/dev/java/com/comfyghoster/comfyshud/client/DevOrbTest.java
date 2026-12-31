package com.comfyghoster.comfyshud.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyshud-orbes.txt. Abre un mundo plano nuevo (sin borrar los de
// antes) en supervivencia, pone al jugador con algo de daño, hambre, armadura, experiencia, objetos y escudo, finge maná y temperatura
// (en las pruebas no hay Iron's Spells ni sistema de temperatura) y saca capturas del HUD de orbes en varias situaciones:
// run/screenshots/comfyshud-orbes-*.png
public final class DevOrbTest {
    private static final String WORLD = "comfyshud-orbes";
    private static int ticks = -1;

    private DevOrbTest() {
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
            boolean menu = mc.screen instanceof TitleScreen
                    || (mc.screen != null && mc.screen.getClass().getSimpleName().equals("StoryTitleScreen"));
            if (menu && mc.level == null && new File(mc.gameDirectory, "comfyshud-orbes.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 126 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = mc.player.getUUID();
        switch (t) {
            case 5 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.getInventory().selected = 2;
                StatusHud.devMana = new float[] { 62.0f, 100.0f };
                HudClimate.devCold = 0.35f;
                HudClimate.devHeat = 0.0f;
                HudClimate.devWarmth = 7;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 180.0f, 10.0f);
                    p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                    p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
                    p.getInventory().setItem(1, new ItemStack(Items.BOW));
                    p.getInventory().setItem(2, new ItemStack(Items.BREAD, 12));
                    p.getInventory().setItem(3, new ItemStack(Items.TORCH, 40));
                    p.getInventory().setItem(5, new ItemStack(Items.IRON_PICKAXE));
                    p.getInventory().setItem(8, new ItemStack(Items.OAK_LOG, 64));
                    p.getInventory().selected = 2;
                    p.setHealth(15.0f);
                    p.getFoodData().setFoodLevel(13);
                    p.getFoodData().setSaturation(6.0f);
                    p.setExperienceLevels(12);
                    p.experienceProgress = 0.55f;
                });
            }
            case 60 -> shot(mc, "reposo");
            case 62 -> onServer(server, id, p -> p.hurt(p.damageSources().generic(), 6.0f));
            case 63 -> shot(mc, "rotura");
            case 66 -> shot(mc, "dano");
            case 90 -> onServer(server, id, p -> p.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 0)));
            case 100 -> shot(mc, "veneno");
            case 102 -> onServer(server, id, p -> {
                p.removeAllEffects();
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 1));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 0));
            });
            case 112 -> shot(mc, "absorcion");
            case 114 -> {
                HudClimate.devCold = 0.0f;
                HudClimate.devHeat = 0.85f;
                onServer(server, id, p -> {
                    p.removeAllEffects();
                    p.setAbsorptionAmount(0.0f);
                    p.setHealth(4.0f);
                    p.getFoodData().setFoodLevel(4);
                    p.getFoodData().setSaturation(0.0f);
                });
            }
            case 124 -> shot(mc, "poca-vida-calor");
            case 126 -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            case 145 -> shot(mc, "inventario");
            case 150 -> {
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

    // Siempre un mundo nuevo (sin borrar los de antes): si ya existe, con otro número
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
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(777L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-orbes-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevOrbTest] {}", message.getString()));
    }
}
