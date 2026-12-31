package com.comfyghoster.comfysanimations.client;

import java.io.File;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-sostener.txt):
//  1. El jugador entra en un macizo de hierba alta y se QUEDA QUIETO dentro: la mano tiene que entrar, quedarse apartando la planta (sin
//     repetir el gesto) y la planta moverse de verdad (con Comfy's Atmosphere). Capturas a lo largo del tiempo en tercera y primera persona
//     y el estado de las manos en el registro ([DevHoldTest])
//  2. Andar y correr por un pasillo vacío (el balanceo del cuerpo)
//  3. Con una antorcha en la segunda mano: el retrato del HUD y el muñeco del inventario de Comfy's HUD (si está)
// Capturas: run/screenshots/sostener-*.png
public final class DevHoldTest {
    private static final String WORLD = "comfysanimations-sostener";
    private static int ticks = -1;
    private static int stopAt = -1;
    private static BlockPos base;

    private DevHoldTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysanimations-sostener.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        var p = mc.player;
        var server = mc.getSingleplayerServer();
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 40 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 15 && server != null) {
            base = p.blockPosition();
            BlockPos b = base;
            server.execute(() -> build(server.overworld(), b));
        }
        // 1. Entrar andando en la hierba (tercera persona de frente) y quedarse quieto dentro
        if (t == 40) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            place(mc, 3.0);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        if (t == 46) {
            mc.options.keyUp.setDown(true);
        }
        if (t > 46 && stopAt < 0 && base != null && p.getZ() >= base.getZ() + 7.7) {
            mc.options.keyUp.setDown(false);
            stopAt = t;
        }
        if (stopAt > 0) {
            int s = t - stopAt;
            if (s % 10 == 0 && s <= 260) {
                log(mc, "quieto+" + s);
            }
            // (comparación: sin el gesto un rato, para ver la planta en su sitio, y se vuelve a encender)
            if (s == 50) {
                com.comfyghoster.comfysanimations.Config.FOLIAGE_SWEEP.set(false);
            }
            if (s == 95) {
                com.comfyghoster.comfysanimations.Config.FOLIAGE_SWEEP.set(true);
            }
            if (s == 4 || s == 20 || s == 45 || s == 80 || s == 120) {
                shot(mc, "3p-quieto-" + s);
            }
            if (s == 125) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            if (s == 135 || s == 150) {
                shot(mc, "3pb-quieto-" + s);
            }
            if (s == 152) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            if (s == 160 || s == 185 || s == 215) {
                shot(mc, "fp-quieto-" + s);
            }
            // Sale de la hierba andando (en primera persona): la mano suelta la planta y baja
            if (s == 220) {
                mc.options.keyUp.setDown(true);
            }
            if (s >= 222 && s <= 250 && s % 4 == 0) {
                shot(mc, "fp-sale-" + s);
            }
            if (s == 250) {
                mc.options.keyUp.setDown(false);
            }
            // 2. Andar y correr (de espaldas, tercera persona)
            if (s == 262) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                place(mc, 20.0);
            }
            if (s == 266) {
                mc.options.keyUp.setDown(true);
            }
            if (s >= 280 && s <= 300 && s % 2 == 0) {
                shot(mc, "andar-" + s);
            }
            if (s == 302) {
                p.setSprinting(true);
                mc.options.keySprint.setDown(true);
            }
            if (s >= 315 && s <= 335 && s % 2 == 0) {
                shot(mc, "correr-" + s);
            }
            if (s == 336) {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                p.setSprinting(false);
            }
            // 3. Antorcha en la segunda mano: el retrato del HUD (Pack) y el inventario
            if (s == 345) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                place(mc, 20.0);
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
            }
            if (s == 375) {
                shot(mc, "antorcha-hud");
                ComfysAnimations.LOGGER.info("[DevHoldTest] antorcha: {}", TorchLight.debug(p));
            }
            if (s == 380) {
                mc.setScreen(new InventoryScreen(p));
            }
            if (s == 400) {
                shot(mc, "antorcha-inventario");
                ComfysAnimations.LOGGER.info("[DevHoldTest] pantalla: {}", mc.screen == null ? "-" : mc.screen.getClass().getName());
            }
            if (s == 405) {
                mc.setScreen(null);
            }
            if (s == 415 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    // Lleva al jugador al pasillo (mirando al sur, +Z), a dz bloques del principio
    private static void place(Minecraft mc, double dz) {
        var server = mc.getSingleplayerServer();
        if (server == null || base == null) {
            return;
        }
        BlockPos b = base;
        server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> sp.teleportTo(server.overworld(), b.getX() + 0.5, b.getY(),
                b.getZ() + 0.5 + dz, 0.0f, 5.0f)));
        mc.player.setYRot(0.0f);
        mc.player.setXRot(5.0f);
    }

    private static void log(Minecraft mc, String when) {
        var p = mc.player;
        float[] r = FoliageSweep.sweep(p, true, 1.0f);
        float[] l = FoliageSweep.sweep(p, false, 1.0f);
        ComfysAnimations.LOGGER.info("[DevHoldTest] {} z={} densidad={} derecha peso={} progreso={} | izquierda peso={} progreso={}", when,
                String.format("%.2f", p.getZ() - base.getZ()), String.format("%.2f", FoliageSweep.density(p)), String.format("%.2f", r[0]),
                String.format("%.2f", r[1]), String.format("%.2f", l[0]), String.format("%.2f", l[1]));
    }

    // Un macizo de hierba alta de 3x3 (z 7-9) y, más allá, un pasillo vacío para andar y correr
    private static void build(ServerLevel level, BlockPos b) {
        for (int x = -6; x <= 6; x++) {
            for (int z = -1; z <= 80; z++) {
                for (int y = 0; y <= 3; y++) {
                    level.setBlock(b.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(b.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            }
        }
        // (un pasillo: hierba alta a los dos lados del camino, para ver al jugador y la planta que aparta)
        for (int z = 6; z <= 10; z++) {
            for (int x : new int[] { -1, 1 }) {
                DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), b.offset(x, 0, z), 2);
            }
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "sostener-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.info("[DevHoldTest] {}", message.getString()));
    }
}
