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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-1vs1.txt. En un mundo plano, de día y a cámara lenta, un
// zombi quieto con espada delante del jugador; entre los dos salen un parry, un choque de armas, un bloqueo con espada, uno a puño y una
// guardia rota (CombatFx), con capturas de cada uno en run/screenshots/comfyscombat-choque-*.png
public final class DevTangleTest {
    private static final String WORLD = "comfyscombat-1vs1";
    private static int ticks = -1;
    private static UUID zombieId;

    private DevTangleTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, "comfyscombat-1vs1.txt").exists()) {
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
        if (t > 31 && t < 70 && t % 2 == 0) {
            onServer(server, id, com.comfyghoster.comfyscombat.duel.Duel::onMash);
        }
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(6000L);
                p.setGameMode(GameType.SURVIVAL);
                p.setHealth(p.getMaxHealth());
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(0.5, p.getY(), 1.8, 180.0f, 0.0f);
                    zombie.setNoAi(true);
                    zombie.setPersistenceRequired();
                    zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    p.serverLevel().addFreshEntity(zombie);
                    zombieId = zombie.getUUID();
                }
                // Los demás: cuatro zombis y un esqueleto, cerca y con ganas de pelea
                double[][] at = { { -3, -2 }, { 3, -1 }, { -2, 3 }, { 3, 3 }, { 0, -4 } };
                for (int i = 0; i < at.length; i++) {
                    net.minecraft.world.entity.Mob mob = i == 4 ? EntityType.SKELETON.create(p.serverLevel()) : EntityType.ZOMBIE.create(p.serverLevel());
                    if (mob != null) {
                        mob.moveTo(0.5 + at[i][0], p.getY(), 0.5 + at[i][1], 0.0f, 0.0f);
                        mob.setPersistenceRequired();
                        p.serverLevel().addFreshEntity(mob);
                        mob.setTarget(p);
                    }
                }
            });
            case 15 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setYRot(180.0f);
                player.setXRot(55.0f);
            }
            case 30 -> onServer(server, id, p -> {
                if (p.serverLevel().getEntity(zombieId) instanceof Zombie zombie) {
                    com.comfyghoster.comfyscombat.duel.Duel.devStartTangle(zombie, p);
                }
            });
            case 32 -> player.setYRot(180.0f);
            case 34, 44, 54, 64, 74, 90 -> {
                shot(mc, "duelo-" + (t - 30));
                onServer(server, id, p -> {
                    StringBuilder sb = new StringBuilder();
                    for (net.minecraft.world.entity.Mob m : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(20))) {
                        sb.append(String.format(" %s=%.1f", m.getType().getDescriptionId().replace("entity.minecraft.", ""), m.distanceTo(p)));
                    }
                    ComfysCombat.LOGGER.info("[DevTangleTest] t={} vida={} duelo={} distancias:{}", t, p.getHealth(), com.comfyghoster.comfyscombat.client.TangleClient.active(), sb);
                });
            }
            case 120 -> {
                ComfysCombat.LOGGER.info("[DevTangleTest] fin");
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-1vs1-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevTangleTest] {}", message.getString()));
    }
}
