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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyshud-mano-libre.txt. Mundo plano nuevo: llega a la mano libre con la
// rueda, sale con la rueda, las teclas y el botón central, e intenta meterle objetos (F, comandos) y tirar lo que no tiene (Q)
public final class DevFreeHandTest {
    private static final String WORLD = "comfyshud-mano-libre";
    private static int ticks = -1;

    private DevFreeHandTest() {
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
            if (menu && mc.level == null && new File(mc.gameDirectory, "comfyshud-mano-libre.txt").exists()) {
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
        if (t >= 3 && mc.screen != null) {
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
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 180.0f, 60.0f);
                    p.getInventory().clearContent();
                    p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
                    p.getInventory().setItem(8, new ItemStack(Items.DIAMOND_AXE));
                    p.getInventory().setItem(20, new ItemStack(Items.GRASS_BLOCK, 3));
                    p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH, 5));
                });
            }
            case 20 -> mc.player.getInventory().selected = 8;
            case 25 -> shot(mc, "casilla9");
            case 26 -> wheel(mc, -1);
            case 32 -> check(mc, server, id, "de la 9 a la mano libre", true, 8);
            case 33 -> shot(mc, "libre");
            case 34 -> wheel(mc, -1);
            case 40 -> check(mc, server, id, "de la mano libre a la 1", false, 0);
            case 41 -> wheel(mc, 1);
            case 47 -> check(mc, server, id, "de la 1 hacia atrás a la mano libre", true, 0);
            case 48 -> wheel(mc, 1);
            case 54 -> check(mc, server, id, "de la mano libre a la 9", false, 8);
            case 55 -> wheel(mc, -1);
            case 58 -> net.minecraft.client.KeyMapping.click(mc.options.keyHotbarSlots[8].getKey());
            case 64 -> check(mc, server, id, "tecla 9 (la misma casilla)", false, 8);
            case 65 -> wheel(mc, -1);
            case 68 -> net.minecraft.client.KeyMapping.click(mc.options.keySwapOffhand.getKey());
            case 71 -> net.minecraft.client.KeyMapping.click(mc.options.keyDrop.getKey());
            case 74 -> onServer(server, id, p -> {
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD));
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
            case 80 -> {
                check(mc, server, id, "tras F, Q y un objeto a la fuerza", true, 8);
                onServer(server, id, p -> ComfysHud.LOGGER.info("[DevFreeHandTest] {} esmeraldas en el inventario={} izquierda={} hacha={} dano={}",
                        p.getInventory().countItem(Items.EMERALD) == 1 && p.getOffhandItem().is(Items.TORCH)
                                && p.getInventory().getItem(8).is(Items.DIAMOND_AXE) ? "OK" : "FALLO", p.getInventory().countItem(Items.EMERALD),
                        p.getOffhandItem(), p.getInventory().getItem(8),
                        p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)));
            }
            case 82 -> onServer(server, id, p -> p.teleportTo(server.getLevel(net.minecraft.world.level.Level.END), 100.5, 60, 0.5, 0.0f, 60.0f));
            case 110 -> check(mc, server, id, "en otra dimension", true, 8);
            case 112 -> onServer(server, id, p -> p.teleportTo(server.overworld(), 0.5, -60, 0.5, 0.0f, 80.0f));
            case 135 -> {
                ComfysHud.LOGGER.info("[DevFreeHandTest] apunta a {}", mc.hitResult == null ? null : mc.hitResult.getType());
                call(mc, "pickBlock");
            }
            case 142 -> {
                boolean bare = com.comfyghoster.comfyshud.BareHand.is(mc.player);
                ComfysHud.LOGGER.info("[DevFreeHandTest] {} boton central: libre={} mano={}",
                        !bare && mc.player.getMainHandItem().is(Items.GRASS_BLOCK) ? "OK" : "FALLO", bare, mc.player.getMainHandItem());
                check(mc, server, id, "boton central (servidor)", false, mc.player.getInventory().selected);
            }
            case 150 -> mc.stop();
            default -> {
            }
        }
    }

    // Un paso de la rueda, por el mismo camino que el ratón de verdad (negativo = hacia abajo = a la derecha)
    private static void wheel(Minecraft mc, int step) {
        try {
            var method = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onScroll", long.class, double.class, double.class);
            method.setAccessible(true);
            method.invoke(mc.mouseHandler, mc.getWindow().getWindow(), 0.0, (double) step);
        } catch (ReflectiveOperationException e) {
            ComfysHud.LOGGER.error("[DevFreeHandTest] FALLO rueda", e);
        }
    }

    private static void call(Minecraft mc, String name) {
        try {
            var method = Minecraft.class.getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(mc);
        } catch (ReflectiveOperationException e) {
            ComfysHud.LOGGER.error("[DevFreeHandTest] FALLO {}", name, e);
        }
    }

    // El cliente y el servidor tienen que estar de acuerdo: con la mano libre, la mano vacía; si no, el objeto de la casilla
    private static void check(Minecraft mc, MinecraftServer server, UUID id, String what, boolean bare, int slot) {
        boolean client = com.comfyghoster.comfyshud.BareHand.is(mc.player) == bare && mc.player.getInventory().selected == slot
                && mc.player.getMainHandItem().isEmpty() == bare;
        onServer(server, id, p -> {
            boolean ok = com.comfyghoster.comfyshud.BareHand.is(p) == bare && p.getInventory().selected == slot
                    && p.getMainHandItem().isEmpty() == bare;
            ComfysHud.LOGGER.info("[DevFreeHandTest] {} {}: cliente={} servidor={} (mano {})", client && ok ? "OK" : "FALLO", what, client, ok,
                    p.getMainHandItem());
        });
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
        Screenshot.grab(mc.gameDirectory, "comfyshud-mano-libre-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevFreeHandTest] {}", message.getString()));
    }
}
