package com.comfyghoster.comfyscombat.client;

import java.io.File;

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
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-duelo.txt. Prueba el duelo con los zombis: pone zombis alrededor
// del jugador (con mucha vida), les da golpes de mentira de vez en cuando (para que se esquiven, se cubran y empiece la secuencia de golpes
// seguidos), apunta la vida y las capturas en run/screenshots/. Datos en logs/latest.log ("[DevDuelTest]")
public final class DevDuelTest {
    private static final String WORLD = "comfyscombat-duelo";
    private static int ticks = -1;
    private static boolean shotTangle;
    private static int lastThrows;
    private static int shotLater = -1;
    private static net.minecraft.world.phys.Vec3 throwFrom = net.minecraft.world.phys.Vec3.ZERO;

    private DevDuelTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // Desde qué distancia (de borde a borde del cuerpo) le llega cada golpe al jugador, para vigilar el alcance de los mobs
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, event -> {
            if (ticks >= 0 && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer p
                    && event.getSource().getDirectEntity() instanceof net.minecraft.world.entity.Mob mob) {
                double dx = p.getX() - mob.getX();
                double dz = p.getZ() - mob.getZ();
                ComfysCombat.LOGGER.info("[DevDuelTest] golpe de {} con {} a {} bloques, balanceo={}", mob.getType().toShortString(),
                        mob.getMainHandItem().getItem(), String.format("%.2f", Math.sqrt(dx * dx + dz * dz) - (p.getBbWidth() + mob.getBbWidth()) / 2.0),
                        mob.swinging);
            }
        });
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(), m -> {
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null && new File(mc.gameDirectory, "comfyscombat-duelo.txt").exists()) {
                ticks = 0;
                if (mc.getLevelSource().levelExists(WORLD)) {
                    mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
                } else {
                    GameRules rules = new GameRules();
                    LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
                            WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(7L, false, false),
                            registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                                    .createWorldDimensions(),
                            new TitleScreen());
                }
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 60 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        java.util.UUID id = player.getUUID();
        if (t == 4) {
            try {
                com.comfyghoster.comfyscombat.Config.MOB_TANGLE_CHANCE.set(1.0);
                // (marcador comfyscombat-duelo-normales.txt: zombis normales, no duelistas, y esqueletos pegados al jugador)
                com.comfyghoster.comfyscombat.Config.MOB_DUEL_PERCENT.set(new File(mc.gameDirectory, "comfyscombat-duelo-normales.txt").exists() ? 0 : 100);
                // Modo "antes" (marcador comfyscombat-duelo-antes.txt): los valores de antes del reequilibrio, para comparar
                if (new File(mc.gameDirectory, "comfyscombat-duelo-antes.txt").exists()) {
                    com.comfyghoster.comfyscombat.Config.CLASH_WINDOW_TICKS.set(4);
                    com.comfyghoster.comfyscombat.Config.GUARD_CLASH_CHANCE.set(0.0);
                    com.comfyghoster.comfyscombat.Config.MOB_GUARD_SCALE.set(1.0);
                    com.comfyghoster.comfyscombat.Config.MOB_GUARD_POISE.set(6.0);
                    com.comfyghoster.comfyscombat.Config.MOB_TANGLE_STRENGTH.set(1.0);
                } else {
                    com.comfyghoster.comfyscombat.Config.CLASH_WINDOW_TICKS.set(8);
                    com.comfyghoster.comfyscombat.Config.GUARD_CLASH_CHANCE.set(0.35);
                    com.comfyghoster.comfyscombat.Config.MOB_GUARD_SCALE.set(1.8);
                    com.comfyghoster.comfyscombat.Config.MOB_GUARD_POISE.set(3.5);
                    com.comfyghoster.comfyscombat.Config.MOB_TANGLE_STRENGTH.set(1.6);
                }
            } catch (RuntimeException e) {
                ComfysCombat.LOGGER.warn("[DevDuelTest] could not set the config", e);
            }
        }
        if (t == 5) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(18000L);
                p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000.0);
                p.setHealth(2000.0f);
                p.getFoodData().setFoodLevel(20);
                // (modo espada: marcador comfyscombat-duelo-espada.txt: el jugador con espada y todos los zombis con espada)
                if (new File(Minecraft.getInstance().gameDirectory, "comfyscombat-duelo-espada.txt").exists()) {
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                    com.comfyghoster.comfyscombat.Config.MOB_SWORD_CHANCE.set(1.0);
                } else {
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    com.comfyghoster.comfyscombat.Config.MOB_SWORD_CHANCE.set(0.22);
                }
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        // Modo "uno": sin nadie más, con luz y en primera persona, para ver bien sus golpes
        if (t == 60 && new File(mc.gameDirectory, "comfyscombat-duelo-uno.txt").exists()) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            onServer(server, id, p -> {
                p.serverLevel().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 2000));
                java.util.List<net.minecraft.world.entity.Mob> others = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                        p.getBoundingBox().inflate(100.0));
                others.forEach(net.minecraft.world.entity.Entity::discard);
            });
        }
        // Zombis alrededor (cada uno pasa por su finalizeSpawn: algunos salen con espada)
        if (t == 70) {
            onServer(server, id, p -> {
                int count = new File(Minecraft.getInstance().gameDirectory, "comfyscombat-duelo-uno.txt").exists() ? 1 : 10;
                for (int i = 0; i < count; i++) {
                    Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                    if (zombie != null) {
                        double angle = i * Math.PI * 2.0 / 10.0 + 1.5708;
                        zombie.moveTo(p.getX() + Math.cos(angle) * 4.0, p.getY(), p.getZ() + Math.sin(angle) * 4.0, 0.0f, 0.0f);
                        zombie.finalizeSpawn(p.serverLevel(), p.serverLevel().getCurrentDifficultyAt(zombie.blockPosition()), MobSpawnType.COMMAND, null);
                        zombie.setTarget(p);
                        zombie.setBaby(false);
                        p.serverLevel().addFreshEntity(zombie);
                    }
                }
            });
        }
        if (t == 70 && new File(mc.gameDirectory, "comfyscombat-duelo-normales.txt").exists()) {
            onServer(server, id, p -> {
                for (int i = 0; i < 4; i++) {
                    net.minecraft.world.entity.monster.Skeleton skeleton = EntityType.SKELETON.create(p.serverLevel());
                    if (skeleton != null) {
                        double angle = i * Math.PI / 2.0;
                        skeleton.moveTo(p.getX() + Math.cos(angle) * 1.8, p.getY(), p.getZ() + Math.sin(angle) * 1.8, 0.0f, 0.0f);
                        skeleton.finalizeSpawn(p.serverLevel(), p.serverLevel().getCurrentDifficultyAt(skeleton.blockPosition()), MobSpawnType.COMMAND, null);
                        skeleton.setTarget(p);
                        p.serverLevel().addFreshEntity(skeleton);
                    }
                }
            });
        }
        // Golpes de mentira al zombi más cercano (como si los diera el jugador)
        if (t >= 100 && t % 30 == 0) {
            onServer(server, id, p -> {
                Zombie near = null;
                for (Zombie zombie : p.serverLevel().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(4.0))) {
                    if (near == null || zombie.distanceTo(p) < near.distanceTo(p)) {
                        near = zombie;
                    }
                }
                if (near != null) {
                    near.hurt(p.damageSources().playerAttack(p), 2.0f);
                }
            });
        }
        if (new File(mc.gameDirectory, "comfyscombat-duelo-uno.txt").exists() && t >= 90 && t <= 260 && t % 2 == 0) {
            shot(mc, "uno-" + t);
        }
        if (t >= 100 && t % 60 == 0) {
            ComfysCombat.LOGGER.info("[DevDuelTest] t={} vida={} secuencia={} stats(golpes,esquives,guardias,paradas,bloqueos,choques,secuencias,clics)={} choques(espada,cuerpo)={} derrotas={}", t,
                    String.format("%.1f", player.getHealth()), TangleClient.active(), java.util.Arrays.toString(com.comfyghoster.comfyscombat.duel.Duel.STATS),
                    java.util.Arrays.toString(com.comfyghoster.comfyscombat.duel.Duel.CLASH_STATS), com.comfyghoster.comfyscombat.duel.Duel.THROW_STATS[0]);
            shot(mc, "duelo-" + t);
        }
        if (com.comfyghoster.comfyscombat.duel.Duel.THROW_STATS[0] > lastThrows) {
            lastThrows = com.comfyghoster.comfyscombat.duel.Duel.THROW_STATS[0];
            ComfysCombat.LOGGER.info("[DevDuelTest] DERROTA en el forcejeo t={}: lanzado hacia el zombi dir=({}, {}) vel=({}, {}, {})", t,
                    com.comfyghoster.comfyscombat.duel.Duel.THROW_STATS[1] / 1000.0, com.comfyghoster.comfyscombat.duel.Duel.THROW_STATS[2] / 1000.0,
                    String.format("%.2f", player.getDeltaMovement().x), String.format("%.2f", player.getDeltaMovement().y), String.format("%.2f", player.getDeltaMovement().z));
            shotLater = t + 6;
            throwFrom = player.position();
        }
        if (t == shotLater) {
            net.minecraft.world.phys.Vec3 moved = player.position().subtract(throwFrom);
            ComfysCombat.LOGGER.info("[DevDuelTest] tras la derrota (6 ticks): desplazamiento=({}, {}, {}) aturdido={}", String.format("%.2f", moved.x),
                    String.format("%.2f", moved.y), String.format("%.2f", moved.z), player.hasEffect(com.comfyghoster.comfyscombat.ModEffects.STUNNED));
            shot(mc, "duelo-derrota");
        }
        if (TangleClient.active() && !shotTangle) {
            shotTangle = true;
            ComfysCombat.LOGGER.info("[DevDuelTest] EMPEZÓ la secuencia de golpes seguidos en t={}", t);
            shot(mc, "duelo-secuencia");
        }
        if (t == 700 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
            }
        });
    }
}
