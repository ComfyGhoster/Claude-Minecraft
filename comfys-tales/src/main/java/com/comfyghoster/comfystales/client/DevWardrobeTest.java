package com.comfyghoster.comfystales.client;

import java.io.File;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.ModAttachments;
import com.comfyghoster.comfystales.ModBlocks;
import com.comfyghoster.comfystales.ServerRaces;
import com.comfyghoster.comfystales.ServerWardrobe;
import com.comfyghoster.comfystales.WardrobeBlock;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfystales-guardarropa.txt. En el jar del modpack no hace nada. Prueba el guardarropa y las prendas: coloca dos armarios
// (de frente y de lado), hace fotos del jugador en ropa interior y vestido (humano y elfo con su capa), del brazo en primera
// persona, de la pantalla del guardarropa (y cambia de pestaña), de zombis con ropa y comprueba que recoger una prenda del
// suelo la aprende sin meterla en el inventario. Capturas en run/screenshots/comfystales-ga-*.png; datos en logs/latest.log
public final class DevWardrobeTest {
    private static final String WORLD = "comfystales-guardarropa";
    private static int ticks = -1;
    private static int ground;

    private DevWardrobeTest() {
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
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen)
                    && new File(mc.gameDirectory, "comfystales-guardarropa.txt").exists()) {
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
        // Fuera la pantalla de elegir raza (y cualquier otra), salvo el guardarropa cuando toca verlo
        if (t >= 3 && mc.screen != null && !(mc.screen instanceof WardrobeScreen)) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        java.util.UUID id = player.getUUID();
        switch (t) {
            case 4 -> NakedSkins.devDump(new File(mc.gameDirectory, "screenshots/cuerpo"));
            case 5 -> onServer(server, id, p -> {
                p.setGameMode(GameType.CREATIVE);
                p.serverLevel().setDayTime(6000L);
                ground = p.getBlockY();
                p.setData(ModAttachments.CAN_CHOOSE, true);
                ServerRaces.choose(p, "human");
                p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 180.0f, 8.0f);
            });
            // Dos armarios: uno mirando al jugador y otro de lado
            case 10 -> onServer(server, id, p -> {
                place(p, new BlockPos(0, ground, -3), Direction.SOUTH);
                place(p, new BlockPos(3, ground, -3), Direction.WEST);
            });
            case 14 -> {
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                aim(player, 180.0f, 8.0f);
            }
            case 20 -> shot(mc, "ga-armario-frente");
            case 22 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), -2.0, ground, 0.2, 225.0f, 12.0f));
            case 26 -> aim(player, 225.0f, 12.0f);
            case 30 -> shot(mc, "ga-armario-34");
            case 32 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 1.6, ground + 1.2, -0.6, 160.0f, 25.0f));
            case 36 -> aim(player, 160.0f, 25.0f);
            case 40 -> shot(mc, "ga-armario-cerca");
            // Recoger una prenda del suelo (no va al inventario: se aprende)
            case 42 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, ground, 3.5, 0.0f, 10.0f);
                ItemEntity item = new ItemEntity(p.serverLevel(), 0.5, ground, 3.5, new ItemStack(Garments.WOOL_CAP.item().get()));
                item.setNoPickUpDelay();
                p.serverLevel().addFreshEntity(item);
            });
            case 50 -> onServer(server, id, p -> ComfysTales.LOGGER.info(
                    "[DevWardrobeTest] tras recoger el gorro: lo conoce={} en el inventario={}",
                    ServerWardrobe.dataOf(p).knows(Garments.WOOL_CAP.id()),
                    p.getInventory().countItem(Garments.WOOL_CAP.item().get())));
            // En ropa interior, de frente (la cámara delante, mirando un poco arriba para que no choque con el suelo)
            case 52 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                aim(player, 0.0f, -10.0f);
            }
            case 58 -> shot(mc, "ga-ropa-interior");
            case 59 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                aim(player, 0.0f, 10.0f);
            }
            case 61 -> shot(mc, "ga-ropa-interior-espalda");
            case 62 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                aim(player, 0.0f, -10.0f);
            }
            // Vestido: aprende todo y se pone sombrero, bufanda, camisa, pantalones y botas
            case 63 -> onServer(server, id, p -> {
                for (Garments.Garment garment : Garments.ALL) {
                    ServerWardrobe.learn(p, garment, false);
                }
                for (Garments.Garment garment : new Garments.Garment[] { Garments.STRAW_HAT, Garments.WOOL_SCARF,
                        Garments.LINEN_SHIRT, Garments.CLOTH_TROUSERS, Garments.LEATHER_BOOTS }) {
                    ServerWardrobe.toggle(p, garment.id());
                }
            });
            case 66 -> shot(mc, "ga-vestido-frente");
            case 68 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                aim(player, 0.0f, 15.0f);
            }
            case 72 -> shot(mc, "ga-vestido-espalda");
            // Elfo: con su capa (la aprende y se la pone sola) y el gorro de lana en vez del sombrero
            case 74 -> onServer(server, id, p -> {
                p.setData(ModAttachments.CAN_CHOOSE, true);
                ServerRaces.choose(p, "elf");
                ServerWardrobe.toggle(p, Garments.WOOL_CAP.id());
                // (ya la había aprendido antes, siendo humano en esta prueba: no se la pone sola)
                if (!ServerWardrobe.dataOf(p).wears(Garments.ELF_MANTLE.id())) {
                    ServerWardrobe.toggle(p, Garments.ELF_MANTLE.id());
                }
            });
            case 80 -> shot(mc, "ga-elfo-espalda");
            case 82 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                aim(player, 0.0f, -10.0f);
            }
            case 86 -> shot(mc, "ga-elfo-frente");
            // La pantalla del guardarropa
            case 94 -> {
                mc.options.hideGui = false;
                mc.setScreen(new WardrobeScreen());
            }
            case 98 -> shot(mc, "ga-pantalla");
            case 100 -> {
                if (mc.screen != null) {
                    double scale = mc.getWindow().getGuiScale();
                    int width = mc.getWindow().getGuiScaledWidth();
                    int height = mc.getWindow().getGuiScaledHeight();
                    // La pestaña del torso (la tercera)
                    mc.screen.mouseClicked((width - 256) / 2.0 + 108 + 2 * 23 + 10, (height - 196) / 2.0 + 30, 0);
                    ComfysTales.LOGGER.info("[DevWardrobeTest] escala de la interfaz {}", scale);
                }
            }
            case 104 -> shot(mc, "ga-pantalla-torso");
            case 106 -> mc.setScreen(null);
            // Zombis con ropa (quietos), delante
            case 108 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, ground, 6.5, 0.0f, 5.0f);
                zombie(p, -1.0, 10.0, Garments.STRAW_HAT, Garments.CLOTH_TROUSERS);
                zombie(p, 1.0, 10.0, Garments.WOOL_CAP, Garments.WOOL_SCARF);
                zombie(p, 3.0, 10.5, Garments.LINEN_SHIRT, Garments.LEATHER_BOOTS);
            });
            case 112 -> {
                mc.options.hideGui = true;
                aim(player, 0.0f, 5.0f);
            }
            case 118 -> shot(mc, "ga-zombis");
            // El brazo en primera persona, con la mano vacía (la piel en ropa interior y la manga de la camisa encima)
            case 120 -> {
                onServer(server, id, p -> p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY));
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.gui.clear();
                mc.gui.getChat().clearMessages(false);
                aim(player, 0.0f, 20.0f);
            }
            case 126 -> shot(mc, "ga-brazo");
            case 130 -> {
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void place(ServerPlayer p, BlockPos pos, Direction facing) {
        BlockState lower = ModBlocks.WARDROBE.get().defaultBlockState().setValue(WardrobeBlock.FACING, facing)
                .setValue(WardrobeBlock.HALF, DoubleBlockHalf.LOWER);
        p.serverLevel().setBlock(pos, lower, Block.UPDATE_ALL);
        p.serverLevel().setBlock(pos.above(), lower.setValue(WardrobeBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    private static void zombie(ServerPlayer p, double x, double z, Garments.Garment a, Garments.Garment b) {
        Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
        if (zombie == null) {
            return;
        }
        zombie.moveTo(x, ground, z, 180.0f, 0.0f);
        zombie.setNoAi(true);
        zombie.setPersistenceRequired();
        for (Garments.Garment garment : new Garments.Garment[] { a, b }) {
            EquipmentSlot slot = garment.zombieSlot();
            if (slot != null) {
                zombie.setItemSlot(slot, new ItemStack(garment.item().get()));
            }
        }
        p.serverLevel().addFreshEntity(zombie);
    }

    private static void aim(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setXRot(pitch);
        player.xRotO = pitch;
        player.setYBodyRot(yaw);
        player.yBodyRotO = yaw;
        player.setYHeadRot(yaw);
        player.yHeadRotO = yaw;
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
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
        Screenshot.grab(mc.gameDirectory, "comfystales-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysTales.LOGGER.info("[DevWardrobeTest] {}", message.getString()));
    }
}
