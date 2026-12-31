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
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-arco.txt. Prueba el ARCO EN EL AIRE (AirBowController): en un
// mundo plano nuevo, el jugador (en supervivencia, con arco y flechas, mirando al sur) salta, tensa el arco en el aire (como si mantuviera
// el clic derecho) y lo suelta. En el registro ("[DevAirBowTest]") sale tick a tick su altura y su velocidad (tiene que flotar y luego
// salir empujado más hacia atrás, al norte, que hacia arriba). Capturas de lado en run/screenshots/comfyscombat-arco-*.png
public final class DevAirBowTest {
    private static final String WORLD = "comfyscombat-arco";
    private static int ticks = -1;
    private static int ground;
    private static int standId = -1;
    private static Vec3 start;

    private DevAirBowTest() {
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
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && mc.level == null && new File(mc.gameDirectory, "comfyscombat-arco.txt").exists()) {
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
        if (t >= 58 && t <= 110) {
            Vec3 motion = player.getDeltaMovement();
            ComfysCombat.LOGGER.info("[DevAirBowTest] t={} altura={} atras(norte)={} vy={} suelo={} tensando={}", t,
                    String.format("%.2f", player.getY() - ground), String.format("%.2f", start == null ? 0.0 : start.z - player.getZ()),
                    String.format("%.3f", motion.y), player.onGround(), player.isUsingItem());
        }
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 0.0f);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
                    p.getInventory().add(new ItemStack(Items.ARROW, 64));
                    // Postes cada 2 bloques hacia el norte (para ver cuánto se aleja) y la cámara de lado: un soporte invisible al este
                    for (int z = 0; z >= -8; z -= 2) {
                        p.serverLevel().setBlockAndUpdate(new BlockPos(-2, ground, z), Blocks.RED_WOOL.defaultBlockState());
                    }
                    ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                    if (stand != null) {
                        stand.moveTo(7.5, ground + 1.0, -1.5, 90.0f, 8.0f);
                        stand.setInvisible(true);
                        stand.setNoGravity(true);
                        p.serverLevel().addFreshEntity(stand);
                        standId = stand.getId();
                    }
                });
            }
            case 40 -> {
                player.setYRot(0.0f);
                player.setXRot(-5.0f);
                net.minecraft.world.entity.Entity stand = mc.level.getEntity(standId);
                if (stand != null) {
                    mc.setCameraEntity(stand);
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
            case 60 -> {
                start = player.position();
                player.jumpFromGround();
            }
            // Empieza a tensar en el aire (como mantener el clic derecho)
            case 63 -> mc.options.keyUse.setDown(true);
            // (lo tensado que está el arco a los 6 ticks de empezar: en el aire se tensa airBowDrawSpeed veces más rápido)
            case 69 -> ComfysCombat.LOGGER.info("[DevAirBowTest] tensado a los 6 ticks: {} ticks, fuerza {}", player.getTicksUsingItem(),
                    net.minecraft.world.item.BowItem.getPowerForTime(player.getTicksUsingItem()));
            case 72, 80 -> shot(mc, "arco-flotando-" + (t - 60));
            // Lo suelta: la flecha sale y el retroceso le empuja
            case 84 -> mc.options.keyUse.setDown(false);
            case 85, 87, 89, 91, 93, 95, 99 -> shot(mc, "arco-retroceso-" + (t - 84));
            case 115 -> {
                mc.setCameraEntity(player);
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        // La cámara de lado no conserva su giro: se le pone en cada tick
        if (t >= 40 && mc.level.getEntity(standId) instanceof ArmorStand stand) {
            stand.setYRot(90.0f);
            stand.yRotO = 90.0f;
            stand.setYHeadRot(90.0f);
            stand.yHeadRotO = 90.0f;
            stand.setXRot(8.0f);
            stand.xRotO = 8.0f;
            // Con la cámara en otra entidad, Minecraft no manda al servidor dónde está el jugador: se manda a mano
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(),
                        player.getY(), player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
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
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevAirBowTest] {}", message.getString()));
    }
}
