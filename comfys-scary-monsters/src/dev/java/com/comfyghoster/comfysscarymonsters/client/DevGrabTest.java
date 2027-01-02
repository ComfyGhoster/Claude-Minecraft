package com.comfyghoster.comfysscarymonsters.client;

import java.io.File;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.attack.GrabManager;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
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

// PRUEBA (run/comfysscarymonsters-agarre.txt, con Comfy's Combat en run/mods): un zombi se te agarra y te sueltas, con cada arma (de lado) y con cuatro de
// ellas en primera persona. Capturas agarre-<arma>-<momento>.png; en el registro, hacia dónde sale el zombi
public final class DevGrabTest {
    private static final Item[] ITEMS = { Items.IRON_SWORD, Items.IRON_AXE, Items.MACE, Items.TRIDENT, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_HOE, Items.SHIELD,
            Items.BOW, Items.AIR, Items.IRON_SWORD, Items.MACE, Items.TRIDENT, Items.AIR, Items.IRON_AXE };
    private static final int SIDE_VIEWS = 10;
    private static final int EACH = 40;
    private static int ticks = -1;
    private static ArmorStand camera;
    private static volatile Zombie zombie;

    private DevGrabTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfysscarymonsters-agarre.txt").exists()) {
                // (con algo escrito en el archivo: solo las de primera persona)
                ticks = new File(mc.gameDirectory, "comfysscarymonsters-agarre.txt").length() > 0 ? SIDE_VIEWS * EACH : 0;
                openWorld(mc);
            }
            return;
        }
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        int s = ticks - 40;
        if (s < 0) {
            return;
        }
        int run = s / EACH;
        int in = s % EACH;
        if (run >= ITEMS.length) {
            mc.setCameraEntity(player);
            mc.options.hideGui = false;
            mc.stop();
            return;
        }
        boolean side = run < SIDE_VIEWS;
        player.setYRot(0.0f);
        player.setXRot(0.0f);
        player.yBodyRot = player.yHeadRot = 0.0f;
        mc.options.hideGui = side;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (camera == null || camera.level() != mc.level) {
            camera = new ArmorStand(mc.level, 5.2, -60.4, 1.2);
        }
        camera.setPos(5.2, -60.4, 1.2);
        camera.setYRot(90.0f);
        camera.setOldPosAndRot();
        camera.yRotO = 90.0f;
        camera.setYHeadRot(90.0f);
        camera.yHeadRotO = 90.0f;
        mc.setCameraEntity(side ? camera : player);
        String name = (side ? "" : "1p-") + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ITEMS[run]).getPath();
        if (in == 0) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ITEMS[run]));
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                server.tickRateManager().setTickRate(14.0f);
                GrabManager.clear();
                if (zombie != null) {
                    zombie.discard();
                }
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 9999, 4, false, false));
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ITEMS[run]));
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
            });
        } else if (in == 4) {
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                Zombie z = EntityType.HUSK.create(p.serverLevel());
                z.moveTo(0.5, -60.0, 1.5, 180.0f, 0.0f);
                z.setPersistenceRequired();
                p.serverLevel().addFreshEntity(z);
                zombie = z;
                GrabManager.start(p, z);
            });
        } else if (in >= 9 && in <= 12) {
            server.execute(() -> GrabManager.onEscapePresses(server.getPlayerList().getPlayer(player.getUUID()), 3));
        }
        if (in == 9 || in == 16 || in == 19 || in == 21 || in == 23 || in == 25 || in == 27) {
            Screenshot.grab(mc.gameDirectory, "agarre-" + name + "-" + in + ".png", mc.getMainRenderTarget(), message -> {
            });
        }
        if (in == 30) {
            server.execute(() -> ComfysScaryMonsters.LOGGER.info("[DevGrabTest] {}: agarrado={} durabilidad={} zombi en {}", name,
                    GrabManager.isGrabbed(server.getPlayerList().getPlayer(player.getUUID())), player.getMainHandItem().getMaxDamage(), zombie.position().subtract(0.5, -60.0, 0.5)));
        }
    }

    private static void openWorld(Minecraft mc) {
        String world = "comfysscarymonsters-agarre";
        for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
            world = "comfysscarymonsters-agarre-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        LevelSettings settings = new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(5L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
    }
}
