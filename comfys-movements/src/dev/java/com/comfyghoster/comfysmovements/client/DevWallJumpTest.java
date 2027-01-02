package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfysmovements-pared.txt): ¿cuándo sale el salto de pared? Junto a un muro al norte (z = 0), en el aire, distintos giros de cámara y Espacio
final class DevWallJumpTest {
    // { nombre, altura del muro, altura de los pies, orientación al empezar (180 = mirando al muro, 90 = a lo largo, 0 = hacia fuera), grados por tick,
    // ticks girando, ¿tiene que salir? (1 = sí) }
    private static final Object[][] CASES = {
            { "quieto mirando al muro", 6, 1.3, 180f, 0f, 0, 0 },
            { "quieto a lo largo", 6, 1.3, 90f, 0f, 0, 0 },
            { "quieto hacia fuera", 6, 1.3, 0f, 0f, 0, 0 },
            { "girando normal (6 grados por tick)", 6, 1.3, 90f, -6f, 10, 0 },
            { "girando deprisa pero sin golpe (9 por tick)", 6, 1.3, 90f, -9f, 8, 0 },
            { "golpe de camara a lo largo del muro", 6, 1.3, 0f, 45f, 2, 0 },
            { "golpe de camara hacia fuera", 6, 1.3, 90f, -40f, 2, 1 },
            { "media vuelta mirando al muro", 6, 1.3, 180f, -60f, 3, 1 },
            { "golpe junto a un escalon", 1, 0.9, 90f, -40f, 2, 0 },
            { "golpe casi en el suelo", 6, 0.3, 90f, -40f, 2, 0 } };
    private static final int EACH = 34;
    private static int ticks = -1;
    private static boolean opened;
    private static String seen = "";

    private DevWallJumpTest() {
    }

    static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!opened && mc.level == null && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen
                || !opened && mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) {
            if (new File(mc.gameDirectory, "comfysmovements-pared.txt").exists()) {
                opened = true;
                String world = "comfysmovements-pared-" + System.currentTimeMillis();
                mc.createWorldOpenFlows().createFreshLevel(world, new net.minecraft.world.level.LevelSettings(world, net.minecraft.world.level.GameType.SURVIVAL, false,
                        net.minecraft.world.Difficulty.PEACEFUL, true, new net.minecraft.world.level.GameRules(), net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                        new net.minecraft.world.level.levelgen.WorldOptions(5L, false, false),
                        r -> r.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT)
                                .value().createWorldDimensions(), mc.screen);
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null || !new File(mc.gameDirectory, "comfysmovements-pared.txt").exists()) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        int t = ++ticks - 40;
        if (t < 0) {
            return;
        }
        if (t / EACH >= CASES.length) {
            mc.stop();
            return;
        }
        Object[] c = CASES[t / EACH];
        int in = t % EACH;
        var player = mc.player;
        int y = 200;
        int turning = (Integer) c[5];
        int press = 14 + turning;
        if (in == 0) {
            seen = "";
            mc.options.keyJump.setDown(false);
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var level = server.getPlayerList().getPlayer(player.getUUID()).serverLevel();
                BlockPos.betweenClosed(-4, y - 1, -1, 4, y + 7, 6).forEach(b -> level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState()));
                BlockPos.betweenClosed(-4, y - 1, -1, 4, y - 1, 6).forEach(b -> level.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState()));
                BlockPos.betweenClosed(-4, y, -1, 4, y + (Integer) c[1] - 1, -1).forEach(b -> level.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState()));
                server.getPlayerList().getPlayer(player.getUUID()).teleportTo(level, 0.5, y, 0.4, (Float) c[3], 0.0f);
            });
        } else if (in >= 6 && in <= press) {
            // (colgado en el aire hasta pulsar, para que la altura sea siempre la misma)
            player.setPos(0.5, y + (Double) c[2], 0.4);
            player.setDeltaMovement(0.0, -0.05, 0.0);
            player.setOnGround(false);
            player.setYRot((Float) c[3] + (Float) c[4] * Math.max(0, Math.min(turning, in - 13)));
            mc.options.keyJump.setDown(in == press);
        } else if (in > press) {
            mc.options.keyJump.setDown(false);
        }
        if (in > press) {
            var move = MoveAnimator.current(player);
            if (move != null && !seen.contains(move.name())) {
                seen += " " + move.name();
            }
        }
        if (in == EACH - 1) {
            boolean jumped = seen.contains("WALL_JUMP");
            boolean wanted = (Integer) c[6] == 1;
            ComfysMovements.LOGGER.info("[DevWallJumpTest] {} {}: salto de pared {} ({})", jumped == wanted ? "BIEN" : "MAL", c[0], jumped ? "si" : "no", seen.trim());
        }
    }
}
