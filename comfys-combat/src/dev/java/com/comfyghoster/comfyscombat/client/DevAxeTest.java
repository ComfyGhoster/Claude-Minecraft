package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo run/comfyscombat-hacha.txt.
// Prueba el combate con HACHA (los cuatro combos del sorteo, golpe a golpe, con fotos de perfil en cada impacto: run/screenshots/
// comfyscombat-hacha-*.png) y el modo FOCUS (fijar al más cercano, un tirón de cámara a la derecha salta al siguiente, y al morir el fijado
// salta solo a otro). Datos en logs/latest.log ("[DevAxeTest]")
public final class DevAxeTest {
    private static final String WORLD = "comfyscombat-hacha";
    private static int ticks = -1;
    // ("ojos" en el archivo: todo en primera persona)
    private static boolean eyes;
    private static boolean sideView;
    private static volatile int dummyId = -1;
    private static final List<Integer> FOCUS_IDS = new ArrayList<>();
    // Tick -> {combo, paso}
    private static final Map<Integer, int[]> PLAN = new HashMap<>();
    private static final Map<Integer, String> SHOTS = new HashMap<>();
    private static int comboEnd;

    private DevAxeTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // Los cuatro combos del hacha, golpe tras golpe (cada golpe sale justo después del impacto del anterior), con fotos alrededor del impacto
        int at = 150;
        int number = 0;
        for (Combo axeCombo : Combo.drawable(Strike.Kind.SWORD, Strike.Style.DEFAULT, true)) {
            int combo = axeCombo.id;
            number++;
            for (int step = 0; step < Strike.comboLength(combo); step++) {
                Strike strike = Strike.of(combo, step);
                PLAN.put(at, new int[] { combo, step });
                String name = "hacha-" + number + "-" + (step + 1) + "-" + strike.name().toLowerCase();
                SHOTS.put(at + Math.max(1, strike.impact - 3), name + "-a");
                SHOTS.put(at + strike.impact, name + "-b");
                at += Strike.isLast(combo, step) ? strike.length + 12 : strike.impact + 2;
            }
        }
        comboEnd = at;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            // (la pantalla de título de Comfy's Tales se llama StoryTitleScreen: vale cualquiera que sea "de título")
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfyscombat-hacha.txt").exists()) {
                ticks = 0;
                try {
                    eyes = java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("comfyscombat-hacha.txt")).contains("ojos");
                } catch (java.io.IOException e) {
                    eyes = false;
                }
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
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        if (t == 5) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                p.setInvulnerable(true);
            });
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.hideGui = true;
            player.setYRot(0.0f);
            player.setXRot(10.0f);
        }
        if (t == 12) {
            onServer(server, id, p -> dummyId = spawn(p, 3.5, p.getY(), 0.5, 1000.0f));
        }
        if (t == 20) {
            sideView = true;
            log(server, "antes de los combos");
        }
        hold(mc, player, server, id, t);
        if (eyes) {
            sideView = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        int[] plan = PLAN.get(t);
        if (plan != null) {
            // (el muñeco vuelve a su sitio antes de cada golpe: los golpes de hacha empujan mucho)
            onServer(server, id, p -> {
                if (p.serverLevel().getEntity(dummyId) instanceof LivingEntity dummy) {
                    dummy.teleportTo(3.5, p.getY(), 0.5);
                }
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
            });
            ComfysCombat.LOGGER.info("[DevAxeTest] golpe combo {} paso {} ({})", plan[0], plan[1], Strike.of(plan[0], plan[1]));
            FistController.devStrike(player, plan[0], plan[1]);
        }
        String shotName = SHOTS.get(t);
        if (shotName != null) {
            shot(mc, shotName);
        }
        int f = t - comboEnd;
        // ---- El modo FOCUS
        switch (f) {
            case 0 -> {
                log(server, "tras los combos (el muñeco tiene que haber perdido vida)");
                sideView = false;
                onServer(server, id, p -> {
                    if (p.serverLevel().getEntity(dummyId) instanceof LivingEntity dummy) {
                        dummy.discard();
                    }
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 5.0f);
                    // Tres enemigos delante: uno cerca en el centro, otro a la derecha y otro a la izquierda (el del centro con poca vida)
                    FOCUS_IDS.clear();
                    FOCUS_IDS.add(spawn(p, 0.5, p.getY(), 4.0, 4.0f));
                    FOCUS_IDS.add(spawn(p, -4.5, p.getY(), 7.0, 1000.0f));
                    FOCUS_IDS.add(spawn(p, 5.5, p.getY(), 7.0, 1000.0f));
                });
                player.setYRot(25.0f);
                player.setXRot(0.0f);
            }
            case 10 -> {
                LockOn.devToggle(player);
                ComfysCombat.LOGGER.info("[DevAxeTest] Focus activado: objetivo {}", targetInfo());
            }
            case 30 -> {
                shot(mc, "focus-1-fijado");
                ComfysCombat.LOGGER.info("[DevAxeTest] tras 20 ticks: la cámara mira hacia yaw {} (objetivo {})", player.getYRot(), targetInfo());
            }
            // Un tirón de cámara a la derecha (yaw positivo en Minecraft = girar a la derecha)
            case 32 -> player.setYRot(player.getYRot() + 40.0f);
            case 40 -> ComfysCombat.LOGGER.info("[DevAxeTest] tras el tirón a la derecha: objetivo {}", targetInfo());
            case 55 -> shot(mc, "focus-2-tiron-derecha");
            case 60 -> player.setYRot(player.getYRot() - 45.0f);
            case 68 -> ComfysCombat.LOGGER.info("[DevAxeTest] tras el tirón a la izquierda: objetivo {}", targetInfo());
            case 80 -> shot(mc, "focus-3-tiron-izquierda");
            // Muere el fijado: tiene que saltar solo a otro
            case 85 -> onServer(server, id, p -> {
                LivingEntity locked = LockOn.target();
                if (locked != null && p.serverLevel().getEntity(locked.getId()) instanceof LivingEntity victim) {
                    victim.kill();
                }
            });
            case 100 -> {
                ComfysCombat.LOGGER.info("[DevAxeTest] tras morir el fijado: objetivo {}", targetInfo());
                shot(mc, "focus-4-tras-morir");
            }
            case 110 -> {
                LockOn.devToggle(player);
                ComfysCombat.LOGGER.info("[DevAxeTest] Focus desactivado: objetivo {}", targetInfo());
            }
            case 120 -> cleaveTest(mc, player, server, id, 0);
            default -> {
                if (f > 120) {
                    cleaveTest(mc, player, server, id, f - 120);
                }
            }
        }
    }

    // ---- El HACHAZO cargado: cargar (foto quieto y andando), soltar el grande (fotos arriba, impacto y clavado) y ver que el muñeco pierde vida
    private static void cleaveTest(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int g) {
        switch (g) {
            case 0 -> {
                onServer(server, id, p -> {
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, -90.0f, 10.0f);
                    dummyId = spawn(p, 3.6, p.getY(), 1.4, 1000.0f);
                });
                player.setYRot(-90.0f);
                player.setXRot(10.0f);
            }
            case 8 -> log(server, "antes del hachazo");
            case 10 -> {
                SpinAnimator.play(player, com.comfyghoster.comfyscombat.SpinAction.AXE_CHARGE_START);
                ChargeFx.start(player);
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.comfyghoster.comfyscombat.SpinPayload(com.comfyghoster.comfyscombat.SpinAction.CHARGE_START.ordinal()));
            }
            case 18 -> shot(mc, "hachazo-1-cargando");
            case 40 -> shot(mc, "hachazo-2-andando");
            case 46 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, -90.0f, 10.0f));
            case 70 -> {
                ChargeFx.stop(player);
                SpinAnimator.play(player, com.comfyghoster.comfyscombat.SpinAction.AXE_GREAT_CLEAVE);
                AxeCleaveFx.start(player, com.comfyghoster.comfyscombat.SpinAction.AXE_GREAT_CLEAVE);
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.comfyghoster.comfyscombat.SpinPayload(com.comfyghoster.comfyscombat.SpinAction.GREAT_SPIN.ordinal()));
                ComfysCombat.LOGGER.info("[DevAxeTest] hachazo grande soltado");
            }
            case 72 -> shot(mc, "hachazo-3-tiron");
            case 75 -> shot(mc, "hachazo-4-impacto");
            case 80 -> shot(mc, "hachazo-5-clavado");
            case 95 -> log(server, "tras el hachazo (tiene que haber perdido vida)");
            case 110 -> {
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
                // Andando de lado mientras carga (la pose tiene que cambiar a la de andar)
                if (g > 24 && g < 42) {
                    player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.09);
                }
            }
        }
    }

    // Quieto (t 50), andando (72) y TALANDO un tronco (100-112): a una mano, a una mano y a dos
    private static void hold(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, int t) {
        var log = new net.minecraft.core.BlockPos(0, player.getBlockY() + 1, 2);
        if (t == 50) {
            shot(mc, "hacha-0-quieto");
        } else if (t >= 60 && t < 76) {
            player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.12);
            if (t == 72) {
                shot(mc, "hacha-0-andando");
            }
        } else if (t == 78) {
            onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                p.serverLevel().setBlockAndUpdate(log, net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState());
            });
        } else if (t >= 85 && t < 126 && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit) {
            mc.options.keyAttack.setDown(true);
            mc.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection());
            player.swing(InteractionHand.MAIN_HAND);
            if (t >= 100 && t <= 112 && t % 3 == 1) {
                shot(mc, "hacha-0-picando-" + t);
            }
        } else if (t == 126) {
            mc.options.keyAttack.setDown(false);
            mc.gameMode.stopDestroyBlock();
            onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(log, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()));
        }
        if (t == 50 || t == 72 || t == 105 || PLAN.containsKey(t - 5)) {
            ComfysCombat.LOGGER.info("[DevAxeTest] t={} {}", t, TwoHandGrip.debug(player));
        }
    }

    private static String targetInfo() {
        LivingEntity target = LockOn.target();
        if (target == null) {
            return "ninguno";
        }
        int index = FOCUS_IDS.indexOf(target.getId());
        String[] names = { "centro", "izquierda (x -4,5)", "derecha (x 5,5)" };
        return index >= 0 ? names[index] : "id " + target.getId();
    }

    private static int spawn(ServerPlayer p, double x, double y, double z, float health) {
        Husk husk = EntityType.HUSK.create(p.serverLevel());
        if (husk == null) {
            return -1;
        }
        husk.moveTo(x, y, z, 180.0f, 0.0f);
        husk.setNoAi(true);
        husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(Math.max(20.0, health));
        husk.setHealth(health);
        husk.setPersistenceRequired();
        p.serverLevel().addFreshEntity(husk);
        return husk.getId();
    }

    private static void log(MinecraftServer server, String when) {
        server.execute(() -> ComfysCombat.LOGGER.info("[DevAxeTest] {}: muñeco vida={}", when,
                server.overworld().getEntity(dummyId) instanceof LivingEntity dummy ? dummy.getHealth() : -1.0f));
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevAxeTest] {}", message.getString()));
    }
}
