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

// Herramienta de desarrollo: SOLO funciona con runClient y si existe run/comfyscombat-giropose.txt. El giro y el gran giro de la espada
// manteniendo de verdad el botón de atacar: en el suelo, en un salto normal, desde más alto (acaba en el aire), saltando a la carrera y
// en primera persona. Capturas en run/screenshots/comfyscombat-giropose-*.png; en el registro, por qué animaciones pasó y los golpes
public final class DevSpinPoseTest {
    private static final String WORLD = "comfyscombat-giropose";
    private static final int PRESS = 10;

    // Vista: 0 = de frente, 1 = de lado, 2 = primera persona. jump: impulso hacia arriba (0 = en el suelo). husk: uno detrás, para los golpes
    private record Case(String name, boolean great, int view, double jump, boolean run, boolean husk) {
    }

    // (si el archivo marcador nombra casos, solo esos)
    private static List<Case> chosen() {
        try {
            String only = java.nio.file.Files.readString(new File(Minecraft.getInstance().gameDirectory, "comfyscombat-giropose.txt").toPath());
            return only.isBlank() ? ALL : ALL.stream().filter(c -> List.of(only.trim().split("\\s+")).contains(c.name)).toList();
        } catch (java.io.IOException e) {
            return ALL;
        }
    }

    private static List<Case> CASES = List.of();
    private static final List<Case> ALL = List.of(
            new Case("suelo-frente", false, 0, 0.0, false, false), new Case("suelo-lado", false, 1, 0.0, false, false),
            new Case("gran-frente", true, 0, 0.0, false, false), new Case("gran-lado", true, 1, 0.0, false, false),
            new Case("salto-frente", false, 0, 0.42, false, false), new Case("alto-frente", false, 0, 0.8, false, false),
            new Case("alto-lado", false, 1, 0.8, false, false), new Case("granalto-frente", true, 0, 1.0, false, false),
            new Case("golpe-suelo", false, 0, 0.0, false, true), new Case("golpe-salto", true, 0, 0.42, false, true),
            new Case("suelo-1p", false, 2, 0.0, false, false), new Case("alto-1p", false, 2, 0.8, false, false),
            new Case("carrera-salto", false, 1, 0.42, true, false));

    private static int ticks = -1;
    private static int index;
    private static int s;
    private static int groundY;
    private static int standId = -1;
    private static int huskId = -1;
    // (los escribe el hilo del servidor)
    private static volatile double huskTop;
    private static volatile String hits = "";
    private static volatile float lastHealth;

    private DevSpinPoseTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-giropose.txt").exists()) {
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
            CASES = chosen();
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
            ComfysCombat.LOGGER.info("[DevSpinPoseTest] fin");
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
            seen = "";
            hits = "";
            huskId = -1;
            Styles.setLocal(Strike.Style.DEFAULT);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            onServer(server, id, p -> {
                clear(p.serverLevel());
                Styles.set(p, Strike.Style.DEFAULT);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 0.0f);
                if (c.husk) {
                    spawn(p.serverLevel());
                }
                if (p.serverLevel().getEntity(standId) instanceof ArmorStand stand) {
                    double up = c.jump > 0.5 ? 1.8 : 0.0;
                    stand.teleportTo(c.view == 0 ? 0.5 : -3.6, groundY + up, c.view == 0 ? 4.6 : 0.5);
                }
            });
        }
        if (s == 5) {
            mc.setCameraEntity(c.view < 2 && mc.level.getEntity(standId) instanceof ArmorStand stand ? stand : player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (s >= 3) {
            player.setYRot(0.0f);
            player.yRotO = 0.0f;
            player.setXRot(c.view == 2 ? 15.0f : 0.0f);
            player.xRotO = player.getXRot();
        }
        if (mc.getCameraEntity() instanceof ArmorStand stand) {
            float yaw = c.view == 0 ? 180.0f : -90.0f;
            stand.setYRot(yaw);
            stand.yRotO = yaw;
            stand.setYHeadRot(yaw);
            stand.yHeadRotO = yaw;
            stand.setXRot(8.0f);
            stand.xRotO = 8.0f;
            mc.getConnection().send(new ServerboundMovePlayerPacket.PosRot(player.getX(), player.getY(), player.getZ(), player.getYRot(),
                    player.getXRot(), player.onGround()));
        }
        if (s >= PRESS && s < release) {
            mc.options.keyAttack.setDown(true);
        }
        if (s == release - 12) {
            server.execute(() -> server.tickRateManager().setTickRate(10.0f));
        }
        if (c.run) {
            mc.options.keyUp.setDown(s >= release - 10 && s < release + 3);
            mc.options.keySprint.setDown(s >= release - 10 && s < release + 3);
        }
        if (c.jump > 0.0 && s == release - 4) {
            player.setDeltaMovement(player.getDeltaMovement().x, c.jump, player.getDeltaMovement().z);
        }
        if (s == release) {
            mc.options.keyAttack.setDown(false);
        }
        int k = s - release;
        if (k >= -2 && k <= 40) {
            Object now = SpinAnimator.currentAction(player);
            String step = String.valueOf(now);
            if (!step.equals(lastSeen)) {
                seen += " " + k + ":" + step + (player.onGround() ? "" : "(aire)");
                lastSeen = step;
            }
            int tick = k;
            server.execute(() -> watch(server.overworld(), tick));
            if (k >= 0 && k <= (c.great ? 28 : 22)) {
                shot(mc, c.name + String.format(Locale.ROOT, "-%02d", k));
            }
        }
        if (k == 30) {
            server.execute(() -> server.tickRateManager().setTickRate(60.0f));
        }
        if (k == 45) {
            ComfysCombat.LOGGER.info("[DevSpinPoseTest] {}: {} | golpes (tick:daño)={}", c.name, seen, hits.isEmpty() ? "ninguno" : hits);
            index++;
            s = -1;
        }
    }

    private static String seen = "";
    private static String lastSeen = "";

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

    private static void spawn(ServerLevel level) {
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(0.5, groundY, -1.3, 180.0f, 0.0f);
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-giropose-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
