package com.comfyghoster.comfyscinematics;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (run/comfyscinematics-horda.txt): la cinemática de la horda con zombis de verdad, en un mundo plano de
// noche. El archivo dice qué casos hacer, separados por espacios (o nada: todos): frente, espalda, tercera, fps30, pared, tecla, ventana
// y, con el mundo abierto a la red local (ahí el juego NO se pausa), dano, muerte y cerrar. Cada caso guarda fotos en screenshots/
// (horda-<caso>-*.png) y un archivo run/horda-<caso>.csv con la cámara y las franjas de CADA fotograma, para buscar saltos.
// Hace falta firstFall = false y joinCinematic = false en el config (la prueba no los toca). Registro: "[DevHordeTest]"
public final class DevHordeTest {
    private static final String MARKER = "comfyscinematics-horda.txt";
    private static final String WORLD = "comfyscinematics-horda";
    private static final double[] SHOTS = { 0, 2, 4, 7, 12, 16.5, 19, 21, 23 };
    private static List<String> cases;
    private static int index = -1;
    private static int ticks;
    private static boolean seen;
    private static boolean done;
    private static boolean cutDone;
    private static int shot;
    private static int after;
    private static int framesAfter;
    private static long startNanos;
    private static double lengthMs;
    private static final List<String> ROWS = new ArrayList<>();

    private DevHordeTest() {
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
            if (mc.screen instanceof TitleScreen && marker.exists()) {
                try {
                    String text = Files.readString(marker.toPath()).trim();
                    cases = List.of((text.length() < 3 ? "frente espalda tercera fps30 pared tecla ventana dano muerte cerrar" : text).split("\\s+"));
                } catch (IOException e) {
                    cases = List.of("frente");
                }
                open(mc);
            }
            return;
        }
        if (done) {
            // (tras "cerrar" se vuelve al título: se comprueba que no quedó nada puesto)
            if (++after == 40) {
                log("al final: estado={} interfazEscondida={} superpuesta={} vista={}", CinematicDirector.state(), mc.options.hideGui, mc.getOverlay(),
                        mc.options.getCameraType());
                mc.stop();
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        ticks++;
        if (index < 0) {
            if (ticks == 60) {
                next(mc);
            }
            return;
        }
        String c = cases.get(index);
        if (c.equals("config")) {
            configScreen(mc);
            return;
        }
        if (ticks == 5) {
            arrange(mc, c);
        }
        boolean on = playing();
        if (seen && on) {
            double t = CinematicDirector.time(0.0f);
            if (!cutDone && t >= 14) {
                cutDone = true;
                cut(mc, c);
            }
        }
        if (seen && !on && !CinematicDirector.blocking() && ++after > 25) {
            report(mc, c);
            next(mc);
        } else if (ticks > 400) {
            log("caso {}: ERROR, no hubo cinemática (o no acabó): estado={}", c, CinematicDirector.state());
            next(mc);
        }
    }

    // La pantalla de configuración: fotos de la portada y de las dos secciones
    private static void configScreen(Minecraft mc) {
        if (ticks == 5 || ticks == 40) {
            var mod = net.neoforged.fml.ModList.get().getModContainerById(ComfysCinematics.MODID).orElseThrow();
            mc.setScreen(new net.neoforged.neoforge.client.gui.ConfigurationScreen(mod, new net.minecraft.client.gui.screens.PauseScreen(true)));
        }
        if (ticks == 15) {
            shoot(mc, "config", "0");
        }
        if (ticks == 20 || ticks == 50) {
            String wanted = Component.translatable("comfyscinematics.configuration.section.comfyscinematics." + (ticks == 20 ? "client" : "common") + ".toml").getString();
            for (var child : List.copyOf(mc.screen.children())) {
                press(child, wanted);
            }
        }
        if (ticks == 30 || ticks == 60) {
            shoot(mc, "config", ticks == 30 ? "cliente" : "comun");
        }
        if (ticks == 70) {
            mc.setScreen(null);
            next(mc);
        }
    }

    private static void press(net.minecraft.client.gui.components.events.GuiEventListener item, String wanted) {
        if (item instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().contains(wanted)) {
            b.onPress();
        } else if (item instanceof net.minecraft.client.gui.components.events.ContainerEventHandler box) {
            for (var child : List.copyOf(box.children())) {
                press(child, wanted);
            }
        }
    }

    private static boolean playing() {
        Cinematic current = CinematicDirector.current();
        return current != null && current.id().equals("horde");
    }

    private static void open(Minecraft mc) {
        log("casos: {}", cases);
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(7L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    // Prepara el caso: el jugador en su sitio y siete zombis de verdad a unos 9-13 bloques
    private static void arrange(Minecraft mc, String c) {
        mc.options.setCameraType(c.equals("tercera") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        mc.options.framerateLimit().set(c.equals("fps30") ? 30 : 120);
        if ((c.equals("dano") || c.equals("muerte") || c.equals("cerrar")) && !mc.getSingleplayerServer().isPublished()) {
            log("abierto a la red local: {}", mc.getSingleplayerServer().publishServer(GameType.SURVIVAL, true, 25611));
        }
        server(mc, p -> {
            // (sin matarlos: el humo de los muertos taparía la siguiente toma)
            for (var e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(80.0))) {
                e.discard();
            }
            run(p, "time set 13200");
            run(p, "effect clear @s");
            run(p, "effect give @s instant_health 1 5 true");
            run(p, "fill -6 -60 -6 6 -55 6 air");
            if (c.equals("pared")) {
                // un techo a ras de la cabeza: la cámara, que sube un poco, no puede meterse en él (y tiene que quedarse por debajo de -58)
                run(p, "fill -3 -58 -3 3 -58 3 stone");
            }
            float yaw = c.equals("fps30") ? 60.0f : c.equals("espalda") ? 180.0f : c.equals("tercera") ? 40.0f : 25.0f;
            run(p, "tp @s 0.5 -60 0.5 " + yaw + " 8");
            for (int i = 0; i < 7; i++) {
                run(p, "summon zombie " + (-4.5 + i * 1.5) + " -60 " + (10.5 + i % 3 * 1.6) + " {PersistenceRequired:1b,Rotation:[180f,0f]}");
            }
        });
        try {
            Field f = HordeWatcher.class.getDeclaredField("nextAllowed");
            f.setAccessible(true);
            f.setLong(null, 0L);
        } catch (ReflectiveOperationException e) {
            log("sin acceso al tiempo de espera: {}", e.toString());
        }
    }

    // Lo que corta la cinemática a medias, según el caso
    private static void cut(Minecraft mc, String c) {
        switch (c) {
            case "tecla" -> CinematicDirector.skip();
            case "ventana" -> mc.setScreen(new AlertScreen(() -> mc.setScreen(null), Component.literal("OTRA VENTANA"),
                    Component.literal("Tiene que abrirse al acabar la cinemática")));
            case "dano" -> server(mc, p -> p.hurt(p.damageSources().generic(), 3.0f));
            case "muerte" -> server(mc, ServerPlayer::kill);
            case "cerrar" -> {
                shoot(mc, c, "cerrando");
                report(mc, c);
                done = true;
                after = 0;
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
            }
            default -> {
            }
        }
    }

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (cases == null || index < 0 || done || mc.player == null || mc.level == null || ticks < 6) {
            return;
        }
        String c = cases.get(index);
        boolean on = playing();
        if (on && !seen) {
            seen = true;
            startNanos = System.nanoTime();
            if (ROWS.size() > 20) {
                ROWS.subList(0, ROWS.size() - 20).clear();
            }
        }
        if (seen && !on && framesAfter++ == 0) {
            lengthMs = (System.nanoTime() - startNanos) / 1.0e6;
            shoot(mc, c, "fin");
        }
        if (framesAfter > (c.equals("muerte") ? 90 : 20)) {
            return;
        }
        double t = on ? CinematicDirector.time(0.0f) : -1.0;
        var cam = mc.gameRenderer.getMainCamera();
        var pos = cam.getPosition();
        ROWS.add(String.format(Locale.ROOT, "%.2f;%s;%.3f;%.4f;%.4f;%.4f;%.3f;%.3f;%.4f", System.nanoTime() / 1.0e6, on ? "si" : "no", t, pos.x, pos.y, pos.z,
                cam.getYRot(), cam.getXRot(), CinematicDirector.barOpenness()));
        if (on && shot < SHOTS.length && t >= SHOTS[shot]) {
            shoot(mc, c, String.format("%03d", (int) SHOTS[shot]));
            while (shot < SHOTS.length && t >= SHOTS[shot]) {
                shot++;
            }
        }
        if (c.equals("ventana") && framesAfter == 12) {
            shoot(mc, c, "ventana");
        }
        if (c.equals("muerte") && (framesAfter == 5 || framesAfter == 20 || framesAfter == 60)) {
            shoot(mc, c, "muerte-" + framesAfter);
        }
    }

    private static void shoot(Minecraft mc, String c, String name) {
        Screenshot.grab(mc.gameDirectory, "horda-" + c + "-" + name + ".png", mc.getMainRenderTarget(), m -> {
        });
    }

    private static void report(Minecraft mc, String c) {
        log("caso {}: dura {} ms, {} fotogramas anotados, vista={}, interfazEscondida={}, superpuesta={}, pantalla={}, camaraDelJugador={}", c,
                String.format(Locale.ROOT, "%.0f", lengthMs), ROWS.size(), mc.options.getCameraType(), mc.options.hideGui, mc.getOverlay(),
                mc.screen == null ? "-" : mc.screen.getClass().getSimpleName(), mc.getCameraEntity() == mc.player);
        try {
            Files.write(new File(mc.gameDirectory, "horda-" + c + ".csv").toPath(), ROWS);
        } catch (IOException e) {
            log("no se pudo escribir el csv: {}", e.toString());
        }
        if (mc.screen instanceof AlertScreen) {
            mc.setScreen(null);
        }
    }

    private static void next(Minecraft mc) {
        index++;
        ticks = 0;
        seen = false;
        cutDone = false;
        shot = 0;
        after = 0;
        framesAfter = 0;
        lengthMs = 0.0;
        ROWS.clear();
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

    private static void run(ServerPlayer player, String command) {
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
    }

    private static void log(String text, Object... args) {
        ComfysCinematics.LOGGER.info("[DevHordeTest] " + text, args);
    }
}
