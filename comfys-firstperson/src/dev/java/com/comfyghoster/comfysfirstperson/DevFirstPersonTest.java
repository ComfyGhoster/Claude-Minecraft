package com.comfyghoster.comfysfirstperson;

import java.io.File;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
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

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con run/comfysfirstperson-test.txt): mundo plano, primera persona, y capturas de las
// manos en reposo, andando, corriendo, saltando, al aterrizar, minando, con espada y comiendo
public final class DevFirstPersonTest {
    private static String WORLD = "comfysfirstperson-test";
    private static int ticks = -1;
    private static boolean reactions;
    private static boolean swim;
    private static boolean mine;
    private static boolean elf;
    private static boolean fallos;
    private static boolean atlas;
    private static boolean items;

    private DevFirstPersonTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfysfirstperson-objetos.txt").exists()) {
                items = true;
                WORLD = "comfysfirstperson-objetos";
                ticks = 0;
                openWorld(mc);
                return;
            }
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfysfirstperson-atlas.txt").exists()) {
                atlas = true;
                WORLD = "comfysfirstperson-atlas";
                ticks = 0;
                openWorld(mc);
                return;
            }
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfysfirstperson-fallos.txt").exists()) {
                fallos = true;
                WORLD = "comfysfirstperson-fallos";
                ticks = 0;
                openWorld(mc);
                return;
            }
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfysfirstperson-reacciones.txt").exists()) {
                reactions = true;
                ticks = 0;
                openWorld(mc);
                return;
            }
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfysfirstperson-minar.txt").exists()) {
                mine = true;
                ticks = 0;
                openWorld(mc);
                return;
            }
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfysfirstperson-elfo.txt").exists()) {
                elf = true;
                WORLD = "comfysfirstperson-elfo";
                ticks = 0;
                openWorld(mc);
                return;
            }
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfysfirstperson-nadar.txt").exists()) {
                swim = true;
                ticks = 0;
                openWorld(mc);
                return;
            }
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfysfirstperson-test.txt").exists()) {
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
        if (items) {
            DevHoldTest.tick(mc, t);
            return;
        }
        if (atlas) {
            DevAtlasTest.tick(mc, t);
            return;
        }
        if (fallos) {
            DevFallosTest.tick(mc, t);
            return;
        }
        if (reactions) {
            DevReactionsTest.tick(mc, t);
            return;
        }
        if (swim) {
            // (con algo escrito dentro: la comida a la boca, la visera al sol y las brazadas)
            if (new File(mc.gameDirectory, "comfysfirstperson-nadar.txt").length() > 2) {
                DevFaceTest.tick(mc, t);
                return;
            }
            DevSwimTest.tick(mc, t);
            return;
        }
        if (elf) {
            DevElfTest.tick(mc, t);
            return;
        }
        if (mine) {
            DevMineTest.tick(mc, t);
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 250 && mc.screen != null) {
            mc.setScreen(null);
        }
        var p = mc.player;
        switch (t) {
            case 20 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setXRot(10.0f);
            }
            case 30 -> shot(mc, "reposo");
            case 40 -> p.setXRot(-55.0f);
            case 46 -> shot(mc, "mirando-arriba");
            case 47 -> {
                p.setXRot(55.0f);
                // (con armadura puesta: el pecho, las piernas y las botas se ven; el casco se recorta)
                var server = mc.getSingleplayerServer();
                if (server != null) {
                    server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> {
                        sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
                        sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
                        sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(net.minecraft.world.item.Items.GOLDEN_LEGGINGS));
                        sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS));
                    }));
                }
            }
            case 49 -> shot(mc, "mirando-abajo");
            case 50 -> p.setXRot(80.0f);
            case 53 -> shot(mc, "mirando-pies");
            case 54 -> {
                p.setXRot(10.0f);
                mc.options.keyUp.setDown(true);
            }
            case 62 -> p.setXRot(65.0f);
            case 66 -> shot(mc, "andando-abajo");
            case 67 -> p.setXRot(10.0f);
            case 70 -> shot(mc, "andando");
            case 72 -> p.setSprinting(true);
            case 76 -> mc.options.keySprint.setDown(true);
            // (soltar y volver a mantener la tecla: el "correr rápido" de Comfy's Movements)
            case 80 -> mc.options.keySprint.setDown(false);
            case 83 -> mc.options.keySprint.setDown(true);
            case 88 -> shot(mc, "corriendo");
            case 92 -> shot(mc, "corriendo-2");
            case 94 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                p.setSprinting(false);
            }
            case 110 -> p.jumpFromGround();
            case 114 -> shot(mc, "saltando");
            case 130 -> {
                var server = mc.getSingleplayerServer();
                if (server != null) {
                    server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> sp.teleportTo(sp.getX(), sp.getY() + 4.0, sp.getZ())));
                }
            }
            case 141 -> shot(mc, "cayendo");
            case 150 -> shot(mc, "aterrizaje");
            case 160 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                p.setXRot(45.0f);
            }
            case 166 -> p.swing(InteractionHand.MAIN_HAND);
            case 168 -> shot(mc, "minando");
            case 180 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                p.setXRot(10.0f);
            }
            case 190 -> shot(mc, "espada-escudo");
            case 192 -> p.swing(InteractionHand.MAIN_HAND);
            case 194 -> shot(mc, "espada-golpe");
            case 200 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                p.getFoodData().setFoodLevel(10);
            }
            case 204 -> mc.options.keyUse.setDown(true);
            case 214 -> {
                logLayers(p);
                shot(mc, "comiendo");
            }
            case 215 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 222 -> shot(mc, "comer-3p-frente");
            case 223 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 224 -> p.setYRot(p.getYRot() + 90.0f);
            case 230 -> shot(mc, "comer-3p-lado");
            case 232 -> {
                mc.options.keyUse.setDown(false);
                p.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION,
                        net.minecraft.world.item.alchemy.Potions.WATER));
                p.setYRot(p.getYRot() - 90.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case 236 -> mc.options.keyUse.setDown(true);
            case 252 -> shot(mc, "beber-3p-frente");
            case 254 -> mc.options.keyUse.setDown(false);
            case 258 -> mc.setScreen(new com.comfyghoster.comfysfirstperson.client.HandEditorScreen(null));
            case 264 -> shot(mc, "editor");
            case 266 -> mc.setScreen(null);
            case 270 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    // Qué capas de cada tipo (las que los mods apuntaron en Core) están activas ahora, para comparar pruebas
    private static void logLayers(net.minecraft.client.player.LocalPlayer p) {
        var data = dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.getPlayerAssociatedData(p);
        StringBuilder sb = new StringBuilder("usando=" + p.isUsingItem());
        for (var kind : com.comfyghoster.comfyscore.api.client.FirstPersonActions.Kind.values()) {
            for (var id : com.comfyghoster.comfyscore.api.client.FirstPersonActions.layers(kind)) {
                var layer = data.get(id);
                sb.append(" ").append(kind).append(":").append(id).append("=")
                        .append(layer == null ? "SIN-CAPA" : String.valueOf(layer instanceof dev.kosmx.playerAnim.api.layered.IAnimation a && a.isActive()));
            }
        }
        ComfysFirstPerson.LOGGER.info("[DevFirstPersonTest] capas: {}", sb);
    }

    static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "fp-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysFirstPerson.LOGGER.info("[DevFirstPersonTest] {}", message.getString()));
    }
}
