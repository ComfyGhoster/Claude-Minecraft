package com.comfyghoster.comfysscarymonsters.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.stealth.Stealth;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.MoveThroughVillageGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysscarymonsters-sigilo.txt. En un mundo plano, de noche y en
// supervivencia (con resistencia para no morir), prueba el sigilo con zombis quietos (sin pasear):
// 1) de espaldas no te ve; de frente sí (capturas del ojo llenándose y del "!")
// 2) escondido en hierba alta no te ve; sin la hierba, sí
// 3) te alejas: te pierde y te busca donde te vio
// 4) un ruido a su espalda: se gira, te ve y te descubre (captura de la flecha en el borde)
// 5) te ve entrar en una casa: va a la puerta (su mecánica de llamar y aporrear)
// 7) ruido: un paso agachado no se oye, uno corriendo sí; con una pared en medio, romper un bloque no se oye
// 8) ataque por la espalda: x2.5 sin que sospeche; de frente, sin bonus
// Resultados en el log ([DevStealthTest]) y capturas en run/screenshots/comfysscarymonsters-sigilo-*.png
public final class DevStealthTest {
    private static final String WORLD = "comfysscarymonsters-sigilo";
    private static int ticks = -1;
    private static double y;
    private static UUID current;

    private DevStealthTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysscarymonsters-sigilo.txt").exists()) {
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
                ServerLevel level = p.serverLevel();
                level.setDayTime(18000L);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 600, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 600, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 20 * 600, 4, false, false));
                // (el suelo: donde está el jugador al aparecer en el mundo plano)
                y = Math.floor(p.getY() + 0.01);
                p.teleportTo(level, 0.5, y, 0.5, 0.0f, 8.0f);
                ComfysScaryMonsters.LOGGER.info("[DevStealthTest] suelo y={} bloque debajo={}", y, level.getBlockState(BlockPos.containing(0.5, y - 1, 0.5)));
            });
            case 10 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
            }
            // 1) De espaldas / de frente
            case 20 -> spawn(server, 0.5, 12.5, 0.0f);
            case 80 -> {
                log(server, "1a zombi DE ESPALDAS a 12 bloques (esperado: UNAWARE, sin objetivo)");
                shot(mc, "1-espaldas");
            }
            case 82 -> turn(server, 180.0f);
            case 86, 92, 98 -> shot(mc, "1-sospecha-" + (t - 82));
            case 112 -> {
                log(server, "1b zombi DE FRENTE a 12 bloques (esperado: ALERTED, objetivo = jugador)");
                shot(mc, "1-descubierto");
            }
            // 2) Escondido en hierba alta
            case 120 -> {
                discard(server);
                onServer(server, id, p -> {
                    p.teleportTo(p.serverLevel(), 0.5, y, 0.5, 0.0f, 8.0f);
                    grass(p.serverLevel(), true);
                });
            }
            case 124 -> spawn(server, 0.5, 8.5, 180.0f);
            case 184 -> {
                onServer(server, id, p -> ComfysScaryMonsters.LOGGER.info("[DevStealthTest] en el sitio del jugador: {} / {}",
                        p.serverLevel().getBlockState(p.blockPosition()), p.serverLevel().getBlockState(p.blockPosition().above())));
                log(server, "2a jugador EN HIERBA ALTA, zombi de frente a 8 bloques (esperado: UNAWARE)");
                shot(mc, "2-escondido");
            }
            case 186 -> onServer(server, id, p -> grass(p.serverLevel(), false));
            case 220 -> log(server, "2b SIN la hierba (esperado: ALERTED)");
            // 3) Te alejas: te pierde y te busca
            case 222 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, y, -32.5, 180.0f, 8.0f));
            case 370 -> log(server, "3a jugador lejos 7 s (esperado: SEARCHING, sin objetivo)");
            case 430 -> log(server, "3b buscando (esperado: cerca de donde te vio, 0.5 0.5)");
            // 4) Un ruido a su espalda
            case 440 -> {
                discard(server);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, y, 0.5, 0.0f, 8.0f));
            }
            case 444 -> spawn(server, 0.5, -5.5, 180.0f);
            case 484 -> log(server, "4a zombi detrás del jugador, de espaldas a él (esperado: UNAWARE)");
            case 486 -> onServer(server, id, p -> p.serverLevel().gameEvent(GameEvent.BLOCK_DESTROY, p.position(), GameEvent.Context.of(p)));
            case 489 -> shot(mc, "4-flecha");
            case 492 -> log(server, "4b justo tras el ruido (esperado: SUSPICIOUS)");
            case 530 -> log(server, "4c poco después (esperado: se giró, te vio: ALERTED)");
            // 5) Te ve entrar en una casa
            case 540 -> {
                discard(server);
                onServer(server, id, p -> {
                    house(p.serverLevel());
                    p.teleportTo(p.serverLevel(), 0.5, y, 16.5, 0.0f, 8.0f);
                });
            }
            case 546 -> spawn(server, 0.5, 3.5, 0.0f);
            case 560 -> log(server, "5a te ve fuera, junto a la puerta (esperado: SUSPICIOUS)");
            case 562 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, y, 20.5, 0.0f, 8.0f));
            case 572 -> onServer(server, id, p -> ComfysScaryMonsters.LOGGER.info("[DevStealthTest] jugador dentro: ve el cielo={} puerta={}",
                    p.serverLevel().canSeeSky(p.blockPosition().above()), p.serverLevel().getBlockState(BlockPos.containing(0, y, 18))));
            case 700 -> log(server, "5b 7 s después de entrar (esperado: el zombi junto a la puerta, fuera: 0.5 17.5)");
            case 640 -> log(server, "5b0 4 s después de entrar");
            case 760 -> log(server, "5c 10 s después (esperado: ha llamado y aporrea, o ya te persigue)");
            // 6) Muchos a la vez: el indicador tiene que seguir siendo discreto
            case 1100 -> {
                log(server, "5d 27 s después (esperado: puerta rota y el zombi a por ti, ALERTED)");
                onServer(server, id, p -> ComfysScaryMonsters.LOGGER.info("[DevStealthTest] 5d puerta: {}", p.serverLevel().getBlockState(BlockPos.containing(0, y, 18))));
            }
            case 1400 -> {
                log(server, "5e 42 s después (esperado: puerta rota y el zombi a por ti, ALERTED)");
                onServer(server, id, p -> ComfysScaryMonsters.LOGGER.info("[DevStealthTest] 5e puerta: {}", p.serverLevel().getBlockState(BlockPos.containing(0, y, 18))));
            }
            case 1410 -> {
                discard(server);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, y, -40.5, 0.0f, 8.0f));
            }
            case 1416 -> crowd(server);
            case 1423, 1432, 1444, 1490 -> shot(mc, "6-muchos-" + (t - 1416));
            case 1500 -> {
                clearCrowd(server);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 20.5, y, 0.5, 0.0f, 8.0f));
            }
            // 7) Ruido: zombi a 6 bloques DETRÁS del jugador y de espaldas a él (no le ve)
            case 1504 -> spawn(server, 20.5, -5.5, 180.0f);
            case 1520 -> onServer(server, id, p -> {
                p.setShiftKeyDown(true);
                p.setPose(Pose.CROUCHING);
                p.serverLevel().gameEvent(GameEvent.STEP, p.position(), GameEvent.Context.of(p));
            });
            case 1526 -> log(server, "7a paso AGACHADO a 6 bloques (esperado: UNAWARE)");
            case 1528 -> onServer(server, id, p -> {
                p.setShiftKeyDown(false);
                p.setPose(Pose.STANDING);
                p.setSprinting(true);
                p.serverLevel().gameEvent(GameEvent.STEP, p.position(), GameEvent.Context.of(p));
                p.setSprinting(false);
            });
            case 1534 -> log(server, "7b paso CORRIENDO a 6 bloques (esperado: SUSPICIOUS)");
            // 7c) Con una pared de piedra en medio, romper un bloque (alcance 9, con pared 4.5) a 6 bloques no se oye
            case 1540 -> {
                discard(server);
                onServer(server, id, p -> {
                    for (int x = 18; x <= 23; x++) {
                        for (int dy = 0; dy <= 2; dy++) {
                            p.serverLevel().setBlock(BlockPos.containing(x, y + dy, -2), Blocks.STONE.defaultBlockState(), 2);
                        }
                    }
                });
            }
            case 1544 -> spawn(server, 20.5, -5.5, 180.0f);
            case 1560 -> onServer(server, id, p -> p.serverLevel().gameEvent(GameEvent.BLOCK_DESTROY, p.position(), GameEvent.Context.of(p)));
            case 1566 -> log(server, "7c romper bloque con PARED en medio a 6 bloques (esperado: UNAWARE)");
            // 8) Ataque por la espalda: el jugador detrás de un zombi que mira hacia el otro lado
            case 1570 -> {
                discard(server);
                onServer(server, id, p -> {
                    for (int x = 18; x <= 23; x++) {
                        for (int dy = 0; dy <= 2; dy++) {
                            p.serverLevel().setBlock(BlockPos.containing(x, y + dy, -2), Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                });
            }
            case 1574 -> spawn(server, 20.5, 3.3, 0.0f);
            case 1590 -> hit(server, id, "8a por la ESPALDA, sin que sospeche (esperado: x2.5)");
            case 1600 -> discard(server);
            case 1604 -> spawn(server, 20.5, 3.3, 180.0f);
            case 1620 -> hit(server, id, "8b de FRENTE (esperado: sin bonus, x0)");
            case 1640 -> {
                discard(server);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // El jugador (de pie a 2,8 bloques del zombi: más lejos que el "contacto" que te delata, mirándolo) le da un puñetazo: se apunta en el log la vida perdida y el multiplicador
    private static void hit(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> {
            if (current == null || !(server.overworld().getEntity(current) instanceof Mob mob)) {
                return;
            }
            p.teleportTo(p.serverLevel(), 20.5, y, 0.5, 0.0f, 8.0f);
            p.setYHeadRot(0.0f);
            Stealth.LAST_BACKSTAB = 0.0;
            float before = mob.getHealth();
            p.attack(mob);
            ComfysScaryMonsters.LOGGER.info("[DevStealthTest] {} -> multiplicador={} vida {} -> {}", what, Stealth.LAST_BACKSTAB,
                    before, mob.getHealth());
        });
    }

    // Un zombi quieto (sin pasear ni mirar al azar) en x, z, mirando hacia yaw (0 = hacia +z)
    private static void spawn(MinecraftServer server, double x, double z, float yaw) {
        server.execute(() -> {
            ServerLevel level = server.overworld();
            Mob mob = EntityType.ZOMBIE.create(level);
            if (mob == null) {
                return;
            }
            mob.moveTo(x, y, z, yaw, 0.0f);
            mob.setYHeadRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setPersistenceRequired();
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            level.addFreshEntity(mob);
            mob.goalSelector.removeAllGoals(g -> g instanceof RandomStrollGoal || g instanceof RandomLookAroundGoal
                    || g instanceof MoveThroughVillageGoal);
            current = mob.getUUID();
        });
    }

    // 8 zombis en abanico delante del jugador (de -40.5 mirando a +z), a distintas distancias, mirándole
    private static final java.util.List<UUID> CROWD = new java.util.ArrayList<>();

    private static void crowd(MinecraftServer server) {
        server.execute(() -> {
            ServerLevel level = server.overworld();
            for (int i = 0; i < 8; i++) {
                Mob mob = EntityType.ZOMBIE.create(level);
                if (mob == null) {
                    continue;
                }
                double x = 0.5 + (i - 3.5) * 2.2;
                double z = -40.5 + 7.0 + (i % 3) * 3.5;
                mob.moveTo(x, y, z, 180.0f, 0.0f);
                mob.setYHeadRot(180.0f);
                mob.setYBodyRot(180.0f);
                mob.setPersistenceRequired();
                mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                level.addFreshEntity(mob);
                mob.goalSelector.removeAllGoals(g -> g instanceof RandomStrollGoal || g instanceof RandomLookAroundGoal
                        || g instanceof MoveThroughVillageGoal);
                CROWD.add(mob.getUUID());
            }
        });
    }

    private static void clearCrowd(MinecraftServer server) {
        server.execute(() -> {
            for (UUID uuid : CROWD) {
                if (server.overworld().getEntity(uuid) instanceof Entity e) {
                    e.discard();
                }
            }
            CROWD.clear();
        });
    }

    private static void turn(MinecraftServer server, float yaw) {
        server.execute(() -> {
            if (current != null && server.overworld().getEntity(current) instanceof Mob mob) {
                mob.setYRot(yaw);
                mob.setYBodyRot(yaw);
                mob.setYHeadRot(yaw);
            }
        });
    }

    private static void discard(MinecraftServer server) {
        server.execute(() -> {
            if (current != null && server.overworld().getEntity(current) instanceof Entity e) {
                e.discard();
            }
            current = null;
        });
    }

    private static void log(MinecraftServer server, String what) {
        server.execute(() -> {
            if (current == null || !(server.overworld().getEntity(current) instanceof Mob mob)) {
                ComfysScaryMonsters.LOGGER.info("[DevStealthTest] {} -> (no hay zombi)", what);
                return;
            }
            Vec3 pos = mob.position();
            ComfysScaryMonsters.LOGGER.info("[DevStealthTest] {} -> {} objetivo={} pos=({}, {}) yaw={} ordenPuerta={}", what, Stealth.describe(mob),
                    mob.getTarget() == null ? "ninguno" : mob.getTarget().getName().getString(),
                    String.format("%.1f", pos.x), String.format("%.1f", pos.z), String.format("%.0f", mob.getYHeadRot()),
                    com.comfyghoster.comfysscarymonsters.door.HouseWatch.hasDoorOrder(mob));
        });
    }

    // Hierba alta en los 3x3 bloques alrededor del jugador (o la quita)
    private static void grass(ServerLevel level, boolean place) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = BlockPos.containing(x, y, z);
                if (place) {
                    DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), pos, 2);
                } else {
                    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    // Una casita de piedra (dentro 3x3, de x -1 a 1 y z 19 a 21) con tejado y una puerta de roble cerrada al norte (x 0, z 18)
    private static void house(ServerLevel level) {
        int by = (int) Math.floor(y);
        for (int x = -2; x <= 2; x++) {
            for (int z = 18; z <= 22; z++) {
                boolean wall = x == -2 || x == 2 || z == 18 || z == 22;
                for (int dy = 0; dy <= 3; dy++) {
                    BlockPos pos = new BlockPos(x, by + dy, z);
                    if (dy == 3) {
                        level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    } else if (wall) {
                        level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    }
                }
            }
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        level.setBlock(new BlockPos(0, by, 18), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
        level.setBlock(new BlockPos(0, by + 1, 18), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(78L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysscarymonsters-sigilo-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysScaryMonsters.LOGGER.info("[DevStealthTest] {}", message.getString()));
    }
}
