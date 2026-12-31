package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.SpinAction;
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

// Herramienta de desarrollo: SOLO al lanzar desde el proyecto (runClient) y si existe run/comfyscombat-espadapose.txt.
// Fotos (run/screenshots/comfyscombat-pose-*.png) de las POSTURAS DE ESPADA y lo que las rodea:
//  1) quieto a dos manos (perfil, espaldas, primera persona), 2) andando a una mano (perfil, espaldas, primera persona), 3) el giro y el gran
//  giro (que la postura no le cambie la espada), 4) deslizarse y atacar con espada (solo el tajo, sin barrida de pierna; hace falta Comfy's
//  Movements en run/mods) y 5) golpes de espada en primera persona, una foto por tick. Datos en logs/latest.log ("[DevSwordPoseTest]")
// Con run/comfyscombat-espadapose-sonda.txt, además, varias posturas a una mano para comparar (SwordStance.probeOneHand)
public final class DevSwordPoseTest {
    private static final String WORLD = "comfyscombat-espadapose";
    private static int ticks = -1;
    // 0 = de espaldas, 1 = de perfil
    private static int view;
    private static boolean walking;
    private static boolean sprinting;
    private static final Map<Integer, Runnable> PLAN = new HashMap<>();

    private DevSwordPoseTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-espadapose.txt").exists()) {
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
        if (view == 1) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        } else if (Math.abs(net.minecraft.util.Mth.wrapDegrees(player.yBodyRot - player.getYRot())) > 1.0f) {
            // (de vuelta de perfil: el cuerpo otra vez de frente; si no, Minecraft lo deja girado hasta 50° y las fotos de frente salen torcidas)
            player.yBodyRot = player.getYRot();
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        if (walking) {
            double yaw = Math.toRadians(view == 1 ? player.getYRot() - 90.0f : player.getYRot());
            double speed = sprinting ? 0.25 : 0.1;
            player.setDeltaMovement(-Math.sin(yaw) * speed, player.getDeltaMovement().y, Math.cos(yaw) * speed);
            player.setSprinting(sprinting);
        }
        if (t == 5) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                p.setInvulnerable(true);
                p.getFoodData().setFoodLevel(20);
            });
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.hideGui = true;
            player.setYRot(0.0f);
            player.setXRot(10.0f);
            buildPlan(mc, player, server, id);
        }
        Runnable step = PLAN.get(t);
        if (step != null) {
            step.run();
        }
    }

    // Prueba RÁPIDA (run/comfyscombat-espadapose-rapida.txt): solo las posturas de reposo, vistas de frente, de perfil y en primera persona
    // (en primera persona con el HUD visible: con hideGui Minecraft no dibuja las manos), un tajo en primera persona (para ver que los
    // ataques siguen bien) y, si está Comfy's Animations en run/mods, la mano en la tripa con hambre (manos vacías). Fotos "q-*"
    // Sonda de la hoja a dos manos (run/comfyscombat-espadapose-sonda2.txt): la postura a dos manos con la hoja calculada para apuntar
    // recta ARRIBA (90) y recta AL FRENTE (0), con el roll normal (+1) y al revés (-1), de frente y de perfil. Fotos "s2-*"
    private static void buildBladeProbe(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id) {
        double[][] probes = {{90, 1}, {90, -1}, {0, 1}, {0, -1}};
        int t = 30;
        for (double[] p : probes) {
            String tag = (int) p[0] + (p[1] > 0 ? "-normal" : "-invertido");
            at(t, () -> {
                view = 0;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                SwordStance.probeTwoHand(player, p[0], p[1]);
            });
            at(t + 4, () -> shot(mc, "s2-" + tag + "-frente"));
            at(t + 5, () -> {
                view = 1;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
            at(t + 9, () -> shot(mc, "s2-" + tag + "-perfil"));
            t += 12;
        }
        at(t + 2, () -> {
            mc.options.hideGui = false;
            mc.stop();
        });
    }

    // Sonda de la hoja en reposo de Comfy's First Person (run/comfyscombat-espadapose-sonda3.txt): fotos en primera persona con la hoja
    // forzada a apuntar al frente, a la izquierda (x+) y arriba, para ver los ejes. Fotos "s3-*"
    private static void buildFirstPersonProbe(Minecraft mc, LocalPlayer player) {
        float[][] probes = {{0, -0.2f, -1}, {1, -0.2f, 0}, {0, -1, -0.2f}};
        String[] names = {"frente", "izquierda", "arriba"};
        int t = 30;
        at(t - 4, () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
        });
        for (int i = 0; i < probes.length; i++) {
            float[] p = probes[i];
            String n = names[i];
            at(t, () -> setDevBlade(p));
            at(t + 3, () -> shot(mc, "s3-" + n));
            t += 6;
        }
        at(t, () -> {
            setDevBlade(null);
            mc.stop();
        });
    }

    private static void setDevBlade(float[] blade) {
        try {
            Class.forName("com.comfyghoster.comfysfirstperson.client.FirstPersonLayer").getField("devRestBlade").set(null, blade);
        } catch (ReflectiveOperationException e) {
            log("sin devRestBlade: " + e);
        }
    }

    private static void buildQuickPlan(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id) {
        if (new File(mc.gameDirectory, "comfyscombat-espadapose-sonda3.txt").exists()) {
            buildFirstPersonProbe(mc, player);
            return;
        }
        if (new File(mc.gameDirectory, "comfyscombat-espadapose-sonda2.txt").exists()) {
            buildBladeProbe(mc, player, server, id);
            return;
        }
        // ---- Quieto a dos manos
        at(24, () -> view = 1);
        at(36, () -> shot(mc, "q-dos-perfil"));
        at(37, () -> {
            view = 0;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        at(43, () -> shot(mc, "q-dos-frente"));
        at(44, () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
        });
        at(52, () -> shot(mc, "q-dos-1p"));
        at(53, () -> {
            player.setXRot(35.0f);
            onServer(server, id, p -> p.setXRot(35.0f));
        });
        at(58, () -> shot(mc, "q-dos-1p-abajo"));
        at(59, () -> {
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            home(server, id, player);
        });
        // ---- Andando a una mano
        at(62, () -> {
            view = 1;
            walking = true;
        });
        at(74, () -> shot(mc, "q-una-perfil"));
        at(75, () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            view = 0;
        });
        at(83, () -> shot(mc, "q-una-1p"));
        at(84, () -> {
            walking = false;
            home(server, id, player);
        });
        // ---- Un tajo en primera persona (de quieto: los ataques no deben cambiar)
        int s = 100;
        s = everyTick(mc, player, s, Combo.SIDE_CUTS.id, 0, "q-1p-corte");
        at(s, () -> shot(mc, "q-1p-tras-corte"));
        s += 20;
        at(s, () -> shot(mc, "q-1p-reposo-final"));
        // ---- Con hambre (manos vacías): la mano en la tripa
        int h = s + 4;
        at(h, () -> {
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            onServer(server, id, p -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.getFoodData().setFoodLevel(4);
            });
            player.getFoodData().setFoodLevel(4);
        });
        at(h + 30, () -> shot(mc, "q-hambre-frente"));
        at(h + 31, () -> {
            view = 1;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        at(h + 40, () -> shot(mc, "q-hambre-perfil"));
        at(h + 41, () -> {
            view = 0;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
        });
        at(h + 50, () -> shot(mc, "q-hambre-1p"));
        at(h + 54, () -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> p.getFoodData().setFoodLevel(20));
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        });
    }

    private static void buildPlan(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id) {
        if (new File(mc.gameDirectory, "comfyscombat-espadapose-rapida.txt").exists()) {
            buildQuickPlan(mc, player, server, id);
            return;
        }
        // ---- 1) Quieto a dos manos
        at(20, () -> view = 1);
        at(34, () -> shot(mc, "1-dos-manos-perfil"));
        at(36, () -> view = 0);
        at(42, () -> shot(mc, "1-dos-manos-espaldas"));
        at(44, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        at(50, () -> shot(mc, "1-dos-manos-1p"));
        at(52, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        // ---- 2) Andando a una mano
        at(56, () -> {
            view = 1;
            walking = true;
        });
        at(70, () -> shot(mc, "2-una-mano-perfil"));
        at(72, () -> view = 0);
        at(78, () -> shot(mc, "2-una-mano-espaldas"));
        at(80, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        at(86, () -> shot(mc, "2-una-mano-1p"));
        at(88, () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            walking = false;
            home(server, id, player);
        });
        int t = 100;
        // (sonda: varias posturas a una mano andando, de perfil y de espaldas; {giro del brazo, inclinación de la hoja, -, -})
        if (new File(mc.gameDirectory, "comfyscombat-espadapose-sonda.txt").exists()) {
            double[][] probes = {{0, 20, 0, 0}, {0, 35, 0, 0}, {0, 5, 0, 0}, {15, 20, 0, 0}, {-15, 20, 0, 0}};
            at(t, () -> {
                walking = true;
                view = 0;
            });
            for (int i = 0; i < probes.length; i++) {
                double[] p = probes[i];
                int t0 = t + 8 + i * 10;
                String tag = (int) p[0] + "_" + (int) p[1];
                at(t0, () -> {
                    view = 0;
                    SwordStance.probeOneHand(player, p[0], p[1], p[2], p[3]);
                });
                at(t0 + 3, () -> shot(mc, "9-sonda-" + tag + "-espaldas"));
                at(t0 + 4, () -> view = 1);
                at(t0 + 7, () -> shot(mc, "9-sonda-" + tag + "-perfil"));
            }
            t = t + 8 + probes.length * 10 + 4;
            at(t - 2, () -> {
                walking = false;
                view = 0;
                home(server, id, player);
            });
            t += 10;
        }
        // ---- 3) El giro y el gran giro (desde la postura a dos manos, que es cuando se notaba)
        at(t, () -> view = 1);
        int spin = t + 10;
        at(spin, () -> {
            SpinAnimator.play(player, SpinAction.CHARGE_START);
            log("giro: postura puesta=" + SwordStance.isHolding(player));
        });
        at(spin + 4, () -> shot(mc, "3-carga"));
        at(spin + 12, () -> SpinAnimator.play(player, SpinAction.SPIN));
        at(spin + 14, () -> shot(mc, "3-giro-a"));
        at(spin + 16, () -> shot(mc, "3-giro-b"));
        at(spin + 18, () -> shot(mc, "3-giro-c"));
        int great = spin + 40;
        at(great, () -> SpinAnimator.play(player, SpinAction.CHARGE_START));
        at(great + 10, () -> SpinAnimator.play(player, SpinAction.GREAT_SPIN));
        at(great + 12, () -> shot(mc, "3-gran-giro-a"));
        at(great + 15, () -> shot(mc, "3-gran-giro-b"));
        at(great + 18, () -> shot(mc, "3-gran-giro-c"));
        at(great + 21, () -> shot(mc, "3-gran-giro-d"));
        // ---- 4) Deslizarse (correr y agacharse, Comfy's Movements) y atacar con la espada
        int slide = great + 50;
        at(slide - 4, () -> {
            SpinAnimator.stop(player);
            home(server, id, player);
            view = 1;
        });
        at(slide, () -> {
            walking = true;
            sprinting = true;
        });
        at(slide + 10, () -> {
            walking = false;
            sprinting = false;
            // (el deslizamiento de Movements, como al pulsar agacharse corriendo; por reflexión: su clase no es pública)
            try {
                java.lang.reflect.Method m = Class.forName("com.comfyghoster.comfysmovements.client.SlideMove")
                        .getDeclaredMethod("trySlide", LocalPlayer.class, boolean.class);
                m.setAccessible(true);
                m.invoke(null, player, true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                log("no se pudo deslizar: " + e);
            }
        });
        at(slide + 13, () -> {
            log("deslizando=" + MovementsCompat.isSliding());
            shot(mc, "4-deslizando");
        });
        at(slide + 14, () -> {
            FistController.onClick(player);
            log("tras el clic: estado=" + FistController.state + " combo=" + Combo.byId(FistController.combo) + " golpe="
                    + FistAnimator.currentStrike(player) + " patada=" + FistAnimator.usesLegs(player));
        });
        at(slide + 16, () -> shot(mc, "4-tajo-a"));
        at(slide + 18, () -> shot(mc, "4-tajo-b"));
        at(slide + 20, () -> shot(mc, "4-tajo-c"));
        // ---- 5) Golpes de espada en primera persona, una foto por tick
        int fp = slide + 40;
        at(fp - 4, () -> {
            home(server, id, player);
            view = 0;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        });
        int s = fp;
        // (el mismo tajo en tercera persona, de espaldas, para comparar hacia dónde apunta la hoja)
        at(s - 2, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        s = everyTick(mc, player, s, Combo.SWORD_SLASHES.id, 0, "5-3p-tajo");
        at(s - 2, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        s = everyTick(mc, player, s, Combo.SIDE_CUTS.id, 0, "5-1p-corte");
        s = everyTick(mc, player, s, Combo.SIDE_CUTS.id, 1, "5-1p-reves");
        s = everyTick(mc, player, s, Combo.GREAT_CUTS.id, 0, "5-1p-diagonal");
        s = everyTick(mc, player, s, Combo.SWORD_SLASHES.id, 0, "5-1p-tajo");
        s = everyTick(mc, player, s, Combo.SWORD_SLASHES.id, 1, "5-1p-tajo2");
        int end = s + 6;
        at(end, () -> {
            mc.options.hideGui = false;
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        });
    }

    // Un golpe con una foto en cada tick. Devuelve el tick siguiente
    private static int everyTick(Minecraft mc, LocalPlayer player, int start, int combo, int step, String name) {
        Strike strike = Strike.of(combo, step);
        at(start, () -> {
            log("golpe " + Combo.byId(combo) + " paso " + step + " (" + strike + ") impacto en el tick " + strike.impact);
            FistController.devStrike(player, combo, step);
        });
        for (int i = 1; i < strike.length; i++) {
            int k = i;
            at(start + i, () -> shot(mc, name + "-" + String.format("%02d", k)));
        }
        return start + strike.length + 6;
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

    private static void log(String text) {
        ComfysCombat.LOGGER.info("[DevSwordPoseTest] {}", text);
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
        // (los ángulos FINALES de todas las capas juntas, en grados: brazos, codos, hoja y torso)
        if (mc.player instanceof dev.kosmx.playerAnim.impl.IAnimatedPlayer animated && name.startsWith("q-")) {
            var applier = animated.playerAnimator_getAnimation();
            StringBuilder text = new StringBuilder("FINAL ").append(name).append(":");
            for (String part : new String[] {"rightArm", "leftArm", "rightItem", "body"}) {
                dev.kosmx.playerAnim.core.util.Vec3f r = applier.get3DTransform(part, dev.kosmx.playerAnim.api.TransformType.ROTATION,
                        dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
                text.append(String.format(" %s(%.0f, %.0f, %.0f)", part, Math.toDegrees(r.getX()), Math.toDegrees(r.getY()), Math.toDegrees(r.getZ())));
            }
            for (String part : new String[] {"rightArm", "leftArm"}) {
                dev.kosmx.playerAnim.core.util.Vec3f b = applier.get3DTransform(part, dev.kosmx.playerAnim.api.TransformType.BEND,
                        dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
                text.append(String.format(" codo-%s(%.2f, %.0f)", part, b.getX(), Math.toDegrees(b.getY())));
            }
            double[] blade = SwordStance.twoBlade(1.0);
            text.append(String.format(" hojaCalculada(%.0f, %.0f)", blade[0], blade[1]));
            log(text.toString());
        }
        // (los ángulos de la capa de golpes en ese instante, en grados: el brazo derecho, la espada en la mano y el torso)
        if (mc.player != null && dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.getPlayerAssociatedData(mc.player)
                .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fists"))
                instanceof dev.kosmx.playerAnim.api.layered.IAnimation anim && anim.isActive()) {
            StringBuilder text = new StringBuilder(name).append(":");
            for (String part : new String[] {"rightArm", "rightItem", "body"}) {
                dev.kosmx.playerAnim.core.util.Vec3f r = anim.get3DTransform(part, dev.kosmx.playerAnim.api.TransformType.ROTATION, 0.0f,
                        dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
                text.append(String.format(" %s(%.0f, %.0f, %.0f)", part, Math.toDegrees(r.getX()), Math.toDegrees(r.getY()), Math.toDegrees(r.getZ())));
            }
            log(text.toString());
        }
        Screenshot.grab(mc.gameDirectory, "comfyscombat-pose-" + name + ".png", mc.getMainRenderTarget(), message -> log(message.getString()));
    }
}
