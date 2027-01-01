package com.comfyghoster.comfysmovements.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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

// PRUEBA (solo con runClient y run/comfysmovements-aire.txt, con los nombres de las escenas separados por espacios; vacío = todas): EL CULAZO, LA BOLA
// del esquive y ESQUIVAR O SALTAR CON EL ARCO TENSADO, con las teclas de verdad y en supervivencia. Cada escena anota alturas, distancias, daños y
// ticks tensados. Las que empiezan por "ojos-" son en primera persona
public final class DevAirMovesTest {
    private static final String WORLD = "comfysmovements-aire";
    private static final String ALL = "culazo-alto culazo-salto culazo-nunca culazo-mantener bola-delante bola-lado bola-atras arco-esquiva arco-esquiva-lado arco-dash arco-salto "
            + "sin-arco-salto arco-salto-corriendo ballesta-esquiva ojos-arco ojos-arco-esquiva ojos-culazo ojos-bola ojos-ballesta-esquiva";
    private static final int END = 60;
    private static final int GO = 25;
    private static final List<String> SCENES = new ArrayList<>();
    private static int ticks = -1;
    private static int scene;
    private static int t;
    private static Vec3 from;
    private static double top;
    private static float health;
    private static int lastUse;
    private static boolean lostDraw;
    private static String moves = "";

    private DevAirMovesTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File file = new File(mc.gameDirectory, "comfysmovements-aire.txt");
            if (mc.screen instanceof TitleScreen && file.exists()) {
                ticks = 0;
                try {
                    String text = Files.readString(file.toPath()).trim();
                    SCENES.addAll(List.of((text.isEmpty() ? ALL : text).split("\\s+")));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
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
        if (scene >= SCENES.size()) {
            mc.stop();
            return;
        }
        run(mc, player, SCENES.get(scene));
        if (++t > END) {
            t = 0;
            scene++;
        }
    }

    private static void run(Minecraft mc, LocalPlayer player, String full) {
        // "lado-": el cuerpo girado de perfil respecto a la cámara
        boolean profile = full.startsWith("lado-");
        boolean eyes = full.startsWith("ojos-");
        String name = eyes || profile ? full.substring(5) : full;
        if (profile) {
            player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = player.getYRot() - 90.0f;
        }
        boolean bow = name.startsWith("arco");
        boolean draws = bow || name.startsWith("ballesta");
        boolean high = name.startsWith("culazo-alto") || eyes && name.equals("culazo");
        int a = t - GO;
        if (t == 0) {
            release(mc);
            moves = "";
            lostDraw = false;
            mc.options.hideGui = !eyes;
            mc.options.setCameraType(eyes ? CameraType.FIRST_PERSON : bow ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
            player.setYRot(0.0f);
            player.setXRot(name.equals("arco-arriba") ? -50.0f : name.equals("arco-abajo") ? 50.0f : eyes ? 0.0f : 12.0f);
            onServer(mc, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40.0)).forEach(Mob::discard);
                p.setHealth(20.0f);
                p.getFoodData().setFoodLevel(20);
                p.getInventory().clearContent();
                p.getInventory().setItem(p.getInventory().selected, draws ? new ItemStack(bow ? Items.BOW : Items.CROSSBOW) : ItemStack.EMPTY);
                p.getInventory().setItem(20, new ItemStack(Items.ARROW, 64));
                p.teleportTo(scene * 30.0 + 0.5, -60.0, 0.5);
            });
        }
        if (t == 12 && name.startsWith("culazo")) {
            onServer(mc, p -> {
                double[][] at = { { 1.2, 0.0 }, { -2.0, 0.0 }, { 0.0, 2.8 }, { 0.0, -5.0 } };
                for (double[] c : at) {
                    Mob z = EntityType.ZOMBIE.create(p.serverLevel());
                    z.moveTo(p.getX() + c[0], p.getY(), p.getZ() + c[1], 0.0f, 0.0f);
                    z.goalSelector.removeAllGoals(g -> true);
                    z.targetSelector.removeAllGoals(g -> true);
                    z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    p.serverLevel().addFreshEntity(z);
                }
            });
        }
        if (high && t == GO - 4) {
            onServer(mc, p -> p.teleportTo(p.getX(), p.getY() + (name.endsWith("20") ? 20.0 : 9.0), p.getZ()));
        }
        if (draws) {
            mc.options.keyUse.setDown(t >= 4);
            int use = player.getTicksUsingItem();
            if (t > 8 && use < lastUse) {
                lostDraw = true;
            }
            lastUse = use;
        }
        if (a < 0) {
            return;
        }
        if (a == 0) {
            from = player.position();
            top = from.y;
            health = player.getHealth();
        }
        top = Math.max(top, player.getY());
        switch (name) {
            case "culazo-alto", "culazo-alto20", "culazo" -> mc.options.keyShift.setDown(a >= 2 && a < 6);
            case "culazo-salto" -> {
                mc.options.keyJump.setDown(a < 2);
                mc.options.keyShift.setDown(a >= 5 && a < 9);
            }
            case "culazo-nunca" -> {
                mc.options.keyJump.setDown(a < 2);
                mc.options.keyShift.setDown(a >= 12 && a < 16);
            }
            case "culazo-mantener" -> {
                mc.options.keyShift.setDown(a < 20);
                mc.options.keyJump.setDown(a >= 3 && a < 5);
            }
            case "bola-delante", "bola", "arco-bola" -> dodge(mc, mc.options.keyUp, a, true);
            case "bola-lado" -> dodge(mc, mc.options.keyLeft, a, true);
            case "bola-atras" -> dodge(mc, mc.options.keyDown, a, true);
            case "arco-esquiva", "ballesta-esquiva" -> dodge(mc, mc.options.keyUp, a, false);
            case "arco-esquiva-lado" -> dodge(mc, mc.options.keyLeft, a, false);
            case "arco-dash" -> {
                mc.options.keyRight.setDown(a < 12);
                if (a == 2) {
                    click(MovementController.DASH_KEY);
                }
            }
            case "arco-salto", "sin-arco-salto" -> mc.options.keyJump.setDown(a < 2);
            case "arco-salto-corriendo" -> {
                mc.options.keyUp.setDown(a < 30);
                mc.options.keySprint.setDown(a < 30);
                mc.options.keyJump.setDown(a >= 10 && a < 12);
            }
            default -> {
            }
        }
        var move = MoveAnimator.current(player);
        if (move != null && !moves.endsWith(move.name())) {
            moves += " " + a + ":" + move.name();
        }
        boolean shoot = a >= 2 && a <= 30 && (a <= 20 || a % 2 == 0);
        if (name.equals("arco") || name.equals("arco-arriba") || name.equals("arco-abajo")) {
            shoot = a % 10 == 0;
        }
        if (shoot) {
            shot(mc, String.format("%02d-%s-%02d", scene, full, a));
        }
        if (a == 34) {
            Vec3 now = player.position();
            StringBuilder mobs = new StringBuilder();
            for (LivingEntity e : mc.level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(12.0))) {
                mobs.append(String.format(" %.1f vida a %.1f bloques;", e.getHealth(), e.distanceTo(player)));
            }
            ComfysMovements.LOGGER.info("[DevAirMovesTest] {}: sube {} bloques, avanza {}, vida {} -> {}, tensado {} ticks (perdido: {}), movimientos:{} zombis:{}", full,
                    String.format("%.2f", top - from.y), String.format("%.2f", Math.hypot(now.x - from.x, now.z - from.z)), health, player.getHealth(),
                    player.getTicksUsingItem(), lostDraw, moves, mobs);
        }
    }

    private static void dodge(Minecraft mc, KeyMapping key, int a, boolean ball) {
        key.setDown(a < 12);
        if (a == 2) {
            click(MovementController.DODGE_KEY);
        }
        mc.options.keyJump.setDown(ball && a >= 6 && a < 8);
    }

    private static void release(Minecraft mc) {
        for (KeyMapping key : new KeyMapping[] { mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump,
                mc.options.keyShift, mc.options.keySprint, mc.options.keyUse }) {
            key.setDown(false);
        }
    }

    // Un "clic" en una tecla que se lee contando pulsaciones
    private static void click(KeyMapping key) {
        try {
            var clicks = KeyMapping.class.getDeclaredField("clickCount");
            clicks.setAccessible(true);
            clicks.setInt(key, clicks.getInt(key) + 1);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void onServer(Minecraft mc, Consumer<ServerPlayer> action) {
        MinecraftServer server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> action.accept(server.getPlayerList().getPlayer(id)));
    }

    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.EASY, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "aire-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
