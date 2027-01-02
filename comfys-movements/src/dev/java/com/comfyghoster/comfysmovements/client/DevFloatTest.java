package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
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

// PRUEBA (run/comfysmovements-flotando.txt): cuánto cuerpo queda fuera del agua al flotar, quieto y andando; y nadando rápido, mirando cada vez más abajo,
// cuándo se sumerge. Capturas flotando-<caso>.png
final class DevFloatTest {
    private static final Object[][] CASES = { { "cae", 0f, false, false }, { "armadura", 0f, false, false }, { "tumbado", 0f, false, false }, { "adelante", 0f, true, false }, { "rapido-0", 0f, true, true }, { "rapido-25", 25f, true, true },
            { "rapido-42", 42f, true, true }, { "rapido-60", 60f, true, true }, { "ojos-rapido", 5f, true, true }, { "sumergirse", 0f, false, false },
            { "pelea-flotando", 0f, false, false }, { "pelea-nadando", 0f, true, true } };
    // (caer, la armadura y tumbarse duran más)
    private static int length(int i) {
        return i == 2 ? 190 : i < 2 ? 100 : 70;
    }

    private static final StringBuilder HEIGHTS = new StringBuilder();
    private static final int TOP = 200;
    private static int ticks = -1;
    private static boolean opened;

    private DevFloatTest() {
    }

    static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!opened && mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                && new File(mc.gameDirectory, "comfysmovements-flotando.txt").exists()) {
            opened = true;
            String world = "comfysmovements-flotando-" + System.currentTimeMillis();
            mc.createWorldOpenFlows().createFreshLevel(world, new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(),
                    WorldDataConfiguration.DEFAULT), new WorldOptions(5L, false, false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            return;
        }
        if (!opened || mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        int t = ++ticks - 40;
        if (t == -30) {
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.teleportTo(p.serverLevel(), 0.5, TOP + 1, -30.0, 0.0f, 0.0f);
                BlockPos.betweenClosed(-7, TOP - 22, -34, 7, TOP - 22, 60).forEach(b -> p.serverLevel().setBlock(b, Blocks.SANDSTONE.defaultBlockState(), 2));
                BlockPos.betweenClosed(-7, TOP - 21, -34, 7, TOP, 60).forEach(b -> p.serverLevel().setBlock(b,
                        Math.abs(b.getX()) == 7 || b.getZ() == -34 || b.getZ() == 60 ? Blocks.SANDSTONE.defaultBlockState() : Blocks.WATER.defaultBlockState(), 2));
            });
        }
        if (t < 0) {
            return;
        }
        int i = 7;
        int in = t;
        while (i < CASES.length && in >= length(i)) {
            in -= length(i++);
        }
        if (i >= CASES.length) {
            mc.stop();
            return;
        }
        Object[] c = CASES[i];
        int which = i;
        if (in == 0) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            mc.options.setCameraType(((String) c[0]).startsWith("ojos") ? CameraType.FIRST_PERSON : which < 3 || which == 9 || which == 10 ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
            HEIGHTS.setLength(0);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.teleportTo(p.serverLevel(), 0.5, which == 0 ? TOP + 4.0 : TOP - 0.3, -28.0, 0.0f, 0.0f);
                p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(which == 1 ? net.minecraft.world.item.Items.NETHERITE_CHESTPLATE : net.minecraft.world.item.Items.AIR));
                p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(which == 1 ? net.minecraft.world.item.Items.NETHERITE_LEGGINGS : net.minecraft.world.item.Items.AIR));
                p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(which == 1 ? net.minecraft.world.item.Items.NETHERITE_BOOTS : net.minecraft.world.item.Items.AIR));
            });
        }
        boolean dive = c[0].equals("sumergirse");
        boolean fight = ((String) c[0]).startsWith("pelea");
        if (fight) {
            if (in == 1) {
                server.execute(() -> server.getPlayerList().getPlayer(player.getUUID()).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)));
            }
            if (in == 40 || in == 50 || in == 60) {
                net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
            }
            if (in >= 41 && in <= 67 && in % 3 == 2) {
                Screenshot.grab(mc.gameDirectory, "flotando-" + c[0] + "-" + in + ".png", mc.getMainRenderTarget(), m -> {
                });
            }
        }
        mc.options.keyShift.setDown(dive && in > 24 && in < 60);
        if (dive && in >= 24 && in <= 60 && in % 4 == 0) {
            ComfysMovements.LOGGER.info("[DevFloatTest] sumergirse {}: ojos {} sobre el agua, velocidad {}", in, String.format("%.2f", player.getEyeY() - TOP - 8.0 / 9.0), String.format("%.2f", player.getY() - player.yo));
            Screenshot.grab(mc.gameDirectory, "flotando-baja-" + in + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
        mc.options.keyUp.setDown((Boolean) c[2] && in > 20);
        mc.options.keySprint.setDown((Boolean) c[3] && in > 24);
        player.setXRot(in > 34 ? (Float) c[1] : 0.0f);
        // (con la cámara al hombro manda ella: se gira como haría el ratón)
        try {
            Class<?> cam = Class.forName("com.comfyghoster.comfyscamera.client.ShoulderCamera");
            if ((Boolean) cam.getMethod("isDecoupled").invoke(null)) {
                cam.getMethod("setView", float.class, float.class).invoke(null, (Float) cam.getMethod("yaw").invoke(null), player.getXRot());
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            // (sin Comfy's Camera)
        }
        double surface = TOP + 8.0 / 9.0;
        if (which < 3 && in % 6 == 0) {
            HEIGHTS.append(String.format(" %.2f", player.getEyeY() - surface));
        }
        if (which < 3 && (in == 40 || in == 80 || in == 110 || in == 130 || in == 180)) {
            Screenshot.grab(mc.gameDirectory, "flotando-" + c[0] + "-" + in + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
        if (in == length(which) - 2 && which < 3) {
            ComfysMovements.LOGGER.info("[DevFloatTest] {}: ojos sobre el agua cada 6 ticks:{}", c[0], HEIGHTS);
        }
        if ((Boolean) c[3] && in >= 22 && in <= 32) {
            ComfysMovements.LOGGER.info("[DevFloatTest] t {} {}: nada={} corre={} avanza={} puede={} ojos={} tecla={} suelo={}", c[0], in, player.isSwimming(), player.isSprinting(),
                    player.input.hasForwardImpulse(), SwimController.canSwim(player), String.format("%.2f", player.getEyeY() - surface), mc.options.keySprint.isDown(), player.onGround());
        }
        if (c[0].equals("rapido-60") && in >= 34 && in % 5 == 0) {
            ComfysMovements.LOGGER.info("[DevFloatTest] mirada {}: jugador {}, camara {}, velocidad {}, ojos {}", in, String.format("%.0f", player.getXRot()),
                    String.format("%.0f", mc.gameRenderer.getMainCamera().getXRot()), String.format("%.2f", player.getY() - player.yo), String.format("%.2f", player.getEyeY() - surface));
        }
        if (in == 64) {
            ComfysMovements.LOGGER.info("[DevFloatTest] {}: pies {} bajo el agua, ojos {} sobre ella, nadando={}, ojos bajo el agua={}, cuenta como nadar={}", c[0],
                    String.format("%.2f", surface - player.getY()), String.format("%.2f", player.getEyeY() - surface), player.isSwimming(), player.isUnderWater(),
                    SwimAnimator.isDeepEnough(player));
            Screenshot.grab(mc.gameDirectory, "flotando-" + c[0] + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
    }
}
