package com.comfyghoster.comfysspawn.client;

import java.io.File;

import com.comfyghoster.comfysspawn.ComfysSpawn;
import com.comfyghoster.comfysspawn.GranPuertaBlockEntity;
import com.comfyghoster.comfysspawn.SpawnZoneData;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, si existe run/comfysspawn-test.txt): crea un mundo NUEVO (normal), y hace
// capturas del interior de la cúpula, del cofre de regalo y de la gran puerta cerrada, a media apertura y abierta (desde dentro y
// desde fuera); luego cierra el juego. Las capturas quedan en run/screenshots/spawn-*.png
public final class DevSpawnTest {
    private static int ticks = -1;
    private static String TAG = "";
    private static volatile BlockPos door;
    private static volatile BlockPos chest;
    private static volatile BlockPos center;
    private static volatile BlockPos spawn;

    private DevSpawnTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysspawn-test.txt").exists()) {
                ticks = 0;
                createWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null && !(t >= 120 && t < 132)) {
            mc.setScreen(null);
        }
        var server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        switch (t) {
            case 5 -> server.execute(() -> {
                SpawnZoneData d = SpawnZoneData.of(server.overworld());
                door = d.door;
                chest = d.chest;
                center = d.center;
                spawn = d.spawn;
                ComfysSpawn.LOGGER.info("[DevSpawnTest] built={} center={} door={} chest={}", d.built, d.center, d.door, d.chest);
                server.overworld().setDayTime(6000);
                server.getPlayerList().getPlayers().forEach(p -> p.setGameMode(GameType.CREATIVE));
            });
            case 8 -> {
                mc.options.hideGui = true;
                mc.player.getAbilities().flying = true;
            }
            case 100 -> look(mc, 0, 0);
            case 110 -> shot(mc, "inicio-mirando-puerta");
            case 112 -> look(mc, 180, 5);
            case 118 -> shot(mc, "interior-hacia-cofre");
            case 119 -> {
                rel(mc, chest, 0, 0.6, 3.2, 180, 30);
                // Abre el cofre desde el servidor para ver su nombre y su contenido
                server.execute(() -> {
                    var sp = server.getPlayerList().getPlayers().get(0);
                    if (server.overworld().getBlockEntity(chest) instanceof MenuProvider menu) {
                        sp.openMenu(menu);
                    }
                });
            }
            case 128 -> {
                mc.options.hideGui = false;
            }
            case 130 -> shot(mc, "cofre-abierto");
            case 132 -> {
                mc.options.hideGui = true;
                mc.player.closeContainer();
            }
            case 140 -> shot(mc, "cofre");
            case 142 -> rel(mc, center, 6.5, 6.5, -8.5, 145, 25);
            case 155 -> shot(mc, "interior-alto");
            case 160 -> rel(mc, door, 0, 0.2, -6.5, 0, -12);
            case 180 -> shot(mc, "puerta-cerrada");
            case 182 -> toggle(server);
            case 182 + 10 -> shot(mc, "puerta-desatranque");
            case 182 + 45 -> shot(mc, "puerta-media");
            case 182 + 100 -> shot(mc, "puerta-abierta");
            case 290 -> rel(mc, door, 0, 1.5, 12.5, 180, 5);
            case 305 -> shot(mc, "fuera-abierta");
            case 307 -> toggle(server);
            case 307 + 45 -> shot(mc, "fuera-cerrando");
            case 307 + 100 -> shot(mc, "fuera-cerrada");
            case 410 -> rel(mc, door, 14, 12, 16, 150, 30);
            case 430 -> shot(mc, "exterior");
            case 432 -> rel(mc, center, -30, 14, -6, -100, 22);
            case 450 -> shot(mc, "exterior-lado");
            case 452 -> rel(mc, center, 10, 18, -34, 15, 25);
            case 470 -> shot(mc, "exterior-detras");
            case 472 -> rel(mc, door, 0, 3, 22, 180, 8);
            case 490 -> shot(mc, "exterior-frente");
            case 500 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Teletransporte RELATIVO a la puerta: "fwd" = hacia fuera (por donde mira la puerta), "right" = a su lado; yaw relativo también
    private static void rel(Minecraft mc, BlockPos base, double right, double up, double fwd, float yaw, float pitch) {
        var f = mc.level.getBlockState(door).getOptionalValue(com.comfyghoster.comfysspawn.GranPuertaBlock.FACING)
                .orElse(net.minecraft.core.Direction.SOUTH);
        var s = f.getCounterClockWise();
        tp(mc, base.getX() + 0.5 + s.getStepX() * right + f.getStepX() * fwd, base.getY() + up,
                base.getZ() + 0.5 + s.getStepZ() * right + f.getStepZ() * fwd, f.toYRot() + yaw, pitch);
    }

    private static void look(Minecraft mc, float yaw, float pitch) {
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
    }

    private static void tp(Minecraft mc, double x, double y, double z, float yaw, float pitch) {
        mc.player.getAbilities().flying = true;
        mc.player.moveTo(x, y, z, yaw, pitch);
        mc.player.setDeltaMovement(0, 0, 0);
        var server = mc.getSingleplayerServer();
        server.execute(() -> server.getPlayerList().getPlayers().forEach(p -> p.connection.teleport(x, y, z, yaw, pitch)));
    }

    private static void toggle(net.minecraft.server.MinecraftServer server) {
        server.execute(() -> {
            if (server.overworld().getBlockEntity(door) instanceof GranPuertaBlockEntity be) {
                be.toggle();
            }
        });
    }

    private static void createWorld(Minecraft mc) {
        String name = "comfysspawn-test-" + System.currentTimeMillis();
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        // El archivo de la prueba puede llevar "semilla" (y "plano" para un mundo superplano); si no, la semilla de siempre
        long seed = 20261210L;
        TAG = "";
        boolean flat = false;
        try {
            String txt = java.nio.file.Files.readString(new File(Minecraft.getInstance().gameDirectory, "comfysspawn-test.txt").toPath()).trim();
            for (String w : txt.split("[ ,;]+")) {
                if (w.equals("plano")) {
                    flat = true;
                } else if (!w.isEmpty()) {
                    seed = Long.parseLong(w);
                }
            }
        } catch (Exception ignored) {
        }
        var preset = flat ? WorldPresets.FLAT : WorldPresets.NORMAL;
        TAG = (flat ? "plano-" : "") + seed + "-";
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(seed, true, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(preset).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "spawn-" + TAG + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysSpawn.LOGGER.info("[DevSpawnTest] {}", message.getString()));
    }
}
