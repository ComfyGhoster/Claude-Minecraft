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

// Herramienta de desarrollo: SOLO con runClient y run/comfyscombat-respeto.txt. EL RESPETO DEL DUELO en los tres tipos (1 vs 1, Espada vs Espada y
// Confrontamiento): seis enemigos pegados al jugador no le pueden dañar mientras dura, se apartan, y al acabar vuelven a atacar
public final class DevRespectTest {
    private static final String WORLD = "comfyscombat-respeto";
    private static int ticks = -1;

    private DevRespectTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfyscombat-respeto.txt").exists()) {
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
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t < 40) {
            return;
        }
        String[] names = { "1vs1", "espada-vs-espada", "confrontamiento" };
        if (kind >= names.length) {
            ComfysCombat.LOGGER.info("[DevRespectTest] fin");
            mc.stop();
            return;
        }
        int k = s++;
        int which = kind;
        if (k == 0) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> setup(p));
        }
        if (k < 20) {
            player.setYRot(0.0f);
            player.setXRot(25.0f);
        }
        // INTENTAR SEPARARSE: esquivar y dash de verdad a mitad del duelo, andar hacia atrás y un empujón del servidor a cada uno
        for (String name : new String[] { "dodge", "dash" }) {
            net.minecraft.client.KeyMapping key = java.util.Arrays.stream(mc.options.keyMappings).filter(m -> m.getName().equals("key.comfysmovements." + name)).findFirst().orElse(null);
            if (key != null && (k == 30 && name.equals("dodge") || k == 38 && name.equals("dash"))) {
                net.minecraft.client.KeyMapping.click(key.getKey());
            }
        }
        mc.options.keyDown.setDown(k >= 26 && k < 46);
        onServer(server, id, p -> step(p, which, k));
        if (k == 36 || k == 44 || which != 1 && k == 60) {
            shot(mc, names[which] + "-" + (k - 20));
        }
        if (k == 190) {
            onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevRespectTest] {}", String.format(java.util.Locale.ROOT, "%s: %s | duró %d ticks, golpes de otros durante el duelo=%d, distancias al empezar:%s | al acabar:%s | el más cercano pasado 1 s=%.1f | daño de otros después=%d", names[which],
                    lasted > 0 && during == 0 && after > 0 && closest > 2.4 ? "BIEN" : "MAL", lasted, during, startAt, endAt, closest, after)));
            onServer(server, id, p -> ComfysCombat.LOGGER.info(String.format(java.util.Locale.ROOT, "[DevRespectTest] %s: lo mas lejos del rival durante el duelo %.2f bloques, avisos de parry %d", names[which], farthest, cues)));
            kind++;
            s = 0;
        }
    }

    private static int kind;
    private static int s;
    // (del hilo del servidor)
    private static Zombie rival;
    private static final java.util.List<net.minecraft.world.entity.Mob> CROWD = new java.util.ArrayList<>();
    private static int lasted;
    private static int during;
    private static int after;
    private static double closest;
    private static double farthest;
    private static int cues;
    private static String startAt = "";
    private static String endAt = "";

    private static void setup(ServerPlayer p) {
        p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
        p.serverLevel().setDayTime(6000L);
        p.setGameMode(GameType.SURVIVAL);
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
        p.setHealth(1000.0f);
        p.getFoodData().setFoodLevel(20);
        p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 25.0f);
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        CROWD.clear();
        lasted = during = after = 0;
        closest = 99.0;
        farthest = 0.0;
        cues = 0;
        rival = (Zombie) spawn(p, EntityType.HUSK, 0.0, 1.5);
        rival.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        CROWD.clear();
        spawn(p, EntityType.HUSK, -2, -1);
        spawn(p, EntityType.HUSK, 2, 1);
        spawn(p, EntityType.SPIDER, 2, -2);
        spawn(p, EntityType.SKELETON, -3, 3).setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        spawn(p, EntityType.VINDICATOR, 0, -2).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        spawn(p, EntityType.PIGLIN, -2, 1).setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
    }

    private static net.minecraft.world.entity.Mob spawn(ServerPlayer p, EntityType<? extends net.minecraft.world.entity.Mob> type, double x, double z) {
        net.minecraft.world.entity.Mob mob = type.create(p.serverLevel());
        mob.moveTo(p.getX() + x, p.getY(), p.getZ() + z, 180.0f, 0.0f);
        mob.setPersistenceRequired();
        if (mob instanceof net.minecraft.world.entity.monster.piglin.Piglin piglin) {
            piglin.setImmuneToZombification(true);
            piglin.getBrain().setMemoryWithExpiry(net.minecraft.world.entity.ai.memory.MemoryModuleType.ANGRY_AT, p.getUUID(), 600L);
        }
        p.serverLevel().addFreshEntity(mob);
        mob.setTarget(p);
        CROWD.add(mob);
        return mob;
    }

    private static void step(ServerPlayer p, int which, int k) {
        if (k == 20) {
            if (which == 0) {
                com.comfyghoster.comfyscombat.duel.Duel.devStartTangle(rival, p);
            } else {
                com.comfyghoster.comfyscombat.BladeLock.devStart(p, rival, which == 2);
            }
            startAt = distances(p);
        }
        if (k < 20) {
            return;
        }
        boolean duel = com.comfyghoster.comfyscombat.duel.TangleCrowd.inDuel(p);
        // Empujando lo justo para que el duelo dure
        if (duel && k % 5 == 0) {
            if (which == 0) {
                com.comfyghoster.comfyscombat.duel.Duel.onMash(p);
            } else {
                com.comfyghoster.comfyscombat.BladeLock.onPress(p, k / 5 % 2 == 0 ? com.comfyghoster.comfyscombat.BladeLockInputPayload.LEFT : com.comfyghoster.comfyscombat.BladeLockInputPayload.RIGHT);
            }
        }
        boolean hurt = p.getHealth() < p.getMaxHealth();
        net.minecraft.world.entity.Entity by = p.getLastDamageSource() == null ? null : p.getLastDamageSource().getEntity();
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        if (duel) {
            lasted++;
            // (el primer tick puede traer un golpe de justo antes de empezar)
            if (hurt && k > 21 && by != rival) {
                during++;
            }
            endAt = distances(p);
            farthest = Math.max(farthest, k > 21 ? Math.hypot(rival.getX() - p.getX(), rival.getZ() - p.getZ()) : 0.0);
            cues += com.comfyghoster.comfyscombat.Parry.announce(rival, p, 2) > 0 ? 1 : 0;
            if (k == 34) {
                rival.teleportTo(rival.getX() + 2.5, rival.getY(), rival.getZ() + 1.0);
            }
            if (k > 40) {
                CROWD.forEach(m -> closest = Math.min(closest, m.distanceTo(p)));
            }
        } else if (hurt && by != rival) {
            after++;
        }
    }

    private static String distances(ServerPlayer p) {
        StringBuilder sb = new StringBuilder();
        for (net.minecraft.world.entity.Mob m : CROWD) {
            sb.append(String.format(java.util.Locale.ROOT, " %s=%.1f", m.getType().toShortString(), m.distanceTo(p)));
        }
        return sb.toString();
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-respeto-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevRespectTest] {}", message.getString()));
    }
}
