package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Husk;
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

// Herramienta de desarrollo: SOLO funciona con runClient y si existe run/comfyscombat-rafaga.txt. Prueba la RÁFAGA ASCENDENTE manteniendo
// de verdad el botón de atacar (pasa por SpinController, la red y el servidor), y que lo demás que se suelta cargado sigue igual:
//   normal y potente de perfil con un husk delante, antiaéreo con uno cayendo encima, las dos en 1ª persona, giro y gran giro de frente,
//   patada ágil hacia arriba, hachazo y azote del mazo (los dos mirando arriba)
// Capturas en run/screenshots/comfyscombat-rafaga-*.png y resultados en el registro ("[DevUpFlurryTest]")
public final class DevUpFlurryTest {
    private static final String WORLD = "comfyscombat-rafaga";
    private static final int PRESS = 10;

    // Un caso: con qué objeto, giro normal o gran giro, hacia dónde mira, cámara de perfil o 1ª persona, estilo ágil, y dónde está el husk
    // (altura sobre el suelo y distancia hacia delante; negativa = detrás)
    private record Case(String name, Item item, boolean great, float pitch, boolean side, boolean agile, double huskUp, double huskForward,
            boolean shots) {
    }

    private static final List<Case> CASES = List.of(
            new Case("normal-perfil", Items.IRON_SWORD, false, -65.0f, true, false, 0.0, 1.8, true),
            new Case("potente-perfil", Items.IRON_SWORD, true, -65.0f, true, false, 0.0, 1.8, true),
            new Case("normal-antiaereo", Items.IRON_SWORD, false, -65.0f, true, false, 3.2, 0.6, false),
            new Case("normal-1p", Items.IRON_SWORD, false, -65.0f, false, false, 0.0, 1.8, true),
            new Case("potente-1p", Items.IRON_SWORD, true, -65.0f, false, false, 0.0, 1.8, true),
            new Case("giro-frente", Items.IRON_SWORD, false, 0.0f, true, false, 0.0, -1.8, false),
            new Case("grangiro-frente", Items.IRON_SWORD, true, 0.0f, true, false, 0.0, -1.8, false),
            new Case("patada-arriba", Items.AIR, false, -65.0f, true, true, 2.6, 0.7, false),
            new Case("hachazo-arriba", Items.IRON_AXE, false, -65.0f, true, false, 0.0, 1.8, false),
            new Case("azote-arriba", Items.MACE, false, -65.0f, true, false, 0.0, 1.8, false));

    private static int ticks = -1;
    private static int index;
    private static int s;
    private static int groundY;
    private static int standId = -1;
    private static int huskId = -1;
    private static boolean sawFlurry;
    private static boolean sawCharge;
    private static double playerTop;
    // (los escribe el hilo del servidor)
    private static volatile double huskTop;
    private static volatile String hits = "";
    private static volatile float lastHealth;

    private DevUpFlurryTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-rafaga.txt").exists()) {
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
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        UUID id = player.getUUID();
        if (t == 5) {
            mc.options.hideGui = true;
            onServer(server, id, p -> {
                p.setGameMode(GameType.CREATIVE);
                p.serverLevel().setDayTime(6000L);
                groundY = p.getBlockY();
                // (la carga, a doble velocidad: cuenta en ticks, así que es igual y la prueba tarda menos)
                server.tickRateManager().setTickRate(60.0f);
                ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                stand.moveTo(6.0, groundY, 1.2, 90.0f, -10.0f);
                stand.setInvisible(true);
                stand.setNoGravity(true);
                p.serverLevel().addFreshEntity(stand);
                standId = stand.getId();
            });
        }
        if (t < 40) {
            return;
        }
        if (index >= CASES.size()) {
            ComfysCombat.LOGGER.info("[DevUpFlurryTest] fin");
            mc.options.hideGui = false;
            mc.setCameraEntity(player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.stop();
            return;
        }
        run(mc, server, player, id, CASES.get(index));
        s++;
    }

    private static void run(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, Case c) {
        int release = PRESS + 18 + (int) (c.great ? Config.greatSpinChargeTicks() : Config.spinChargeTicks());
        if (s == 0) {
            sawFlurry = false;
            sawCharge = false;
            playerTop = 0.0;
            huskTop = 0.0;
            hits = "";
            Styles.setLocal(c.agile ? Strike.Style.AGILE : Strike.Style.DEFAULT);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.item));
            onServer(server, id, p -> {
                clear(p.serverLevel());
                // (setLocal solo cambia el estilo en el cliente; el servidor decide con el suyo)
                Styles.set(p, c.agile ? Strike.Style.AGILE : Strike.Style.DEFAULT);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.item));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, c.pitch);
                if (c.huskUp <= 0.0) {
                    spawn(p.serverLevel(), c);
                }
            });
        }
        if (s == 3) {
            if (c.side && mc.level.getEntity(standId) instanceof ArmorStand stand) {
                mc.setCameraEntity(stand);
            } else {
                mc.setCameraEntity(player);
            }
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (s >= 3) {
            player.setYRot(0.0f);
            player.yRotO = 0.0f;
            player.setXRot(c.pitch);
            player.xRotO = c.pitch;
        }
        if (mc.getCameraEntity() instanceof ArmorStand stand) {
            stand.setYRot(90.0f);
            stand.yRotO = 90.0f;
            stand.setYHeadRot(90.0f);
            stand.yHeadRotO = 90.0f;
            stand.setXRot(-10.0f);
            stand.xRotO = -10.0f;
            // (con la cámara en otra entidad Minecraft no manda al servidor la posición ni la mirada del jugador)
            mc.getConnection().send(new ServerboundMovePlayerPacket.PosRot(player.getX(), player.getY(), player.getZ(), player.getYRot(),
                    player.getXRot(), player.onGround()));
        }
        if (s >= PRESS && s < release) {
            mc.options.keyAttack.setDown(true);
            sawCharge |= SpinController.isCharging();
        }
        // El del antiaéreo aparece arriba justo antes de soltar, para que los tajos lo cojan cayendo
        if (s == release - 2 && c.huskUp > 0.0) {
            onServer(server, id, p -> spawn(p.serverLevel(), c));
        }
        if (s == release) {
            mc.options.keyAttack.setDown(false);
            // (más lento, para que cada captura sea de su tick)
            server.execute(() -> server.tickRateManager().setTickRate(10.0f));
        }
        int k = s - release;
        if (k >= 0 && k <= 45) {
            sawFlurry |= SpinAnimator.flurryElapsed(player) >= 0;
            playerTop = Math.max(playerTop, player.getY() - groundY);
            int now = k;
            server.execute(() -> watch(server.overworld(), now));
            if (c.shots && k >= 1 && k <= 28) {
                shot(mc, c.name + String.format(Locale.ROOT, "-%02d", k));
            }
            if (!c.shots && k % 4 == 3 && k <= 23) {
                shot(mc, c.name + String.format(Locale.ROOT, "-%02d", k));
            }
        }
        if (k == 30) {
            server.execute(() -> server.tickRateManager().setTickRate(60.0f));
        }
        if (k == 50) {
            ComfysCombat.LOGGER.info(String.format(Locale.ROOT,
                    "[DevUpFlurryTest] %s: cargó=%s ráfaga=%s salto del jugador=%.2f | husk: altura máxima=%.2f golpes (tick:daño)=%s", c.name,
                    sawCharge, sawFlurry, playerTop, huskTop, hits.isEmpty() ? " ninguno" : hits));
            index++;
            s = -1;
        }
    }

    // Cada tick, en el servidor: lo más alto que ha estado el husk y cuándo ha perdido vida
    private static void watch(ServerLevel level, int k) {
        if (level.getEntity(huskId) instanceof LivingEntity husk) {
            huskTop = Math.max(huskTop, husk.getY() - groundY);
            if (husk.getHealth() < lastHealth - 0.01f) {
                hits += String.format(Locale.ROOT, " %d:%.1f", k, lastHealth - husk.getHealth());
            }
            lastHealth = husk.getHealth();
        }
    }

    private static void spawn(ServerLevel level, Case c) {
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(0.5, groundY + c.huskUp, 0.5 + c.huskForward, 180.0f, 0.0f);
        husk.setYHeadRot(180.0f);
        husk.setYBodyRot(180.0f);
        husk.setSilent(true);
        husk.setPersistenceRequired();
        // (con IA, porque sin ella no tiene física; lentitud enorme para que no se mueva)
        husk.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 120, 10, false, false));
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
        husk.setHealth(500.0f);
        level.addFreshEntity(husk);
        huskId = husk.getId();
        lastHealth = 500.0f;
    }

    private static void clear(ServerLevel level) {
        List<Husk> old = new ArrayList<>();
        level.getAllEntities().forEach(e -> {
            if (e instanceof Husk husk) {
                old.add(husk);
            }
        });
        old.forEach(Husk::discard);
        huskId = -1;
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(77L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-rafaga-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
