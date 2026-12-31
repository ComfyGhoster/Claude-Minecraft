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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-tumbo.txt (antes compartía marcador con DevDownedTest). En un mundo plano, de día y a cámara lenta, un
// zombi quieto con espada delante del jugador; entre los dos salen un parry, un choque de armas, un bloqueo con espada, uno a puño y una
// guardia rota (CombatFx), con capturas de cada uno en run/screenshots/comfyscombat-choque-*.png
public final class DevTumbleTest {
    private static final String WORLD = "comfyscombat-tumbo";
    private static int ticks = -1;
    private static UUID zombieId;

    private DevTumbleTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfyscombat-tumbo.txt").exists()) {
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
                p.serverLevel().setDayTime(6000L);
                p.setGameMode(GameType.SURVIVAL);
                p.setHealth(p.getMaxHealth());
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
                    p.serverLevel().addFreshEntity(zombie);
                    zombieId = zombie.getUUID();
                }
            });
            case 15 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
                player.setYRot(-70.0f);
                player.setXRot(15.0f);
            }
            // El choque de espadas: los dos se deslizan hacia atrás
            case 30 -> onServer(server, id, p -> {
                if (p.serverLevel().getEntity(zombieId) instanceof Zombie zombie) {
                    com.comfyghoster.comfyscombat.duel.Duel.clash(zombie, p);
                }
            });
            case 32, 36, 40, 46, 54, 64 -> shot(mc, "choque-" + (t - 30));
            case 75 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, -70.0f, 15.0f);
                if (p.serverLevel().getEntity(zombieId) instanceof Zombie zombie) {
                    zombie.moveTo(0.5, p.getY(), 2.3, 180.0f, 0.0f);
                }
            });
            case 80 -> player.setYRot(-70.0f);
            case 20 -> { player.setYRot(0.0f); player.setXRot(12.0f); }
            case 25 -> shot(mc, "contorno");
            case 27 -> player.setYRot(-70.0f);
            case 8, 12, 28, 50 -> ComfysCombat.LOGGER.info("[DevTumbleTest] t={} vida={} muerto={} deathTime={} pose={} pos={}", t, player.getHealth(), player.isDeadOrDying(), player.deathTime, player.getPose(), player.position());
            // Derribo de espaldas (golpe desde delante) y levantarse solo
            case 90 -> onServer(server, id, p -> com.comfyghoster.comfyscombat.Tumble.devLaunch(p, p.position().add(0.0, 1.0, 2.0), 14.0f));
            case 93, 97, 102, 108, 116, 126, 140, 160, 175, 185, 195 -> shot(mc, "espaldas-" + (t - 90));
            case 230 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, -70.0f, 15.0f));
            case 235 -> player.setYRot(-70.0f);
            // Derribo boca abajo (golpe por detrás) y levantarse de un salto con Espacio
            case 245 -> onServer(server, id, p -> com.comfyghoster.comfyscombat.Tumble.devLaunch(p, p.position().add(0.0, 1.0, -2.0), 14.0f));
            case 250, 256, 264, 272 -> shot(mc, "bruces-" + (t - 245));
            case 280 -> onServer(server, id, com.comfyghoster.comfyscombat.Tumble::onQuickRise);
            case 282, 285, 288, 292, 298 -> shot(mc, "salto-" + (t - 280));
            case 320 -> {
                mc.options.hideGui = false;
                ComfysCombat.LOGGER.info("[DevTumbleTest] fin");
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-tumbo-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevTumbleTest] {}", message.getString()));
    }
}
