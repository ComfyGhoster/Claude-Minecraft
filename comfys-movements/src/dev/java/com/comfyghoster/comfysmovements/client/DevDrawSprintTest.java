package com.comfyghoster.comfysmovements.client;

import java.io.File;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

// PRUEBA (solo con runClient y run/comfysmovements-tensar.txt): CORRER TENSANDO EL ARCO (DrawSprint), con las teclas de verdad y en supervivencia.
// Cada escena anota la velocidad (bloques por segundo), si corre y cuánto lleva tensado; con capturas desde detrás, de frente y en primera persona
public final class DevDrawSprintTest {
    private static final String WORLD = "comfysmovements-tensar";
    private static final String[] SCENES = { "andando-con-arco", "corriendo-sin-arco", "correr-y-tensar", "tensado-y-echar-a-correr", "tensado-doble-toque",
            "rapido-sin-arco", "rapido-y-tensar", "ballesta-corriendo", "ballesta-quieto", "comer-corriendo", "opcion-apagada" };
    private static final int END = 90;
    private static int ticks = -1;
    private static int scene;
    private static int t;
    private static Vec3 from;

    private DevDrawSprintTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysmovements-tensar.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (++ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (ticks < 40) {
            return;
        }
        if (scene >= SCENES.length) {
            mc.stop();
            return;
        }
        run(mc, player, SCENES[scene]);
        if (++t > END) {
            t = 0;
            scene++;
        }
    }

    private static void run(Minecraft mc, LocalPlayer player, String name) {
        var up = mc.options.keyUp;
        var sprint = mc.options.keySprint;
        var use = mc.options.keyUse;
        if (t == 0) {
            up.setDown(false);
            sprint.setDown(false);
            use.setDown(false);
            FastSprint.devHeld = false;
            Config.DRAW_SPRINT.set(!name.equals("opcion-apagada"));
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.getInventory().clearContent();
                p.getInventory().setItem(p.getInventory().selected, new ItemStack(name.startsWith("ballesta") ? Items.CROSSBOW
                        : name.startsWith("comer") ? Items.GOLDEN_APPLE : name.contains("sin-arco") ? Items.STICK : Items.BOW));
                p.getInventory().setItem(20, new ItemStack(Items.ARROW, 64));
            });
        }
        boolean fast = name.startsWith("rapido");
        boolean later = name.startsWith("tensado");
        boolean twice = name.endsWith("doble-toque");
        int a = t - 15;
        if (a < 0) {
            return;
        }
        use.setDown(!name.contains("sin-arco") && a >= (later ? 1 : 12));
        if (twice) {
            up.setDown(a == 36 || a == 37 || a >= 40);
        } else {
            up.setDown(!name.endsWith("quieto") && (!later || a >= 36));
            sprint.setDown(name.startsWith("andando") || name.endsWith("quieto") ? false : a >= (later ? 38 : 2) && a < (later ? 42 : 6));
        }
        FastSprint.devHeld = fast && a >= 9;
        int begin = name.startsWith("ballesta") || name.startsWith("comer") ? 18 : 48;
        int end = name.startsWith("ballesta") || name.startsWith("comer") ? 33 : 72;
        if (a == begin) {
            from = player.position();
        }
        if (a == end) {
            Vec3 now = player.position();
            log(String.format("%s: %.2f bloques/s, corre %s, rápido %s, usando %s (%d ticks)", name, Math.hypot(now.x - from.x, now.z - from.z) / (end - begin) * 20.0,
                    player.isSprinting(), FastSprint.isFast(player), player.isUsingItem(), player.getTicksUsingItem()));
        }
        mc.options.hideGui = a < 58 || a > 64;
        mc.options.setCameraType(a < 50 ? CameraType.THIRD_PERSON_BACK : a < 58 ? CameraType.THIRD_PERSON_FRONT : a <= 64 ? CameraType.FIRST_PERSON
                : CameraType.THIRD_PERSON_BACK);
        if (name.startsWith("ballesta") && a < 46) {
            mc.options.hideGui = a < 26 || a > 33;
            mc.options.setCameraType(a < 26 || a > 33 ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
        }
        if (a == 24 || a == 30 || a == 33 || a == 46 || a == 49 || a == 53 || a == 56 || a == 61 || a == 64) {
            Screenshot.grab(mc.gameDirectory, String.format("tensar-%02d-%s-%02d.png", scene, name, a), mc.getMainRenderTarget(), message -> {
            });
        }
    }

    private static void log(String message) {
        ComfysMovements.LOGGER.info("[DevDrawSprintTest] {}", message);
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
