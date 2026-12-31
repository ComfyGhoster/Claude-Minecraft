package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Riders;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Herramienta de desarrollo: SOLO con runClient y el archivo comfyscombat-jinetes.txt en la carpeta del juego. En un mundo plano de día:
// A) zombi con espada a caballo que ataca desde la silla; B) zombi sin arma a caballo que llega y se baja; C) otro zombi (y un segundo a
// la vez) que se sube al caballo libre, y el que bajó vuelve a subir si el jugador se aleja; D) el jugador montado intenta pegar a mano
// limpia (no hace daño) y luego con espada (sí); E) apariciones "naturales" con probabilidad 100 %. Capturas en
// screenshots/comfyscombat-jinetes-*.png y todo al registro con [DevRidersTest]
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class DevRidersTest {
    private static final String WORLD = "comfyscombat-jinetes";
    private static final String MARKER = "comfyscombat-jinetes.txt";
    private static int ticks = -1;
    private static final List<UUID> MOBS = new ArrayList<>();
    private static UUID victimId;
    private static UUID playerHorseId;
    private static float healthBefore;

    private DevRidersTest() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (!FMLEnvironment.production) {
            tick();
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && new File(mc.gameDirectory, MARKER).exists()) {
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
        // Que el jugador no muera y siga pudiendo ser golpeado
        if (t % 20 == 0) {
            onServer(server, id, p -> p.setHealth(p.getMaxHealth()));
        }
        if (t % 20 == 0 && t < 820) {
            onServer(server, id, p -> log(p, t));
        }
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(6000L);
                p.setGameMode(GameType.SURVIVAL);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20000, 3, false, false));
                Arrays.fill(Riders.STATS, 0);
            });
            case 8 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = false;
                player.setYRot(0.0f);
                player.setXRot(10.0f);
            }
            // A) zombi con espada a caballo
            case 10 -> onServer(server, id, p -> {
                Mob zombie = rider(p, EntityType.ZOMBIE, 0.5, 16.5, new ItemStack(Items.IRON_SWORD));
                ComfysCombat.LOGGER.info("[DevRidersTest] A: zombi con espada montado={} vehiculo={}", zombie.isPassenger(), zombie.getVehicle());
            });
            case 50, 70, 85, 100, 120 -> shot(mc, "A-espada-" + t);
            case 140 -> onServer(server, id, p -> {
                ComfysCombat.LOGGER.info("[DevRidersTest] A fin: STATS={}", Arrays.toString(Riders.STATS));
                clear(p);
            });
            // B) zombi sin arma a caballo: llega y se baja
            case 150 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                rider(p, EntityType.ZOMBIE, 0.5, 16.5, ItemStack.EMPTY);
            });
            case 155 -> { player.setYRot(0.0f); player.setXRot(10.0f); }
            case 180, 200, 215, 230, 250 -> shot(mc, "B-manos-" + t);
            // C) el jugador se aleja; se quita el zombi B y salen dos zombis junto al caballo libre: solo uno debe subir
            case 262 -> onServer(server, id, p -> {
                ComfysCombat.LOGGER.info("[DevRidersTest] B fin: STATS={}", Arrays.toString(Riders.STATS));
                Horse horse = freeHorse(p);
                for (Mob mob : mobs(p)) {
                    if (!(mob instanceof Horse)) {
                        mob.discard();
                    }
                }
                MOBS.clear();
                if (horse != null) {
                    MOBS.add(horse.getUUID());
                    p.teleportTo(p.serverLevel(), horse.getX(), p.getY(), horse.getZ() - 18.0, 0.0f, 10.0f);
                    walker(p, horse.getX() + 3.0, horse.getZ() + 2.0);
                    walker(p, horse.getX() - 3.0, horse.getZ() + 2.5);
                    ComfysCombat.LOGGER.info("[DevRidersTest] C: caballo libre en {} (dueño={})", horse.blockPosition(), horse.getOwnerUUID());
                } else {
                    ComfysCombat.LOGGER.info("[DevRidersTest] C: NO hay caballo libre");
                }
            });
            case 266 -> { player.setYRot(0.0f); player.setXRot(8.0f); }
            case 280, 300, 320, 345, 370, 400 -> shot(mc, "C-otro-" + t);
            // ... y el jugador vuelve a alejarse: el que se bajó debe volver a subir
            case 430 -> onServer(server, id, p -> {
                ComfysCombat.LOGGER.info("[DevRidersTest] C fin: STATS={}", Arrays.toString(Riders.STATS));
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ() + 22.0, 180.0f, 10.0f);
            });
            case 434 -> { player.setYRot(180.0f); player.setXRot(8.0f); }
            case 470, 510, 540 -> shot(mc, "C-vuelve-" + t);
            // D) el jugador montado intenta pegar a mano limpia
            case 560 -> onServer(server, id, p -> {
                ComfysCombat.LOGGER.info("[DevRidersTest] C2 fin: STATS={}", Arrays.toString(Riders.STATS));
                clear(p);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                Horse horse = EntityType.HORSE.create(p.serverLevel());
                horse.moveTo(0.5, p.getY(), 0.5, 0.0f, 0.0f);
                horse.setTamed(true);
                horse.setOwnerUUID(p.getUUID());
                horse.equipSaddle(new ItemStack(Items.SADDLE), null);
                horse.setNoAi(true);
                p.serverLevel().addFreshEntity(horse);
                p.startRiding(horse, true);
                playerHorseId = horse.getUUID();
                MOBS.add(horse.getUUID());
                Mob victim = EntityType.ZOMBIE.create(p.serverLevel());
                victim.moveTo(0.5, p.getY(), 2.8, 180.0f, 0.0f);
                victim.setNoAi(true);
                victim.setPersistenceRequired();
                victim.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                p.serverLevel().addFreshEntity(victim);
                victimId = victim.getUUID();
                MOBS.add(victimId);
                p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            });
            case 570 -> { player.setYRot(0.0f); player.setXRot(20.0f); }
            case 575 -> onServer(server, id, p -> healthBefore = victimHealth(p));
            case 578 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 579 -> shot(mc, "D-mano-clic");
            case 582 -> onServer(server, id, p -> {
                if (p.serverLevel().getEntity(victimId) instanceof Mob victim) {
                    // (también directamente en el servidor, como si el paquete del ataque hubiera llegado)
                    victim.invulnerableTime = 0;
                    p.resetAttackStrengthTicker();
                    p.attack(victim);
                }
            });
            case 590 -> onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevRidersTest] D mano limpia: vida antes={} despues={} montado={} STATS={}",
                    healthBefore, victimHealth(p), p.isPassenger(), Arrays.toString(Riders.STATS)));
            case 595 -> onServer(server, id, p -> p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD)));
            case 620 -> onServer(server, id, p -> healthBefore = victimHealth(p));
            case 622 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 624 -> shot(mc, "D-espada-clic");
            case 640 -> onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevRidersTest] D espada: vida antes={} despues={} STATS={}",
                    healthBefore, victimHealth(p), Arrays.toString(Riders.STATS)));
            // E) apariciones "naturales" con probabilidad 100 %
            case 650 -> onServer(server, id, p -> {
                p.stopRiding();
                clear(p);
                p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                p.setGameMode(GameType.CREATIVE);
                double old = Config.MOUNTED_SPAWN_CHANCE.get();
                Config.MOUNTED_SPAWN_CHANCE.set(1.0);
                ServerLevel level = p.serverLevel();
                EntityType<?>[] types = {EntityType.ZOMBIE, EntityType.SKELETON, EntityType.HUSK, EntityType.STRAY, EntityType.ZOMBIE};
                for (int i = 0; i < types.length; i++) {
                    if (types[i].create(level) instanceof Mob mob) {
                        mob.moveTo(-6.0 + i * 3.0, p.getY(), 9.5, 180.0f, 0.0f);
                        net.neoforged.neoforge.event.EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()),
                                MobSpawnType.NATURAL, null);
                        mob.setPersistenceRequired();
                        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                        level.addFreshEntityWithPassengers(mob);
                        MOBS.add(mob.getUUID());
                        if (mob.getVehicle() != null) {
                            MOBS.add(mob.getVehicle().getUUID());
                        }
                        ComfysCombat.LOGGER.info("[DevRidersTest] E: {} montado={} bebe={} mano={} vehiculo={}", types[i].toShortString(),
                                mob.isPassenger(), mob.isBaby(), mob.getMainHandItem(), mob.getVehicle());
                    }
                }
                Config.MOUNTED_SPAWN_CHANCE.set(old);
            });
            case 652 -> { player.setYRot(0.0f); player.setXRot(15.0f); }
            case 665, 700 -> shot(mc, "E-natural-" + t);
            case 720 -> onServer(server, id, p -> {
                for (Mob mob : mobs(p)) {
                    ComfysCombat.LOGGER.info("[DevRidersTest] E fin: {} montado={} vehiculo={} pos={}", mob.getType().toShortString(),
                            mob.isPassenger(), mob.getVehicle() == null ? "-" : mob.getVehicle().getType().toShortString(), mob.blockPosition());
                }
            });
            case 740 -> {
                ComfysCombat.LOGGER.info("[DevRidersTest] fin STATS={}", Arrays.toString(Riders.STATS));
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static Mob rider(ServerPlayer p, EntityType<? extends Mob> type, double x, double z, ItemStack weapon) {
        Mob mob = type.create(p.serverLevel());
        mob.moveTo(x, p.getY(), z, 180.0f, 0.0f);
        mob.setPersistenceRequired();
        mob.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        p.serverLevel().addFreshEntity(mob);
        Horse horse = Riders.devMount(mob);
        mob.setTarget(p);
        MOBS.add(mob.getUUID());
        if (horse != null) {
            MOBS.add(horse.getUUID());
        }
        return mob;
    }

    private static void walker(ServerPlayer p, double x, double z) {
        Mob mob = EntityType.ZOMBIE.create(p.serverLevel());
        mob.moveTo(x, p.getY(), z, 180.0f, 0.0f);
        mob.setPersistenceRequired();
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        p.serverLevel().addFreshEntity(mob);
        mob.setTarget(p);
        MOBS.add(mob.getUUID());
    }

    private static List<Mob> mobs(ServerPlayer p) {
        List<Mob> list = new ArrayList<>();
        for (Mob mob : p.serverLevel().getEntitiesOfClass(Mob.class, new AABB(p.blockPosition()).inflate(80.0))) {
            list.add(mob);
        }
        return list;
    }

    private static Horse freeHorse(ServerPlayer p) {
        for (Mob mob : mobs(p)) {
            if (mob instanceof Horse horse && !horse.isVehicle()) {
                return horse;
            }
        }
        return null;
    }

    private static void clear(ServerPlayer p) {
        for (Mob mob : mobs(p)) {
            mob.discard();
        }
        MOBS.clear();
    }

    private static float victimHealth(ServerPlayer p) {
        Entity e = p.serverLevel().getEntity(victimId);
        return e instanceof Mob mob ? mob.getHealth() : -1.0f;
    }

    private static void log(ServerPlayer p, int t) {
        StringBuilder sb = new StringBuilder();
        for (Mob mob : mobs(p)) {
            if (mob instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) {
                sb.append(String.format(" [caballo %s id=%d jinete=%s]", horse.getType().toShortString(), horse.getId(),
                        horse.getFirstPassenger() == null ? "-" : horse.getFirstPassenger().getId()));
                continue;
            }
            sb.append(String.format(" [%s id=%d mano=%s montado=%s dist=%.1f objetivo=%s]", mob.getType().toShortString(), mob.getId(),
                    mob.getMainHandItem().isEmpty() ? "-" : mob.getMainHandItem().getItem().toString(), mob.isPassenger(), mob.distanceTo(p),
                    mob.getTarget() == null ? "-" : mob.getTarget().getName().getString()));
        }
        ComfysCombat.LOGGER.info("[DevRidersTest] t={} vidaJugador={} STATS={}{}", t, p.getHealth(), Arrays.toString(Riders.STATS), sb);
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
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(77L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-jinetes-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevRidersTest] {}", message.getString()));
    }
}
