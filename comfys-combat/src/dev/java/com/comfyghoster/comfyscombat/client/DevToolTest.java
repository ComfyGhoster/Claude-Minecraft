package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-herramientas.txt. Prueba los golpes con herramientas
// (ToolSwing / ToolSwings): para cada caso pica un bloque (o usa la herramienta sobre él) como lo haría Minecraft con el botón pulsado, y
// saca fotos de lado, de frente y en primera persona en varios momentos del ciclo (run/screenshots/comfyscombat-herr-*.png).
// En el registro ("[DevToolTest]") apunta cada foto con el golpe y su fase, y cada bloque roto con el número de golpes que llevaba (para
// ver que el golpe cae cuando se rompe). Con el archivo run/comfyscombat-herramientas-solo.txt que contiene un nombre de caso, solo ese
public final class DevToolTest {
    private static final String WORLD = "comfyscombat-herramientas";
    // Un caso: nombre, lo de la mano principal y la otra, el bloque, dónde (delante a la altura de los ojos, o en el suelo) y si es usar
    private record Case(String name, Item main, Item off, Block block, boolean floor, boolean use) {
    }

    private static final List<Case> CASES = new ArrayList<>();
    private static int ticks = -1;
    private static int caseIndex = -1;
    private static int caseTick;
    // 0 = de espaldas a la cámara pero girado de perfil, 1 = de frente, 2 = primera persona
    private static int view;
    private static BlockPos target;
    private static Block targetBlock;
    private static int lastBreakTick;

    private DevToolTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        CASES.add(new Case("espada-hojas", Items.IRON_SWORD, Items.AIR, Blocks.OAK_LEAVES, false, false));
        CASES.add(new Case("espada-piedra", Items.IRON_SWORD, Items.AIR, Blocks.STONE, false, false));
        CASES.add(new Case("pico-dos-manos", Items.IRON_PICKAXE, Items.AIR, Blocks.STONE, false, false));
        CASES.add(new Case("pico-antorcha", Items.IRON_PICKAXE, Items.TORCH, Blocks.STONE, false, false));
        CASES.add(new Case("pico-pan", Items.IRON_PICKAXE, Items.BREAD, Blocks.STONE, false, false));
        CASES.add(new Case("pico-escudo", Items.IRON_PICKAXE, Items.SHIELD, Blocks.STONE, false, false));
        CASES.add(new Case("pico-tierra", Items.IRON_PICKAXE, Items.AIR, Blocks.DIRT, false, false));
        CASES.add(new Case("pico-obsidiana-madera", Items.WOODEN_PICKAXE, Items.AIR, Blocks.OBSIDIAN, false, false));
        CASES.add(new Case("hacha-tronco", Items.IRON_AXE, Items.AIR, Blocks.OAK_LOG, false, false));
        CASES.add(new Case("hacha-piedra", Items.IRON_AXE, Items.AIR, Blocks.STONE, false, false));
        CASES.add(new Case("pala-tierra", Items.IRON_SHOVEL, Items.AIR, Blocks.DIRT, true, false));
        CASES.add(new Case("pala-tierra-antorcha", Items.IRON_SHOVEL, Items.TORCH, Blocks.DIRT, true, false));
        CASES.add(new Case("pala-piedra", Items.IRON_SHOVEL, Items.AIR, Blocks.STONE, false, false));
        CASES.add(new Case("azada-heno", Items.IRON_HOE, Items.AIR, Blocks.HAY_BLOCK, false, false));
        CASES.add(new Case("azada-piedra", Items.IRON_HOE, Items.AIR, Blocks.STONE, false, false));
        CASES.add(new Case("tridente-piedra", Items.TRIDENT, Items.AIR, Blocks.STONE, false, false));
        CASES.add(new Case("usar-azada-arar", Items.IRON_HOE, Items.AIR, Blocks.GRASS_BLOCK, true, true));
        CASES.add(new Case("usar-pala-camino", Items.IRON_SHOVEL, Items.AIR, Blocks.GRASS_BLOCK, true, true));
        CASES.add(new Case("usar-hacha-descortezar", Items.IRON_AXE, Items.AIR, Blocks.OAK_LOG, false, true));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfyscombat-herramientas.txt").exists()) {
                ticks = 0;
                File only = new File(mc.gameDirectory, "comfyscombat-herramientas-solo.txt");
                if (only.exists()) {
                    try {
                        String name = java.nio.file.Files.readString(only.toPath()).trim();
                        CASES.removeIf(c -> !c.name.equals(name));
                    } catch (java.io.IOException e) {
                        // (todos)
                    }
                }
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
        java.util.UUID id = player.getUUID();
        if (t == 5) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.setInvulnerable(true);
            });
            mc.options.hideGui = true;
        }
        if (t < 20) {
            return;
        }
        if (caseIndex < 0 || caseTick >= caseLength()) {
            caseIndex++;
            caseTick = 0;
            if (caseIndex >= CASES.size()) {
                finish(mc, player);
                return;
            }
            setup(mc, player, server, id, CASES.get(caseIndex));
            return;
        }
        Case c = CASES.get(caseIndex);
        caseTick++;
        // La vista: de perfil los primeros 52 ticks, de frente hasta 76, en primera persona hasta el final
        int newView = caseTick < 52 ? 0 : caseTick < 76 ? 1 : 2;
        if (newView != view) {
            view = newView;
            mc.options.setCameraType(view == 0 ? CameraType.THIRD_PERSON_BACK : view == 1 ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
            // (de frente, el bloque delante taparía al jugador: se pica el mismo bloque, pero en el suelo)
            moveTarget(server, id, player, c, view == 1 || c.floor);
            // (unos ticks sin picar, hasta que el bloque nuevo llega del servidor)
            pauseUntil = caseTick + 4;
        }
        aimAt(player, c);
        // Los primeros ticks de cada caso, quieto (así la animación del caso anterior acaba y esta empieza de cero)
        if (caseTick < 12) {
            mc.options.keyAttack.setDown(false);
            return;
        }
        if (view == 0) {
            // (el cuerpo girado 90°: la cámara de detrás lo ve de perfil; la mirada sigue en el bloque)
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        // El bloque, de vuelta si se rompió (para seguir picando)
        if (mc.level.getBlockState(target).isAir() && caseTick - lastBreakTick > 2) {
            log(String.format("%s: bloque roto en el tick %d (%d ticks desde el anterior), golpes de la animación=%d, %s", c.name, caseTick,
                    caseTick - lastBreakTick, ToolSwing.impacts(player), ToolSwing.debug(player)));
            lastBreakTick = caseTick;
            onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(target, targetBlock.defaultBlockState()));
        }
        if (c.use) {
            // Usar cada 24 ticks (con el bloque de vuelta antes)
            int k = caseTick % 24;
            if (k == 2) {
                onServer(server, id, p -> p.serverLevel().setBlockAndUpdate(target, targetBlock.defaultBlockState()));
            }
            mc.options.keyUse.setDown(k >= 4 && k <= 6);
            if (k == 5 && mc.hitResult instanceof BlockHitResult hit && mc.gameMode != null) {
                var result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
                if (result.shouldSwing()) {
                    player.swing(InteractionHand.MAIN_HAND);
                }
            }
            if (k == 6 || k == 7 || k == 8 || k == 9 || k == 11 || k == 13) {
                shot(mc, player, c, k);
            }
        } else {
            // Picar como Minecraft con el botón pulsado
            // (con la ventana activa, Minecraft ya pica solo con el botón pulsado; si se llamara también aquí, picaría dos veces por tick)
            mc.options.keyAttack.setDown(caseTick >= pauseUntil);
            // (sin la ventana activa, Minecraft no "agarra" el ratón y deja de picar cada tick: se le dice que sí, como al jugar)
            grabMouse(mc);
            if (mc.hitResult instanceof BlockHitResult hit && mc.gameMode != null && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                // (como Minecraft con el botón pulsado: siempre "seguir picando", que respeta la espera de 5 ticks entre bloques y empieza
                // el siguiente solo)
                if (caseTick >= pauseUntil && (mc.screen != null || !mc.mouseHandler.isMouseGrabbed())
                        && mc.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection())) {
                    player.swing(InteractionHand.MAIN_HAND);
                }
            }
            // Fotos: de perfil un ciclo entero tick a tick, de frente y en primera persona cada 2 ticks
            if ((view == 0 && caseTick >= 30 && caseTick <= 44) || (view == 1 && caseTick >= 62 && caseTick % 2 == 0)
                    || (view == 2 && caseTick >= 86 && caseTick % 2 == 0)) {
                shot(mc, player, c, caseTick);
            }
        }
    }

    private static int pauseUntil;

    private static void grabMouse(Minecraft mc) {
        try {
            java.lang.reflect.Field f = net.minecraft.client.MouseHandler.class.getDeclaredField("mouseGrabbed");
            f.setAccessible(true);
            f.setBoolean(mc.mouseHandler, true);
        } catch (ReflectiveOperationException e) {
            log("no se pudo agarrar el ratón: " + e);
        }
    }

    private static int caseLength() {
        return 100;
    }

    private static void setup(Minecraft mc, LocalPlayer player, MinecraftServer server, java.util.UUID id, Case c) {
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        view = 0;
        lastBreakTick = 0;
        pauseUntil = 0;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        int y = (int) Math.floor(player.getY());
        BlockPos old = target;
        Block oldBlock = targetBlock;
        target = c.floor ? new BlockPos(0, y - 1, 2) : new BlockPos(0, y + 1, 2);
        targetBlock = c.block;
        log("---- caso " + c.name);
        onServer(server, id, p -> {
            if (old != null) {
                // (lo de antes: el suelo vuelve a ser hierba; delante, aire)
                p.serverLevel().setBlockAndUpdate(old, old.getY() < y ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            p.serverLevel().setBlockAndUpdate(new BlockPos(0, y - 1, 2), Blocks.GRASS_BLOCK.defaultBlockState());
            p.serverLevel().setBlockAndUpdate(target, c.block.defaultBlockState());
            p.teleportTo(p.serverLevel(), 0.5, y, 0.5, 0.0f, 10.0f);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.main));
            p.setItemInHand(InteractionHand.OFF_HAND, c.off == Items.AIR ? ItemStack.EMPTY : new ItemStack(c.off));
        });
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(c.main));
        player.setItemInHand(InteractionHand.OFF_HAND, c.off == Items.AIR ? ItemStack.EMPTY : new ItemStack(c.off));
        player.setDeltaMovement(Vec3.ZERO);
        if (oldBlock == null) {
            log("inicio");
        }
    }

    // Pone el bloque del caso delante a la altura de los ojos o en el suelo (y quita el de antes)
    private static void moveTarget(MinecraftServer server, java.util.UUID id, LocalPlayer player, Case c, boolean floor) {
        int y = (int) Math.floor(player.getY());
        BlockPos old = target;
        BlockPos now = floor ? new BlockPos(0, y - 1, 2) : new BlockPos(0, y + 1, 2);
        if (now.equals(old)) {
            return;
        }
        target = now;
        onServer(server, id, p -> {
            p.serverLevel().setBlockAndUpdate(old, old.getY() < y ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
            p.serverLevel().setBlockAndUpdate(now, c.block.defaultBlockState());
        });
    }

    private static void aimAt(LocalPlayer player, Case c) {
        Vec3 center = Vec3.atCenterOf(target);
        // (en el suelo, a la cara de arriba)
        boolean floor = target.getY() < player.getY();
        Vec3 point = floor ? center.add(0.0, 0.45, 0.0) : center.add(0.0, 0.0, -0.45);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, point);
        player.xRotO = player.getXRot();
        player.yRotO = player.getYRot();
    }

    private static void shot(Minecraft mc, LocalPlayer player, Case c, int k) {
        String v = view == 0 ? "lado" : view == 1 ? "frente" : "1p";
        String name = c.name + "-" + v + "-" + String.format("%03d", k);
        log(name + ": " + ToolSwing.debug(player));
        Screenshot.grab(mc.gameDirectory, "comfyscombat-herr-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }

    private static void finish(Minecraft mc, LocalPlayer player) {
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        mc.options.hideGui = false;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        log("fin");
        if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    private static void log(String text) {
        ComfysCombat.LOGGER.info("[DevToolTest] {}", text);
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, Consumer<ServerPlayer> action) {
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
        rules.getRule(GameRules.RULE_DOBLOCKDROPS).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
