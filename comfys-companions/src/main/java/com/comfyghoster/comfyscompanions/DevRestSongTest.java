package com.comfyghoster.comfyscompanions;

import java.io.File;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscompanions-cancion.txt. Prueba "sentarse con la música":
// simula los avisos que mandaría el cliente (suena una canción para descansar de Comfy's Melodies, el jugador se sienta con
// Take a Seat...) y apunta en el registro ("[DevRestSongTest]" y "[Asha] says") si Asha se sienta, qué dice y cuándo se levanta
public final class DevRestSongTest {
    private static final String WORLD = "comfyscompanions-cancion";
    private static int ticks = -1;

    private DevRestSongTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfyscompanions-cancion.txt").exists()) {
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
                Config.ASHA_MUSIC_REST_CHANCE.set(1.0);
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(id);
                    ServerLevel level = player.serverLevel();
                    server.setDifficulty(Difficulty.PEACEFUL, true);
                    player.setGameMode(GameType.CREATIVE);
                    level.setDayTime(18000L);
                    for (int dx = -10; dx <= 10; dx++) {
                        for (int dz = -10; dz <= 10; dz++) {
                            level.setBlock(new BlockPos(dx, -61, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        }
                    }
                    player.teleportTo(level, 0.5, -60.0, 0.5, 180.0f, -60.0f);
                });
            }
            case 30 -> server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                ServerLevel level = player.serverLevel();
                CompanionEntity asha = asha(level);
                if (asha == null) {
                    asha = ModEntities.COMPANION.get().create(level);
                    asha.moveTo(0.5, -60.0, -6.5, 0.0f, 0.0f);
                    level.addFreshEntity(asha);
                } else {
                    asha.teleportTo(0.5, -60.0, -6.5);
                }
                asha.setOwner(id);
                CompanionManager.adopt(asha, player);
                log(t, "Asha a 7 bloques");
            });
            case 100 -> command(server, id, t, CommandPayload.MUSIC_REST_START, "EMPIEZA la canción para descansar (el jugador está quieto)");
            case 400 -> command(server, id, t, CommandPayload.SIT_START, "el jugador SE SIENTA (Asha no debe volver a sentarse ni decir nada)");
            case 420 -> Screenshot.grab(mc.gameDirectory, "comfyscompanions-cancion-sentados.png", mc.getMainRenderTarget(), c -> {
            });
            case 560 -> command(server, id, t, CommandPayload.SIT_STOP, "el jugador SE LEVANTA (Asha debe levantarse también)");
            case 640 -> command(server, id, t, CommandPayload.MUSIC_REST_STOP, "termina la canción");
            case 700 -> command(server, id, t, CommandPayload.SIT_START, "el jugador se sienta otra vez (Asha se sienta con él SIN frase)");
            case 820 -> command(server, id, t, CommandPayload.SIT_STOP, "el jugador se levanta");
            case 900 -> command(server, id, t, CommandPayload.MUSIC_REST_START, "OTRA canción para descansar (nuevo sorteo: debe sentarse y hablar)");
            case 1200 -> command(server, id, t, CommandPayload.MUSIC_REST_STOP, "termina la canción con Asha sentada sola (se levanta en 3-8 s)");
            case 1450 -> {
                Config.ASHA_MUSIC_REST_CHANCE.set(0.6);
                mc.stop();
            }
            default -> {
            }
        }
        if (t >= 60 && t % 20 == 0) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                CompanionEntity asha = player == null ? null : asha(player.serverLevel());
                if (asha != null) {
                    log(t, "Asha " + (asha.isResting() ? "SENTADA" : "de pie") + " a " + String.format("%.1f", asha.distanceTo(player)) + " bloques");
                }
            });
        }
    }

    private static void command(MinecraftServer server, UUID id, int t, int command, String what) {
        log(t, ">> " + what);
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                CompanionManager.command(player, command);
            }
        });
    }

    private static CompanionEntity asha(ServerLevel level) {
        List<CompanionEntity> found = level.getEntitiesOfClass(CompanionEntity.class, new AABB(-60, -70, -60, 60, -40, 60));
        return found.isEmpty() ? null : found.get(0);
    }

    private static void log(int t, String text) {
        ComfysCompanions.LOGGER.info("[DevRestSongTest] t={} ({}s) {}", t, String.format("%.1f", t / 20.0), text);
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
