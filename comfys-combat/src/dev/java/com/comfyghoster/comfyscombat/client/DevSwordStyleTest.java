package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.ServerFists;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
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

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo run/comfyscombat-espada.txt.
// Prueba los DOS ESTILOS DE ESPADA (SwordStance, StanceStrikes, SwordStyle) con fotos en tercera persona (de perfil o de espaldas) y en
// primera persona (run/screenshots/comfyscombat-espada-*.png):
//  postura a dos manos (quieto), a una mano (andando), el cambio entre las dos, el combo quieto a dos manos, el combo andando a una mano,
//  el tajo al pasar corriendo, el tajo en el aire (media luna), la esgrima desde la guardia (que no cambia y no baja la guardia en el
//  servidor) y con una antorcha en la otra mano. Datos en logs/latest.log ("[DevSwordStyleTest]")
public final class DevSwordStyleTest {
    private static final String WORLD = "comfyscombat-espada";
    private static int ticks = -1;
    // 0 = de espaldas, 1 = de perfil (el cuerpo girado 90° respecto a la cámara)
    private static int view;
    private static boolean walking;
    private static boolean sprinting;
    private static volatile int dummyId = -1;
    private static final Map<Integer, Runnable> PLAN = new HashMap<>();

    private DevSwordStyleTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-espada.txt").exists()) {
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
        }
        if (walking) {
            // (andando hacia donde mira el cuerpo: así, de perfil, se le ve cruzar la pantalla)
            double yaw = Math.toRadians(view == 1 ? player.getYRot() - 90.0f : player.getYRot());
            double speed = sprinting ? 0.2 : 0.1;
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

    private static void buildPlan(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id) {
        // ---- Solo la primera persona tick a tick (con run/comfyscombat-espada-1p.txt): los cortes horizontales (el barrido a dos manos y los
        // dos cortes a una mano) y, para comparar, un combo de puños; una foto en CADA tick del golpe (para ver si la hoja se sale del encuadre)
        if (new File(mc.gameDirectory, "comfyscombat-espada-1p.txt").exists()) {
            at(14, () -> onServer(server, id, p -> dummyId = spawn(p, 0.5, p.getY(), 4.5)));
            at(20, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            int t = 30;
            t = everyTick(mc, player, t, Combo.GREAT_CUTS.id, 1, "9-1p-barrido");
            t = everyTick(mc, player, t, Combo.GREAT_CUTS.id, 0, "9-1p-diagonal");
            at(t, () -> walking = true);
            t = everyTick(mc, player, t + 10, Combo.SIDE_CUTS.id, 0, "9-1p-corte");
            t = everyTick(mc, player, t, Combo.SIDE_CUTS.id, 1, "9-1p-reves");
            int fists = t;
            at(fists, () -> {
                walking = false;
                home(server, id, player);
                onServer(server, id, p -> p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
            t = fists + 10;
            for (int step = 0; step < Strike.comboLength(Combo.BOXER.id); step++) {
                t = everyTick(mc, player, t, Combo.BOXER.id, step, "9-1p-punos-" + (step + 1));
            }
            int end = t + 6;
            at(end, () -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            });
            return;
        }
        // ---- A) La postura a dos manos, quieto: de perfil, de espaldas y en primera persona
        at(14, () -> onServer(server, id, p -> dummyId = spawn(p, 0.5, p.getY(), 4.5)));
        at(20, () -> view = 1);
        at(34, () -> {
            log("quieto: dos manos=" + SwordStance.isTwoHanded(player) + ", combo elegido=" + Combo.byId(SwordStyle.pickByStance(player)));
            shot(mc, "1-postura-dos-manos-perfil");
        });
        at(36, () -> view = 0);
        at(40, () -> shot(mc, "1-postura-dos-manos-espaldas"));
        at(42, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        at(48, () -> shot(mc, "1-postura-dos-manos-1p"));
        at(50, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        // ---- B) Echa a andar: el cambio a una mano y la postura andando (de perfil y en primera persona), y vuelta a dos manos al pararse
        at(56, () -> {
            view = 1;
            walking = true;
        });
        at(58, () -> shot(mc, "2-cambio-a-una-mano-1"));
        at(60, () -> shot(mc, "2-cambio-a-una-mano-2"));
        at(70, () -> {
            log("andando: dos manos=" + SwordStance.isTwoHanded(player) + ", combo elegido=" + Combo.byId(SwordStyle.pickByStance(player)));
            shot(mc, "2-postura-una-mano-perfil");
        });
        at(72, () -> view = 0);
        at(76, () -> shot(mc, "2-postura-una-mano-espaldas"));
        at(78, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        at(84, () -> shot(mc, "2-postura-una-mano-1p"));
        at(86, () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            walking = false;
            view = 1;
            home(server, id, player);
        });
        at(94, () -> shot(mc, "2-cambio-a-dos-manos-1"));
        at(99, () -> shot(mc, "2-cambio-a-dos-manos-2"));
        // ---- C) El combo quieto a dos manos (diagonal, barrido y remate) y el remate ascendente del otro combo: de perfil y en primera persona
        int t = 110;
        t = combo(mc, player, server, id, t, Combo.GREAT_CUTS.id, "3-dos-manos", false);
        t = single(mc, player, server, id, t, Combo.GREAT_RISING.id, 2, "3-dos-manos-ascendente", false);
        t = combo(mc, player, server, id, t + 4, Combo.GREAT_CUTS.id, "3-dos-manos-1p", true);
        // ---- D) El combo andando a una mano (de perfil y en primera persona)
        int walkStart = t;
        at(walkStart, () -> walking = true);
        t = combo(mc, player, server, id, walkStart + 10, Combo.SIDE_CUTS.id, "4-una-mano", false);
        t = combo(mc, player, server, id, t, Combo.SIDE_CUTS.id, "4-una-mano-1p", true);
        int stop = t;
        at(stop, () -> {
            walking = false;
            home(server, id, player);
        });
        // ---- E) Corriendo: el tajo al pasar
        int run = stop + 14;
        at(run, () -> {
            walking = true;
            sprinting = true;
        });
        t = single(mc, player, server, id, run + 10, Combo.SWORD_RUN_CUT.id, 0, "5-corriendo", false);
        int stopRun = t;
        at(stopRun, () -> {
            walking = false;
            sprinting = false;
            player.setSprinting(false);
            home(server, id, player);
        });
        // ---- F) El tajo en el aire (la media luna): salta y golpea en lo alto
        int air = stopRun + 14;
        t = airSlash(mc, player, server, id, air, "6-aire", false);
        t = airSlash(mc, player, server, id, t + 6, "6-aire-1p", true);
        // ---- G) La esgrima desde la guardia (no cambia): cubierto con el botón derecho y clic izquierdo; el servidor no baja la guardia
        int guard = t + 10;
        at(guard, () -> {
            home(server, id, player);
            mc.options.keyUse.setDown(true);
        });
        at(guard + 8, () -> {
            log("guardia: estado " + FistController.state);
            shot(mc, "7-guardia");
        });
        at(guard + 10, () -> {
            GuardClient.boxingClick(player);
            log("esgrima desde la guardia: combo " + Combo.byId(FistController.combo) + " (" + Strike.of(FistController.combo, 0) + ")");
        });
        at(guard + 13, () -> shot(mc, "7-guardia-esgrima-a"));
        at(guard + 16, () -> {
            shot(mc, "7-guardia-esgrima-b");
            onServer(server, id, p -> log("servidor: sigue cubierto tras el golpe de esgrima = " + ServerFists.isGuarding(p)));
        });
        // Un golpe de esgrima conocido (el doble tajo en cruz, con su vuelta) dado desde la guardia, para comparar con antes
        at(guard + 30, () -> {
            onServer(server, id, p -> ServerFists.handle(p, FistAction.GUARD_START, 0, 0, -1));
            FistController.devStrike(player, Combo.SWORD_CROSS.id, 2);
        });
        at(guard + 30 + Strike.X_SLASH.impactTick(0), () -> shot(mc, "7-esgrima-cruz-a"));
        at(guard + 30 + Strike.X_SLASH.impactTick(1), () -> shot(mc, "7-esgrima-cruz-b"));
        at(guard + 31 + Strike.X_SLASH.impactTick(1), () -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            FistController.devStrike(player, Combo.SWORD_SLASHES.id, 0);
        });
        at(guard + 31 + Strike.X_SLASH.impactTick(1) + 1, () -> shot(mc, "7-esgrima-tajo-1p-a"));
        at(guard + 31 + Strike.X_SLASH.impactTick(1) + 3, () -> shot(mc, "7-esgrima-tajo-1p-b"));
        at(guard + 31 + Strike.X_SLASH.impactTick(1) + 5, () -> shot(mc, "7-esgrima-tajo-1p-c"));
        // ---- Sonda (solo si existe run/comfyscombat-espada-sonda.txt): andando, varios giros de la hoja a una mano, de espaldas y de perfil
        int torch = guard + 60;
        if (new File(mc.gameDirectory, "comfyscombat-espada-sonda.txt").exists()) {
            double[][] probes = {{75, 35, 0, 0}, {-75, 35, 0, 0}, {75, 0, 0, 0}, {-75, 0, 0, 0}, {75, 60, 0, 0}, {-75, 60, 0, 0}, {90, 35, 0, 55}, {-90, 35, 0, -55}};
            int probe = guard + 60;
            at(probe, () -> {
                mc.options.keyUse.setDown(false);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                home(server, id, player);
                walking = true;
                view = 0;
            });
            for (int i = 0; i < probes.length; i++) {
                double[] p = probes[i];
                int t0 = probe + 12 + i * 10;
                String tag = (int) p[0] + "_" + (int) p[1] + "_" + (int) p[2] + "_" + (int) p[3];
                at(t0, () -> {
                    view = 0;
                    SwordStance.probeOneHand(player, p[0], p[1], p[2], p[3]);
                });
                at(t0 + 3, () -> shot(mc, "9-sonda-" + tag + "-espaldas"));
                at(t0 + 4, () -> view = 1);
                at(t0 + 7, () -> shot(mc, "9-sonda-" + tag + "-perfil"));
            }
            torch = probe + 12 + probes.length * 10 + 6;
            at(torch - 3, () -> walking = false);
        }
        at(torch - 4, () -> {
            mc.options.keyUse.setDown(false);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        // ---- H) Con una antorcha en la otra mano: postura a una mano quieto y un corte (el brazo de la antorcha no se toca)
        at(torch, () -> {
            onServer(server, id, p -> p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH)));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
            view = 0;
            home(server, id, player);
        });
        at(torch + 14, () -> {
            log("con antorcha: dos manos=" + SwordStance.isTwoHanded(player) + ", combo elegido=" + Combo.byId(SwordStyle.pickByStance(player)));
            shot(mc, "8-antorcha-postura-espaldas");
        });
        at(torch + 16, () -> view = 1);
        at(torch + 20, () -> shot(mc, "8-antorcha-postura-perfil"));
        t = single(mc, player, server, id, torch + 24, Combo.SIDE_CUTS.id, 0, "8-antorcha-corte", false);
        at(t, () -> view = 0);
        t = single(mc, player, server, id, t + 4, Combo.SIDE_CUTS.id, 1, "8-antorcha-reves-espaldas", false);
        t = single(mc, player, server, id, t + 4, Combo.SIDE_CUTS.id, 0, "8-antorcha-corte-1p", true);
        int end = t + 10;
        at(end, () -> {
            onServer(server, id, p -> log("muñeco vida al final=" + (p.serverLevel().getEntity(dummyId) instanceof LivingEntity d ? d.getHealth() : -1)));
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        });
        at(end + 6, () -> {
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        });
    }

    // Todos los golpes de un combo, cada uno al poder encadenarse, con fotos en la preparación y en el impacto. Devuelve el tick siguiente
    private static int combo(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int start, int combo, String name,
            boolean firstPerson) {
        int t = start;
        if (firstPerson) {
            at(t - 2, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        }
        for (int step = 0; step < Strike.comboLength(combo); step++) {
            t = single(mc, player, server, id, t, combo, step, name + "-" + (step + 1), firstPerson, false);
        }
        int after = t + 6;
        if (firstPerson) {
            at(after, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        }
        return after + 2;
    }

    private static int single(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int start, int combo, int step,
            String name, boolean firstPerson) {
        if (firstPerson) {
            at(start - 2, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        }
        int t = single(mc, player, server, id, start, combo, step, name, firstPerson, true);
        if (firstPerson) {
            at(t + 2, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        }
        return t + 4;
    }

    private static int single(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int start, int combo, int step,
            String name, boolean firstPerson, boolean whole) {
        Strike strike = Strike.of(combo, step);
        at(start, () -> {
            log("golpe " + Combo.byId(combo) + " paso " + step + " (" + strike + ")");
            FistController.devStrike(player, combo, step);
        });
        int wind = Math.max(1, strike.impact - 2);
        at(start + wind, () -> shot(mc, "golpe-" + name + "-a"));
        at(start + strike.impact, () -> shot(mc, "golpe-" + name + "-b"));
        at(start + Math.min(strike.length - 1, strike.impact + 2), () -> shot(mc, "golpe-" + name + "-c"));
        return start + (whole ? strike.length + 2 : strike.impact + 3);
    }

    // Un golpe con una foto en cada tick, de principio a fin. Devuelve el tick siguiente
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
        return start + strike.length + 4;
    }

    private static int airSlash(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int start, String name,
            boolean firstPerson) {
        at(start - 2, () -> {
            home(server, id, player);
            if (firstPerson) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
        });
        at(start, () -> player.setDeltaMovement(player.getDeltaMovement().x, 0.5, player.getDeltaMovement().z));
        int t = single(mc, player, server, id, start + 3, Combo.SWORD_AIR.id, 0, name, firstPerson, true);
        if (firstPerson) {
            at(t, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        }
        return t + 4;
    }

    private static void at(int tick, Runnable action) {
        Runnable previous = PLAN.get(tick);
        PLAN.put(tick, previous == null ? action : () -> {
            previous.run();
            action.run();
        });
    }

    // Vuelve al sitio (y el muñeco al suyo, delante)
    private static void home(MinecraftServer server, java.util.UUID id, LocalPlayer player) {
        onServer(server, id, p -> {
            p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
            if (p.serverLevel().getEntity(dummyId) instanceof LivingEntity dummy) {
                dummy.teleportTo(0.5, p.getY(), 4.5);
                dummy.setHealth(dummy.getMaxHealth());
            }
        });
        player.setYRot(0.0f);
        player.setXRot(10.0f);
        player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
    }

    private static int spawn(ServerPlayer p, double x, double y, double z) {
        Husk husk = EntityType.HUSK.create(p.serverLevel());
        if (husk == null) {
            return -1;
        }
        husk.moveTo(x, y, z, 180.0f, 0.0f);
        husk.setNoAi(true);
        husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
        husk.setHealth(1000.0f);
        husk.setPersistenceRequired();
        p.serverLevel().addFreshEntity(husk);
        return husk.getId();
    }

    private static void log(String text) {
        ComfysCombat.LOGGER.info("[DevSwordStyleTest] {}", text);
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
        // (los ángulos de la capa de golpes en ese instante, en grados, para ajustar las poses: brazo derecho, izquierdo y torso)
        if (mc.player != null && dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.getPlayerAssociatedData(mc.player)
                .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fists"))
                instanceof dev.kosmx.playerAnim.api.layered.IAnimation anim && anim.isActive()) {
            StringBuilder text = new StringBuilder(name).append(":");
            for (String part : new String[] {"rightArm", "leftArm", "body"}) {
                dev.kosmx.playerAnim.core.util.Vec3f r = anim.get3DTransform(part, dev.kosmx.playerAnim.api.TransformType.ROTATION, 0.0f,
                        dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
                text.append(String.format(" %s(%.0f, %.0f, %.0f)", part, Math.toDegrees(r.getX()), Math.toDegrees(r.getY()), Math.toDegrees(r.getZ())));
            }
            log(text.toString());
        }
        Screenshot.grab(mc.gameDirectory, "comfyscombat-espada-" + name + ".png", mc.getMainRenderTarget(),
                message -> log(message.getString()));
    }
}
