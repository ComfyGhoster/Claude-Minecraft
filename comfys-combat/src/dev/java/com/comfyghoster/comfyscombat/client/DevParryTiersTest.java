package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Fencing;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.Openings;
import com.comfyghoster.comfyscombat.Parry;
import com.comfyghoster.comfyscombat.ParryCharges;
import com.comfyghoster.comfyscombat.ServerFists;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-parry.txt. El PARRY EN DOS NIVELES (2026-12-25):
//  A) zombi CON espada: parry perfecto (guardia y su golpe 2 ticks después), bueno (7 ticks), bloqueo normal (14 ticks: gasta carga) y
//     tu golpe justo después de cada uno (x1,6 tras el perfecto, x1 tras el bueno); 3 parries perfectos seguidos le ROMPEN la guardia y
//     tu golpe es el remate (x2); el contraataque tras un bloqueo (x1,2) y tras un perfecto (no se suman: manda la apertura)
//  B) zombi SIN espada: lo mismo (también tiene aguante)
//  C) 0 cargas: el parry perfecto vale igual y no gasta; un golpe fuera de la ventana entra entero (el icono tiembla)
//  D) un golpe desde un lado (fuera de los 80°) con la guardia recién levantada: no se para
//  E) flechas: el perfecto la devuelve al esqueleto; el bueno la aparta al suelo
//  F) primera persona: perfecto y bueno (los efectos delante de la cámara)
// Capturas en run/screenshots/comfyscombat-parry-*.png y el resultado en el registro ("[DevParryTiersTest]" y "[parry]")
public final class DevParryTiersTest {
    private static final String WORLD = "comfyscombat-parry";
    private static int ticks = -1;
    private static UUID zombieId;
    private static UUID skeletonId;
    private static float skeletonBefore;

    private DevParryTiersTest() {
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
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen"))
                    && new File(mc.gameDirectory, "comfyscombat-parry.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int raw = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (raw >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        // (todo empieza 60 ticks después de entrar: los primeros 3 segundos el jugador recién llegado es invulnerable)
        int t = raw - 60;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        // Las rondas de romper la guardia con parries perfectos (cada 30 ticks: el perfecto lo deja aturdido 24)
        breakRounds(mc, player, server, id, t, 170, "A");
        breakRounds(mc, player, server, id, t, 430, "B");
        switch (t) {
            case -55 -> onServer(server, id, p -> {
                server.setDifficulty(Difficulty.HARD, true);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 120, 2, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 120, 3, false, false));
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                // (que la hoja del zombi no pare tus golpes de prueba: aquí se mide el castigo, no la esgrima)
                Config.FENCING_MOB_BLOCK_CHANCE.set(0.0);
                Config.FENCING_PLAYER_BLOCK_CHANCE.set(0.0);
                ParryCharges.devSet(p, 3.0f);
                spawn(p, true);
                ComfysCombat.LOGGER.info("[DevParryTiersTest] valores: ventana={}s perfecto={}t bueno abre={}s ángulo={}° guardia={}",
                        Config.PERFECT_GUARD_SECONDS.get(), Config.PERFECT_PARRY_TICKS.get(), Config.GOOD_PARRY_OPEN_SECONDS.get(),
                        Config.GUARD_ARC_DEGREES.get(), Config.FENCING_GUARD_POISE.get());
            });
            case -40 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setYRot(-50.0f);
                player.setXRot(18.0f);
            }
            // ---- A) Con espada
            case 40, 75, 115, 270, 310, 345, 385, 610, 760, 790 -> guard(server, id, true);
            case 52, 92, 140, 285, 322, 362, 405, 620, 770, 805 -> guard(server, id, false);
            case 42 -> zombieHit(server, id, "A perfecto (espada)");
            case 43, 44, 46, 49 -> shot(mc, "A1-perfecto-" + (t - 42));
            case 47 -> playerHit(server, id, "A tras el perfecto (x1,6)");
            case 82 -> zombieHit(server, id, "A bueno (espada)");
            case 83, 84, 86, 89 -> shot(mc, "A2-bueno-" + (t - 82));
            case 87 -> playerHit(server, id, "A tras el bueno (x1)");
            case 129 -> zombieHit(server, id, "A bloqueo normal (espada: gasta carga)");
            case 130, 132 -> shot(mc, "A3-bloqueo-" + (t - 129));
            case 131 -> riposte(player, server, id, "A contraataque tras bloqueo (x1,2)");
            case 160 -> onServer(server, id, p -> spawn(p, true));
            case 260 -> onServer(server, id, p -> spawn(p, true));
            case 272 -> zombieHit(server, id, "A perfecto antes del contraataque");
            case 274 -> riposte(player, server, id, "A contraataque tras perfecto (no se suma)");
            case 139, 282 -> logRiposte(server, id);
            // ---- B) Sin espada
            case 300 -> onServer(server, id, p -> spawn(p, false));
            case 312 -> zombieHit(server, id, "B perfecto (sin espada)");
            case 313, 315 -> shot(mc, "B1-perfecto-" + (t - 312));
            case 317 -> playerHit(server, id, "B tras el perfecto (x1,6)");
            case 352 -> zombieHit(server, id, "B bueno (sin espada)");
            case 353, 355 -> shot(mc, "B2-bueno-" + (t - 352));
            case 357 -> playerHit(server, id, "B tras el bueno (x1)");
            case 399 -> zombieHit(server, id, "B bloqueo normal (sin espada)");
            case 400 -> shot(mc, "B3-bloqueo");
            case 420 -> onServer(server, id, p -> spawn(p, false));
            // ---- C) 0 cargas
            case 520 -> onServer(server, id, p -> {
                spawn(p, true);
                ParryCharges.devSet(p, 0.0f);
            });
            case 530, 560 -> guard(server, id, true);
            case 532 -> zombieHit(server, id, "C 0 cargas, perfecto (vale y no gasta)");
            case 533, 535 -> shot(mc, "C1-0cargas-perfecto-" + (t - 532));
            case 545, 580 -> guard(server, id, false);
            // (las cargas se habrán recargado un poco con la guardia bajada: otra vez a 0 justo antes)
            case 572 -> onServer(server, id, p -> ParryCharges.devSet(p, 0.0f));
            case 574 -> zombieHit(server, id, "C 0 cargas, fuera de la ventana (entra entero)");
            case 575, 577 -> shot(mc, "C2-0cargas-fuera-" + (t - 574));
            // ---- D) Desde un lado, fuera de los 80°
            case 598 -> onServer(server, id, p -> {
                ParryCharges.devSet(p, 3.0f);
                spawn(p, true);
                zombie(p, z -> {
                    // (a unos 87° de donde mira el jugador, que mira hacia +Z)
                    z.moveTo(2.4, p.getY(), 0.6, 90.0f, 0.0f);
                    z.setYHeadRot(90.0f);
                    z.setYBodyRot(90.0f);
                });
            });
            case 612 -> zombieHit(server, id, "D desde un lado (87°) con la guardia recién levantada");
            case 613 -> shot(mc, "D-lado");
            // ---- E) Flechas
            case 640 -> onServer(server, id, p -> {
                zombie(p, Zombie::discard);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 5.0f);
                Skeleton skeleton = EntityType.SKELETON.create(p.serverLevel());
                if (skeleton != null) {
                    skeleton.moveTo(0.5, p.getY(), 9.5, 180.0f, 0.0f);
                    skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    skeleton.setYHeadRot(180.0f);
                    skeleton.setNoAi(true);
                    skeleton.setSilent(true);
                    skeleton.setPersistenceRequired();
                    skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                    p.serverLevel().addFreshEntity(skeleton);
                    skeleton.setTarget(p);
                    skeletonId = skeleton.getUUID();
                }
            });
            case 645 -> {
                player.setYRot(-30.0f);
                player.setXRot(10.0f);
            }
            case 650, 700 -> guard(server, id, true);
            case 651 -> arrow(server, id);
            case 652, 653, 655 -> shot(mc, "E1-flecha-perfecto-" + (t - 651));
            case 665 -> logArrow(server, id, "E perfecto");
            case 670, 725 -> guard(server, id, false);
            case 706 -> arrow(server, id);
            case 707, 708, 710, 714 -> shot(mc, "E2-flecha-bueno-" + (t - 706));
            case 720 -> logArrow(server, id, "E bueno");
            // ---- F) Primera persona
            case 740 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                player.setYRot(0.0f);
                player.setXRot(8.0f);
                onServer(server, id, p -> {
                    if (p.serverLevel().getEntity(skeletonId) instanceof Skeleton s) {
                        s.discard();
                    }
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 8.0f);
                    spawn(p, true);
                });
            }
            case 762 -> zombieHit(server, id, "F primera persona perfecto");
            case 763, 764, 766 -> shot(mc, "F1-fp-perfecto-" + (t - 762));
            case 797 -> zombieHit(server, id, "F primera persona bueno");
            case 798, 799, 801 -> shot(mc, "F2-fp-bueno-" + (t - 797));
            case 830 -> ComfysCombat.LOGGER.info(
                    "[DevParryTiersTest] RESUMEN: perfectos={} buenos={} flechas devueltas={} apartadas={} | cargas: sin carga={} desgastes={} agotadas={} | guardias rotas={} | aperturas={} castigos={}",
                    Parry.STATS[0], Parry.STATS[3], Parry.STATS[1], Parry.STATS[4], ParryCharges.STATS[0], ParryCharges.STATS[1],
                    ParryCharges.STATS[2], Fencing.STATS[1], Openings.STATS[0], Openings.STATS[1]);
            case 840 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Tres parries perfectos seguidos (a los 0, 30 y 60 ticks de "start"); el tercero le rompe la guardia y luego tu golpe es el remate
    private static void breakRounds(Minecraft mc, LocalPlayer player, MinecraftServer server, UUID id, int t, int start, String part) {
        int d = t - start;
        if (d < 0 || d > 70) {
            return;
        }
        int round = d / 30 + 1;
        int r = d % 30;
        if (round <= 3 && r == 0) {
            guard(server, id, true);
        } else if (round <= 3 && r == 2) {
            zombieHit(server, id, part + " romper la guardia: perfecto " + round);
        } else if (round <= 3 && r == 10) {
            guard(server, id, false);
        }
        if (d == 63 || d == 64) {
            shot(mc, part + "4-rota-" + (d - 62));
        }
        if (d == 66) {
            playerHit(server, id, part + " remate tras romper la guardia con parries (x2)");
        }
    }

    private static void guard(MinecraftServer server, UUID id, boolean up) {
        onServer(server, id, p -> {
            p.setYRot(0.0f);
            Parry.devGuard(p, up);
        });
    }

    // El golpe del zombi al jugador (de verdad: pasa por la guardia, el parry y las cargas)
    private static void zombieHit(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> zombie(p, z -> {
            p.setYRot(0.0f);
            p.invulnerableTime = 0;
            z.removeEffect(com.comfyghoster.comfyscombat.ModEffects.STUNNED);
            float before = p.getHealth();
            float charges = ParryCharges.value(p);
            boolean hurt = z.doHurtTarget(p);
            ComfysCombat.LOGGER.info("[DevParryTiersTest] {}: hurt={} vida {} -> {} cargas {} -> {} | zombi abierto={} guardia={}%", what, hurt,
                    String.format("%.2f", before), String.format("%.2f", p.getHealth()), String.format("%.2f", charges),
                    String.format("%.2f", ParryCharges.value(p)), Openings.isOpen(z), Math.round(Fencing.poiseFraction(z) * 100.0f));
        }));
    }

    // Tu golpe al zombi (4 de daño de base): se ve el castigo de la apertura
    private static void playerHit(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> zombie(p, z -> {
            z.invulnerableTime = 0;
            float before = z.getHealth();
            boolean hurt = z.hurt(p.damageSources().playerAttack(p), 4.0f);
            ComfysCombat.LOGGER.info("[DevParryTiersTest] {}: entra={} daño={} (base 4, armadura aparte)", what, hurt,
                    String.format("%.2f", before - z.getHealth()));
        }));
    }

    // El contraataque de verdad (el combo SWORD_RIPOSTE desde la guardia, por ServerFists): su daño lo apunta el registro
    private static void riposte(LocalPlayer player, MinecraftServer server, UUID id, String what) {
        FistAnimator.playStrike(player, Strike.RIPOSTE);
        onServer(server, id, p -> zombie(p, z -> {
            z.invulnerableTime = 0;
            riposteBefore = z.getHealth();
            riposteWhat = what;
            ServerFists.handle(p, FistAction.STRIKE, Combo.SWORD_RIPOSTE.id, 0, z.getId());
        }));
    }

    // (el impacto del contraataque llega unos ticks después: se mira entonces)
    private static float riposteBefore;
    private static String riposteWhat = "";

    private static void logRiposte(MinecraftServer server, UUID id) {
        onServer(server, id, p -> zombie(p, z -> ComfysCombat.LOGGER.info("[DevParryTiersTest] {}: daño={}", riposteWhat,
                String.format("%.2f", riposteBefore - z.getHealth()))));
    }

    private static void arrow(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            if (p.serverLevel().getEntity(skeletonId) instanceof Skeleton skeleton) {
                skeletonBefore = skeleton.getHealth();
                Arrow arrow = new Arrow(p.serverLevel(), skeleton, new ItemStack(Items.ARROW), null);
                // (cerca del jugador: así llega en 1-2 ticks y se sabe en qué parte de la ventana)
                Vec3 from = p.position().add(0.0, 1.35, 3.0);
                arrow.setPos(from.x, from.y, from.z);
                Vec3 to = p.position().add(0.0, p.getBbHeight() * 0.6, 0.0).subtract(from);
                arrow.shoot(to.x, to.y, to.z, 2.4f, 0.0f);
                p.serverLevel().addFreshEntity(arrow);
            }
        });
    }

    private static void logArrow(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> {
            float after = p.serverLevel().getEntity(skeletonId) instanceof Skeleton s ? s.getHealth() : -1.0f;
            ComfysCombat.LOGGER.info("[DevParryTiersTest] {}: devueltas={} apartadas={} ({}) vida del esqueleto {} -> {} cargas={}", what,
                    Parry.STATS[1], Parry.STATS[4], Parry.lastDeflect, skeletonBefore, after, String.format("%.2f", ParryCharges.value(p)));
        });
    }

    // Un zombi nuevo delante del jugador (quieto, sin IA, mirándole y con el jugador de objetivo), con espada o sin ella
    private static void spawn(ServerPlayer p, boolean armed) {
        zombie(p, Zombie::discard);
        // (los bloqueos normales empujan al jugador hacia atrás: vuelve a su sitio, mirando hacia +Z)
        p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, p.getXRot());
        Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
        if (zombie == null) {
            return;
        }
        zombie.moveTo(0.5, p.getY(), 2.2, 180.0f, 0.0f);
        zombie.setYHeadRot(180.0f);
        zombie.setYBodyRot(180.0f);
        zombie.setNoAi(true);
        zombie.setSilent(true);
        zombie.setPersistenceRequired();
        if (armed) {
            zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        }
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200.0);
        zombie.setHealth(200.0f);
        p.serverLevel().addFreshEntity(zombie);
        zombie.setTarget(p);
        zombieId = zombie.getUUID();
        ComfysCombat.LOGGER.info("[DevParryTiersTest] zombi nuevo {}", armed ? "CON espada" : "SIN espada");
    }

    private static void zombie(ServerPlayer p, Consumer<Zombie> action) {
        if (zombieId != null && p.serverLevel().getEntity(zombieId) instanceof Zombie zombie) {
            action.accept(zombie);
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.HARD, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-parry-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevParryTiersTest] {}", message.getString()));
    }
}
