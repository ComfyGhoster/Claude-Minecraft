package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.CombatFx;
import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-choques.txt. En un mundo plano, de día y a cámara lenta, un
// zombi quieto con espada delante del jugador; entre los dos salen un parry, un choque de armas, un bloqueo con espada, uno a puño y una
// guardia rota (CombatFx), con capturas de cada uno en run/screenshots/comfyscombat-choque-*.png
public final class DevClashTest {
    private static final String WORLD = "comfyscombat-choques";
    private static int ticks = -1;
    private static UUID zombieId;

    private DevClashTest() {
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
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && new File(mc.gameDirectory, "comfyscombat-choques.txt").exists()) {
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
                p.serverLevel().setDayTime(13500L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                server.tickRateManager().setTickRate(10.0f);
                Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(0.5, p.getY(), 2.3, 180.0f, 0.0f);
                    zombie.setNoAi(true);
                    zombie.setSilent(true);
                    zombie.setPersistenceRequired();
                    zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    p.serverLevel().addFreshEntity(zombie);
                    zombieId = zombie.getUUID();
                }
            });
            case 15 -> {
                // De lado, para ver a los dos
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
                player.setYRot(-60.0f);
                player.setXRot(15.0f);
            }
            case 30 -> fx(server, id, 0);
            case 31, 33, 35, 38, 44 -> shot(mc, "parry-" + (t - 30));
            case 60 -> fx(server, id, 3);
            case 61, 63, 65, 68, 74 -> shot(mc, "choque-" + (t - 60));
            case 90 -> fx(server, id, 1);
            case 91, 93, 96 -> shot(mc, "bloqueo-espada-" + (t - 90));
            case 110 -> fx(server, id, 4);
            case 111, 113, 116 -> shot(mc, "bloqueo-puno-" + (t - 110));
            case 130 -> fx(server, id, 2);
            case 131, 133, 136, 142 -> shot(mc, "guardia-rota-" + (t - 130));
            case 160 -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // 0 parry, 1 bloqueo con espada, 2 guardia rota, 3 choque, 4 bloqueo a puño (el zombi ataca y el jugador para)
    private static void fx(MinecraftServer server, UUID id, int kind) {
        onServer(server, id, p -> {
            if (!(p.serverLevel().getEntity(zombieId) instanceof Zombie zombie)) {
                return;
            }
            Vec3 at = p.position().add(zombie.position()).scale(0.5).add(0.0, 1.3, 0.0);
            switch (kind) {
                case 0 -> CombatFx.parry(p.serverLevel(), at, zombie, p, true);
                case 1 -> CombatFx.block(p.serverLevel(), at, zombie, p, true);
                case 2 -> CombatFx.guardBreak(p.serverLevel(), at, zombie, p, true);
                case 3 -> CombatFx.clash(p.serverLevel(), at, p, zombie);
                default -> CombatFx.block(p.serverLevel(), at, zombie, p, false);
            }
        });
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-choque-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevClashTest] {}", message.getString()));
    }
}
