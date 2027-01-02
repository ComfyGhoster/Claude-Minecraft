package com.comfyghoster.comfysmovements.client;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Locale;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA DEL VUELO EN CREATIVO (solo con runClient y run/comfysmovements-vuelo.txt), con las teclas de verdad. Dentro del archivo, los nombres de
// los casos separados por espacios (vacío = todos). Cada caso: se coloca en el aire, pulsa sus teclas, apunta cada 2 ticks la velocidad y lo
// inclinado que va el cuerpo, y saca capturas desde una cámara puesta a un lado. Los acabados en "-1p" son en primera persona
public final class DevFlyTest {
    private static final String WORLD = "comfysmovements-vuelo";
    private static final int CASE_TICKS = 62;

    // keys: w a s d, _ saltar, v agacharse, r correr, R correr rápido, q dash, e esquivar; pitch = inclinación de la mirada; shots = ticks de las capturas
    private record Case(String name, String keys, float pitch, Vec3 camera, int... shots) {
    }

    private static final Vec3 SIDE = new Vec3(4.2, 0.4, 0.0);
    private static final Vec3 DIAGONAL = new Vec3(3.0, 1.0, 3.2);
    private static final Vec3 BEHIND = new Vec3(0.6, 1.0, -4.5);
    private static final Case[] CASES = {
            new Case("quieto", "", 0, DIAGONAL, 40),
            new Case("vuela", "w", 0, SIDE, 44), new Case("vuela-diag", "w", 0, DIAGONAL, 44),
            new Case("corre", "wr", 0, SIDE, 44), new Case("rapido", "wR", 0, SIDE, 50), new Case("rapido-diag", "wR", 0, DIAGONAL, 50),
            new Case("sube", "_", 0, SIDE, 44), new Case("sube-rapido", "_R", 0, SIDE, 50),
            new Case("sube-mirando", "w_", -75, SIDE, 44), new Case("sube-diagonal", "w_", 0, SIDE, 44),
            new Case("baja", "v", 0, DIAGONAL, 44), new Case("baja-lado", "v", 0, SIDE, 44),
            new Case("mira-abajo", "w", 45, SIDE, 44), new Case("picado", "wr", 85, SIDE, 30, 44), new Case("mira-arriba", "wr", -45, SIDE, 44), new Case("mira-cielo", "w", -88, SIDE, 44),
            new Case("dash", "wq", 0, new Vec3(6.5, 1.5, -3.0), 33, 36, 39, 43, 48), new Case("dash-arriba", "_q", 0, new Vec3(7.5, 0.5, 2.0), 35, 39),
            new Case("esquiva-izq", "ae", 0, new Vec3(0.5, 0.8, 4.2), 33, 35, 38), new Case("esquiva-atras", "e", 0, SIDE, 33, 35, 38),
            new Case("esquiva-delante", "We", 0, SIDE, 33, 35, 37, 40),
            new Case("tonel", "wrDe", 0, BEHIND, 33, 35, 37, 39, 41),
            new Case("vuela-1p", "w", 0, null, 44), new Case("corre-1p", "wr", 0, null, 44), new Case("rapido-1p", "wR", 0, null, 50),
            new Case("baja-1p", "v", 0, null, 44), new Case("dash-1p", "wq", 0, null, 32, 34, 37), new Case("esquiva-1p", "ae", 0, null, 34, 37),
            new Case("tonel-1p", "wrDe", 0, null, 33, 36) };

    private static final java.util.List<Case> RUN = new java.util.ArrayList<>();
    private static int ticks = -1;
    private static int ground;
    private static Case current;
    // Con la palabra "hombro" en el archivo: sin cámara propia, se ve como en el juego (con Comfy's Camera en run/mods)
    private static boolean gameCamera;
    private static Method setPosition;

    private DevFlyTest() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, DevFlyTest::camera);
    }

    private static void camera(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (gameCamera || current == null || current.camera() == null || player == null) {
            return;
        }
        Vec3 middle = player.getPosition((float) event.getPartialTick()).add(0.0, 1.0, 0.0);
        Vec3 at = middle.add(current.camera());
        try {
            if (setPosition == null) {
                setPosition = Camera.class.getDeclaredMethod("setPosition", Vec3.class);
                setPosition.setAccessible(true);
            }
            setPosition.invoke(event.getCamera(), at);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        Vec3 look = middle.subtract(at);
        event.setYaw((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
        event.setPitch((float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        File file = new File(mc.gameDirectory, "comfysmovements-vuelo.txt");
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && file.exists()) {
                ticks = 0;
                try {
                    String wanted = " " + java.nio.file.Files.readString(file.toPath()).trim() + " ";
                    gameCamera = wanted.contains(" hombro ");
                    for (Case c : CASES) {
                        if (wanted.isBlank() || wanted.contains(" " + c.name() + " ")) {
                            RUN.add(c);
                        }
                    }
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 5) {
            ground = player.getBlockY();
            server.execute(() -> server.overworld().setDayTime(4000L));
        }
        if (t < 30) {
            return;
        }
        int index = (t - 30) / CASE_TICKS;
        int k = (t - 30) % CASE_TICKS;
        if (index >= RUN.size()) {
            keys(mc, "", 0);
            mc.stop();
            return;
        }
        current = RUN.get(index);
        boolean first = current.camera() == null;
        if (k == 0) {
            keys(mc, "", 0);
            mc.options.hideGui = false;
            mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                p.teleportTo(p.serverLevel(), 0.5, ground + 45, 0.5, 0.0f, 0.0f);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            player.setDeltaMovement(Vec3.ZERO);
        }
        player.setYRot(0.0f);
        player.setXRot(current.pitch());
        keys(mc, current.keys(), k);
        // (Q y E como al pulsarlas, a los 30 ticks)
        if (k == 30 && current.keys().contains("q")) {
            DashMove.tryDash(player);
        } else if (k == 30 && current.keys().contains("e")) {
            DodgeMove.tryDodge(mc, player);
        }
        if (k >= 10 && k % 3 == 0) {
            Vec3 v = new Vec3(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo);
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            ComfysMovements.LOGGER.info(String.format(Locale.ROOT, "[DevFlyTest] %s k=%d v=(%.2f %.2f %.2f) corre=%s rapido=%s viento=%.2f servidor-a=%.1f mov=%s | %s",
                    current.name(), k, v.x, v.y, v.z, player.isSprinting(), FastSprint.isFast(player), FlyMoves.screenWind(), p.position().distanceTo(player.position()),
                    FlyMoveLayer.isAnimating(player), pose()));
        }
        for (int shot : current.shots()) {
            if (shot == k) {
                Screenshot.grab(mc.gameDirectory, "comfysmovements-vuelo-" + current.name() + "-" + k + ".png", mc.getMainRenderTarget(), m -> { });
            }
        }
    }

    // Lo que calcula la postura del vuelo de Comfy's Animations, si está
    private static String pose() {
        try {
            return String.valueOf(Class.forName("com.comfyghoster.comfysanimations.client.FlightPose").getField("devState").get(null));
        } catch (ReflectiveOperationException e) {
            return "(sin Animations)";
        }
    }

    private static void keys(Minecraft mc, String keys, int k) {
        boolean on = k >= 5;
        // (en mayúscula, la tecla solo un momento antes de la acción: así no llega a coger velocidad)
        boolean late = k >= 29 && k <= 31;
        set(mc.options.keyUp, on && keys.contains("w") || late && keys.contains("W"));
        set(mc.options.keyLeft, late && keys.contains("a"));
        set(mc.options.keyRight, late && keys.contains("D"));
        set(mc.options.keyJump, k >= 12 && keys.contains("_"));
        set(mc.options.keyShift, k >= 12 && keys.contains("v"));
        boolean fast = keys.contains("R");
        // (correr rápido: mantener, soltar y volver a mantener)
        boolean sprint = on && (keys.contains("r") && k < 20 || fast && (k < 20 || k >= 23));
        set(mc.options.keySprint, sprint);
        FastSprint.devHeld = sprint;
    }

    private static void set(KeyMapping key, boolean down) {
        key.setDown(down);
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
        mc.createWorldOpenFlows().createFreshLevel(WORLD, new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT), new WorldOptions(4321L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
