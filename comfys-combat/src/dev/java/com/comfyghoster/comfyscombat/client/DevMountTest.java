package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Riders;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// PRUEBA (run/comfyscombat-montar.txt, con Comfy's Voice en run/mods): 1) no se puede subir al caballo de un zombi ni un zombi detrás de ti;
// 2) el salto atascado al bajarse del caballo; 3) el tridente solo se lanza con el clic izquierdo. Todo al registro con [DevMountTest]
public final class DevMountTest {
    private static int ticks = -1;
    private static volatile int jumps;
    private static volatile boolean force;
    private static volatile boolean lie;
    private static volatile int lied;
    private static Horse horse;
    private static Husk husk;

    private DevMountTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(LivingEvent.LivingJumpEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer) {
                jumps++;
            }
        });
        // (justo antes de que CreativeLanding lo mire)
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerTickEvent.Post.class, event -> {
            if (lie && event.getEntity() instanceof ServerPlayer p) {
                p.setOnGround(true);
                lied++;
            }
        });
        // (después del arreglo de Voice: como si no estuviera)
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerTickEvent.Pre.class, event -> {
            if (force && event.getEntity() instanceof ServerPlayer p) {
                p.setJumping(true);
            }
        });
    }

    private static void log(String text, Object... args) {
        ComfysCombat.LOGGER.info("[DevMountTest] " + text, args);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-montar.txt").exists()) {
                ticks = 0;
                String world = "comfyscombat-montar";
                for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
                    world = "comfyscombat-montar-" + n;
                }
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel(world, new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
                        WorldDataConfiguration.DEFAULT), new WorldOptions(5L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
            }
            return;
        }
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        waveShots(mc);
        highest = Math.max(highest, player.getY());
        airTicks = player.onGround() ? airTicks : airTicks + 1;
        switch (t) {
            case 40 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                husk = EntityType.HUSK.create(p.serverLevel());
                husk.setNoAi(true);
                husk.moveTo(p.getX() + 1.5, p.getY(), p.getZ() + 1.5, 0.0f, 0.0f);
                p.serverLevel().addFreshEntity(husk);
                horse = Riders.devMount(husk);
                horse.setTamed(true);
                horse.interact(p, InteractionHand.MAIN_HAND);
                log("1a clic en el caballo del zombi: jugador montado={} (esperado false); primero={}", p.isPassenger(), horse.getFirstPassenger());
                log("1b a la fuerza: {} (esperado false)", p.startRiding(horse, true));
                husk.stopRiding();
                log("1c sin el zombi: {} (esperado true)", p.startRiding(horse, true));
                log("1d el zombi detrás: {} (esperado false); pasajeros={}", husk.startRiding(horse, true), horse.getPassengers().size());
            });
            case 50 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                p.setPlayerInput(0.0f, 0.0f, true, false);
                p.stopRiding();
                horse.discard();
                husk.discard();
                jumps = 0;
            });
            // 7) un zombi cubierto a puño: con espada le entra un poco (25 % cubierto, 10 % con parada perfecta); a puñetazos, nada; y con espada él, nada
            case 60, 66, 72, 78 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                net.minecraft.world.entity.monster.Zombie z = EntityType.ZOMBIE.create(p.serverLevel());
                z.setNoAi(true);
                z.moveTo(p.getX(), p.getY(), p.getZ() + 1.5, 180.0f, 0.0f);
                z.setYHeadRot(180.0f);
                z.setItemInHand(InteractionHand.MAIN_HAND, t == 78 ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
                p.serverLevel().addFreshEntity(z);
                p.setItemInHand(InteractionHand.MAIN_HAND, t == 72 ? ItemStack.EMPTY : new ItemStack(Items.IRON_SWORD));
                com.comfyghoster.comfyscombat.duel.Duel.devGuard(z, t == 66 ? 2 : 20);
                z.hurt(p.damageSources().playerAttack(p), 10.0f);
                log("7 {}: le entran {} de 10", t == 60 ? "a puño, cubierto, contra espada" : t == 66 ? "a puño, parada perfecta, contra espada" : t == 72 ? "a puño contra puño"
                        : "con espada contra espada", String.format("%.2f", 20.0f - z.getHealth()));
                z.discard();
            });
            case 95 -> {
                log("2a con el arreglo de Voice, saltos fantasma en 45 ticks: {} (esperado 0)", jumps);
                jumps = 0;
                force = true;
            }
            case 140 -> {
                log("2b sin el arreglo: {} (esto era el fallo)", jumps);
                force = false;
                server.execute(() -> server.getPlayerList().getPlayer(player.getUUID()).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT)));
            }
            case 150, 185 -> {
                player.setXRot(-10.0f);
                mc.options.keyUse.setDown(true);
            }
            case 170 -> {
                log("3a apuntando: {}", player.isUsingItem());
                mc.options.keyUse.setDown(false);
            }
            case 180 -> log("3b al soltar el derecho: tridente en la mano={} (esperado true), volando={}", player.getMainHandItem().is(Items.TRIDENT), flying(mc));
            // (un servidor con retraso: empieza a contar 3 ticks más tarde)
            case 187 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                p.stopUsingItem();
                p.startUsingItem(InteractionHand.MAIN_HAND);
                log("3 (el servidor vuelve a contar desde 0)");
            });
            // (a los 3 ticks de apuntar: tiene que esperar a estar listo)
            case 188 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 192 -> log("3c clic pronto, aún sin lanzar: {}", player.getMainHandItem().is(Items.TRIDENT));
            case 202 -> {
                log("3d tras el clic izquierdo: tridente en la mano={} (esperado false), volando={} (esperado 1)", player.getMainHandItem().is(Items.TRIDENT), flying(mc));
                mc.options.keyUse.setDown(false);
            }
            // 4) creativo: dejar de volar a 8 y a 40 bloques; y bajar volando (nada)
            case 210 -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                player.setXRot(25.0f);
                server.execute(() -> server.getPlayerList().getPlayer(player.getUUID()).setGameMode(GameType.CREATIVE));
            }
            case 216, 246 -> {
                com.comfyghoster.comfyscombat.CreativeLanding.lastRadius = 0.0;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.setPos(player.getX(), -60.0 + (t == 216 ? 8.0 : 40.0), player.getZ());
                player.setDeltaMovement(0.0, 0.0, 0.0);
                server.execute(() -> {
                    ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                    if (husk != null) {
                        husk.discard();
                    }
                    husk = EntityType.HUSK.create(p.serverLevel());
                    husk.setNoAi(true);
                    husk.moveTo(player.getX() + 2.0, -60.0, player.getZ(), 0.0f, 0.0f);
                    p.serverLevel().addFreshEntity(husk);
                });
            }
            // (en plena caída, decirle al servidor que pisa suelo: no puede dar el golpe ahí)
            case 256 -> lie = true;
            case 270 -> lie = false;
            case 271 -> log("4b «suelo» falso a {} bloques: radio {} (esperado 0.0)", lied + " veces, a " + String.format("%.1f", player.getY() + 60.0),
                    com.comfyghoster.comfyscombat.CreativeLanding.lastRadius);
            case 222, 252 -> {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
            case 245, 300 -> log("4 caída en creativo de {}: radio {}, a {} del suelo, vida del zombi {} de 20", t == 245 ? 8 : 40,
                    com.comfyghoster.comfyscombat.CreativeLanding.lastRadius, com.comfyghoster.comfyscombat.CreativeLanding.lastGap, husk.getHealth());
            case 302 -> {
                com.comfyghoster.comfyscombat.CreativeLanding.lastRadius = 0.0;
                player.setPos(player.getX(), -55.0, player.getZ());
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                mc.options.keyShift.setDown(true);
            }
            case 335 -> {
                mc.options.keyShift.setDown(false);
                log("4c bajando volando: en el suelo={}, radio {} (esperado más de 2.5)", player.onGround(), com.comfyghoster.comfyscombat.CreativeLanding.lastRadius);
            }
            // 5) la altura del salto, sin nada y con el tridente (Comfy's Movements)
            case 336 -> server.execute(() -> server.getPlayerList().getPlayer(player.getUUID()).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT)));
            case 440 -> {
                player.setXRot(60.0f);
                mc.options.keyUse.setDown(true);
            }
            case 454 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 458 -> {
                mc.options.keyUse.setDown(false);
                log("6 creativo, lanzado: tridentes en el inventario={} (esperado 0), fuera={} (esperado 1)", player.getInventory().countItem(Items.TRIDENT), flying(mc));
                mc.options.keyUp.setDown(true);
            }
            case 490 -> {
                mc.options.keyUp.setDown(false);
                log("6b tras pasar por encima: en el inventario={} (esperado 1)", player.getInventory().countItem(Items.TRIDENT));
                mc.stop();
            }
            case 340, 380 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                p.setGameMode(GameType.SURVIVAL);
                p.setItemInHand(InteractionHand.MAIN_HAND, t == 340 ? ItemStack.EMPTY : new ItemStack(Items.TRIDENT));
            });
            case 355, 395 -> {
                highest = player.getY();
                airTicks = 0;
                mc.options.keyJump.setDown(true);
            }
            case 357, 397 -> mc.options.keyJump.setDown(false);
            case 375, 415 -> log("5 salto {}: {} bloques, {} ticks en el aire", t == 375 ? "normal" : "con tridente", highest + 60.0, airTicks);
            case 418 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                p.serverLevel().getEntitiesOfClass(ThrownTrident.class, p.getBoundingBox().inflate(200.0)).forEach(net.minecraft.world.entity.Entity::discard);
                p.getInventory().clearContent();
                p.setGameMode(GameType.CREATIVE);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
            });
            default -> {
            }
        }
    }

    private static int since = -1;
    private static double highest;
    private static int airTicks;

    // Tres capturas de cada onda, desde que sale
    private static void waveShots(Minecraft mc) {
        double radius = com.comfyghoster.comfyscombat.CreativeLanding.lastRadius;
        since = radius > 0.0 ? since + 1 : -1;
        if (since == 1 || since == 4 || since == 8) {
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "comfyscombat-caida-" + (radius > 8.0 ? "40" : "8") + "-" + since + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
    }

    private static int flying(Minecraft mc) {
        return mc.level.getEntitiesOfClass(ThrownTrident.class, mc.player.getBoundingBox().inflate(80.0)).size();
    }
}
