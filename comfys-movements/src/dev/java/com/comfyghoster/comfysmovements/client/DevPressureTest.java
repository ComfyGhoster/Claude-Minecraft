package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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

// Herramienta de desarrollo (run/comfysmovements-presion.txt): LA PRESIÓN DEL AGUA. En un pozo de 50 bloques, a qué velocidad se sube desde cada profundidad con
// Espacio y nadando rápido hacia arriba, con la opción apagada, con ella, bajo un techo y con el Poder del conducto
final class DevPressureTest {
    private record Case(String name, double depth, boolean fast, double strength, boolean conduit, boolean roof) {
    }

    private static final Case[] CASES = { new Case("espacio sin presion 40", 40, false, 0, false, false), new Case("espacio 5", 5, false, 0.65, false, false),
            new Case("espacio 20", 20, false, 0.65, false, false), new Case("espacio 42", 42, false, 0.65, false, false),
            new Case("rapido sin presion 42", 42, true, 0, false, false), new Case("rapido 20", 20, true, 0.65, false, false),
            new Case("rapido 42", 42, true, 0.65, false, false), new Case("espacio conducto 42", 42, false, 0.65, true, false),
            new Case("espacio techo 42", 42, false, 0.65, false, true) };
    private static final int LENGTH = 45;
    private static final int TOP = 200;
    private static int ticks = -1;
    private static boolean opened;
    private static double from;

    private DevPressureTest() {
    }

    static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!opened && mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                && new File(mc.gameDirectory, "comfysmovements-presion.txt").exists()) {
            opened = true;
            String world = "comfysmovements-presion-" + System.currentTimeMillis();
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
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.teleportTo(p.serverLevel(), 0.5, TOP - 10, 0.5, 0.0f, 0.0f);
                BlockPos.betweenClosed(-4, TOP - 51, -4, 4, TOP, 4).forEach(b -> p.serverLevel().setBlock(b,
                        Math.abs(b.getX()) == 4 || Math.abs(b.getZ()) == 4 || b.getY() == TOP - 51 ? Blocks.SANDSTONE.defaultBlockState() : Blocks.WATER.defaultBlockState(), 2));
            });
        }
        if (t < 0) {
            return;
        }
        int i = t / LENGTH;
        int in = t % LENGTH;
        if (i >= CASES.length) {
            Config.WATER_PRESSURE.set(0.65);
            mc.stop();
            return;
        }
        Case c = CASES[i];
        if (in == 0) {
            Config.WATER_PRESSURE.set(c.strength);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.removeAllEffects();
                p.setAirSupply(p.getMaxAirSupply());
                if (c.conduit) {
                    p.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 200));
                }
                p.teleportTo(p.serverLevel(), 0.5, TOP + 1 - c.depth - 1.6, 0.5, 0.0f, 0.0f);
            });
        }
        // (el techo, cuando ya se ha visto la superficie una vez)
        if (c.roof && in == 6) {
            server.execute(() -> BlockPos.betweenClosed(-3, TOP - 20, -3, 3, TOP - 20, 3)
                    .forEach(b -> server.overworld().setBlock(b, Blocks.SANDSTONE.defaultBlockState(), 2)));
        }
        player.setXRot(c.fast ? -80.0f : 0.0f);
        mc.options.keyJump.setDown(!c.fast && in > 8);
        mc.options.keyUp.setDown(c.fast && in > 8);
        mc.options.keySprint.setDown(c.fast && in > 10);
        if (in == 30) {
            from = player.getY();
        }
        if (in == 40) {
            ComfysMovements.LOGGER.info("[DevPressureTest] {}: sube a {} bloques por segundo, a {} de profundidad, queda {}, nadando={}", c.name,
                    String.format("%.2f", (player.getY() - from) * 2.0), String.format("%.1f", TOP + 0.89 - player.getEyeY()),
                    String.format("%.2f", SwimController.riseLeft(player)), player.isSwimming());
        }
    }
}
