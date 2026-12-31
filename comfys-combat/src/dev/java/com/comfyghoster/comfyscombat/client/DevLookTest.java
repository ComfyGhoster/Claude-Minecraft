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

// Herramienta de desarrollo: SOLO con runClient y run/comfyscombat-mirada.txt. Con clics de verdad (el mismo camino que el ratón) ante un husk
// DE PIE: mirando arriba y abajo tiene que salir el combo entero de esa dirección, con cada arma y a puño, y cambiar al cambiar la mirada
public final class DevLookTest {
    private static final String WORLD = "comfyscombat-mirada";
    private static final net.minecraft.world.item.Item[] HANDS = { Items.IRON_SWORD, Items.AIR, Items.IRON_AXE, Items.IRON_PICKAXE, Items.MACE };
    private static int ticks = -1;
    private static int round;
    private static int s;
    private static String done = "";
    private static volatile float before;
    private static volatile float after;
    private static net.minecraft.world.entity.LivingEntity husk;

    private DevLookTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfyscombat-mirada.txt").exists()) {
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
        int k = s++;
        int looks = HANDS.length * 2;
        // Las rondas: cada arma arriba y abajo; luego cambiar la mirada a mitad (frente, abajo, arriba) y, sin enemigos, picar o no
        boolean change = round == looks;
        boolean alone = round > looks;
        net.minecraft.world.item.Item item = change ? Items.IRON_SWORD : alone ? (round == looks + 1 ? Items.IRON_SWORD : Items.AIR) : HANDS[round / 2];
        boolean up = !change && !alone && round % 2 == 0;
        if (k == 0) {
            done = "";
            mc.options.setCameraType(DevAirComboTest.first() ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
                p.serverLevel().setDayTime(6000L);
                p.setGameMode(GameType.SURVIVAL);
                p.getFoodData().setFoodLevel(20);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
                if (!alone) {
                    Zombie z = EntityType.HUSK.create(p.serverLevel());
                    z.moveTo(0.5, p.getY(), 2.3, 180.0f, 0.0f);
                    z.setNoAi(true);
                    z.setPersistenceRequired();
                    z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
                    z.setHealth(1000.0f);
                    p.serverLevel().addFreshEntity(z);
                    husk = z;
                    before = 1000.0f;
                }
            });
        }
        float pitch = change ? (k < 24 ? 0.0f : k < 40 ? 45.0f : -40.0f) : up ? -40.0f : 45.0f;
        player.setYRot(0.0f);
        player.setXRot(pitch);
        if (k >= 20 && k < 85) {
            // Un clic cada 4 ticks, hasta acabar el primer combo
            if (k % 4 == 0 && (alone || change ? k < 60 : !finished())) {
                mc.gameRenderer.pick(1.0f);
                boolean punch = FistInput.isPunch(mc, player);
                if (alone) {
                    done += punch ? " ataca" : " pica";
                } else if (punch) {
                    FistController.onClick(player);
                }
            }
            note();
            if (round < 4 && (k == 24 || k == 28 || k == 36 || k == 40 || k == 48 || k == 52)) {
                shot(mc, (DevAirComboTest.first() ? "1p-" : "") + (up ? "arriba-" : "abajo-") + (round / 2 == 0 ? "espada-" : "puno-") + (k - 20));
            }
        }
        if (k == 85 && !alone) {
            onServer(server, id, p -> after = husk.getHealth());
        }
        if (k == 90) {
            String name = change ? "cambio frente>abajo>arriba" : (alone ? "sin enemigos, abajo, " : up ? "arriba " : "abajo ") + item;
            boolean ok = change ? done.contains("_GROUND:") && done.contains("_SKY:") : alone ? done.contains(item == Items.AIR ? "pica" : "ataca")
                    : done.contains(up ? item == Items.MACE ? "MACE_UP:" : "_SKY:" : "_GROUND:") && finished() && after < before;
            ComfysCombat.LOGGER.info("[DevLookTest] {} {}:{} | daño {}", ok ? "BIEN" : "MAL", name, done, alone ? "-" : before - after);
            s = 0;
            if (++round > looks + 2) {
                ComfysCombat.LOGGER.info("[DevLookTest] fin");
                mc.stop();
            }
        }
    }

    private static com.comfyghoster.comfyscombat.Combo current() {
        return FistController.state == FistController.State.STRIKING ? com.comfyghoster.comfyscombat.Combo.byId(FistController.combo) : null;
    }

    private static boolean last;

    private static boolean finished() {
        return last;
    }

    private static String noted = "";

    private static void note() {
        com.comfyghoster.comfyscombat.Combo combo = current();
        if (s == 21) {
            last = false;
            noted = "";
        }
        String now = combo == null ? "" : combo + ":" + combo.strike(FistController.step);
        if (!now.isEmpty() && !now.equals(noted)) {
            done += " " + now;
            last |= combo.isLast(FistController.step);
        }
        noted = now;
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-mirada-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevLookTest] {}", message.getString()));
    }
}
