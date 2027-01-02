package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe run/comfyscombat-combosherramienta.txt.
// Prueba los combos de PICO, PALA, AZADA y del ESCUDO EN LA MANO (con "la puerta"), golpe a golpe, contra un husk quieto, con fotos de lado,
// de tres cuartos (una cámara aparte, colocada a un lado: el jugador mira de verdad al husk) y en primera persona. Al final, PICA un bloque
// con el pico para ver las dos manos en el mango (TwoHandGrip). Fotos en run/screenshots/comfyscombat-ch-*.png; datos en logs/latest.log
// ("[DevToolComboTest]": la vida del husk antes y después de cada combo, sus efectos tras la puerta y el agarre)
public final class DevToolComboTest {
    private static final String WORLD = "comfyscombat-combosherramienta";
    private static final String MARKER = "comfyscombat-combosherramienta.txt";
    // El jugador en (0.5, 0.5) mirando al este (x+); el husk delante
    private static final double PX = 0.5;
    private static final double PZ = 0.5;
    private static final float FACING = -90.0f;
    private static final double DUMMY_X = 3.0;
    private static int ticks = -1;
    private static volatile int dummyId = -1;
    private static ArmorStand camera;
    private static String view = "lado";

    private record Segment(Item item, Combo combo, String view) {
    }

    private static final List<Segment> SEGMENTS = new ArrayList<>();
    // Tick -> lo que pasa
    private static final Map<Integer, Runnable> PLAN = new HashMap<>();
    private static int miningAt;
    private static final String MARKER_DENSE = "comfyscombat-combosherramienta-1p.txt";
    private static boolean dense;
    private static boolean book;
    private static boolean water;

    private DevToolComboTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // Modo minado (run/comfyscombat-combosherramienta-1p.txt): sin combos, solo primera persona minando sin soltar el clic con cada
        // herramienta (pico en piedra, hacha en un tronco, pala en tierra, azada en hierba), con una foto por tick
        dense = new File(MARKER_DENSE).exists();
        // (run/comfyscombat-libro.txt: solo los combos del Atlas de Comfy's Atlas, y al final, el libro volando, en el suelo y recogido)
        book = new File("comfyscombat-libro.txt").exists();
        if (book) {
            SEGMENTS.add(new Segment(null, Combo.BOOK_LESSON, "1p"));
            SEGMENTS.add(new Segment(null, Combo.BOOK_CHAPTERS, "1p"));
            SEGMENTS.add(new Segment(null, Combo.BOOK_LESSON, "lado"));
            SEGMENTS.add(new Segment(null, Combo.BOOK_SLAM, "34"));
            SEGMENTS.add(new Segment(null, Combo.BOOK_LESSON, "1p"));
            SEGMENTS.add(new Segment(null, Combo.BOOK_THE_END, "lado"));
        } else if (water = new File("comfyscombat-agua.txt").exists()) {
            // (run/comfyscombat-agua.txt: los mismos golpes flotando, y nadando en la superficie con "nada")
            SEGMENTS.add(new Segment(Items.DIAMOND_SWORD, Combo.drawable(com.comfyghoster.comfyscombat.Weapons.Weapon.SWORD).get(0), "lado"));
            SEGMENTS.add(new Segment(Items.AIR, Combo.byId(Strike.combosOf(Strike.Kind.FIST, Strike.Style.DEFAULT, false)[0]), "lado"));
            SEGMENTS.add(new Segment(Items.DIAMOND_SWORD, Combo.drawable(com.comfyghoster.comfyscombat.Weapons.Weapon.SWORD).get(0), "nada"));
            SEGMENTS.add(new Segment(Items.AIR, Combo.byId(Strike.combosOf(Strike.Kind.FIST, Strike.Style.DEFAULT, false)[0]), "nada"));
        } else if (!dense) {
        SEGMENTS.add(new Segment(Items.IRON_PICKAXE, Combo.PICK_MINER, "lado"));
        SEGMENTS.add(new Segment(Items.IRON_PICKAXE, Combo.PICK_DRILL, "34"));
        SEGMENTS.add(new Segment(Items.IRON_PICKAXE, Combo.PICK_MINER, "1p"));
        SEGMENTS.add(new Segment(Items.IRON_SHOVEL, Combo.SHOVEL_PUSHER, "lado"));
        SEGMENTS.add(new Segment(Items.IRON_SHOVEL, Combo.SHOVEL_DIGGER, "34"));
        SEGMENTS.add(new Segment(Items.IRON_HOE, Combo.HOE_HARVEST, "lado"));
        SEGMENTS.add(new Segment(Items.IRON_HOE, Combo.HOE_REAPER, "34"));
        SEGMENTS.add(new Segment(Items.SHIELD, Combo.SHIELD_SMASH, "lado"));
        SEGMENTS.add(new Segment(Items.SHIELD, Combo.SHIELD_SMASH, "34"));
        SEGMENTS.add(new Segment(Items.SHIELD, Combo.SHIELD_SMASH, "1p"));
        }
        int at = 30;
        for (Segment s : SEGMENTS) {
            final Segment seg = s;
            PLAN.put(at, () -> startSegment(seg));
            at += 14;
            for (int step = 0; step < s.combo.length(); step++) {
                final int st = step;
                Strike strike = Strike.of(s.combo.id, step);
                PLAN.put(at, () -> strike(seg, st));
                String name = s.combo.name().toLowerCase() + "-" + s.view + "-" + (step + 1) + "-" + strike.name().toLowerCase();
                int span = Strike.isLast(s.combo.id, step) ? strike.length : strike.impact + 2;
                if (dense) {
                    for (int k = 1; k <= span; k++) {
                        final String n = name + "-t" + (k < 10 ? "0" : "") + k;
                        PLAN.put(at + k, () -> {
                            shot(n);
                            ComfysCombat.LOGGER.info("[DevToolComboTest] {}: {}", n, TwoHandGrip.debug(mc().player));
                        });
                    }
                } else if (strike == Strike.SHIELD_DOOR) {
                    // (la puerta, fotograma a fotograma: subir, arriba, estampar, astillas)
                    for (int k = 2; k <= strike.impact + 6; k += 2) {
                        final String n = name + "-t" + (k < 10 ? "0" : "") + k;
                        PLAN.put(at + k, () -> shot(n));
                    }
                } else {
                    final String a = name + "-a";
                    final String b = name + "-b";
                    PLAN.put(at + Math.max(1, strike.impact - 3), () -> shot(a));
                    PLAN.put(at + strike.impact, () -> shot(b));
                }
                // (con el libro, al ritmo que acepta el servidor, contando con la pausa de cada impacto)
                at += Strike.isLast(s.combo.id, step) ? strike.length + 10 : book ? strike.chainTick() + 6 : strike.impact + 2;
            }
            final Segment done = s;
            PLAN.put(at, () -> endSegment(done));
            at += 6;
        }
        if (water) {
            PLAN.put(at + 5, () -> mc().stop());
            at += 1000;
        }
        if (book) {
            // (donde acaba el libro lanzado y si vuelve a las manos al ir a por él)
            int from = at - 6 - Strike.BOOK_TOSS.length - 10;
            for (int k = 8; k <= 20; k += 3) {
                final int n = k;
                PLAN.put(from + k + 1, () -> shot("libro-vuelo-" + (n < 10 ? "0" : "") + n));
            }
            PLAN.put(at + 50, () -> {
                shot("libro-suelo");
                onServer(p -> {
                    for (var e : p.serverLevel().getEntitiesOfClass(com.comfyghoster.comfyscombat.ThrownMace.class, p.getBoundingBox().inflate(40))) {
                        ComfysCombat.LOGGER.info("[DevToolComboTest] libro en el suelo={} es libro={} mano={} a {} bloques", e.isResting(), e.isBook(), p.getMainHandItem(), e.distanceTo(p));
                        p.teleportTo(p.serverLevel(), e.getX(), e.getY(), e.getZ(), FACING, 8.0f);
                    }
                });
            });
            PLAN.put(at + 75, () -> {
                onServer(p -> ComfysCombat.LOGGER.info("[DevToolComboTest] recogido: mano={} quedan={}", p.getMainHandItem(),
                        p.serverLevel().getEntitiesOfClass(com.comfyghoster.comfyscombat.ThrownMace.class, p.getBoundingBox().inflate(40)).size()));
                shot("libro-recogido");
            });
            PLAN.put(at + 82, () -> mc().stop());
            at += 1000;
        }
        miningAt = at;
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static void tick() {
        Minecraft mc = mc();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, MARKER).exists()) {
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
        if (t == 5) {
            onServer(p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), PX, p.getY(), PZ, FACING, 10.0f);
                p.setInvulnerable(true);
                // (el bloque que deja la prueba de picar)
                p.serverLevel().setBlockAndUpdate(new BlockPos(2, p.blockPosition().getY(), 0), Blocks.AIR.defaultBlockState());
            });
            mc.options.hideGui = true;
            player.setYRot(FACING);
            player.setXRot(10.0f);
        }
        if (water) {
            if (t == 6) {
                onServer(p -> {
                    BlockPos at = p.blockPosition();
                    for (BlockPos b : BlockPos.betweenClosed(at.offset(-8, 0, -8), at.offset(24, 5, 8))) {
                        boolean edge = b.getX() == at.getX() - 8 || b.getX() == at.getX() + 24 || Math.abs(b.getZ() - at.getZ()) == 8;
                        p.serverLevel().setBlock(b, (edge ? Blocks.GLASS : Blocks.WATER).defaultBlockState(), 2);
                    }
                    p.teleportTo(p.serverLevel(), PX, at.getY() + 4.6, PZ, FACING, 8.0f);
                });
            }
            mc.options.keyUp.setDown("nada".equals(view));
            mc.options.keySprint.setDown("nada".equals(view));
        }
        if (t == 9) {
            // (fuera lo que quedó guardado en el mundo de otras veces: muñecos, que se llevaban los golpes, y el agua)
            onServer(p -> {
                p.serverLevel().getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(60)).forEach(Husk::discard);
                p.serverLevel().getEntitiesOfClass(com.comfyghoster.comfyscombat.ThrownMace.class, p.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
                if (!water) {
                    BlockPos at = new BlockPos(0, -60, 0);
                    for (BlockPos b : BlockPos.betweenClosed(at.offset(-9, 0, -9), at.offset(25, 11, 9))) {
                        p.serverLevel().setBlock(b, Blocks.AIR.defaultBlockState(), 2);
                    }
                    p.teleportTo(p.serverLevel(), PX, -60.0, PZ, FACING, 8.0f);
                }
            });
        }
        if (t == 12) {
            onServer(p -> dummyId = spawn(p, DUMMY_X, p.getY(), PZ));
        }
        // (mira siempre al husk)
        if (t > 5 && t < miningAt) {
            player.setYRot(FACING);
            player.setXRot(8.0f);
        }
        placeCamera(mc, player);
        Runnable step = PLAN.get(t);
        if (step != null) {
            step.run();
        }
        if (t >= miningAt) {
            mining(mc, player, t - miningAt);
        }
    }

    // (sin objeto: el Atlas. Se busca ahora y no al arrancar, que aún no está registrado)
    private static Item item(Segment s) {
        return s.item != null ? s.item : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"));
    }

    private static void startSegment(Segment s) {
        Minecraft mc = mc();
        LocalPlayer player = mc.player;
        view = s.view;
        onServer(p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item(s)));
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.getCooldowns().removeCooldown(item(s));
            p.teleportTo(p.serverLevel(), PX, p.getY(), PZ, FACING, 8.0f);
            if (p.serverLevel().getEntity(dummyId) instanceof LivingEntity dummy) {
                dummy.removeAllEffects();
                dummy.setHealth(dummy.getMaxHealth());
                dummy.teleportTo(DUMMY_X, p.getY(), PZ);
            }
        });
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item(s)));
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.getCooldowns().removeCooldown(item(s));
        // (modo denso con run/comfyscombat-sinagarre.txt: los combos sin el agarre a dos manos, para comparar)
        if (dense) {
            com.comfyghoster.comfyscombat.Config.TWO_HAND_GRIP.set(!new File("comfyscombat-sinagarre.txt").exists());
        }
        log("empieza " + s.combo + " con " + item(s) + " (" + s.view + ")");
    }

    private static void strike(Segment s, int step) {
        onServer(p -> {
            if (p.serverLevel().getEntity(dummyId) instanceof LivingEntity dummy) {
                dummy.teleportTo(book ? 2.1 : DUMMY_X, p.getY(), PZ);
            }
            p.teleportTo(p.serverLevel(), PX, p.getY(), PZ, FACING, 8.0f);
        });
        ComfysCombat.LOGGER.info("[DevToolComboTest] golpe {} paso {} ({})", s.combo, step, Strike.of(s.combo.id, step));
        FistController.devStrike(mc().player, s.combo.id, step);
        if (book) {
            int at = Strike.of(s.combo.id, step).impact + 1;
            PLAN.put(ticks + at, () -> onServer(p -> ComfysCombat.LOGGER.info("[DevToolComboTest] servidor: jugador {} suelo={} mira {}/{} husk {}", p.position(), p.onGround(), p.getYRot(), p.getXRot(),
                    p.serverLevel().getEntity(dummyId) instanceof LivingEntity d ? d.position() + " vida " + d.getHealth() : "no")));
        }
    }

    private static void endSegment(Segment s) {
        MinecraftServer server = mc().getSingleplayerServer();
        server.execute(() -> {
            if (server.overworld().getEntity(dummyId) instanceof LivingEntity dummy) {
                ComfysCombat.LOGGER.info("[DevToolComboTest] fin de {}: husk vida={}/{} lentitud={} debilidad={}", s.combo, dummy.getHealth(),
                        dummy.getMaxHealth(), dummy.getEffect(MobEffects.MOVEMENT_SLOWDOWN), dummy.getEffect(MobEffects.WEAKNESS));
            }
            ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
            if (p != null) {
                ItemStack main = p.getMainHandItem();
                ComfysCombat.LOGGER.info("[DevToolComboTest] {}: durabilidad {}/{} en espera={}", main.getItem(), main.getMaxDamage() - main.getDamageValue(),
                        main.getMaxDamage(), p.getCooldowns().isOnCooldown(main.getItem()));
            }
        });
    }

    // ---- Picar un bloque con el pico (las dos manos en el mango): de lado, de tres cuartos y en primera persona
    private static void mining(Minecraft mc, LocalPlayer player, int m) {
        int y = player.blockPosition().getY();
        BlockPos block = new BlockPos(2, y, 0);
        if (m == 0) {
            onServer(p -> {
                if (p.serverLevel().getEntity(dummyId) instanceof LivingEntity dummy) {
                    dummy.discard();
                }
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                p.teleportTo(p.serverLevel(), PX, p.getY(), PZ, FACING, 40.0f);
                p.serverLevel().setBlockAndUpdate(block, Blocks.OBSIDIAN.defaultBlockState());
            });
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            view = "lado";
        }
        if (m > 0) {
            player.setYRot(FACING);
            player.setXRot(40.0f);
        }
        if (dense) {
            miningDense(mc, player, m, block);
            return;
        }
        {
        if (m == 40) {
            view = "34";
        }
        if (m == 80) {
            view = "1p";
        }
        }
        boolean on = m >= 8 && m < 120;
        mc.options.keyAttack.setDown(on);
        grabMouse(mc);
        if (on && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && mc.gameMode != null
                && (mc.screen != null || !mc.mouseHandler.isMouseGrabbed())
                && mc.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection())) {
            player.swing(InteractionHand.MAIN_HAND);
        }
        boolean take = dense ? (m >= 20 && m < 47) || (m >= 72 && m < 99) : m % 3 == 0 && ((m >= 20 && m < 38) || (m >= 60 && m < 78) || (m >= 96 && m < 114));
        if (on && take) {
            shot("picar-" + view + (dense ? (m < 60 ? "-agarre-" : "-sinagarre-") : "-") + (m < 100 ? "0" : "") + m);
            ComfysCombat.LOGGER.info("[DevToolComboTest] picando ({}): {} | {}", view, TwoHandGrip.debug(player), ToolSwing.debug(player));
        }
        if (m == 125) {
            mc.options.keyAttack.setDown(false);
            mc.setCameraEntity(player);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            ComfysCombat.LOGGER.info("[DevToolComboTest] terminado");
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    private static final net.minecraft.world.item.Item[] DENSE_TOOLS = { Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL, Items.IRON_HOE };
    private static final net.minecraft.world.level.block.Block[] DENSE_BLOCKS = { Blocks.STONE, Blocks.OAK_LOG, Blocks.DIRT, Blocks.GRASS_BLOCK };
    private static final String[] DENSE_NAMES = { "pico", "hacha", "pala", "azada" };
    private static final int DENSE_PHASE = 120;

    // Minar sin soltar el clic, como el jugador: el bloque roto vuelve a ponerse, así que se repiten el swing y la pausa entre bloques.
    // Cada herramienta: primero de lado en tercera persona y luego en primera persona, para comparar
    private static void miningDense(Minecraft mc, LocalPlayer player, int m, BlockPos block) {
        int tool = m / DENSE_PHASE;
        int q = m % DENSE_PHASE;
        view = q < DENSE_PHASE / 2 ? "lado" : "1p";
        if (tool >= DENSE_TOOLS.length) {
            mc.options.keyAttack.setDown(false);
            mc.options.hideGui = false;
            ComfysCombat.LOGGER.info("[DevToolComboTest] terminado");
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            return;
        }
        final net.minecraft.world.item.Item item = DENSE_TOOLS[tool];
        final net.minecraft.world.level.block.Block target = DENSE_BLOCKS[tool];
        if (q == 0) {
            onServer(p -> {
                if (p.serverLevel().getEntity(dummyId) instanceof LivingEntity dummy) {
                    dummy.discard();
                }
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                p.teleportTo(p.serverLevel(), PX, p.getY(), PZ, FACING, 40.0f);
                p.serverLevel().setBlockAndUpdate(block, target.defaultBlockState());
            });
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        } else {
            onServer(p -> {
                if (p.serverLevel().getBlockState(block).isAir()) {
                    p.serverLevel().setBlockAndUpdate(block, target.defaultBlockState());
                }
            });
        }
        player.setYRot(FACING);
        player.setXRot(40.0f);
        boolean on = q >= 8 && q < DENSE_PHASE - 4;
        mc.options.keyAttack.setDown(on);
        grabMouse(mc);
        if (on && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && mc.gameMode != null
                && (mc.screen != null || !mc.mouseHandler.isMouseGrabbed())
                && mc.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection())) {
            player.swing(InteractionHand.MAIN_HAND);
        }
        if (on && ((q >= 20 && q < 50) || (q >= 80 && q < 110))) {
            String n = "minar-" + DENSE_NAMES[tool] + "-" + view + "-" + (q < 100 ? "0" : "") + q;
            shot(n);
            ComfysCombat.LOGGER.info("[DevToolComboTest] {}: {} | {}", n, TwoHandGrip.debug(player), ToolSwing.debug(player));
        }
    }

    // La cámara: "lado" = una cámara aparte a la izquierda del jugador (se ve el brazo del mango y el husk); "34" = de tres cuartos por
    // delante; "1p" = la primera persona de siempre
    private static void placeCamera(Minecraft mc, LocalPlayer player) {
        if (ticks < 20) {
            return;
        }
        if (ticks >= miningAt) {
            // (picando: la cámara tiene que ser el propio jugador, porque Minecraft apunta al bloque desde la cámara. Para verlo de lado,
            // cámara de detrás y el CUERPO girado 90 o 45 grados, como en DevToolPoseTest: la mirada sigue clavada en el bloque)
            if (mc.getCameraEntity() != player) {
                mc.setCameraEntity(player);
            }
            boolean firstPerson = "1p".equals(view);
            mc.options.setCameraType(firstPerson ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            mc.options.hideGui = !firstPerson;
            if (!firstPerson) {
                player.yBodyRot = player.getYRot() - ("lado".equals(view) ? 90.0f : 45.0f);
                player.yBodyRotO = player.yBodyRot;
                player.yHeadRot = player.yBodyRot;
                player.yHeadRotO = player.yBodyRot;
            }
            return;
        }
        if ("1p".equals(view)) {
            if (mc.getCameraEntity() != player) {
                mc.setCameraEntity(player);
            }
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            return;
        }
        mc.options.hideGui = true;
        if (camera == null || camera.level() != mc.level) {
            camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            camera.setInvisible(true);
        }
        double cx;
        double cz;
        double cy = player.getY() + 0.25;
        if ("34".equals(view)) {
            cx = PX + 3.4;
            cz = PZ - 3.0;
        } else {
            cx = PX + 1.2;
            cz = PZ - 4.4;
        }
        double tx = PX + 1.1;
        double ty = player.getY() + 1.1;
        double tz = PZ;
        double dx = tx - cx;
        double dz = tz - cz;
        double dy = ty - (cy + camera.getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        camera.moveTo(cx, cy, cz, yaw, pitch);
        camera.setOldPosAndRot();
        camera.setYHeadRot(yaw);
        camera.yHeadRotO = yaw;
        if (mc.getCameraEntity() != camera) {
            mc.setCameraEntity(camera);
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    private static void grabMouse(Minecraft mc) {
        try {
            java.lang.reflect.Field f = net.minecraft.client.MouseHandler.class.getDeclaredField("mouseGrabbed");
            f.setAccessible(true);
            f.setBoolean(mc.mouseHandler, true);
        } catch (ReflectiveOperationException e) {
            log("no se pudo agarrar el ratón: " + e);
        }
    }

    private static int spawn(ServerPlayer p, double x, double y, double z) {
        Husk husk = EntityType.HUSK.create(p.serverLevel());
        if (husk == null) {
            return -1;
        }
        husk.moveTo(x, y, z, 90.0f, 0.0f);
        husk.setYHeadRot(90.0f);
        husk.setNoAi(true);
        husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200.0);
        husk.setHealth(200.0f);
        husk.setPersistenceRequired();
        p.serverLevel().addFreshEntity(husk);
        return husk.getId();
    }

    private static void log(String when) {
        MinecraftServer server = mc().getSingleplayerServer();
        server.execute(() -> ComfysCombat.LOGGER.info("[DevToolComboTest] {}: husk vida={}", when,
                server.overworld().getEntity(dummyId) instanceof LivingEntity dummy ? dummy.getHealth() : -1.0f));
    }

    private static void onServer(java.util.function.Consumer<ServerPlayer> action) {
        MinecraftServer server = mc().getSingleplayerServer();
        java.util.UUID id = mc().player.getUUID();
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(String name) {
        Minecraft mc = mc();
        Screenshot.grab(mc.gameDirectory, "comfyscombat-ch-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevToolComboTest] {}", message.getString()));
    }
}
