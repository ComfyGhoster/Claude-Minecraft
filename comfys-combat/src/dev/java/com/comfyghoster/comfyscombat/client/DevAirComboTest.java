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

// Herramienta de desarrollo: SOLO con runClient y run/comfyscombat-aereo.txt. Con clics de verdad: combo, remate mirando arriba, combo aéreo,
// otra vez arriba, combo aéreo y remate mirando abajo (el enemigo se estrella en estrella)
public final class DevAirComboTest {
    private static final String WORLD = "comfyscombat-aereo";
    private static final net.minecraft.world.item.Item[] HANDS = { Items.AIR, Items.IRON_SWORD, Items.IRON_PICKAXE, Items.MACE };
    private static int ticks = -1;
    private static int round;
    private static int s;
    private static String done = "";
    private static volatile float before;
    private static volatile float after;
    private static volatile net.minecraft.world.entity.LivingEntity husk;

    private DevAirComboTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfyscombat-aereo.txt").exists()) {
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
        net.minecraft.world.item.Item item = HANDS[round];
        int[] stats = com.comfyghoster.comfyscombat.AirCombo.STATS;
        if (k == 0) {
            done = "";
            ends = 0;
            extra = 0;
            noted = "";
            top = 0.0;
            huskTop = 0.0;
            landedAt = -1;
            java.util.Arrays.fill(stats, 0);
            mc.options.setCameraType(first() ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
                p.serverLevel().setDayTime(6000L);
                p.setGameMode(GameType.SURVIVAL);
                p.setHealth(20.0f);
                p.getFoodData().setFoodLevel(20);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
                Zombie z = EntityType.HUSK.create(p.serverLevel());
                z.moveTo(0.5, p.getY(), 2.3, 180.0f, 0.0f);
                z.setPersistenceRequired();
                z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
                z.setHealth(1000.0f);
                p.serverLevel().addFreshEntity(z);
                z.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.comfyghoster.comfyscombat.ModEffects.STUNNED, 30, 0));
                ground = p.getY();
                husk = z;
                before = 1000.0f;
            });
            player.setYRot(0.0f);
        }
        com.comfyghoster.comfyscombat.Combo c = current();
        boolean beforeLast = c != null && c.length() > 1 && c.isLast(FistController.step + 1);
        // Mirada: al frente, y arriba (o abajo la tercera vez) justo antes de cada remate
        player.setXRot(beforeLast ? ends < 2 ? -40.0f : 50.0f : c != null && c.length() == 1 ? player.getXRot() : 0.0f);
        if (k >= 20 && k < 200 && husk != null) {
            if (landedAt < 0 && k % 3 == 0 && ends < 3) {
                FistController.onClick(player);
            }
            String was = noted;
            note();
            c = current();
            if (!noted.equals(was) && c != null && (c.sendsUp(FistController.step) || c.isSpike())) {
                shotAt = k;
            }
            // (solo cuentan los remates que aciertan: de pie, el zombi puede pararlos con su guardia)
            ends = stats[0] + stats[2];
            // En el aire se le obliga a cubrirse, con el escudo y con su guardia: no debe servirle de nada
            onServer(server, id, p -> forceGuard());
            top = Math.max(top, player.getY() - ground);
            huskTop = Math.max(huskTop, husk.getY() - ground);
            if (stats[3] > 0 && landedAt < 0) {
                landedAt = k;
            }
            String hand = (first() ? "1p-" : "") + new String[] { "puno", "espada", "pico", "mazo" }[round];
            if (hand != null) {
                if (landedAt >= 0 && (k == landedAt + 1 || k == landedAt + 5 || k == landedAt + 10 || k == landedAt + 16)) {
                    shot(mc, hand + "-suelo-" + (k - landedAt));
                } else if (landedAt < 0 && k % 4 == 0) {
                    shot(mc, hand + "-" + k);
                }
            }
        }
        if (landedAt >= 0 && k > landedAt + 18 && k < 200) {
            s = 200;
            return;
        }
        if (k == 200 && landedAt < 0 && ends > 0 && extra < 120) {
            // (las armas lentas necesitan más rato)
            extra += 60;
            s = 141;
            return;
        }
        if (k == 200) {
            onServer(server, id, p -> {
                after = husk.getHealth();
                life = p.getHealth();
            });
        }
        if (k == 205) {
            boolean ok = stats[0] >= 2 && stats[2] == 1 && stats[3] == 1 && huskTop > 3.0 && top > 2.0 && life >= 20.0f;
            ComfysCombat.LOGGER.info("[DevAirComboTest] {} {}: {} | arriba={} suspendido={} abajo={} choca={} | altura enemigo {} jugador {} | daño {} | vida {} | ticks cubriéndose en el aire {}",
                    ok ? "BIEN" : "MAL", item, done, stats[0], stats[1], stats[2], stats[3], String.format("%.1f", huskTop), String.format("%.1f", top), before - after, life, forced);
            forced = 0;
            s = 0;
            if (++round >= HANDS.length) {
                ComfysCombat.LOGGER.info("[DevAirComboTest] fin");
                mc.stop();
            }
        }
    }

    // (con run/comfyscombat-1p.txt, las dos pruebas de la mirada se ven en primera persona)
    static boolean first() {
        return new File(Minecraft.getInstance().gameDirectory, "comfyscombat-1p.txt").exists();
    }

    private static int forced;

    private static void forceGuard() {
        if (!com.comfyghoster.comfyscombat.AirCombo.helpless(husk)) {
            return;
        }
        forced++;
        husk.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        if (!husk.isUsingItem()) {
            husk.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
        }
        try {
            Class<?> duel = Class.forName("com.comfyghoster.comfyscombat.duel.Duel");
            for (java.lang.reflect.Method m : duel.getDeclaredMethods()) {
                if (m.getName().equals("state") && m.getParameterCount() == 1) {
                    m.setAccessible(true);
                    Object st = m.invoke(null, husk);
                    java.lang.reflect.Field guard = duel.getDeclaredField("GUARD");
                    guard.setAccessible(true);
                    java.lang.reflect.Field mode = st.getClass().getDeclaredField("mode");
                    mode.setAccessible(true);
                    mode.set(st, guard.get(null));
                }
            }
        } catch (ReflectiveOperationException e) {
            ComfysCombat.LOGGER.info("[DevAirComboTest] sin guardia forzada: {}", e.toString());
        }
    }

    private static int extra;
    private static int ends;
    private static int shotAt;
    private static int landedAt;
    private static double top;
    private static double huskTop;
    private static volatile double ground;
    private static volatile float life;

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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-aereo-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevAirComboTest] {}", message.getString()));
    }
}
