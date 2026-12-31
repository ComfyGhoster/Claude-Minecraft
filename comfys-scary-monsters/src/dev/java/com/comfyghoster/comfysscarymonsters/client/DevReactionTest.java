package com.comfyghoster.comfysscarymonsters.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysscarymonsters-reacciones.txt. En un mundo plano, de día y a cámara
// lenta (10 ticks por segundo), seis criaturas quietas en fila (zombi, esqueleto, vaca, araña, creeper, cerdo) reciben golpes de frente,
// de lado y por la espalda, y luego mueren de frente, por la espalda y por una explosión. Capturas en
// run/screenshots/comfysscarymonsters-reaccion-*.png
public final class DevReactionTest {
    private static final String WORLD = "comfysscarymonsters-reacciones";
    private static final EntityType<?>[] TYPES = { EntityType.ZOMBIE, EntityType.SKELETON, EntityType.VILLAGER, EntityType.COW,
            EntityType.IRON_GOLEM, EntityType.PILLAGER };
    private static final List<UUID> MOBS = new ArrayList<>();
    private static int ticks = -1;

    private DevReactionTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysscarymonsters-reacciones.txt").exists()) {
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
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 6.0, 180.0f, 12.0f);
                server.tickRateManager().setTickRate(10.0f);
            });
            case 12 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = true;
            }
            case 20 -> spawn(server, id);
            // 1) Golpes de frente
            case 40 -> hitAll(server, id, 0.0f, 1.0f);
            case 41, 43, 45, 47, 50, 56 -> shot(mc, "frente-" + (t - 40));
            // (de cerca: la cara del zombi y del aldeano con los ojos apretados)
            case 58 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 - 2.5 * 2.0 + 1.0, p.getY(), 2.2, 180.0f, 8.0f));
            case 62 -> hitAll(server, id, 0.0f, 1.0f);
            case 64 -> shot(mc, "cara-golpe");
            case 66 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, p.getY(), 6.0, 180.0f, 12.0f));
            // 2) De lado (miran a su derecha: el golpe les llega por la izquierda)
            case 70 -> turn(server, 90.0f);
            case 75 -> hitAll(server, id, 90.0f, 1.0f);
            case 76, 78, 80, 84 -> shot(mc, "lado-" + (t - 75));
            // 3) Por la espalda
            case 100 -> turn(server, 180.0f);
            case 105 -> hitAll(server, id, 180.0f, 1.0f);
            case 106, 108, 110, 114 -> shot(mc, "espalda-" + (t - 105));
            // 4) Muerte de frente (caen de espaldas, o de lado los cuadrúpedos; las arañas, patas arriba)
            case 130 -> turn(server, 0.0f);
            case 135 -> hitAll(server, id, 0.0f, 1000.0f);
            case 139, 145, 151, 160, 172 -> shot(mc, "muerte-frente-" + (t - 135));
            case 176 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, p.getY(), 6.0, 180.0f, 12.0f));
            // 5) Muerte por la espalda (caen de bruces)
            case 185 -> spawn(server, id);
            case 195 -> turn(server, 180.0f);
            case 200 -> hitAll(server, id, 180.0f, 1000.0f);
            case 204, 210, 216, 225, 237 -> shot(mc, "muerte-espalda-" + (t - 200));
            // 6) Muerte por explosión (salen despedidos)
            case 250 -> spawn(server, id);
            case 260 -> explodeAll(server, id);
            case 263, 268, 273, 280, 292 -> shot(mc, "muerte-explosion-" + (t - 260));
            // 7) De cerca: la cara al morir (ojos en X)
            case 296 -> spawn(server, id);
            case 302 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 - 2.5 * 2.0 + 1.0, p.getY(), 2.2, 180.0f, 8.0f));
            case 306 -> hitAll(server, id, 0.0f, 1000.0f);
            case 309 -> shot(mc, "cara-muerte");
            case 330 -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void spawn(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            ServerLevel level = p.serverLevel();
            MOBS.clear();
            for (int i = 0; i < TYPES.length; i++) {
                if (!(TYPES[i].create(level) instanceof Mob mob)) {
                    continue;
                }
                mob.moveTo(0.5 + (i - 2.5) * 2.0, p.getY(), 0.5, 0.0f, 0.0f);
                mob.setNoAi(true);
                mob.setSilent(true);
                mob.setPersistenceRequired();
                // (casco: así el zombi y el esqueleto no arden al sol)
                mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                level.addFreshEntity(mob);
                MOBS.add(mob.getUUID());
            }
        });
    }

    private static void turn(MinecraftServer server, float yaw) {
        server.execute(() -> forEachMob(server, mob -> {
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
        }));
    }

    // Golpea a todos "como si fuera el jugador", desde delante de cada uno según hacia dónde miran (relative = 0: de frente)
    private static void hitAll(MinecraftServer server, UUID id, float relative, float damage) {
        onServer(server, id, p -> forEachMob(server, mob -> {
            mob.invulnerableTime = 0;
            mob.hurt(p.damageSources().playerAttack(p), damage);
        }));
    }

    private static void explodeAll(MinecraftServer server, UUID id) {
        onServer(server, id, p -> forEachMob(server, mob -> {
            mob.invulnerableTime = 0;
            mob.hurt(p.damageSources().explosion(null, null), 1000.0f);
        }));
    }

    private static void forEachMob(MinecraftServer server, Consumer<Mob> action) {
        for (UUID uuid : MOBS) {
            if (server.overworld().getEntity(uuid) instanceof Mob mob) {
                action.accept(mob);
            }
        }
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
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(77L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysscarymonsters-reaccion-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysScaryMonsters.LOGGER.info("[DevReactionTest] {}", message.getString()));
    }
}
