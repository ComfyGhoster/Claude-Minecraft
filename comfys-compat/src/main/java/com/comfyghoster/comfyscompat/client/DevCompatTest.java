package com.comfyghoster.comfyscompat.client;

import java.io.File;

import com.comfyghoster.comfyscompat.ComfysCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfyscompat-test.txt): crea un mundo normal, lanza
// /comfycompat estructuras y /comfycompat mobs y cierra el juego. El informe queda en run/comfyscompat/
@EventBusSubscriber(modid = ComfysCompat.MODID, value = Dist.CLIENT)
public final class DevCompatTest {
    private static final String WORLD = "comfyscompat-prueba";
    private static boolean started;
    private static int ticks;

    private DevCompatTest() {
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscompat-test.txt").exists()) {
                started = true;
                if (mc.getLevelSource().levelExists(WORLD)) {
                    mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
                } else {
                    LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(),
                            WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, true, false),
                            registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value()
                                    .createWorldDimensions(),
                            new TitleScreen());
                }
            }
            return;
        }
        if (mc.player == null) {
            return;
        }
        ticks++;
        MinecraftServer server = mc.getSingleplayerServer();
        if (ticks == 60 && server != null) {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "comfycompat estructuras"));
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "comfycompat mobs"));
        }
        if (ticks == 140) {
            mc.gui.getChat().getRecentChat();
            ComfysCompat.LOGGER.info("[DevCompatTest] fin");
            mc.stop();
        }
    }
}
