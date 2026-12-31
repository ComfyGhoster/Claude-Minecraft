package com.comfyghoster.comfysscarymonsters.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysscarymonsters-cojera.txt. En un mundo plano, de día (los zombis
// llevan casco para no quemarse) y en modo creativo (para que no te ataquen y sigan su camino), tres zombis cruzan por delante de la
// cámara: dos paseando y uno "persiguiendo" (brazos al frente). Capturas cada 2 ticks en run/screenshots/comfysscarymonsters-cojera-*.png
public final class DevShambleTest {
    private static final String WORLD = "comfysscarymonsters-cojera";
    private static int ticks = -1;
    private static final List<UUID> ZOMBIES = new ArrayList<>();

    private DevShambleTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysscarymonsters-cojera.txt").exists()) {
                ticks = 0;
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
        if (t >= 3 && t < 40 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t == 5) {
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                if (p != null) {
                    p.setGameMode(GameType.CREATIVE);
                    // (invisible: así no tapa a los zombis)
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, 20000, 0, false, false));
                    server.tickRateManager().setTickRate(10.0f);
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 12.0f);
                }
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.hideGui = true;
        }
        // Tres zombis detrás del jugador (la cámara de frente los ve): cruzan de izquierda a derecha a distintas distancias
        if (t == 30) {
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                if (p == null) {
                    return;
                }
                ServerLevel level = p.serverLevel();
                double[][] lanes = { { -2.5, 9.0 }, { -4.5, 12.0 }, { -6.5, 7.0 } };
                for (int i = 0; i < lanes.length; i++) {
                    Zombie zombie = EntityType.ZOMBIE.create(level);
                    if (zombie == null) {
                        continue;
                    }
                    double z = p.getZ() + lanes[i][0];
                    double from = p.getX() + (i == 1 ? 7.0 : -lanes[i][1] * 0.5 - 3.0);
                    zombie.moveTo(from, p.getY(), z, i == 1 ? 90.0f : -90.0f, 0.0f);
                    zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    zombie.setBaby(false);
                    zombie.setPersistenceRequired();
                    level.addFreshEntity(zombie);
                    ZOMBIES.add(zombie.getUUID());
                }
            });
        }
        // Que anden de un lado a otro (y el del medio, "persiguiendo": brazos al frente)
        if (t >= 32 && t % 20 == 12) {
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                if (p == null) {
                    return;
                }
                for (int i = 0; i < ZOMBIES.size(); i++) {
                    if (p.serverLevel().getEntity(ZOMBIES.get(i)) instanceof Zombie zombie) {
                        double targetX = p.getX() + (i == 1 ? -9.0 : 9.0);
                        zombie.getNavigation().moveTo(targetX, zombie.getY(), zombie.getZ(), 1.0);
                        zombie.setAggressive(i == 1);
                    }
                }
            });
        }
        if (t >= 50 && t <= 110 && t % 2 == 0 && !new File(mc.gameDirectory, "comfysscarymonsters-solo-horda.txt").exists()) {
            shot(mc, String.valueOf(t));
        }
        // Después, la gran horda (de noche, a velocidad normal): se cuentan los zombis reforzados tras cada oleada
        if (t == 115) {
            server.execute(() -> {
                server.tickRateManager().setTickRate(20.0f);
                var p = server.getPlayerList().getPlayer(id);
                if (p != null) {
                    // (las hordas respetan doMobSpawning: aquí estaba apagada para la prueba del caminar)
                    p.serverLevel().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true, server);
                    p.serverLevel().setDayTime(18000L);
                    int total = com.comfyghoster.comfysscarymonsters.horde.GreatHorde.start(p.serverLevel(), p);
                    ComfysScaryMonsters.LOGGER.info("[DevShambleTest] gran horda: {} zombis en camino", total);
                }
            });
        }
        if (t == 200 || t == 800 || t == 1400) {
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                if (p == null) {
                    return;
                }
                net.minecraft.resources.ResourceLocation boost = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                        ComfysScaryMonsters.MODID, "great_horde");
                int strong = 0;
                int brutes = 0;
                for (Zombie zombie : p.serverLevel().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(80.0))) {
                    var health = zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                    if (health != null && health.hasModifier(boost)) {
                        strong++;
                        var scale = zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
                        if (scale != null && scale.hasModifier(boost)) {
                            brutes++;
                        }
                    }
                }
                ComfysScaryMonsters.LOGGER.info("[DevShambleTest] t={} zombis de la gran horda: {} (brutos: {})", t, strong, brutes);
            });
        }
        if (t == 1410) {
            shot(mc, "horda");
        }
        if (t == 1420 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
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
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(99L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysscarymonsters-cojera-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysScaryMonsters.LOGGER.info("[DevShambleTest] {}", message.getString()));
    }
}
