package com.comfyghoster.comfyscompanions.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscompanions.CompanionEntity;
import com.comfyghoster.comfyscompanions.ComfysCompanions;
import com.comfyghoster.comfyscompanions.ModEntities;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscompanions-inventario.txt. En un mundo plano nuevo (sin borrar los
// de antes), hace aparecer a Asha con algo de equipo, abre su inventario y saca una captura (run/screenshots/comfyscompanions-inventario.png)
public final class DevScreenTest {
    private static final String WORLD = "comfyscompanions-inventario";
    private static int ticks = -1;

    private DevScreenTest() {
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
            if (menu && mc.level == null && new File(mc.gameDirectory, "comfyscompanions-inventario.txt").exists()) {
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
        if (t >= 3 && t < 40 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = mc.player.getUUID();
        switch (t) {
            case 10 -> onServer(server, id, p -> {
                p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
                p.getInventory().setItem(1, new ItemStack(Items.BREAD, 16));
                p.getInventory().setItem(12, new ItemStack(Items.OAK_LOG, 32));
                CompanionEntity asha = ModEntities.COMPANION.get().create(p.serverLevel());
                if (asha != null) {
                    asha.moveTo(p.getX() + 2.0, p.getY(), p.getZ(), 180.0f, 0.0f);
                    asha.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    asha.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    p.serverLevel().addFreshEntity(asha);
                }
            });
            case 40 -> onServer(server, id, p -> {
                for (CompanionEntity asha : p.serverLevel().getEntitiesOfClass(CompanionEntity.class, p.getBoundingBox().inflate(8.0))) {
                    asha.openMenuFor(p);
                    break;
                }
            });
            case 60 -> shot(mc);
            case 66 -> {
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
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(4321L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc) {
        Screenshot.grab(mc.gameDirectory, "comfyscompanions-inventario.png", mc.getMainRenderTarget(),
                message -> ComfysCompanions.LOGGER.info("[DevScreenTest] {}", message.getString()));
    }
}
