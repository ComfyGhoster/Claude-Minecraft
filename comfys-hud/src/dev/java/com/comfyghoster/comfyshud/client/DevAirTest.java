package com.comfyghoster.comfyshud.client;

import java.io.File;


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

// Herramienta de desarrollo (run/comfyshud-aire.txt): QUEDARSE SIN AIRE (LowAir). Una captura con cada cantidad de aire, y otra al sacar la cabeza
final class DevAirTest {
    private static final int[] AIR = { 300, 220, 150, 80, 30, 2 };
    private static final int EACH = 60;
    private static int ticks = -1;
    private static boolean opened;

    private DevAirTest() {
    }

    static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!opened && mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                && new File(mc.gameDirectory, "comfyshud-aire.txt").exists()) {
            opened = true;
            String world = "comfyshud-aire-" + System.currentTimeMillis();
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
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        int t = ++ticks - 50;
        if (t == -30) {
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                BlockPos at = p.blockPosition();
                BlockPos.betweenClosed(at.offset(-9, -1, -9), at.offset(9, 6, 9)).forEach(b -> p.serverLevel().setBlock(b,
                        b.getY() < at.getY() || Math.abs(b.getX() - at.getX()) == 9 || Math.abs(b.getZ() - at.getZ()) == 9 ? Blocks.PRISMARINE.defaultBlockState()
                                : Blocks.WATER.defaultBlockState(), 2));
            });
        }
        if (t < 0) {
            return;
        }
        int i = t / EACH;
        int in = t % EACH;
        if (i > AIR.length) {
            mc.stop();
            return;
        }
        if (i < AIR.length) {
            // (quieto en esa cantidad)
            server.execute(() -> server.getPlayerList().getPlayer(id).setAirSupply(AIR[i]));
        } else if (in == 0) {
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                p.teleportTo(p.getX(), p.getY() + 12.0, p.getZ());
            });
        }
        if (in == (i < AIR.length ? 50 : 20)) {
            Screenshot.grab(mc.gameDirectory, "aire-" + i + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
    }
}
