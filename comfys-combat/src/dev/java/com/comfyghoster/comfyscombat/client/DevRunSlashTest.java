package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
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

// Herramienta de desarrollo: SOLO funciona con runClient y si existe run/comfyscombat-tajazo.txt. Prueba el TAJAZO A LA CARRERA con los botones de
// verdad (adelante, correr y atacar), con un husk delante y otro detrás, y que andando, mirando arriba o con hacha sale lo de siempre.
// Capturas en run/screenshots/comfyscombat-tajazo-*.png y resultados en el registro ("[DevRunSlashTest]")
public final class DevRunSlashTest {
    private static final String WORLD = "comfyscombat-tajazo";
    private static final int PRESS = 10;

    // move: 0 = quieto, 1 = andando, 2 = corriendo con la tecla, 3 = corriendo con doble pulsación. camera: 0 = 1ª persona, 1 = detrás, 2 = de frente
    private record Case(String name, Item item, boolean great, float pitch, int move, int camera, String expected) {
    }

    // (camera 3 = de perfil, y estos sin enemigos para que no tapen nada; el último sí, para ver que no se mete dentro de él)
    private static final List<Case> LOOKS = List.of(
            new Case("ver-corre-perfil", Items.IRON_SWORD, false, 0.0f, 2, 3, "RUN_SLASH"),
            new Case("ver-grande-perfil", Items.IRON_SWORD, true, 0.0f, 2, 3, "RUN_GREAT_SLASH"),
            new Case("ver-grande-detras", Items.IRON_SWORD, true, 0.0f, 2, 1, "RUN_GREAT_SLASH"),
            new Case("ver-grande-frente", Items.IRON_SWORD, true, 0.0f, 2, 2, "RUN_GREAT_SLASH"),
            new Case("ver-corre-1p", Items.IRON_SWORD, false, 0.0f, 2, 0, "RUN_SLASH"),
            new Case("choque-1p", Items.IRON_SWORD, true, 0.0f, 2, 0, "RUN_GREAT_SLASH"));

    private static final List<Case> RULES = List.of(
            new Case("corre-detras", Items.IRON_SWORD, false, 0.0f, 2, 1, "RUN_SLASH"),
            new Case("corre-frente", Items.IRON_SWORD, false, 0.0f, 2, 2, "RUN_SLASH"),
            new Case("grande-detras", Items.IRON_SWORD, true, 0.0f, 2, 1, "RUN_GREAT_SLASH"),
            new Case("grande-frente", Items.IRON_SWORD, true, 0.0f, 2, 2, "RUN_GREAT_SLASH"),
            new Case("corre-1p", Items.IRON_SWORD, false, 0.0f, 2, 0, "RUN_SLASH"),
            new Case("grande-1p", Items.IRON_SWORD, true, 0.0f, 2, 0, "RUN_GREAT_SLASH"),
            new Case("doble-pulsacion", Items.IRON_SWORD, false, 0.0f, 3, 1, "RUN_SLASH"),
            new Case("anda", Items.IRON_SWORD, false, 0.0f, 1, 1, "SPIN"),
            new Case("anda-grande", Items.IRON_SWORD, true, 0.0f, 1, 1, "GREAT_SPIN"),
            new Case("corre-arriba", Items.IRON_SWORD, false, -65.0f, 2, 1, "UP_FLURRY"),
            new Case("corre-hacha", Items.IRON_AXE, false, 0.0f, 2, 1, "AXE_CLEAVE"));

    // (marcador comfyscombat-tajazo-ver.txt: solo las de mirar)
    private static final List<Case> CASES = new File(Minecraft.getInstance().gameDirectory, "comfyscombat-tajazo-ver.txt").exists() ? LOOKS : RULES;

    private static int ticks = -1;
    private static int index;
    private static int s;
    private static int groundY;
    private static String seen = "";
    private static double speed;
    private static double near;
    // (los escribe el hilo del servidor)
    private static volatile int frontId = -1;
    private static volatile int backId = -1;
    private static volatile String hits = "";

    private DevRunSlashTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-tajazo.txt").exists()) {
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
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                groundY = p.getBlockY();
                // (la carga, a doble velocidad: cuenta en ticks, así que es igual y la prueba tarda menos)
                server.tickRateManager().setTickRate(60.0f);
            });
        }
        if (t < 40) {
            return;
        }
        if (index >= CASES.size()) {
            ComfysCombat.LOGGER.info("[DevRunSlashTest] fin");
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
            speed = 0.0;
            hits = "";
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.item));
            onServer(server, id, p -> {
                clear(p.serverLevel());
                // (en supervivencia y con el mundo guardado, el hambre se acumula entre pasadas y con 6 o menos no se puede correr)
                if (!new File(mc.gameDirectory, "comfyscombat-tajazo-hambre.txt").exists()) {
                    p.getFoodData().setFoodLevel(20);
                    p.getFoodData().setSaturation(5.0f);
                }
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.item));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, c.pitch);
            });
        }
        int k0 = s - release;
        if (c.camera == 3 && k0 == 0) {
            net.minecraft.world.entity.decoration.ArmorStand stand = new net.minecraft.world.entity.decoration.ArmorStand(mc.level, player.getX() + 5.5, player.getY() - 0.2, player.getZ() + 2.0);
            stand.setYRot(90.0f);
            stand.yRotO = 90.0f;
            stand.setYHeadRot(90.0f);
            stand.yHeadRotO = 90.0f;
            mc.setCameraEntity(stand);
        }
        if (k0 == 24) {
            mc.setCameraEntity(player);
        }
        if (s >= 3) {
            mc.options.setCameraType(c.camera == 0 || c.camera == 3 && k0 >= 0 ? CameraType.FIRST_PERSON : c.camera == 1 ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
            player.setYRot(0.0f);
            player.setXRot(c.pitch);
        }
        int k = s - release;
        // Se mueve desde que ya está cargando (así no salta antes la embestida de correr rápido)
        int from = PRESS + 12;
        boolean moving = c.move > 0 && s >= from && k <= 12 && (c.move != 3 || s != from + 2);
        mc.options.keyUp.setDown(moving);
        mc.options.keySprint.setDown(moving && c.move == 2);
        mc.options.keyAttack.setDown(s >= PRESS && k < 0);
        if (k == -1) {
            speed = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
            shot(mc, c.name + "-carga");
        }
        if (k == -2 && !c.name.startsWith("ver-")) {
            double z = player.getZ();
            double x = player.getX();
            onServer(server, id, p -> {
                frontId = spawn(p.serverLevel(), x, z + 3.6);
                backId = spawn(p.serverLevel(), x, z - 1.2);
            });
        }
        if (k == 0) {
            server.execute(() -> server.tickRateManager().setTickRate(10.0f));
        }
        if (k >= 0 && k <= 20) {
            com.comfyghoster.comfyscombat.SpinAction action = SpinAnimator.currentAction(player);
            if (action != null && !action.isChargeStart()) {
                seen = action.name();
            }
            server.execute(() -> watch(server.overworld(), k));
            if (k >= 1 && k <= 16) {
                shot(mc, c.name + String.format(Locale.ROOT, "-%02d", k));
            }
        }
        if (k == 8) {
            near = mc.level.getEntity(frontId) != null ? mc.level.getEntity(frontId).distanceTo(player) : -1.0;
        }
        if (k == 21) {
            server.execute(() -> server.tickRateManager().setTickRate(60.0f));
        }
        if (k == 30) {
            ComfysCombat.LOGGER.info(String.format(Locale.ROOT, "[DevRunSlashTest] comida=%d %s %s: salió=%s (esperado %s) velocidad cargando=%.3f distancia al de delante=%.2f golpes=%s",
                    player.getFoodData().getFoodLevel(), seen.equals(c.expected) ? "BIEN" : "MAL", c.name, seen, c.expected, speed, near, hits.isEmpty() ? " ninguno" : hits));
            index++;
            s = -1;
        }
    }

    // Cada tick, en el servidor: a cuál de los dos ha golpeado
    private static void watch(ServerLevel level, int k) {
        for (int id : new int[] { frontId, backId }) {
            if (level.getEntity(id) instanceof LivingEntity husk && husk.getHealth() < 499.9f) {
                hits += String.format(Locale.ROOT, " %s@%d:%.1f", id == frontId ? "delante" : "detrás", k, 500.0f - husk.getHealth());
                husk.setHealth(500.0f);
            }
        }
    }

    private static int spawn(ServerLevel level, double x, double z) {
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(x, groundY, z, 180.0f, 0.0f);
        husk.setSilent(true);
        husk.setPersistenceRequired();
        husk.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 120, 10, false, false));
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
        husk.setHealth(500.0f);
        level.addFreshEntity(husk);
        return husk.getId();
    }

    private static void clear(ServerLevel level) {
        List<Husk> old = new ArrayList<>();
        level.getAllEntities().forEach(e -> {
            if (e instanceof Husk husk) {
                old.add(husk);
            }
        });
        old.forEach(Husk::discard);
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-tajazo-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
