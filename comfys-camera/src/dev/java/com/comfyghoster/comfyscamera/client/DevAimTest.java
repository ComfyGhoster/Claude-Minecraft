package com.comfyghoster.comfyscamera.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscamera.ComfysCamera;
import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfyscamera-arco.txt): con el arco en la mano, tensa el arco dos
// (con algo escrito en el archivo y Comfy's Combat puesto: con el MAZO alzado)
// veces (una con "subir al apuntar" apagado y otra encendido), saca capturas y apunta en el registro lo alta que queda la cámara sobre los ojos
public final class DevAimTest {
    private static final String WORLD = "comfyscamera-arco";
    private static int ticks = -1;

    private DevAimTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscamera-arco.txt").exists()) {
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
        // Del tick 60 al 160, cada 5 ticks: la altura de la cámara (para ver que sube y baja poco a poco)
        if (t >= 60 && t <= 160 && t % 5 == 0) {
            log(mc, "t=" + t);
        }
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    p.setGameMode(GameType.CREATIVE);
                    level.setDayTime(6000L);
                    for (int dx = -6; dx <= 6; dx++) {
                        for (int dz = -6; dz <= 12; dz++) {
                            for (int up = 0; up <= 4; up++) {
                                level.setBlock(new BlockPos(dx, -60 + up, dz), Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                    // Una diana de oro a la altura de los ojos, lejos delante
                    level.setBlock(new BlockPos(0, -59, 10), Blocks.GOLD_BLOCK.defaultBlockState(), 2);
                    level.setBlock(new BlockPos(0, -58, 10), Blocks.GOLD_BLOCK.defaultBlockState(), 2);
                    p.teleportTo(level, 0.5, -60.0, 0.5, 0.0f, 0.0f);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(new File(mc.gameDirectory, "comfyscamera-arco.txt").length() > 0 ? Items.MACE : Items.BOW));
                    p.getInventory().add(new ItemStack(Items.ARROW, 64));
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 25 -> ShoulderCamera.setView(0.0f, 0.0f);
            case 50 -> shot(mc, "arco-antes");
            // 1) Tensar con "subir al apuntar" APAGADO (como antes)
            case 55 -> {
                Config.AIM_RAISE.set(false);
                KeyMapping.set(mc.options.keyUse.getKey(), true);
            }
            case 85 -> {
                log(mc, "tensando SIN subir");
                shot(mc, "arco-tensando-sin-subir");
            }
            case 90 -> KeyMapping.set(mc.options.keyUse.getKey(), false);
            // 2) Tensar con "subir al apuntar" ENCENDIDO
            case 115 -> {
                Config.AIM_RAISE.set(true);
                KeyMapping.set(mc.options.keyUse.getKey(), true);
            }
            case 145 -> {
                log(mc, "tensando CON subir");
                shot(mc, "arco-tensando-con-subir");
            }
            case 150 -> KeyMapping.set(mc.options.keyUse.getKey(), false);
            case 175 -> {
                log(mc, "soltado");
                shot(mc, "arco-soltado");
            }
            case 185 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void log(Minecraft mc, String what) {
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 eye = mc.player.getEyePosition();
        ComfysCamera.LOGGER.info("[DevAimTest] {}: usando={} camara-sobre-ojos={} camara-ojos={} alturaGuardada={}", what,
                mc.player.isUsingItem(), String.format("%.3f", cam.y - eye.y), String.format("%.2f", cam.distanceTo(eye)),
                Config.HEIGHT.get());
    }

    static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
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

    static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscamera-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCamera.LOGGER.info("[DevAimTest] {}", message.getString()));
    }
}
