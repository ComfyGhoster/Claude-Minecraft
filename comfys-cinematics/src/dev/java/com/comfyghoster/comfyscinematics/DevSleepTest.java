package com.comfyghoster.comfyscinematics;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (run/comfyscinematics-dormir.txt): se duerme de verdad en un mundo normal y se fotografía la noche. El archivo dice
// los casos, separados por espacios: raso, casa, cueva, tercera, tormenta, siesta, dano, muerte, saltar, sinciclo, despierto, tp, sinserver, apagada,
// cerrar. En todos se mueve el ratón durante la cinemática y se comprueba que el personaje no gira. Registro: "[P]"
public final class DevSleepTest {
    private static final String MARKER = "comfyscinematics-dormir.txt";
    // (con más mods, otro mundo: el de sin ellos no tiene sus cosas)
    private static final String WORLD = "comfyscinematics-dormir" + (net.neoforged.fml.ModList.get().size() > 6 ? "-mods" : "");
    private static int menuTicks;
    private static List<String> cases;
    private static int index = -1;
    private static int ticks;
    private static int seenTicks;
    private static boolean seen;
    private static int after;
    private static boolean done;
    private static BlockPos home;
    private static BlockPos bed;
    private static float yawBefore;
    private static float maxTurn;
    private static int frames;
    private static int shots;
    private static long lastTime;
    private static long maxStep;
    private static int backwards;
    private static double maxMove;
    private static double maxTurnCam;
    private static net.minecraft.world.phys.Vec3 lastCam;
    private static float lastCamYaw;
    private static long began;

    private DevSleepTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> frame());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (cases == null) {
            File marker = new File(mc.gameDirectory, MARKER);
            // (cualquier menú: Comfy's Tales pone el suyo)
            if (mc.level == null && mc.screen != null && mc.getOverlay() == null && ++menuTicks > 40 && marker.exists()) {
                try {
                    cases = List.of(Files.readString(marker.toPath()).trim().split("\\s+"));
                } catch (IOException e) {
                    cases = List.of("raso");
                }
                Config.JOIN_CINEMATIC.set(false);
                Config.FIRST_FALL.set(false);
                Config.TELEPORT_CINEMATIC.set(false);
                Config.TELEPORT_EFFECT.set(false);
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(true, null);
                if (cases.get(0).startsWith("red:")) {
                    // (servidor dedicado: el guion le ha dado permisos a Dev)
                    String address = "127.0.0.1:" + cases.get(0).substring(4);
                    net.minecraft.client.gui.screens.ConnectScreen.startConnecting(mc.screen, mc, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address),
                            new net.minecraft.client.multiplayer.ServerData("prueba", address, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
                    return;
                }
                LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
                if (mc.getLevelSource().levelExists(WORLD)) {
                    mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
                } else {
                    mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(2026L, true, false),
                            r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                            new TitleScreen());
                }
            }
            return;
        }
        if (done) {
            if (++after == 40) {
                log("FIN estado={} hora={} interfaz={} capa={} vista={}", CinematicDirector.state(), NightClock.active(), mc.options.hideGui, mc.getOverlay(),
                        mc.options.getCameraType());
                mc.stop();
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        // (el creador de personaje de Tales, que pausa el juego)
        if (mc.screen != null && mc.screen.getClass().getSimpleName().equals("CharacterScreen") && ticks > 40) {
            server(mc, DevSleepTest::giveRace);
            mc.setScreen(null);
        }
        ticks++;
        if (index < 0) {
            if (ticks == 160) {
                home = mc.player.blockPosition();
                next();
            }
            return;
        }
        String c = cases.get(index);
        if (ticks == 5) {
            arrange(mc, c);
        }
        if (c.startsWith("red:")) {
            network(mc);
        } else if (ticks == 30) {
            server(mc, p -> {
                p.startSleepInBed(bed).ifLeft(problem -> log("{}: no se pudo dormir: {}", c, problem));
            });
        }
        if (ticks == 3 || seen && !on(mc) && after == 40) {
            // (control: fuera de la cinemática el mismo movimiento SÍ gira)
            float before = mc.player.getYRot();
            mouse(mc);
            log("{}: control del ratón fuera de la cinemática: gira {} grados", c, mc.player.getYRot() - before);
            mc.player.setYRot(before);
        }
        if (ticks == 60) {
            log("{}: durmiendo={} hora={}", c, mc.player.isSleeping(), mc.level.getDayTime());
        }
        if (c.equals("despierto") && ticks == 40) {
            SleepClient.onPayload(new NightSkipPayload(mc.level.getDayTime(), mc.level.getDayTime() + 11000L, false));
        }
        if (c.equals("sinserver") && ticks > 60 && !mc.player.isSleeping() && !Config.SLEEP_CINEMATIC.get()) {
            // (el mensaje del servidor se ha ignorado: queda el salto de la hora)
            log("sinserver: despierto, hora={}", mc.level.getDayTime());
            Config.SLEEP_CINEMATIC.set(true);
        }
        boolean on = CinematicDirector.blocking() || NightClock.active();
        if (on && !seen) {
            seen = true;
            began = System.nanoTime();
            yawBefore = mc.player.getYRot();
        }
        if (seen && on) {
            seenTicks++;
            double t = CinematicDirector.time(0.0f);
            if (seenTicks == 50) {
                switch (c) {
                    case "dano" -> server(mc, p -> p.hurt(p.damageSources().generic(), 3.0f));
                    case "muerte" -> server(mc, ServerPlayer::kill);
                    case "saltar" -> CinematicDirector.skip();
                    case "tp", "cuevatp" -> server(mc, p -> run(p, "tp @s ~-1 ~ ~1"));
                    case "cerrar" -> {
                        done = true;
                        after = 0;
                        mc.level.disconnect();
                        mc.disconnect(new TitleScreen());
                    }
                    default -> {
                    }
                }
                if (done) {
                    return;
                }
            }
            if (seenTicks == 20) {
                log("{}: t={} lluvia={} pose={} jugador={} cuerpo escondido={}", c, t, mc.level.getRainLevel(1.0f), mc.player.getPose(), mc.player.position(),
                        CinematicDirector.hidesPlayer());
            }
        }
        if (seen && !on && ++after == 5) {
            shoot(mc, c.replace(':', '-'), "fin");
        }
        if (seen && !on && after > 60 || !seen && ticks > (c.equals("sinciclo") || c.equals("apagada") ? 220 : 500)) {
            report(mc, c);
            next();
        }
    }

    private static boolean on(Minecraft mc) {
        return CinematicDirector.blocking() || NightClock.active();
    }

    private static void report(Minecraft mc, String c) {
        log("{}: vista={} estado={} giro del personaje={} pasos de hora máx={} atrás={} cámara: salto máx={} giro máx={} fotogramas={} capa={} interfaz={} pantalla={} pose={} pos={} hora cliente={} lluvia={}",
                c, mc.options.getCameraType(), seen ? "vista" : "NO HUBO", maxTurn, maxStep, backwards, String.format(Locale.ROOT, "%.3f", maxMove),
                String.format(Locale.ROOT, "%.2f", maxTurnCam), frames, mc.getOverlay(), mc.options.hideGui, mc.screen, mc.player.getPose(), mc.player.position(),
                mc.level.getDayTime(), mc.level.getRainLevel(1.0f));
        server(mc, p -> log("{}: servidor hora={} llueve={} pos={} veces dormido={} desde el descanso={} reaparición={} vida={}", c, p.serverLevel().getDayTime(),
                p.serverLevel().isRaining(), p.position(), p.getStats().getValue(Stats.CUSTOM.get(Stats.SLEEP_IN_BED)),
                p.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)), p.getRespawnPosition(), p.getHealth()));
    }

    private static void network(Minecraft mc) {
        var link = mc.player.connection;
        BlockPos at = home;
        String cell = at.getX() + " " + at.getY() + " ";
        switch (ticks) {
            case 6 -> link.sendCommand("time set 12700");
            case 7 -> link.sendCommand("weather clear");
            case 5 -> link.sendCommand("difficulty peaceful");
            case 28 -> link.sendCommand("tp @s " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 0.5));
            case 8 -> link.sendCommand("fill ~-3 ~ ~-3 ~3 ~3 ~3 air");
            case 9 -> link.sendCommand("setblock " + cell + (at.getZ() + 2) + " red_bed[part=foot,facing=north]");
            case 10 -> link.sendCommand("setblock " + cell + (at.getZ() + 1) + " red_bed[part=head,facing=north]");
            case 30 -> mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                    net.minecraft.world.phys.Vec3.atCenterOf(at.offset(0, 0, 1)), Direction.UP, at.offset(0, 0, 1), false));
            default -> {
            }
        }
    }

    private static void arrange(Minecraft mc, String c) {
        mc.options.setCameraType(c.equals("tercera") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        Config.SLEEP_CINEMATIC.set(!c.equals("apagada") && !c.equals("sinserver"));
        bed = null;
        server(mc, p -> {
            ServerLevel level = p.serverLevel();
            run(p, "effect give @s instant_health 1 5 true");
            run(p, "gamerule doDaylightCycle " + !c.equals("sinciclo"));
            run(p, c.equals("tormenta") || c.equals("siesta") ? "weather thunder 6000" : "weather clear 6000");
            if (c.equals("siesta")) {
                level.setRainLevel(1.0f);
                level.setThunderLevel(1.0f);
            }
            run(p, "time set " + (c.equals("siesta") ? 26000 : 12700));
            int x = home.getX();
            int z = home.getZ();
            boolean house = c.equals("casa") || c.equals("siesta") || c.equals("tercera");
            if (house) {
                x += 24;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (house) {
                fill(level, x - 4, y - 1, z - 4, x + 4, y - 1, z + 4, "oak_planks", p);
                fill(level, x - 4, y, z - 4, x + 4, y + 4, z + 4, "air", p);
                run(p, "fill " + (x - 4) + " " + y + " " + (z - 4) + " " + (x + 4) + " " + (y + 3) + " " + (z + 4) + " oak_planks outline");
                run(p, "fill " + (x - 5) + " " + (y + 4) + " " + (z - 5) + " " + (x + 5) + " " + (y + 4) + " " + (z + 5) + " spruce_planks");
                run(p, "fill " + (x - 3) + " " + (y + 5) + " " + (z - 5) + " " + (x + 3) + " " + (y + 5) + " " + (z + 5) + " spruce_planks");
                run(p, "fill " + (x - 4) + " " + (y + 1) + " " + (z - 1) + " " + (x - 4) + " " + (y + 2) + " " + (z + 1) + " glass");
                run(p, "setblock " + (x + 2) + " " + (y + 2) + " " + (z + 2) + " lantern");
            } else if (c.startsWith("cueva")) {
                y = 14;
                run(p, "fill " + (x - 3) + " " + (y - 1) + " " + (z - 3) + " " + (x + 3) + " " + (y + 3) + " " + (z + 3) + " stone");
                run(p, "fill " + (x - 2) + " " + y + " " + (z - 2) + " " + (x + 2) + " " + (y + 2) + " " + (z + 2) + " air");
                run(p, "setblock " + (x + 2) + " " + y + " " + (z + 2) + " torch");
            } else {
                run(p, "fill " + (x - 3) + " " + y + " " + (z - 3) + " " + (x + 3) + " " + (y + 3) + " " + (z + 3) + " air");
                run(p, "fill " + (x - 3) + " " + (y - 1) + " " + (z - 3) + " " + (x + 3) + " " + (y - 1) + " " + (z + 3) + " grass_block");
            }
            if (c.equals("prado")) {
                // (un claro hacia el este, para la toma junto a la cama)
                for (int i = 0; i < 5; i++) {
                    run(p, "fill " + (x - 8 + i * 20) + " " + y + " " + (z - 22) + " " + (x + 11 + i * 20) + " " + (y + 30) + " " + (z + 22) + " air");
                }
            }
            BlockPos head = new BlockPos(x, y, z);
            var state = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
            level.setBlock(head.south(), state.setValue(BedBlock.PART, BedPart.FOOT), 2);
            level.setBlock(head, state.setValue(BedBlock.PART, BedPart.HEAD), 3);
            run(p, "tp @s " + (x + 1.5) + " " + y + " " + (z + 0.5) + " 90 10");
            bed = head;
        });
    }

    private static void fill(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, String block, ServerPlayer p) {
        run(p, "fill " + x0 + " " + y0 + " " + z0 + " " + x1 + " " + y1 + " " + z1 + " " + block);
    }

    // Mueve el ratón de mentira, por el mismo camino que el de verdad
    private static void mouse(Minecraft mc) {
        try {
            for (String name : new String[] { "accumulatedDX", "accumulatedDY" }) {
                Field f = MouseHandler.class.getDeclaredField(name);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, name.endsWith("X") ? 14.0 : 3.0);
            }
            Method m = MouseHandler.class.getDeclaredMethod("turnPlayer", double.class);
            m.setAccessible(true);
            m.invoke(mc.mouseHandler, 0.016);
        } catch (ReflectiveOperationException e) {
            log("ratón: {}", e.toString());
        }
    }

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (cases == null || index < 0 || done || mc.player == null || mc.level == null || ticks < 6) {
            return;
        }
        String c = cases.get(index);
        if (CinematicDirector.blocking()) {
            float before = mc.player.getYRot();
            mouse(mc);
            maxTurn = Math.max(maxTurn, Math.abs(mc.player.getYRot() - before));
        }
        if (!seen) {
            lastTime = mc.level.getDayTime();
            return;
        }
        if (after == 0) {
            frames++;
            long now = mc.level.getDayTime();
            maxStep = Math.max(maxStep, now - lastTime);
            backwards += now < lastTime ? 1 : 0;
            lastTime = now;
            var cam = mc.gameRenderer.getMainCamera();
            if (lastCam != null && CinematicDirector.sleepBlack() < 0.9) {
                maxMove = Math.max(maxMove, cam.getPosition().distanceTo(lastCam));
                maxTurnCam = Math.max(maxTurnCam, Math.abs(net.minecraft.util.Mth.wrapDegrees(cam.getYRot() - lastCamYaw)));
            }
            lastCam = CinematicDirector.sleepBlack() < 0.9 ? cam.getPosition() : null;
            lastCamYaw = cam.getYRot();
            if ((System.nanoTime() - began) / 1.0e6 > shots * 420.0) {
                shoot(mc, c.replace(':', '-'), String.format("%02d", shots));
                if (shots % 4 == 1) {
                    log("{}: foto {} t={} hora={} cámara={} yaw={} pitch={} negro={}", c, shots, CinematicDirector.frameTime(), now, cam.getPosition(), cam.getYRot(),
                            cam.getXRot(), CinematicDirector.sleepBlack());
                }
                shots++;
            }
        }
    }

    private static void shoot(Minecraft mc, String c, String name) {
        Screenshot.grab(mc.gameDirectory, "sueno-" + c + "-" + name + ".png", mc.getMainRenderTarget(), m -> {
        });
    }

    private static void next() {
        index++;
        ticks = 0;
        seen = false;
        seenTicks = 0;
        after = 0;
        frames = 0;
        shots = 0;
        maxTurn = 0.0f;
        maxStep = 0L;
        backwards = 0;
        maxMove = 0.0;
        maxTurnCam = 0.0;
        lastCam = null;
        if (index >= cases.size()) {
            done = true;
        }
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> action.accept(server.getPlayerList().getPlayers().get(0)));
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void giveRace(ServerPlayer player) {
        try {
            Object race = Class.forName("com.comfyghoster.comfystales.ModAttachments").getField("RACE").get(null);
            player.setData((java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<String>>) (java.util.function.Supplier) race, "human");
        } catch (ReflectiveOperationException e) {
            log("no se pudo dar personaje: {}", e.toString());
        }
    }

    private static void run(ServerPlayer player, String command) {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
    }

    private static void log(String text, Object... args) {
        ComfysCinematics.LOGGER.info("[P] " + text, args);
    }
}
