package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.BladeLock;
import com.comfyghoster.comfyscombat.BladeLockInputPayload;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Fencing;
import com.comfyghoster.comfyscombat.Openings;
import com.comfyghoster.comfyscombat.Parry;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-esgrima.txt. Un zombi con espada (quieto, sin IA, pero
// mirándote y con el jugador de objetivo) y la ESGRIMA de verdad (los golpes pasan por Fencing, ServerGuard, Openings, BladeLock y Parry):
//  1) cinco golpes de frente: chocan contra su hoja (gastan la guardia), la cuarta la rompe y el quinto entra con castigo
//  2) un golpe por la espalda: entra
//  3) parry perfecto a su golpe y contraataque (más daño)
//  4) hojas trabadas normales (clics de ataque simulados)
//  5) el forcejeo 1 contra 1 desde la primera persona (A/D simulados): cámara de perfil, franjas y barra; vuelve la primera persona
//  6) en primera persona: tu hoja para su golpe y el destello del aviso
//  7) un esqueleto dispara y el parry perfecto le devuelve la flecha
// Capturas en run/screenshots/comfyscombat-esgrima-*.png y el resultado de cada parte en el registro ("[DevFencingTest]")
public final class DevFencingTest {
    private static final String WORLD = "comfyscombat-esgrima";
    private static int ticks = -1;
    private static UUID zombieId;
    private static UUID skeletonId;
    private static float healthBefore;

    private DevFencingTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-esgrima.txt").exists()) {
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
        // 1) Intercambio de frente: cada 12 ticks un tajo del jugador
        if (t >= 40 && t <= 88 && (t - 40) % 12 == 0) {
            int n = (t - 40) / 12 + 1;
            FistAnimator.playStrike(player, n % 2 == 0 ? Strike.SLASH_L : Strike.SLASH_R);
            hit(server, id, "frente-" + n);
        }
        if (t >= 40 && t <= 92 && (t - 40) % 12 == 3) {
            shot(mc, "1-frente-" + ((t - 40) / 12 + 1));
        }
        // 4) Traba normal: clics de ataque
        if (t >= 222 && t <= 250 && t % 3 == 0) {
            BladeLockClient.press(BladeLockInputPayload.ATTACK);
        }
        // 5) Forcejeo: A y D alternadas cada tick (el servidor solo cuenta 14 por segundo)
        if (t >= 292 && t <= 370 && t % 2 == 0 && BladeLockClient.localLocked()) {
            BladeLockClient.press(t % 4 == 0 ? BladeLockInputPayload.LEFT : BladeLockInputPayload.RIGHT);
        }
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                server.setDifficulty(Difficulty.HARD, true);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 120, 2, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 120, 3, false, false));
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                Config.FENCING_MOB_BLOCK_CHANCE.set(1.0);
                Config.FENCING_PLAYER_BLOCK_CHANCE.set(1.0);
                Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(0.5, p.getY(), 2.2, 180.0f, 0.0f);
                    zombie.setYHeadRot(180.0f);
                    zombie.setYBodyRot(180.0f);
                    zombie.setNoAi(true);
                    zombie.setSilent(true);
                    zombie.setPersistenceRequired();
                    zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200.0);
                    zombie.setHealth(200.0f);
                    p.serverLevel().addFreshEntity(zombie);
                    zombie.setTarget(p);
                    zombieId = zombie.getUUID();
                }
            });
            case 20 -> {
                // En tercera persona, un poco de lado para ver a los dos
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setYRot(-50.0f);
                player.setXRot(18.0f);
            }
            // 2) Por la espalda
            case 120 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, p.getY(), 3.8, 180.0f, 10.0f));
            case 124 -> {
                player.setYRot(130.0f);
                player.setXRot(18.0f);
            }
            case 128 -> {
                FistAnimator.playStrike(player, Strike.SLASH_R);
                hit(server, id, "espalda");
            }
            case 131 -> shot(mc, "2-espalda");
            // 3) Parry: de vuelta delante; guardia y, 3 ticks después, su golpe
            case 150 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 10.0f);
                zombie(p, z -> z.invulnerableTime = 0);
            });
            case 154 -> {
                player.setYRot(-50.0f);
                player.setXRot(18.0f);
            }
            case 170 -> onServer(server, id, p -> {
                // (que la guardia del zombi esté llena otra vez y el golpe del jugador anterior no cuente)
                p.setYRot(0.0f);
                Parry.devGuard(p, true);
            });
            case 173 -> onServer(server, id, p -> zombie(p, z -> {
                float before = p.getHealth();
                boolean hurt = z.doHurtTarget(p);
                ComfysCombat.LOGGER.info("[DevFencingTest] parry: golpe del zombi hurt={} vida {} -> {}, abierto={}, parries={}", hurt,
                        before, p.getHealth(), Openings.isOpen(z), Parry.STATS[0]);
            }));
            case 174, 176, 180 -> shot(mc, "3-parry-" + (t - 173));
            case 182 -> onServer(server, id, p -> Parry.devGuard(p, false));
            case 184 -> {
                FistAnimator.playStrike(player, Strike.SLASH_R);
                hit(server, id, "contraataque");
            }
            case 187 -> shot(mc, "3-contraataque");
            // 4) Traba normal
            case 215 -> onServer(server, id, p -> {
                p.setYRot(0.0f);
                zombie(p, z -> {
                    boolean ok = BladeLock.devStart(p, z, false);
                    ComfysCombat.LOGGER.info("[DevFencingTest] traba normal empezada={}", ok);
                });
            });
            case 222, 232, 242 -> shot(mc, "4-traba-" + (t - 215));
            case 262 -> ComfysCombat.LOGGER.info("[DevFencingTest] traba normal: {}", BladeLock.lastResult);
            case 265 -> shot(mc, "4-traba-fin");
            // 5) Forcejeo desde la PRIMERA persona y con la interfaz (para ver franjas y barra)
            case 275 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                player.setYRot(0.0f);
                player.setXRot(5.0f);
            }
            case 280 -> onServer(server, id, p -> {
                p.setYRot(0.0f);
                zombie(p, z -> {
                    z.invulnerableTime = 0;
                    boolean ok = BladeLock.devStart(p, z, true);
                    ComfysCombat.LOGGER.info("[DevFencingTest] forcejeo empezado={}", ok);
                });
            });
            case 286, 294, 302, 310, 318, 326 -> shot(mc, "5-forcejeo-" + (t - 280));
            case 340 -> ComfysCombat.LOGGER.info("[DevFencingTest] forcejeo: {} | cámara de vuelta={}", BladeLock.lastResult,
                    mc.options.getCameraType());
            case 342 -> shot(mc, "5-forcejeo-fin");
            // 6) Primera persona: su golpe contra tu hoja (sin guardia: la hoja para sola) y el destello del aviso
            case 380 -> onServer(server, id, p -> zombie(p, z -> {
                p.setYRot(0.0f);
                p.invulnerableTime = 0;
                float before = p.getHealth();
                boolean hurt = z.doHurtTarget(p);
                ComfysCombat.LOGGER.info("[DevFencingTest] primera persona: tu hoja para hurt={} vida {} -> {}", hurt, before, p.getHealth());
            }));
            case 381, 383 -> shot(mc, "6-fp-para-" + (t - 380));
            case 395 -> onServer(server, id, p -> zombie(p, z -> Parry.cue(z, p, 10)));
            case 400, 404 -> shot(mc, "6-fp-aviso-" + (t - 395));
            // 7) Flecha devuelta
            case 420 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                onServer(server, id, p -> {
                    zombie(p, z -> {
                        z.discard();
                        ComfysCombat.LOGGER.info("[DevFencingTest] zombi retirado");
                    });
                    // (a un lado, sin nada en medio; el esqueleto con casco para que no arda al sol)
                    p.teleportTo(p.serverLevel(), 4.5, p.getY(), 0.5, 0.0f, 5.0f);
                    Skeleton skeleton = EntityType.SKELETON.create(p.serverLevel());
                    if (skeleton != null) {
                        skeleton.moveTo(4.5, p.getY(), 9.5, 180.0f, 0.0f);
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
            }
            case 425 -> {
                player.setYRot(-25.0f);
                player.setXRot(10.0f);
            }
            case 440 -> onServer(server, id, p -> {
                p.setYRot(0.0f);
                Parry.devGuard(p, true);
                if (p.serverLevel().getEntity(skeletonId) instanceof Skeleton skeleton) {
                    healthBefore = skeleton.getHealth();
                    Arrow arrow = new Arrow(p.serverLevel(), skeleton, new ItemStack(Items.ARROW), null);
                    Vec3 from = skeleton.getEyePosition().add(0.0, -0.1, -0.6);
                    arrow.setPos(from.x, from.y, from.z);
                    Vec3 to = p.position().add(0.0, p.getBbHeight() * 0.6, 0.0).subtract(from);
                    arrow.shoot(to.x, to.y + to.horizontalDistance() * 0.02, to.z, 2.4f, 0.0f);
                    p.serverLevel().addFreshEntity(arrow);
                }
            });
            case 442, 443, 444, 446, 449, 453 -> shot(mc, "7-flecha-" + (t - 440));
            case 475 -> onServer(server, id, p -> {
                float after = p.serverLevel().getEntity(skeletonId) instanceof Skeleton s ? s.getHealth() : -1.0f;
                ComfysCombat.LOGGER.info("[DevFencingTest] flecha: devueltas={} ({}) vida del esqueleto {} -> {}", Parry.STATS[1],
                        Parry.lastDeflect, healthBefore, after);
                Parry.devGuard(p, false);
            });
            case 480 -> ComfysCombat.LOGGER.info(
                    "[DevFencingTest] RESUMEN esgrima: paradas={} roturas={} lado/espalda={} pillado={} sin parar={} trabas={} rodea={} | aperturas={} castigos={} | parry={} flechas={} avisos={} | trabas={} forcejeos={} ganaJugador={} ganaMob={} separados={}",
                    Fencing.STATS[0], Fencing.STATS[1], Fencing.STATS[2], Fencing.STATS[3], Fencing.STATS[4], Fencing.STATS[5],
                    Fencing.STATS[6], Openings.STATS[0], Openings.STATS[1], Parry.STATS[0], Parry.STATS[1], Parry.STATS[2],
                    BladeLock.STATS[0], BladeLock.STATS[1], BladeLock.STATS[2], BladeLock.STATS[3], BladeLock.STATS[4]);
            case 490 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Un tajo del jugador al zombi, por el camino de verdad (el daño pasa por la esgrima): registra si entró y cuánto
    private static void hit(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> zombie(p, z -> {
            z.invulnerableTime = 0;
            float before = z.getHealth();
            boolean hurt = z.hurt(p.damageSources().playerAttack(p), 4.0f);
            ComfysCombat.LOGGER.info("[DevFencingTest] golpe {}: entra={} daño={} (abierto={}, guardia={}%)", what, hurt,
                    String.format("%.2f", before - z.getHealth()), Openings.isOpen(z), Math.round(Fencing.poiseFraction(z) * 100.0f));
        }));
    }

    private static void zombie(ServerPlayer p, Consumer<Zombie> action) {
        if (p.serverLevel().getEntity(zombieId) instanceof Zombie zombie) {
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
        Screenshot.grab(mc.gameDirectory, "comfyscombat-esgrima-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevFencingTest] {}", message.getString()));
    }
}
