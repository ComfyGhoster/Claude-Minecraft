package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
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

// Herramienta de desarrollo: SOLO con runClient, run/comfyscombat-trepar.txt y el jar de Comfy's Scary Monsters en run/mods. Un zombi a mano
// limpia se lanza por la espalda y se trepa (su mecánica de verdad): tiene que seguir arriba, animado y mordiendo; ningún duelo puede
// empezar con él encima; si algo lo baja, también se baja en la pantalla; y durante un duelo nadie se trepa ni empieza otro
public final class DevClimbTest {
    private static final String WORLD = "comfyscombat-trepar";
    private static final String GRAB = "com.comfyghoster.comfysscarymonsters.attack.GrabManager";
    private static int ticks = -1;
    private static int step;
    private static int since;
    private static volatile int zombieId = -1;
    private static volatile boolean serverRiding;
    private static volatile float lost;
    private static Zombie zombie;

    private DevClimbTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfyscombat-trepar.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (++ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (ticks < 60) {
            return;
        }
        UUID id = player.getUUID();
        since++;
        onServer(server, id, p -> {
            serverRiding = zombie != null && zombie.getVehicle() == p;
            lost += p.getMaxHealth() - p.getHealth();
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
        });
        net.minecraft.world.entity.Entity seen = mc.level.getEntity(zombieId);
        boolean clientRiding = seen != null && seen.getVehicle() == player;
        switch (step) {
            // La zambullida de verdad, con la probabilidad al máximo
            case 0 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                onServer(server, id, p -> prepare(p, 5.0));
                next();
            }
            case 1 -> {
                if (clientRiding) {
                    lost = 0;
                    next();
                } else if (since > 300) {
                    check("el zombi se trepa", false);
                    mc.stop();
                }
            }
            case 2 -> {
                if (since == 30 || since == 32) {
                    shot(mc, "encima-" + since);
                }
                if (since == 50) {
                    check("sigue encima (servidor y pantalla)", serverRiding && clientRiding);
                    check("con su animación de agarre (" + anim(seen) + ")", anim(seen) == 3);
                    check("muerde (vida perdida " + lost + ")", lost > 0);
                    onServer(server, id, p -> {
                        com.comfyghoster.comfyscombat.duel.Duel.devStartTangle(rival(p), p);
                        boolean a = com.comfyghoster.comfyscombat.duel.TangleCrowd.inDuel(p);
                        boolean b = com.comfyghoster.comfyscombat.BladeLock.devStart(p, rival(p), false);
                        boolean c = com.comfyghoster.comfyscombat.BladeLock.devStart(p, rival(p), true);
                        check("con un zombi encima no empieza ningún duelo", !a && !b && !c);
                        zombie.stopRiding();
                    });
                }
                if (since == 60) {
                    check("si algo lo baja, también baja en la pantalla", !serverRiding && !clientRiding);
                    onServer(server, id, p -> prepare(p, 40.0));
                    next();
                }
            }
            // Durante un duelo: ni se trepan ni empieza otro (y Espada vs Espada no se convierte en Confrontamiento)
            case 3 -> {
                if (since == 80) {
                    onServer(server, id, p -> {
                        check("sin duelo se puede trepar", grab(p));
                        int events = com.comfyghoster.comfyscombat.BladeLock.STATS[1];
                        check("empieza Espada vs Espada", com.comfyghoster.comfyscombat.BladeLock.devStart(p, rival(p), false));
                        com.comfyghoster.comfyscombat.duel.Duel.devStartTangle(rival(p), p);
                        check("con Espada vs Espada: ni 1 vs 1, ni Confrontamiento, ni zombi encima",
                                !com.comfyghoster.comfyscombat.duel.Duel.isTangled(p) && !com.comfyghoster.comfyscombat.BladeLock.devStart(p, rival(p), true)
                                        && com.comfyghoster.comfyscombat.BladeLock.STATS[1] == events && !grab(p));
                    });
                }
                if (since == 125) {
                    onServer(server, id, p -> {
                        check("Espada vs Espada acabó", !com.comfyghoster.comfyscombat.duel.TangleCrowd.inDuel(p));
                        com.comfyghoster.comfyscombat.duel.Duel.devStartTangle(rival(p), p);
                        check("con 1 vs 1: ni Espada vs Espada, ni Confrontamiento, ni zombi encima", com.comfyghoster.comfyscombat.duel.Duel.isTangled(p)
                                && !com.comfyghoster.comfyscombat.BladeLock.devStart(p, rival(p), false)
                                && !com.comfyghoster.comfyscombat.BladeLock.devStart(p, rival(p), true) && !grab(p));
                    });
                }
                if (since == 135) {
                    ComfysCombat.LOGGER.info("[DevClimbTest] fin");
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void next() {
        step++;
        since = 0;
    }

    private static Zombie rivalMob;

    private static Zombie rival(ServerPlayer p) {
        if (rivalMob == null || !rivalMob.isAlive()) {
            rivalMob = husk(p, 1.5);
            rivalMob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            rivalMob.setNoAi(true);
        }
        rivalMob.moveTo(p.getX(), p.getY(), p.getZ() + 1.5, 180.0f, 0.0f);
        return rivalMob;
    }

    private static Zombie husk(ServerPlayer p, double z) {
        Zombie husk = EntityType.HUSK.create(p.serverLevel());
        husk.moveTo(p.getX(), p.getY(), p.getZ() + z, 0.0f, 0.0f);
        husk.setPersistenceRequired();
        p.serverLevel().addFreshEntity(husk);
        return husk;
    }

    private static void prepare(ServerPlayer p, double behind) {
        try {
            Class<?> config = Class.forName("com.comfyghoster.comfysscarymonsters.Config");
            for (String name : new String[] { "LUNGE_CHANCE" }) {
                Object value = config.getField(name).get(null);
                for (java.lang.reflect.Method m : value.getClass().getMethods()) {
                    if (m.getName().equals("set") && m.getParameterCount() == 1) {
                        m.invoke(value, 1.0);
                        break;
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            check("falta Comfy's Scary Monsters: " + e, false);
        }
        p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        p.serverLevel().setDayTime(6000L);
        p.setGameMode(GameType.SURVIVAL);
        p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
        p.setHealth(p.getMaxHealth());
        zombie = husk(p, -behind);
        zombie.setTarget(behind < 20.0 ? p : null);
        zombieId = zombie.getId();
    }

    private static boolean grab(ServerPlayer p) {
        try {
            return (boolean) Class.forName(GRAB).getMethod("canGrab", ServerPlayer.class).invoke(null, p);
        } catch (ReflectiveOperationException e) {
            check("canGrab: " + e, false);
            return false;
        }
    }

    private static int anim(net.minecraft.world.entity.Entity entity) {
        try {
            return (int) Class.forName("com.comfyghoster.comfysscarymonsters.client.MobAnimClient")
                    .getMethod("anim", net.minecraft.world.entity.LivingEntity.class).invoke(null, entity);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    private static void check(String what, boolean ok) {
        ComfysCombat.LOGGER.info("[DevClimbTest] {} {}", ok ? "BIEN" : "MAL", what);
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-trepar-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevClimbTest] {}", message.getString()));
    }
}
