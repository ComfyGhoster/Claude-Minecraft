package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysmovements-remo.txt. En el jar del modpack no hace nada. En un mundo
// plano en supervivencia hace una piscina larga, se sube a una barca y mide (velocidad, ritmo de los remos y hambre gastada en el
// servidor) remando normal y remando rápido; después, en tierra, corriendo normal y corriendo rápido. Lo escribe en el registro y cierra
public final class DevRowTest {
    private static final String WORLD = "comfysmovements-remo";
    private static int ticks = -1;
    private static Vec3 from;
    private static float paddleFrom;
    private static net.minecraft.core.BlockPos poolBase;

    private DevRowTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysmovements-remo.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        var up = mc.options.keyUp;
        var sprint = mc.options.keySprint;
        switch (t) {
            case 20 -> {
                player.setYRot(0.0f);
                pool(mc, player);
            }
            case 30 -> mountBoat(mc, player);
            case 40 -> {
                log("en barca: " + (player.getVehicle() instanceof Boat) + ", y=" + player.getVehicle().getY() + ", agua debajo: "
                        + mc.level.getFluidState(player.getVehicle().blockPosition()).getType());
                FastSprint.devHeld = false;
                up.setDown(true);
            }
            // Remando normal (dejando 20 ticks para coger velocidad)
            case 60 -> start(mc, player);
            case 100 -> {
                measure(mc, player, "remando normal");
                FastSprint.devHeld = true;
            }
            case 120 -> start(mc, player);
            case 160 -> {
                measure(mc, player, "remando rápido");
                FastSprint.devHeld = false;
                up.setDown(false);
                command(mc, "ride @s dismount");
            }
            case 170 -> command(mc, "tp @s ~10 -60 ~ 0 0");
            // En tierra: correr normal y luego (soltar y volver a mantener) correr rápido
            case 180 -> {
                up.setDown(true);
                sprint.setDown(true);
            }
            case 200 -> start(mc, player);
            case 240 -> {
                measure(mc, player, "corriendo normal (corre: " + player.isSprinting() + ")");
                FastSprint.devHeld = true;
            }
            case 250 -> start(mc, player);
            case 290 -> {
                measure(mc, player, "corriendo rápido (rápido: " + FastSprint.isFast(player) + ")");
                up.setDown(false);
                sprint.setDown(false);
                FastSprint.devHeld = null;
            }
            case 300 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static ServerPlayer serverPlayer(Minecraft mc, LocalPlayer player) {
        var server = mc.getSingleplayerServer();
        return server == null ? null : server.getPlayerList().getPlayer(player.getUUID());
    }

    private static void command(Minecraft mc, String cmd) {
        var server = mc.getSingleplayerServer();
        LocalPlayer player = mc.player;
        if (server == null || player == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(player.getUUID());
            if (sp != null) {
                server.getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(4), cmd);
            }
        });
    }

    // La piscina: 2 bloques de hondo, 9 de ancho y 60 de largo hacia +Z (en el servidor, bloque a bloque)
    private static void pool(Minecraft mc, LocalPlayer player) {
        var server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(player.getUUID());
            if (sp == null) {
                return;
            }
            var base = sp.blockPosition();
            poolBase = base;
            int n = 0;
            for (int x = -8; x <= 8; x++) {
                for (int z = -3; z <= 90; z++) {
                    for (int y = -2; y <= -1; y++) {
                        if (sp.serverLevel().setBlock(base.offset(x, y, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2)) {
                            n++;
                        }
                    }
                }
            }
            log("piscina: " + n + " bloques de agua");
        });
    }

    // Pone una barca en el agua, mirando hacia +Z, y sube al jugador (en el servidor)
    private static void mountBoat(Minecraft mc, LocalPlayer player) {
        var server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(player.getUUID());
            if (sp == null) {
                return;
            }
            Boat boat = new Boat(sp.serverLevel(), poolBase.getX() + 0.5, poolBase.getY() - 0.1, poolBase.getZ() + 0.5);
            boat.setYRot(0.0f);
            sp.serverLevel().addFreshEntity(boat);
            log("barca puesta: " + sp.startRiding(boat, true));
        });
    }

    private static void start(Minecraft mc, LocalPlayer player) {
        from = (player.getVehicle() != null ? player.getVehicle() : player).position();
        paddleFrom = player.getVehicle() instanceof Boat boat ? boat.getRowingTime(0, 1.0f) : 0.0f;
        ServerPlayer sp = serverPlayer(mc, player);
        if (sp != null) {
            mc.getSingleplayerServer().execute(() -> sp.getFoodData().setExhaustion(0.0f));
        }
    }

    private static void measure(Minecraft mc, LocalPlayer player, String what) {
        Vec3 now = (player.getVehicle() != null ? player.getVehicle() : player).position();
        double blocks = Math.hypot(now.x - from.x, now.z - from.z);
        float paddle = player.getVehicle() instanceof Boat boat ? boat.getRowingTime(0, 1.0f) - paddleFrom : 0.0f;
        ServerPlayer sp = serverPlayer(mc, player);
        float exhaustion = sp != null ? sp.getFoodData().getExhaustionLevel() : -1.0f;
        if (sp != null) {
            Vec3 v = (player.getVehicle() != null ? player.getVehicle() : player).getDeltaMovement();
            log(String.format("  de %.1f,%.1f a %.1f,%.1f, velocidad final %.3f", from.x, from.z, now.x, now.z, Math.hypot(v.x, v.z)));
            log("  vida " + sp.getHealth() + ", saltos " + sp.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.JUMP))
                    + ", comida " + sp.getFoodData().getFoodLevel() + ", saturación " + sp.getFoodData().getSaturationLevel());
        }
        log(String.format("%s: %.2f bloques/s, remos %.2f rad/tick, hambre %.3f en %.1f bloques (%.4f por bloque)", what,
                blocks / 40.0 * 20.0, paddle / 40.0, exhaustion, blocks, blocks > 0 ? exhaustion / blocks : 0.0));
    }

    private static void log(String message) {
        ComfysMovements.LOGGER.info("[DevRowTest] {}", message);
    }

    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
