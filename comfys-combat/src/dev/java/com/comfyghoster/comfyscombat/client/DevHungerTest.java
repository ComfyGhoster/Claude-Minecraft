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

// Herramienta de desarrollo: SOLO funciona con runClient y si existe run/comfyscombat-hambre.txt (con Comfy's Movements, Animations y First
// Person en run/mods). Prueba LUCHAR Y CORRER CON HAMBRE: daño lleno y hambriento, la mano en la tripa en cada ataque, la velocidad al
// correr, el tajazo a la carrera y el tropiezo. Capturas en run/screenshots/comfyscombat-hambre-*.png y resultados en el registro
public final class DevHungerTest {
    private static final String WORLD = "comfyscombat-hambre";
    private static final int PRESS = 10;

    // kind: G = giro quieto, P = tres pulsaciones, C = correr, T = tajazo a la carrera, X = tropezar. camera: 0 = 1ª persona, 1 = detrás, 2 = de
    // frente, 3 = de perfil
    private record Case(String name, char kind, Item item, int food, int camera) {
    }

    // (marcador comfyscombat-hambre-ver.txt: solo los ataques, de frente y sin enemigo que tape)
    private static final boolean LOOK = new File(Minecraft.getInstance().gameDirectory, "comfyscombat-hambre-ver.txt").exists();
    private static final List<Case> ALL = List.of(
            new Case("giro-lleno", 'G', Items.IRON_SWORD, 20, 2), new Case("giro-hambre", 'G', Items.IRON_SWORD, 4, 2),
            new Case("giro-hambre-1p", 'G', Items.IRON_SWORD, 4, 0),
            new Case("punos-lleno", 'P', Items.AIR, 20, 2), new Case("punos-hambre", 'P', Items.AIR, 4, 2),
            new Case("punos-hambre-1p", 'P', Items.AIR, 4, 0),
            new Case("espada-lleno", 'P', Items.IRON_SWORD, 20, 2), new Case("espada-hambre", 'P', Items.IRON_SWORD, 4, 2),
            new Case("espada-hambre-1p", 'P', Items.IRON_SWORD, 4, 0),
            new Case("hacha-hambre", 'P', Items.IRON_AXE, 4, 2),
            new Case("corre-lleno", 'C', Items.AIR, 20, 2), new Case("corre-hambre", 'C', Items.AIR, 4, 2),
            new Case("corre-hambre-detras", 'C', Items.AIR, 4, 1),
            new Case("tajazo-hambre", 'T', Items.IRON_SWORD, 4, 2),
            new Case("tropiezo", 'X', Items.AIR, 4, 3), new Case("tropiezo-1p", 'X', Items.AIR, 4, 0));

    // (con algo escrito en ese marcador: los mismos golpes SIN hambre)
    private static final boolean FED = new File(Minecraft.getInstance().gameDirectory, "comfyscombat-hambre-ver.txt").length() > 2;
    private static final List<Case> CASES = FED ? List.of(new Case("espada-lleno", 'P', Items.IRON_SWORD, 20, 2),
            new Case("hacha-lleno", 'P', Items.IRON_AXE, 20, 2), new Case("espada-lleno-1p", 'P', Items.IRON_SWORD, 20, 0)) : LOOK ? ALL.stream().filter(c -> "GPT".indexOf(c.kind) >= 0 && c.food < 20 && (c.camera == 2 || c.name.equals("espada-hambre-1p"))).toList() : ALL;

    private static int release;
    private static int stunned;

    private static int ticks = -1;
    private static int index;
    private static int s;
    private static int groundY;
    private static String seen = "";
    private static double speed;
    // (los escribe el hilo del servidor)
    private static volatile int frontId = -1;
    private static volatile String hits = "";

    private DevHungerTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-hambre.txt").exists()) {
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
            // (con la pantalla limpia no se dibujan las manos en primera persona)
            mc.options.hideGui = !FED;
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
            ComfysCombat.LOGGER.info("[DevHungerTest] fin");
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
        if (s == 0) {
            seen = "";
            speed = 0.0;
            hits = "";
            stunned = 0;
            release = c.kind == 'G' || c.kind == 'T' ? PRESS + 18 + (int) Config.spinChargeTicks() : c.kind == 'C' ? 50 : c.kind == 'X' ? 9999 : 25;
            tripChance(c.kind == 'X' ? 1.0 : 0.0);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.item));
            onServer(server, id, p -> {
                clear(p.serverLevel());
                p.getFoodData().setFoodLevel(c.food);
                p.getFoodData().setSaturation(0.0f);
                p.setHealth(p.getMaxHealth());
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.item));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 0.0f);
            });
        }
        if (c.kind == 'X' && release == 9999 && MovementsCompat.isStunned()) {
            release = s;
            ComfysCombat.LOGGER.info("[DevHungerTest] tropieza en el tick {}", s);
        }
        int k = s - release;
        if (c.camera == 3 && k == 0) {
            net.minecraft.world.entity.decoration.ArmorStand stand = new net.minecraft.world.entity.decoration.ArmorStand(mc.level, player.getX() + 4.0, player.getY() - 0.8, player.getZ() + 1.2);
            stand.setYRot(90.0f);
            stand.yRotO = 90.0f;
            stand.setYHeadRot(90.0f);
            stand.yHeadRotO = 90.0f;
            mc.setCameraEntity(stand);
        }
        if (k == 40) {
            mc.setCameraEntity(player);
        }
        if (s >= 3) {
            mc.options.setCameraType(c.camera == 0 || c.camera == 3 && k >= 0 ? CameraType.FIRST_PERSON : c.camera == 1 || c.camera == 3 ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
            player.setYRot(0.0f);
            player.setXRot(c.camera == 0 ? 12.0f : 0.0f);
        }
        boolean runs = c.kind == 'C' || c.kind == 'X' || c.kind == 'T' && s >= PRESS + 12;
        boolean moving = runs && s >= 8 && k <= (c.kind == 'C' ? 26 : 12);
        mc.options.keyUp.setDown(moving);
        mc.options.keySprint.setDown(moving);
        mc.options.keyAttack.setDown((c.kind == 'G' || c.kind == 'T') && s >= PRESS && k < 0);
        if (c.kind == 'P' && (k == 0 || k == 8 || k == 16)) {
            net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
        }
        if (k == -1) {
            speed = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
            shot(mc, c.name + "-00");
        }
        if (k == -3 && !LOOK && (c.kind == 'G' || c.kind == 'P' || c.kind == 'T')) {
            double z = player.getZ() + (c.kind == 'T' ? 4.2 : 1.9);
            double x = player.getX();
            onServer(server, id, p -> frontId = spawn(p.serverLevel(), x, z));
        }
        if (k == 0) {
            server.execute(() -> server.tickRateManager().setTickRate(12.0f));
        }
        if (k >= 0 && k <= 32) {
            com.comfyghoster.comfyscombat.SpinAction action = SpinAnimator.currentAction(player);
            String now = action != null ? action.name() : FistAnimator.currentStrike(player);
            if (now != null && !seen.endsWith(now)) {
                seen += " " + now;
            }
            stunned += MovementsCompat.isStunned() ? 1 : 0;
            server.execute(() -> watch(server.overworld(), k));
            if (k >= 2 && k % 2 == 0) {
                shot(mc, c.name + String.format(Locale.ROOT, "-%02d", k));
            }
        }
        if (k == 33) {
            server.execute(() -> server.tickRateManager().setTickRate(60.0f));
        }
        if (k == 45) {
            ComfysCombat.LOGGER.info(String.format(Locale.ROOT, "[DevHungerTest] %s comida=%d hizo=%s velocidad=%.3f aturdido=%d vida=%.1f golpes=%s", c.name,
                    player.getFoodData().getFoodLevel(), seen, speed, stunned, player.getHealth(), hits.isEmpty() ? " ninguno" : hits));
            if (index == CASES.size() - 1) {
                tripChance(0.01);
            }
            index++;
            s = -1;
        }
    }

    // La probabilidad de tropezar de Movements (0 en las pruebas de ataques, para que no estorbe; 1 en la de tropezar)
    private static void tripChance(double chance) {
        try {
            ((net.neoforged.neoforge.common.ModConfigSpec.DoubleValue) Class.forName("com.comfyghoster.comfysmovements.Config").getField("HUNGRY_TRIP_CHANCE").get(null)).set(chance);
        } catch (ReflectiveOperationException e) {
            ComfysCombat.LOGGER.warn("[DevHungerTest] sin Movements: {}", e.toString());
        }
    }

    // Cada tick, en el servidor: a cuál de los dos ha golpeado
    private static void watch(ServerLevel level, int k) {
        for (int id : new int[] { frontId }) {
            if (level.getEntity(id) instanceof LivingEntity husk && husk.getHealth() < 499.9f) {
                hits += String.format(Locale.ROOT, " %s@%d:%.1f", "golpe", k, 500.0f - husk.getHealth());
                husk.setHealth(500.0f);
            }
        }
    }

    private static int spawn(ServerLevel level, double x, double z) {
        Husk husk = EntityType.HUSK.create(level);
        husk.moveTo(x, groundY, z, 180.0f, 0.0f);
        husk.setSilent(true);
        husk.setNoAi(true);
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-hambre-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
