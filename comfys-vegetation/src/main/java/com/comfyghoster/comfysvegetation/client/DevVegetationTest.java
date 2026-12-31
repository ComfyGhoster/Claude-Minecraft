package com.comfyghoster.comfysvegetation.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysvegetation.ComfysVegetation;
import com.comfyghoster.comfysvegetation.Glide;
import com.comfyghoster.comfysvegetation.VegBlocks;
import com.comfyghoster.comfysvegetation.VegItems;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfysvegetation-planeo.txt): mundo plano en supervivencia.
//  1) la hoja en su hueco; el jugador cae desde lo alto y abre la hoja (como al pulsar G): captura planeando en 3ª persona
//  2) aterriza: la vida no debe bajar
//  3) una flor lanzadora y una planta de hoja grande: captura; se mete en la flor, se agacha, suelta: sale disparado (altura máxima en el
//     log), captura subiendo y flotando con los pétalos; al aterrizar, la vida sigue igual
//  4) captura del inventario con la hoja
@EventBusSubscriber(modid = ComfysVegetation.MODID, value = Dist.CLIENT)
public final class DevVegetationTest {
    private static final String WORLD = "comfysvegetation-planeo";
    private static int ticks = -1;
    private static double maxY;
    private static double startY;
    private static int launchedAt = -1;

    private DevVegetationTest() {
    }

    static void launched() {
        if (ticks >= 0) {
            launchedAt = ticks;
            ComfysVegetation.LOGGER.info("[DevVegetationTest] lanzado en el tick {}", ticks);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysvegetation-planeo.txt").exists()) {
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
        if (t >= 3 && t < 420 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = player.getUUID();
        maxY = Math.max(maxY, player.getY());
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    ServerLevel level = p.serverLevel();
                    p.setGameMode(GameType.SURVIVAL);
                    level.setDayTime(6000L);
                    p.getInventory().clearContent();
                    Glide.giveForTest(p, new ItemStack(VegItems.GREAT_LEAF.get()));
                    for (int dx = -6; dx <= 30; dx++) {
                        for (int dz = -6; dz <= 6; dz++) {
                            for (int up = 0; up <= 12; up++) {
                                level.setBlock(new BlockPos(dx, -60 + up, dz), Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                    level.setBlock(new BlockPos(3, -60, 3), VegBlocks.GREAT_LEAF_PLANT.get().defaultBlockState(), 3);
                    level.setBlock(new BlockPos(5, -60, 3), VegBlocks.GREAT_LEAF_PLANT.get().defaultBlockState(), 3);
                    level.setBlock(new BlockPos(4, -60, 0), VegBlocks.LAUNCH_BLOSSOM.get().defaultBlockState(), 3);
                    level.setBlock(new BlockPos(6, -60, -2), VegBlocks.LAUNCH_BLOSSOM.get().defaultBlockState(), 3);
                    p.setHealth(p.getMaxHealth());
                    p.teleportTo(level, 0.5, -48.0, 0.5, -90.0f, 10.0f);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 14 -> {
                ComfysVegetation.LOGGER.info("[DevVegetationTest] hoja en: {}", Glide.whereForTest(player));
                GlideClient.toggle(player);
                startY = player.getY();
            }
            case 45 -> {
                ComfysVegetation.LOGGER.info("[DevVegetationTest] planeando: modo={} y={} vy={} avance={}", GlideClient.mode(player),
                        String.format("%.2f", player.getY()), String.format("%.3f", player.getDeltaMovement().y),
                        String.format("%.2f", player.getX()));
                shot(mc, "planeando");
            }
            case 50 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 53 -> shot(mc, "planeando-frente");
            case 56 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 200 -> ComfysVegetation.LOGGER.info("[DevVegetationTest] aterrizado: suelo={} y={} vida={} modo={} x={}", player.onGround(),
                    String.format("%.2f", player.getY()), player.getHealth(), GlideClient.mode(player), String.format("%.2f", player.getX()));
            case 205 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 4.5, -59.0, -3.5, 0.0f, 28.0f));
            case 210 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 215 -> shot(mc, "flor-y-planta");
            case 217 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 218 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 4.5, -60.0, 0.5, -90.0f, 0.0f));
            case 224 -> mc.options.keyShift.setDown(true);
            case 238 -> {
                shot(mc, "cargando");
                mc.options.keyShift.setDown(false);
                maxY = player.getY();
                startY = player.getY();
            }
            case 246 -> shot(mc, "lanzado");
            case 270 -> {
                ComfysVegetation.LOGGER.info("[DevVegetationTest] lanzamiento: subió {} bloques; modo={}", String.format("%.2f", maxY - startY),
                        GlideClient.mode(player));
                shot(mc, "flotando");
            }
            case 420 -> {
                ComfysVegetation.LOGGER.info("[DevVegetationTest] tras flotar: suelo={} modo={} y={} vida={} lanzado en {}", player.onGround(), GlideClient.mode(player),
                        String.format("%.2f", player.getY()), player.getHealth(), launchedAt);
                if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
                    // La ventana de accesorios de Curios (con el hueco Planeador)
                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                            new top.theillusivec4.curios.common.network.client.CPacketOpenCurios(ItemStack.EMPTY));
                } else {
                    mc.setScreen(new InventoryScreen(player));
                }
            }
            case 426 -> shot(mc, "inventario");
            default -> {
            }
        }
        if (t == 435 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysvegetation-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysVegetation.LOGGER.info("[DevVegetationTest] {}", message.getString()));
    }
}
