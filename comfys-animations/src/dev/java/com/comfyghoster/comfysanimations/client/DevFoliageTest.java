package com.comfyghoster.comfysanimations.client;

import java.io.File;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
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

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-hierba.txt): un pasillo de hierba alta densa, otro con hierba solo a un
// lado y otro con hojas a la altura de la cara. Se camina por ellos en primera y tercera persona (con y sin espada) y se hacen capturas
// hierba-*.png para ver el gesto de apartar y la alternancia de las manos
public final class DevFoliageTest {
    private static final String WORLD = "comfysanimations-hierba";
    private static int ticks = -1;
    private static BlockPos base;

    private DevFoliageTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfysanimations-hierba.txt").exists()) {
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
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 15 && server != null) {
            base = p.blockPosition();
            BlockPos b = base;
            server.execute(() -> build(server.overworld(), b));
        }
        // Pasada 1: primera persona, manos vacías
        if (t == 30) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            walkFrom(mc, 0);
        }
        if (t == 36) {
            mc.options.keyUp.setDown(true);
        }
        if (t >= 44 && t <= 150 && t % 3 == 0) {
            shot(mc, "fp-" + zone(p) + "-" + t);
        }
        // Pasada 2: primera persona con espada
        if (t == 152) {
            mc.options.keyUp.setDown(false);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            walkFrom(mc, 30);
        }
        if (t == 158) {
            mc.options.keyUp.setDown(true);
        }
        if (t >= 166 && t <= 220 && t % 3 == 0) {
            shot(mc, "fp-espada-" + zone(p) + "-" + t);
        }
        // Pasada 3: tercera persona de frente (con espada)
        if (t == 222) {
            mc.options.keyUp.setDown(false);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            walkFrom(mc, 50);
        }
        if (t == 228) {
            mc.options.keyUp.setDown(true);
        }
        if (t >= 236 && t <= 340 && t % 3 == 0) {
            shot(mc, "3p-" + zone(p) + "-" + t);
        }
        // Pasada 4: tercera persona de espaldas, sin nada
        if (t == 342) {
            mc.options.keyUp.setDown(false);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            walkFrom(mc, 50);
        }
        if (t == 348) {
            mc.options.keyUp.setDown(true);
        }
        if (t >= 356 && t <= 420 && t % 4 == 0) {
            shot(mc, "3pb-" + zone(p) + "-" + t);
        }
        if (t == 422) {
            mc.options.keyUp.setDown(false);
        }
        if (t == 430 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    private static String zone(net.minecraft.client.player.LocalPlayer p) {
        if (base == null) {
            return "?";
        }
        int dz = p.blockPosition().getZ() - base.getZ();
        return dz < 22 ? "denso" : dz < 36 ? "lado" : dz < 48 ? "hojas" : "estrecho";
    }

    // Lleva al jugador al principio de los pasillos (mirando al sur, +Z)
    private static void walkFrom(Minecraft mc, int dz) {
        var server = mc.getSingleplayerServer();
        if (server == null || base == null) {
            return;
        }
        BlockPos b = base;
        server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> sp.teleportTo(server.overworld(), b.getX() + 0.5, b.getY(),
                b.getZ() + 0.5 + dz, 0.0f, 8.0f)));
        mc.player.setYRot(0.0f);
        mc.player.setXRot(8.0f);
    }

    // Los tres pasillos: hierba alta densa a los dos lados (z 3-20), solo a la izquierda (z 24-34) y hojas a la altura de la cara (z 38-46)
    private static void build(ServerLevel level, BlockPos b) {
        for (int x = -4; x <= 4; x++) {
            for (int z = -1; z <= 74; z++) {
                for (int y = 0; y <= 3; y++) {
                    level.setBlock(b.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(b.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            }
        }
        for (int z = 3; z <= 20; z++) {
            for (int x = -2; x <= 2; x++) {
                var plant = (x + z) % 3 == 0 ? Blocks.LARGE_FERN : (x * z) % 7 == 3 ? Blocks.ROSE_BUSH : Blocks.TALL_GRASS;
                DoublePlantBlock.placeAt(level, plant.defaultBlockState(), b.offset(x, 0, z), 2);
            }
        }
        // (izquierda mirando al sur = +X)
        for (int z = 24; z <= 34; z++) {
            DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), b.offset(1, 0, z), 2);
            DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), b.offset(2, 0, z), 2);
        }
        // Pasillo estrecho (z 50-72): hierba alta solo en x = -1 y x = 1, el camino libre (para ver al jugador en tercera persona)
        for (int z = 50; z <= 72; z++) {
            DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), b.offset(1, 0, z), 2);
            DoublePlantBlock.placeAt(level, (z % 3 == 0 ? Blocks.LARGE_FERN : Blocks.TALL_GRASS).defaultBlockState(), b.offset(-1, 0, z), 2);
        }
        for (int z = 38; z <= 46; z++) {
            level.setBlock(b.offset(0, 1, z), Blocks.AIR.defaultBlockState(), 2);
            for (int x : new int[] { -1, 1 }) {
                level.setBlock(b.offset(x, 1, z), Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
                level.setBlock(b.offset(x, 2, z), Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
            }
            level.setBlock(b.offset(0, 2, z), Blocks.AZALEA_LEAVES.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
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
        Screenshot.grab(mc.gameDirectory, "hierba-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.info("[DevFoliageTest] {}", message.getString()));
    }
}

