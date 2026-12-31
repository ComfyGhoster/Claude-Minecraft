package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Combo;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.SpinAction;
import com.comfyghoster.comfyscombat.SpinPayload;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Swords;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfyscombat-giro.txt. En el jar del modpack no hace nada. Prueba:
// 1) la cámara del giro en primera persona (capturas tick a tick con pilares de colores alrededor para ver hacia dónde mira),
// 2) el giro con una espada normal y con una "pesada" (velocidad de ataque 1,0): en el registro sale en qué tick recibe el golpe
//    cada husk del anillo (tienen que llegar escalonados, y más tarde con la pesada),
// 3) los tajos al picar obsidiana con espada, vistos de lado desde un soporte de armadura invisible.
// Capturas en run/screenshots/comfyscombat-giro-*.png; datos en logs/latest.log ("[DevSpinTest]")
public final class DevSpinTest {
    private static final String WORLD = "comfyscombat-giro";
    private static int ticks = -1;
    private static int standId = -1;
    private static int ground;
    private static final List<Integer> HUSKS = new ArrayList<>();
    private static final List<Integer> ANGLES = new ArrayList<>();
    private static final int[] BASE = new int[16];
    private static BlockPos minePos;
    private static boolean miningNow;

    private DevSpinTest() {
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
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && new File(mc.gameDirectory, "comfyscombat-giro.txt").exists()) {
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
        // Más lento para poder mirarlo: 10 ticks por segundo en vez de 20
        if (t == 2 && mc.getSingleplayerServer() != null) {
            net.minecraft.server.MinecraftServer slowServer = mc.getSingleplayerServer();
            slowServer.execute(() -> slowServer.tickRateManager().setTickRate(10.0f));
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        java.util.UUID id = player.getUUID();
        // La cámara lateral (el soporte de armadura) no conserva su giro: se le pone en cada tick
        if ((t >= 155 && t < 262 || t >= 340 && t < 452) && mc.getCameraEntity() instanceof ArmorStand stand) {
            stand.setYRot(90.0f);
            stand.yRotO = 90.0f;
            stand.setYHeadRot(90.0f);
            stand.yHeadRotO = 90.0f;
            stand.setXRot(5.0f);
            stand.xRotO = 5.0f;
            // Con la cámara en otra entidad, Minecraft no manda al servidor dónde está el jugador: se manda a mano
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                        player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
            }
        }
        // Mientras pica: cada tick sigue rompiendo el bloque y balancea el brazo, como hace Minecraft con el botón pulsado
        if ((t > 162 && t < 200 || miningNow) && minePos != null && mc.gameMode != null) {
            if (mc.gameMode.continueDestroyBlock(minePos, Direction.NORTH)) {
                player.swing(InteractionHand.MAIN_HAND);
            }
        }
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 0.0f);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                });
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = true;
            }
            // Pilares de colores a 5 bloques: delante (sur) rojo, izquierda (este) azul, detrás (norte) verde, derecha (oeste)
            // amarillo. Y un anillo de 8 husks quietos a 2,2 bloques (cada 45°, empezando delante y girando a la izquierda)
            case 10 -> onServer(server, id, p -> {
                pillar(p, 0, 5, Blocks.RED_WOOL);
                pillar(p, 5, 0, Blocks.BLUE_WOOL);
                pillar(p, 0, -5, Blocks.LIME_WOOL);
                pillar(p, -5, 0, Blocks.YELLOW_WOOL);
                spawnRing(p);
            });
            case 20 -> charge(player);
            case 45 -> release(mc, server, player, "espada normal (lentitud " + Swords.spinSlowness(player.getMainHandItem()) + ")");
            case 46, 47, 48, 49, 50, 51, 52, 53, 54 -> shot(mc, "giro-normal-" + (t - 45));
            case 62 -> logHits(server, "espada normal");
            // La espada pesada: la misma, pero con 1,0 golpes por segundo (como un espadón de otro mod)
            case 70 -> {
                ItemStack heavy = heavySword();
                onServer(server, id, p -> {
                    p.setItemInHand(InteractionHand.MAIN_HAND, heavySword());
                    respawnRing(p);
                });
                player.setItemInHand(InteractionHand.MAIN_HAND, heavy);
            }
            case 90 -> charge(player);
            case 115 -> release(mc, server, player, "espada pesada (lentitud " + Swords.spinSlowness(player.getMainHandItem()) + ")");
            case 116, 118, 120, 122, 124, 126, 128 -> shot(mc, "giro-pesada-" + (t - 115));
            case 140 -> logHits(server, "espada pesada");
            // Picar obsidiana (en supervivencia, para que tarde) vista de lado desde un soporte de armadura
            case 145 -> onServer(server, id, p -> {
                for (int huskId : HUSKS) {
                    if (p.serverLevel().getEntity(huskId) != null) {
                        p.serverLevel().getEntity(huskId).discard();
                    }
                }
                p.setGameMode(GameType.SURVIVAL);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                BlockPos pos = new BlockPos(0, ground + 1, 2);
                p.serverLevel().setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState());
                p.serverLevel().setBlockAndUpdate(pos.below(), Blocks.OBSIDIAN.defaultBlockState());
                minePos = pos;
                p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 5.0f);
                ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                if (stand != null) {
                    stand.moveTo(4.2, ground, 0.9, 90.0f, 5.0f);
                    stand.setInvisible(true);
                    stand.setNoGravity(true);
                    p.serverLevel().addFreshEntity(stand);
                    standId = stand.getId();
                }
            });
            case 155 -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                player.setYRot(0.0f);
                player.setXRot(5.0f);
                net.minecraft.world.entity.Entity stand = mc.level.getEntity(standId);
                if (stand != null) {
                    stand.setYRot(90.0f);
                    stand.setXRot(5.0f);
                    mc.setCameraEntity(stand);
                }
            }
            case 162 -> {
                if (mc.gameMode != null && minePos != null) {
                    mc.gameMode.startDestroyBlock(minePos, Direction.NORTH);
                    player.swing(InteractionHand.MAIN_HAND);
                }
            }
            case 170, 171, 172, 173, 174, 175, 176, 177, 178, 179, 180, 181 -> {
                shot(mc, "giro-picar-" + (t - 169));
                if (t == 170) {
                    ComfysCombat.LOGGER.info("[DevSpinTest] picando: destruyendo={} tajo puesto={} modo={} jugador={} cámara={}",
                            mc.gameMode != null && mc.gameMode.isDestroying(), MiningSwing.isAnimating(player),
                            mc.gameMode != null ? mc.gameMode.getPlayerMode() : null, player.position(),
                            mc.gameRenderer.getMainCamera().getPosition());
                }
            }
            // El barrido con dash: un husk adulto delante, una cría y una gallina (a media altura, la cría apenas y la gallina
            // nada). Se ve de lado desde el mismo soporte de armadura
            case 202 -> onServer(server, id, p -> {
                p.serverLevel().setBlockAndUpdate(minePos, Blocks.AIR.defaultBlockState());
                p.serverLevel().setBlockAndUpdate(minePos.below(), Blocks.AIR.defaultBlockState());
                p.setGameMode(GameType.CREATIVE);
                p.teleportTo(p.serverLevel(), 0.5, ground, -2.0, 0.0f, 5.0f);
                HUSKS.clear();
                ANGLES.clear();
                dashTarget(p, EntityType.HUSK, 0.5, 2.6, false);
                dashTarget(p, EntityType.HUSK, 1.5, 2.2, true);
                dashTarget(p, EntityType.CHICKEN, -0.5, 2.2, false);
            });
            case 212 -> {
                minePos = null;
                player.setYRot(0.0f);
                player.setXRot(5.0f);
                logDash(server, "antes");
                FistController.devStrike(player, Combo.SWORD_DASH.id, 0);
            }
            case 213, 214, 215, 216, 217, 218, 219, 221, 223 -> shot(mc, "giro-dash-" + (t - 212));
            case 232 -> logDash(server, "después (adulto y cría con menos vida; la gallina, intacta)");
            // El tajo ascendente nuevo (el tercer golpe del combo "Ascendente"), de lado
            case 236 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, ground, -0.5, 0.0f, 5.0f));
            case 244 -> {
                player.setYRot(0.0f);
                player.setXRot(5.0f);
                FistController.devStrike(player, 7, 2);
            }
            case 245, 246, 247, 248, 249, 250, 251, 253 -> shot(mc, "giro-ascendente-" + (t - 244));
            // El aura de la carga, vista de frente: tenue al principio, azul con el giro listo y dorada con el gran giro listo
            case 262 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 8.5, ground, -8.5, 0.0f, 10.0f));
                mc.setCameraEntity(player);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                player.setYRot(0.0f);
                player.setXRot(10.0f);
            }
            case 266 -> charge(player);
            case 276, 282, 290, 298, 320 -> shot(mc, "giro-aura-" + (t - 266));
            case 322 -> {
                SpinAnimator.play(player, SpinAction.CHARGE_CANCEL);
                ChargeFx.stop(player);
                PacketDistributor.sendToServer(new SpinPayload(SpinAction.CHARGE_CANCEL.ordinal()));
            }
            // Picar A MANO, visto de lado: el humano a puñetazos (piedra a la altura del pecho) y con martillazos (la hierba del
            // suelo); luego el elfo (estilo ágil) a patadas y a pisotones
            case 330 -> onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.serverLevel().setBlockAndUpdate(new BlockPos(8, ground + 1, -7), Blocks.STONE.defaultBlockState());
                p.serverLevel().setBlockAndUpdate(new BlockPos(8, ground, -7), Blocks.STONE.defaultBlockState());
                p.teleportTo(p.serverLevel(), 8.5, ground, -8.5, 0.0f, 12.0f);
                if (p.serverLevel().getEntity(standId) != null) {
                    p.serverLevel().getEntity(standId).teleportTo(11.9, ground, -8.2);
                }
            });
            case 340 -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                aimAt(player, 12.0f);
                minePos = new BlockPos(8, ground + 1, -7);
                net.minecraft.world.entity.Entity stand = mc.level.getEntity(standId);
                if (stand != null) {
                    mc.setCameraEntity(stand);
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
            case 342, 386, 410, 432 -> {
                miningNow = true;
                if (mc.gameMode != null) {
                    mc.gameMode.startDestroyBlock(minePos, Direction.NORTH);
                    player.swing(InteractionHand.MAIN_HAND);
                }
            }
            case 350, 351, 352, 353, 354, 355, 356, 357, 358, 359, 360, 361 -> shot(mc, "giro-mano-" + (t - 349));
            // Mirando al suelo: la hierba de delante
            case 380 -> {
                miningNow = false;
                aimAt(player, 55.0f);
                minePos = new BlockPos(8, ground - 1, -8);
            }
            case 390, 391, 392, 393, 394, 395, 396, 397, 398, 399 -> shot(mc, "giro-martillo-" + (t - 389));
            // El elfo
            case 404 -> {
                miningNow = false;
                com.comfyghoster.comfyscombat.Styles.setLocal(Strike.Style.AGILE);
                aimAt(player, 12.0f);
                minePos = new BlockPos(8, ground + 1, -7);
            }
            case 414, 415, 416, 417, 418, 419, 420, 421, 422, 423, 424, 425 -> shot(mc, "giro-patada-" + (t - 413));
            case 428 -> {
                // (la hierba la rompieron los martillazos: se vuelve a poner)
                onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(new BlockPos(8, ground - 1, -8),
                        Blocks.GRASS_BLOCK.defaultBlockState()));
                miningNow = false;
                aimAt(player, 55.0f);
                minePos = new BlockPos(8, ground - 1, -8);
            }
            case 436, 437, 438, 439, 440, 441, 442, 443, 444, 445 -> shot(mc, "giro-pisoton-" + (t - 435));
            case 450 -> {
                miningNow = false;
                mc.setCameraEntity(player);
            }
            case 455 -> {
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            }
            default -> {
            }
        }
    }

    private static void aimAt(LocalPlayer player, float pitch) {
        player.setYRot(0.0f);
        player.yRotO = 0.0f;
        player.setXRot(pitch);
        player.xRotO = pitch;
    }

    private static void charge(LocalPlayer player) {
        SpinAnimator.play(player, SpinAction.CHARGE_START);
        ChargeFx.start(player);
        PacketDistributor.sendToServer(new SpinPayload(SpinAction.CHARGE_START.ordinal()));
    }

    private static void release(Minecraft mc, MinecraftServer server, LocalPlayer player, String what) {
        // El tick del servidor al soltar, para contar desde ahí cuándo le llega el golpe a cada husk
        server.execute(() -> {
            for (int i = 0; i < HUSKS.size(); i++) {
                if (server.overworld().getEntity(HUSKS.get(i)) instanceof LivingEntity husk) {
                    BASE[i] = husk.tickCount;
                }
            }
        });
        ChargeFx.stop(player);
        SpinAnimator.play(player, SpinAction.SPIN);
        SpinTrail.start(player, SpinAction.SPIN);
        PacketDistributor.sendToServer(new SpinPayload(SpinAction.SPIN.ordinal()));
        ComfysCombat.LOGGER.info("[DevSpinTest] giro con {}", what);
    }

    private static void logHits(MinecraftServer server, String what) {
        server.execute(() -> {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < HUSKS.size(); i++) {
                if (server.overworld().getEntity(HUSKS.get(i)) instanceof LivingEntity husk) {
                    int when = husk.getLastHurtByMob() != null ? husk.getLastHurtByMobTimestamp() - BASE[i] : -1;
                    line.append(String.format(" [%d°: tick %d, vida %.0f]", ANGLES.get(i), when, husk.getHealth()));
                }
            }
            ComfysCombat.LOGGER.info("[DevSpinTest] golpes con {}:{}", what, line);
        });
    }

    private static void dashTarget(ServerPlayer p, EntityType<? extends net.minecraft.world.entity.Mob> type, double x, double z,
            boolean baby) {
        net.minecraft.world.entity.Mob mob = type.create(p.serverLevel());
        if (mob == null) {
            return;
        }
        mob.moveTo(x, ground, z, 180.0f, 0.0f);
        mob.setNoAi(true);
        mob.setBaby(baby);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
        mob.setHealth(1000.0f);
        mob.setPersistenceRequired();
        p.serverLevel().addFreshEntity(mob);
        HUSKS.add(mob.getId());
        ANGLES.add(0);
    }

    private static void logDash(MinecraftServer server, String when) {
        server.execute(() -> {
            StringBuilder line = new StringBuilder();
            for (int mobId : HUSKS) {
                if (server.overworld().getEntity(mobId) instanceof LivingEntity mob) {
                    line.append(String.format(" [%s%s: vida %.0f en (%.1f, %.1f)]", mob.getType().getDescription().getString(),
                            mob.isBaby() ? " cría" : "", mob.getHealth(), mob.getX(), mob.getZ()));
                }
            }
            ComfysCombat.LOGGER.info("[DevSpinTest] barrido con dash, {}:{}", when, line);
        });
    }

    private static ItemStack heavySword() {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        ResourceLocation damageId = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "dev_heavy_damage");
        ResourceLocation speedId = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "dev_heavy_speed");
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(damageId, 5.0, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(speedId, -3.0, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build());
        return stack;
    }

    private static void pillar(ServerPlayer p, int dx, int dz, Block block) {
        for (int up = 0; up < 3; up++) {
            p.serverLevel().setBlockAndUpdate(new BlockPos(dx, ground + up, dz), block.defaultBlockState());
        }
    }

    private static void spawnRing(ServerPlayer p) {
        HUSKS.clear();
        ANGLES.clear();
        // Ángulo positivo = a la izquierda del jugador (que mira al sur, +Z): la izquierda es el este (+X)
        for (int angle = 0; angle < 360; angle += 45) {
            double rad = Math.toRadians(angle);
            double x = 0.5 + Math.sin(rad) * 2.2;
            double z = 0.5 + Math.cos(rad) * 2.2;
            Husk husk = EntityType.HUSK.create(p.serverLevel());
            if (husk == null) {
                continue;
            }
            husk.moveTo(x, ground, z, 0.0f, 0.0f);
            husk.setNoAi(true);
            husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
            husk.setHealth(1000.0f);
            husk.setPersistenceRequired();
            p.serverLevel().addFreshEntity(husk);
            HUSKS.add(husk.getId());
            ANGLES.add(angle > 180 ? angle - 360 : angle);
        }
    }

    private static void respawnRing(ServerPlayer p) {
        for (int huskId : HUSKS) {
            if (p.serverLevel().getEntity(huskId) != null) {
                p.serverLevel().getEntity(huskId).discard();
            }
        }
        spawnRing(p);
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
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
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevSpinTest] {}", message.getString()));
    }
}
