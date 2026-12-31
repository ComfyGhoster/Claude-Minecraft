package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysanimations.ComfysAnimations;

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
import net.minecraft.world.entity.decoration.ArmorStand;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysanimations-bolsillo.txt. Prueba SACAR DEL BOLSILLO (EquipDraw) y la
// antorcha en PRIMERA PERSONA (con comfysfirstperson en run/mods): de 3/4 por la derecha cambia la espada por un pico (fotograma a
// fotograma); luego con antorcha; luego en primera persona: la antorcha alzada, el cambio de objeto mirando al frente y mirando abajo.
// Capturas en run/screenshots/comfysanimations-bolsillo-*.png; el estado en el log ("[DevEquipTest]")
public final class DevEquipTest {
    private static final String WORLD = "comfysanimations-bolsillo";
    private static int ticks = -1;
    private static int ground;
    private static int frontId = -1;

    private DevEquipTest() {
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
            if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysanimations-bolsillo.txt").exists()) {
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
        if (t >= 3 && mc.screen != null && t < 300) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        ComfysAnimations.LOGGER.info("[DevEquipTest] t={} {} mano={} antorcha={}", t, EquipDraw.debug(player), player.getMainHandItem().getItem(),
                TorchLight.raised(player));
        float pitch = t >= 170 ? 65.0f : 0.0f;
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0.0f, 0.0f);
                    p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                    p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    // Cámara: de 3/4 por delante y a la DERECHA del jugador (el lado de la mano principal)
                    frontId = stand(p.serverLevel(), -2.1, ground + 1.15, 3.9, -146.0f, 8.0f);
                });
            }
            case 30 -> camera(mc, frontId);
            case 45 -> shot(mc, "0-espada");
            case 50 -> onServer(server, id, p -> p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE)));
            case 80 -> onServer(server, id, p -> p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH)));
            case 100 -> shot(mc, "2-antorcha");
            // Primera persona
            case 110 -> {
                mc.setCameraEntity(player);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 130 -> shot(mc, "3-fp-antorcha");
            case 140 -> onServer(server, id, p -> p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD)));
            case 175 -> onServer(server, id, p -> p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SHOVEL)));
            case 200 -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        if (t > 50 && t <= 62) {
            shot(mc, "1-cambio-" + (t - 50));
        }
        if (t > 140 && t <= 152) {
            shot(mc, "4-fp-cambio-" + (t - 140));
        }
        if (t == 172) {
            shot(mc, "5-fp-abajo");
        }
        if (t > 175 && t <= 187 && t % 2 == 0) {
            shot(mc, "6-fp-abajo-cambio-" + (t - 175));
        }
        if (t >= 30 && t < 200) {
            player.setYRot(0.0f);
            player.yHeadRot = 0.0f;
            player.yBodyRot = 0.0f;
            player.setXRot(pitch);
            player.zza = 0.0f;
            if (mc.level.getEntity(frontId) instanceof ArmorStand stand) {
                stand.yRotO = stand.getYRot();
                stand.setYHeadRot(stand.getYRot());
                stand.yHeadRotO = stand.getYRot();
                stand.xRotO = stand.getXRot();
            }
        }
    }

    private static int stand(ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        ArmorStand stand = EntityType.ARMOR_STAND.create(level);
        if (stand == null) {
            return -1;
        }
        stand.moveTo(x, y, z, yaw, pitch);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        level.addFreshEntity(stand);
        return stand.getId();
    }

    private static void camera(Minecraft mc, int standId) {
        if (mc.level != null && mc.level.getEntity(standId) != null) {
            mc.setCameraEntity(mc.level.getEntity(standId));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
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
        Screenshot.grab(mc.gameDirectory, "comfysanimations-bolsillo-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.debug("[DevEquipTest] {}", message.getString()));
    }
}
