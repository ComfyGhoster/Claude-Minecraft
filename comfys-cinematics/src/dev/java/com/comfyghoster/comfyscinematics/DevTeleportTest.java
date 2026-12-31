package com.comfyghoster.comfyscinematics;

import java.io.File;
import java.util.function.Consumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (run/comfyscinematics-teleport.txt): entra a un mundo de pruebas con terreno normal, espera a que acabe
// la cinemática de entrada y prueba los teletransportes uno detrás de otro, haciendo fotos (run/screenshots/comfyscinematics-tp-*.png):
// 0. prepararlo todo (de día, en tierra firme), 1. /tp lejos (el velo y el vuelo desde el cielo), 2. una perla de ender (el destello),
// 3. otra perla vista desde detrás (las hojas alrededor), 4. una fruta coral, 5. un teletransporte "de otro mod" (sin evento: tiene
// que notarlo por el salto). Cada paso espera a que no haya ninguna cinemática.
// Registro en logs/latest.log ("[DevTeleportTest]"). Al acabar cierra el juego (salvo que exista run/mantener-abierto.txt)
public final class DevTeleportTest {
    private static final String MARKER = "comfyscinematics-teleport.txt";
    private static final String WORLD = "comfyscinematics-teleport";
    private static int ticks = -1;
    // Ticks seguidos sin cinemática ni ventana (para empezar cuando todo está quieto)
    private static int idle;
    private static int step;
    private static int stepTicks;
    private static boolean settled;
    private static int lastFlightShot = -1;
    // Cuándo empezó el destello de la perla (para fotografiarlo justo)
    private static int flashSeen = -1;
    private static TeleportPayload lastLogged;

    private DevTeleportTest() {
    }

    static boolean active(Minecraft mc) {
        return !FMLEnvironment.production && new File(mc.gameDirectory, MARKER).exists();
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
            if (mc.screen instanceof TitleScreen && active(mc)) {
                ticks = 0;
                log("abriendo el mundo de pruebas {}", WORLD);
                if (mc.getLevelSource().levelExists(WORLD)) {
                    mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
                } else {
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                    LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                            WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261121L, false, false),
                            registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value()
                                    .createWorldDimensions(),
                            new TitleScreen());
                }
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        logPayload();
        if (step >= 99) {
            return;
        }
        // Cada paso empieza cuando todo está quieto: sin cinemática ni ventana durante 40 ticks seguidos (la entrada al mundo, la
        // caída del cielo si el mundo es nuevo, o el teletransporte del paso anterior)
        if (!settled) {
            idle = CinematicDirector.blocking() || mc.screen != null || !TeleportFx.phase().equals("NADA") ? 0 : idle + 1;
            settled = idle >= 40;
            if (ticks > 20 * 300) {
                log("ERROR: nunca se quedó todo quieto (paso {})", step);
                finish(mc);
            }
            return;
        }
        stepTicks++;
        switch (step) {
            case 0 -> prepare(mc);
            case 1 -> commandTeleport(mc);
            case 2 -> pearl(mc, false);
            case 3 -> pearl(mc, true);
            case 4 -> chorus(mc);
            case 5 -> otherModTeleport(mc);
            default -> finish(mc);
        }
    }

    // 0. De día, sin lluvia y en tierra firme junto al punto de aparición (si el mundo ya existía, el jugador puede estar en el agua)
    private static void prepare(Minecraft mc) {
        if (stepTicks == 1) {
            log("preparando: jugador en {}", mc.player.position());
            server(mc, player -> {
                run(player, "time set 1500");
                run(player, "weather clear");
                var spawn = player.serverLevel().getSharedSpawnPos();
                int[] spot = landSpot(player, spawn.getX(), spawn.getZ());
                player.teleportTo(player.serverLevel(), spot[0] + 0.5, spot[1], spot[2] + 0.5, 0.0f, 0.0f);
            });
        }
        if (stepTicks == 10) {
            next(1);
        }
    }

    // 1. /tp a unos 320 bloques, encima de tierra firme: tiene que salir el velo y después el vuelo
    private static void commandTeleport(Minecraft mc) {
        if (stepTicks == 5) {
            server(mc, player -> {
                int[] spot = landSpot(player, player.getBlockX() + 320, player.getBlockZ() + 60);
                run(player, "tp @s " + spot[0] + ".5 " + spot[1] + " " + spot[2] + ".5");
            });
        }
        // fotos según la fase: el velo cada 10 ticks, el vuelo cada 4 ticks de su tiempo y la apertura del velo
        String phase = TeleportFx.phase();
        if (stepTicks > 5) {
            if (phase.equals("VELO") && (stepTicks - 6) % 10 == 0) {
                shot(mc, "tp1-velo-" + stepTicks);
            } else if (phase.equals("VUELO")) {
                int t = (int) CinematicDirector.time(0.0f);
                if (t % 4 == 0 && t != lastFlightShot) {
                    lastFlightShot = t;
                    shot(mc, "tp1-vuelo-" + t);
                }
            } else if (phase.equals("ABRIENDO") && stepTicks % 3 == 0) {
                shot(mc, "tp1-abriendo-" + stepTicks);
            }
        }
        if (stepTicks > 30 && phase.equals("NADA") && !CinematicDirector.blocking()) {
            shot(mc, "tp1-final");
            next(2);
        } else if (stepTicks > 600) {
            log("ERROR: la cinemática del teletransporte no terminó");
            next(2);
        }
    }

    // 2 y 3. Una perla de ender hacia delante: el destello (en primera persona; y luego desde detrás, para ver las hojas)
    private static void pearl(Minecraft mc, boolean thirdPerson) {
        String name = thirdPerson ? "tp3" : "tp2";
        if (stepTicks == 2) {
            mc.options.setCameraType(thirdPerson ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            flashSeen = -1;
        }
        if (stepTicks == 10) {
            server(mc, player -> {
                ThrownEnderpearl pearl = new ThrownEnderpearl(player.serverLevel(), player);
                pearl.setItem(new ItemStack(Items.ENDER_PEARL));
                pearl.shootFromRotation(player, -20.0f, player.getYRot(), 0.0f, 1.4f, 0.0f);
                player.serverLevel().addFreshEntity(pearl);
            });
        }
        if (flashSeen < 0 && TeleportFx.phase().equals("DESTELLO")) {
            flashSeen = stepTicks;
            log("{}: destello en el tick {}", name, stepTicks);
        }
        if (flashSeen >= 0) {
            int since = stepTicks - flashSeen;
            if (since == 0 || since == 2 || since == 5 || since == 9 || since == 14 || since == 22) {
                shot(mc, name + "-" + since);
            }
        }
        if (stepTicks > 140 || (flashSeen >= 0 && stepTicks - flashSeen > 40)) {
            if (flashSeen < 0) {
                log("ERROR: {}: la perla no dio destello", name);
            }
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            next(step + 1);
        }
    }

    // 5. Como lo haría otro mod (Waystones...): se mueve al jugador sin evento. Tiene que notarse por el salto (tipo 0 = OTHER)
    private static void otherModTeleport(Minecraft mc) {
        if (stepTicks == 5) {
            server(mc, player -> {
                int[] spot = landSpot(player, player.getBlockX() - 150, player.getBlockZ() + 20);
                player.teleportTo(player.serverLevel(), spot[0] + 0.5, spot[1], spot[2] + 0.5, player.getYRot(), player.getXRot());
            });
        }
        if (stepTicks == 20 || stepTicks == 50 || stepTicks == 80) {
            shot(mc, "tp5-" + stepTicks);
        }
        if (stepTicks > 100 && !CinematicDirector.blocking()) {
            next(6);
        } else if (stepTicks > 600) {
            next(6);
        }
    }

    // 4. Una fruta coral (salto corto, al azar; en tierra firme, que en el agua no encuentra sitio)
    private static void chorus(Minecraft mc) {
        if (stepTicks == 5) {
            server(mc, player -> new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(player.serverLevel(), player));
        }
        if (stepTicks == 8 || stepTicks == 14) {
            shot(mc, "tp4-chorus-" + stepTicks);
        }
        if (stepTicks > 50) {
            next(5);
        }
    }

    private static void next(int newStep) {
        step = newStep;
        stepTicks = 0;
        settled = false;
        idle = 0;
        log("--- paso {}", newStep);
    }

    private static void finish(Minecraft mc) {
        log("fin de la prueba");
        if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
        step = 99;
    }

    // Cada aviso de teletransporte que llega, al registro
    private static void logPayload() {
        TeleportPayload p = TeleportFx.lastPayload;
        if (p != null && p != lastLogged) {
            lastLogged = p;
            log("aviso: tipo={} partes={} de {} a {} (distancia {})", p.kind(), p.parts(), p.from(), p.to(),
                    String.format("%.1f", p.from().distanceTo(p.to())));
        }
    }

    private static void shot(Minecraft mc, String name) {
        var cam = mc.gameRenderer.getMainCamera();
        Cinematic current = CinematicDirector.current();
        log("foto {}: fase={} director={} cinematica={} t={} camara={} jugador={}", name, TeleportFx.phase(), CinematicDirector.state(),
                current == null ? "-" : current.id(), String.format("%.1f", CinematicDirector.time(0.0f)), cam.getPosition(),
                mc.player.position());
        Screenshot.grab(mc.gameDirectory, "comfyscinematics-" + name + ".png", mc.getMainRenderTarget(), m -> {
        });
    }

    // Hace algo en el servidor (el del propio mundo), con el jugador de allí
    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            if (!server.getPlayerList().getPlayers().isEmpty()) {
                action.accept(server.getPlayerList().getPlayers().get(0));
            }
        });
    }

    // La altura del suelo en (x, z). Primero se carga (o se genera) ese chunk: si no, Minecraft devuelve el fondo del mundo
    private static int groundAt(ServerPlayer player, int x, int z) {
        player.serverLevel().getChunk(x >> 4, z >> 4);
        return player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    // Un sitio de tierra firme (ni agua ni copa de árbol) cerca de (x, z): {x, y, z}
    private static int[] landSpot(ServerPlayer player, int x0, int z0) {
        for (int k = 0; k < 40; k++) {
            int x = x0 + (k % 8) * 20;
            int z = z0 + (k / 8) * 20;
            int y = groundAt(player, x, z);
            BlockState ground = player.serverLevel().getBlockState(new BlockPos(x, y - 1, z));
            if (ground.getFluidState().isEmpty() && !ground.is(BlockTags.LEAVES)) {
                return new int[] { x, y, z };
            }
        }
        return new int[] { x0, groundAt(player, x0, z0), z0 };
    }

    private static void run(ServerPlayer player, String command) {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
    }

    private static void log(String text, Object... args) {
        ComfysCinematics.LOGGER.info("[DevTeleportTest] " + text, args);
    }
}
