package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO al lanzar desde el proyecto (runClient) y si existe run/comfyscombat-herramientapose.txt.
// Fotos (run/screenshots/comfyscombat-hp-*.png) de:
//  1) la postura quieto en tercera persona (de frente y de perfil) con espada, hacha, pico y pala
//  2) la primera persona quieto y ANDANDO (una foto cada 2 ticks, y corriendo con el hacha) con espada, hacha, pico y pala
//  3) la primera persona de Minecraft sin Comfy's First Person (control: así debe quedar el objeto)
//  4) un tajo de espada en primera persona (la vuelta al reposo debe ser suave)
// Datos en logs/latest.log ("[DevToolPoseTest]")
public final class DevToolPoseTest {
    private static final String WORLD = "comfyscombat-herramientapose";
    private static int ticks = -1;
    // 0 = de frente / espaldas, 1 = de perfil (se ve su lado izquierdo), 2 = tres cuartos, 3 = de perfil (se ve su lado derecho)
    private static int view;
    private static boolean walking;
    private static boolean sprinting;
    private static final Map<Integer, Runnable> PLAN = new HashMap<>();

    private DevToolPoseTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfyscombat-herramientapose.txt").exists()) {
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
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        java.util.UUID id = player.getUUID();
        if (view != 0) {
            player.yBodyRot = player.getYRot() - (view == 1 ? 90.0f : view == 2 ? 45.0f : -90.0f);
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        } else if (Math.abs(net.minecraft.util.Mth.wrapDegrees(player.yBodyRot - player.getYRot())) > 1.0f) {
            player.yBodyRot = player.getYRot();
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        if (walking) {
            double yaw = Math.toRadians(player.getYRot());
            double speed = sprinting ? 0.25 : 0.1;
            player.setDeltaMovement(-Math.sin(yaw) * speed, player.getDeltaMovement().y, Math.cos(yaw) * speed);
            player.setSprinting(sprinting);
        }
        if (t == 5) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                p.setInvulnerable(true);
                p.getFoodData().setFoodLevel(20);
            });
            hold(player, server, id, Items.IRON_SWORD);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.hideGui = true;
            player.setYRot(0.0f);
            player.setXRot(10.0f);
            if (bowOnly(mc)) {
                buildBowPlan(mc, player, server, id);
            } else {
                buildPlan(mc, player, server, id);
            }
        }
        Runnable step = PLAN.get(t);
        if (step != null) {
            step.run();
        }
    }

    // Con la palabra "arco" en el archivo: solo el arco en la mano, diestro y zurdo (medio minuto)
    private static boolean bowOnly(Minecraft mc) {
        try {
            return java.nio.file.Files.readString(new File(mc.gameDirectory, "comfyscombat-herramientapose.txt").toPath()).contains("arco");
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static void buildBowPlan(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id) {
        int t = 20;
        for (boolean left : new boolean[] {false, true}) {
            String n = left ? "arco-zurdo-" : "arco-diestro-";
            int side = left ? 1 : 3;
            at(t, () -> {
                mc.options.mainHand().set(left ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT);
                mc.options.broadcastOptions();
                hold(player, server, id, Items.BOW);
                mc.options.hideGui = true;
                view = side;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
            at(t + 30, () -> shot(mc, n + "1-quieto-perfil"));
            at(t + 31, () -> view = 0);
            at(t + 38, () -> shot(mc, n + "2-quieto-espaldas"));
            at(t + 39, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            at(t + 42, () -> shot(mc, n + "3-quieto-frente"));
            at(t + 43, () -> {
                view = side;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                walking = true;
            });
            at(t + 56, () -> shot(mc, n + "4-andando"));
            at(t + 57, () -> sprinting = true);
            at(t + 70, () -> shot(mc, n + "5-corriendo"));
            at(t + 71, () -> {
                walking = false;
                sprinting = false;
                player.setSprinting(false);
                view = 0;
                home(server, id, player);
                // (con la interfaz oculta, Minecraft no dibuja los brazos)
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            at(t + 95, () -> shot(mc, n + "6-ojos"));
            at(t + 96, () -> player.setXRot(55.0f));
            at(t + 104, () -> shot(mc, n + "7-ojos-abajo"));
            // (control: como lo pinta Minecraft sin Comfy's First Person)
            at(t + 105, () -> {
                player.setXRot(10.0f);
                setFirstPerson(false);
            });
            at(t + 125, () -> shot(mc, n + "7b-ojos-minecraft"));
            at(t + 126, () -> setFirstPerson(true));
            t += 25;
            at(t + 105, () -> {
                onServer(server, id, p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),
                        "summon horse ~ ~ ~ {Tame:1b,Tags:[\"arcotest\"],SaddleItem:{id:\"minecraft:saddle\",count:1}}"));
            });
            at(t + 110, () -> onServer(server, id, p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),
                    "ride @s mount @e[tag=arcotest,limit=1]")));
            at(t + 112, () -> {
                player.setXRot(10.0f);
                mc.options.hideGui = true;
                view = side;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
            at(t + 130, () -> shot(mc, n + "8-caballo"));
            at(t + 131, () -> onServer(server, id, p -> {
                p.stopRiding();
                p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), "kill @e[tag=arcotest]");
            }));
            at(t + 134, () -> home(server, id, player));
            t += 142;
        }
        at(t, () -> {
            mc.options.mainHand().set(net.minecraft.world.entity.HumanoidArm.RIGHT);
            mc.stop();
        });
    }

    private static void buildPlan(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id) {
        Item[] items = {Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_SHOVEL};
        String[] names = {"espada", "hacha", "pico", "pala"};
        // ---- 1) Tercera persona, quieto
        int t = 20;
        // ---- 0) Postura heroica de Comfy's Animations (manos vacías): frente, perfil, 3/4, y andando para ver la transición
        at(t, () -> {
            view = 0;
            walking = false;
            hold(player, server, id, Items.AIR);
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        at(t + 30, () -> shot(mc, "3p-heroica-frente"));
        at(t + 31, () -> {
            view = 1;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        at(t + 40, () -> shot(mc, "3p-heroica-perfil"));
        at(t + 41, () -> view = 2);
        at(t + 50, () -> shot(mc, "3p-heroica-34"));
        at(t + 51, () -> walking = true);
        at(t + 53, () -> shot(mc, "3p-heroica-anda-02"));
        at(t + 55, () -> shot(mc, "3p-heroica-anda-04"));
        at(t + 62, () -> shot(mc, "3p-heroica-anda-11"));
        at(t + 63, () -> walking = false);
        at(t + 68, () -> shot(mc, "3p-heroica-para-05"));
        at(t + 75, () -> shot(mc, "3p-heroica-para-12"));
        at(t + 76, () -> {
            view = 0;
            home(server, id, player);
        });
        t += 82;
        // ---- 0b) Respiración: un ciclo entero de perfil (inspira/espira), correr, y la vuelta a la calma; y primera persona
        at(t, () -> {
            view = 1;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            // (cámara a ras de suelo, para ver los pies)
            player.setXRot(-28.0f);
        });
        for (int k = 0; k < 8; k++) {
            String n = "3p-respira-" + (k * 10);
            at(t + 20 + k * 10, () -> {
                breathLog(n);
                shot(mc, n);
            });
        }
        at(t + 105, () -> player.setXRot(10.0f));
        t += 110;
        final int run = t;
        at(run, () -> {
            view = 0;
            sprinting = true;
            walking = true;
        });
        at(run + 80, () -> {
            walking = false;
            sprinting = false;
            home(server, id, player);
        });
        for (int k = 0; k <= 16; k++) {
            int dt = 70 + k * 20;
            at(run + dt, () -> breathLog("tras-correr-" + (dt - 80)));
        }
        t += 420;
        at(t, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        for (int k = 0; k < 4; k++) {
            String n = "1p-respira-" + (k * 20);
            at(t + 20 + k * 20, () -> shot(mc, n));
        }
        t += 110;
        if (BREATH_ONLY) {
            return;
        }
        for (int i = 0; i < items.length; i++) {
            Item item = items[i];
            String n = names[i];
            at(t, () -> {
                view = 0;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                hold(player, server, id, item);
            });
            at(t + 18, () -> shot(mc, "3p-" + n + "-frente"));
            at(t + 19, () -> {
                view = 1;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
            at(t + 26, () -> shot(mc, "3p-" + n + "-perfil"));
            t += 30;
        }
        // ---- 2) Primera persona, quieto y andando
        at(t, () -> {
            view = 0;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
        });
        t += 2;
        for (int i = 0; i < items.length; i++) {
            Item item = items[i];
            String n = names[i];
            at(t, () -> {
                home(server, id, player);
                hold(player, server, id, item);
            });
            at(t + 16, () -> shot(mc, "1p-" + n + "-quieto"));
            at(t + 17, () -> walking = true);
            for (int k = 0; k < 7; k++) {
                int kk = k;
                at(t + 18 + k * 2, () -> shot(mc, "1p-" + n + "-anda-" + kk));
            }
            int s = t + 18 + 14;
            if (i == 1) {
                // (el hacha también corriendo)
                at(s, () -> sprinting = true);
                for (int k = 0; k < 5; k++) {
                    int kk = k;
                    at(s + 2 + k * 2, () -> shot(mc, "1p-" + n + "-corre-" + kk));
                }
                s += 12;
            }
            at(s, () -> {
                walking = false;
                sprinting = false;
                player.setSprinting(false);
            });
            t = s + 4;
        }
        // ---- 3) Control: la primera persona de Minecraft (sin Comfy's First Person), la nuestra sin y con el giro según el rayo de la vista,
        // y la nuestra sin separación de los brazos (antes) y con la de por defecto (después)
        Item[] ctrl = {Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_PICKAXE, Items.BOW};
        String[] ctrlNames = {"espada", "hacha", "pico", "arco"};
        for (int i = 0; i < ctrl.length; i++) {
            Item item = ctrl[i];
            String n = ctrlNames[i];
            at(t, () -> {
                home(server, id, player);
                hold(player, server, id, item);
                setFirstPerson(false);
            });
            at(t + 40, () -> shot(mc, "1p-" + n + "-vanilla"));
            at(t + 41, () -> {
                setFirstPerson(true);
                setLayerField("devNoViewFix", true);
                setSeparation(0.0);
            });
            at(t + 50, () -> shot(mc, "1p-" + n + "-sin-rayo-sin-sep"));
            at(t + 51, () -> setLayerField("devNoViewFix", false));
            at(t + 56, () -> shot(mc, "1p-" + n + "-con-rayo-sin-sep"));
            at(t + 57, () -> setSeparation(-1.0));
            at(t + 62, () -> shot(mc, "1p-" + n + "-nuestro"));
            t += 66;
        }
        // (mano vacía y con hambre, sin separación y con ella)
        at(t, () -> {
            hold(player, server, id, Items.AIR);
            onServer(server, id, p -> p.getFoodData().setFoodLevel(4));
            player.getFoodData().setFoodLevel(4);
            setSeparation(0.0);
        });
        at(t + 30, () -> shot(mc, "1p-hambre-sin-sep"));
        at(t + 31, () -> setSeparation(-1.0));
        at(t + 37, () -> shot(mc, "1p-hambre-con-sep"));
        at(t + 38, () -> {
            onServer(server, id, p -> p.getFoodData().setFoodLevel(20));
            player.getFoodData().setFoodLevel(20);
        });
        t += 42;
        // ---- 3b) El arco: tercera persona quieto (frente y perfil) y andando (perfil y espaldas), y primera persona andando
        at(t, () -> {
            home(server, id, player);
            hold(player, server, id, Items.BOW);
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        at(t + 20, () -> shot(mc, "3p-arco-frente"));
        at(t + 21, () -> {
            view = 1;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        at(t + 28, () -> shot(mc, "3p-arco-perfil"));
        at(t + 29, () -> walking = true);
        at(t + 40, () -> shot(mc, "3p-arco-anda-perfil"));
        at(t + 41, () -> view = 0);
        at(t + 47, () -> shot(mc, "3p-arco-anda-espaldas"));
        at(t + 48, () -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        });
        at(t + 54, () -> shot(mc, "1p-arco-anda-0"));
        at(t + 57, () -> shot(mc, "1p-arco-anda-1"));
        at(t + 58, () -> {
            walking = false;
            home(server, id, player);
        });
        t += 64;
        // ---- 3c) Control del golpe: la espada a mitad del golpe de Minecraft sin mods
        at(t, () -> {
            home(server, id, player);
            hold(player, server, id, Items.IRON_SWORD);
            setFirstPerson(false);
        });
        at(t + 40, () -> player.swing(net.minecraft.world.InteractionHand.MAIN_HAND));
        at(t + 42, () -> shot(mc, "1p-golpe-vanilla-2"));
        at(t + 43, () -> shot(mc, "1p-golpe-vanilla-3"));
        at(t + 46, () -> setFirstPerson(true));
        t += 50;
        // ---- 4) Un tajo de espada en primera persona, una foto cada tick, y la vuelta al reposo
        at(t, () -> hold(player, server, id, Items.IRON_SWORD));
        t += 14;
        Strike strike = Strike.of(Combo.SIDE_CUTS.id, 0);
        at(t, () -> FistController.devStrike(player, Combo.SIDE_CUTS.id, 0));
        for (int i = 1; i < strike.length + 10; i++) {
            int k = i;
            at(t + i, () -> shot(mc, "1p-corte-" + String.format("%02d", k)));
        }
        t += strike.length + 12;
        // ---- 4b) El brazo en los golpes: barrido (SLASH_R), tajo de arriba abajo (OVERHEAD) y estocada (THRUST), cada uno con el brazo de
        // antes (casi quieto, "antes") y el nuevo ("despues"), una foto cada 2 ticks
        int[][] cuts = {{Combo.SWORD_SLASHES.id, 0}, {Combo.SWORD_SLASHES.id, 2}, {Combo.FENCING.id, 0}};
        String[] cutNames = {"barrido", "tajo", "estocada"};
        for (int c = 0; c < cuts.length; c++) {
            for (int old = 1; old >= 0; old--) {
                int combo = cuts[c][0];
                int step = cuts[c][1];
                String name = cutNames[c] + (old == 1 ? "-antes-" : "-despues-");
                boolean oldArm = old == 1;
                at(t, () -> {
                    setLayerField("devOldArm", oldArm);
                    hold(player, server, id, Items.IRON_SWORD);
                });
                t += 16;
                Strike s = Strike.of(combo, step);
                at(t, () -> FistController.devStrike(player, combo, step));
                for (int i = 2; i < s.length + 6; i += 2) {
                    int k = i;
                    at(t + i, () -> shot(mc, "1p-" + name + String.format("%02d", k)));
                }
                t += s.length + 14;
            }
        }
        at(t, () -> setLayerField("devOldArm", false));
        t += 2;
        at(t, () -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        });
    }

    private static void setFirstPerson(boolean on) {
        try {
            Object value = Class.forName("com.comfyghoster.comfysfirstperson.Config").getField("ENABLED").get(null);
            value.getClass().getMethod("set", Object.class).invoke(value, on);
        } catch (ReflectiveOperationException e) {
            log("no se pudo cambiar Comfy's First Person: " + e);
        }
    }

    private static void setLayerField(String field, Object value) {
        try {
            Class.forName("com.comfyghoster.comfysfirstperson.client.FirstPersonLayer").getField(field).set(null, value);
        } catch (ReflectiveOperationException e) {
            log("sin " + field + ": " + e);
        }
    }

    // (la separación de los brazos de Comfy's First Person; negativo = la de por defecto)
    private static void setSeparation(double value) {
        try {
            Object option = Class.forName("com.comfyghoster.comfysfirstperson.Config").getField("ARM_SEPARATION").get(null);
            Object v = value < 0.0 ? option.getClass().getMethod("getDefault").invoke(option) : Double.valueOf(value);
            option.getClass().getMethod("set", Object.class).invoke(option, v);
        } catch (ReflectiveOperationException e) {
            log("sin armSeparation: " + e);
        }
    }

    private static void hold(LocalPlayer player, MinecraftServer server, java.util.UUID id, Item item) {
        onServer(server, id, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        });
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private static void at(int tick, Runnable action) {
        Runnable previous = PLAN.get(tick);
        PLAN.put(tick, previous == null ? action : () -> {
            previous.run();
            action.run();
        });
    }

    private static void home(MinecraftServer server, java.util.UUID id, LocalPlayer player) {
        onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f));
        player.setYRot(0.0f);
        player.setXRot(10.0f);
        player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
    }

    private static final boolean BREATH_ONLY = false;

    private static void breathLog(String name) {
        try {
            Class<?> br = Class.forName("com.comfyghoster.comfysanimations.client.Breathing");
            String parts = "";
            if (Minecraft.getInstance().player instanceof dev.kosmx.playerAnim.impl.IAnimatedPlayer animated) {
                var ap = animated.playerAnimator_getAnimation();
                var z = dev.kosmx.playerAnim.core.util.Vec3f.ZERO;
                parts = String.format(" torsoY=%.2f brazoY=%.2f cuerpoY=%.3f rodilla=%.1f°",
                        ap.get3DTransform("torso", dev.kosmx.playerAnim.api.TransformType.POSITION, z).getY(),
                        ap.get3DTransform("rightArm", dev.kosmx.playerAnim.api.TransformType.POSITION, z).getY(),
                        ap.get3DTransform("body", dev.kosmx.playerAnim.api.TransformType.POSITION, z).getY(),
                        Math.toDegrees(ap.get3DTransform("rightLeg", dev.kosmx.playerAnim.api.TransformType.BEND, z).getY()));
            }
            log(name + ": respira[" + br.getField("devState").get(null) + String.format(" b=%.2f]", (Float) br.getField("devB").get(null)) + parts);
        } catch (ReflectiveOperationException e) {
            log(name + ": (sin respiración)");
        }
    }

    private static void log(String text) {
        ComfysCombat.LOGGER.info("[DevToolPoseTest] {}", text);
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        // (lo que llega de las capas de debajo de la primera persona, en grados, y los pesos de Comfy's First Person)
        if (mc.player instanceof dev.kosmx.playerAnim.impl.IAnimatedPlayer animated) {
            var applier = animated.playerAnimator_getAnimation();
            StringBuilder text = new StringBuilder(name).append(":");
            for (String part : new String[] {"rightArm", "leftArm", "rightItem"}) {
                dev.kosmx.playerAnim.core.util.Vec3f r = applier.get3DTransform(part, dev.kosmx.playerAnim.api.TransformType.ROTATION,
                        dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
                text.append(String.format(" %s(%.0f, %.0f, %.0f)", part, Math.toDegrees(r.getX()), Math.toDegrees(r.getY()), Math.toDegrees(r.getZ())));
            }
            text.append(" postura=").append(SwordStance.isHolding(mc.player)).append(" dosManos=").append(SwordStance.isTwoHanded(mc.player));
            try {
                text.append(" 1p[").append(Class.forName("com.comfyghoster.comfysfirstperson.client.FirstPersonLayer").getField("devState").get(null))
                        .append("] objeto[").append(Class.forName("com.comfyghoster.comfysfirstperson.client.FirstPersonLayer").getField("devItemScale").get(null)).append("]");
                try {
                    text.append(" heroica=").append(Class.forName("com.comfyghoster.comfysanimations.client.HeroicStance").getField("devWeight").get(null));
                    Class<?> br = Class.forName("com.comfyghoster.comfysanimations.client.Breathing");
                    text.append(" respira[").append(br.getField("devState").get(null)).append(String.format(" b=%.2f]", (Float) br.getField("devB").get(null)));
                } catch (ReflectiveOperationException e) {
                    text.append(" (sin heroica)");
                }
            } catch (ReflectiveOperationException e) {
                text.append(" (sin 1p)");
            }
            log(text.toString());
        }
        Screenshot.grab(mc.gameDirectory, "comfyscombat-hp-" + name + ".png", mc.getMainRenderTarget(), message -> { });
    }
}
