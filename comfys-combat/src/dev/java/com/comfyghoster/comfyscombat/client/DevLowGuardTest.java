package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Parry;
import com.comfyghoster.comfyscombat.ParryCharges;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-golpebajo.txt. GOLPES BAJOS (LowBlows): qué ataques para la guardia de pie,
// agachado y gateando, con la espada (guardia y parry), con el escudo y sin cubrirse (la hoja de la esgrima, 40 golpes). Todo en el registro
public final class DevLowGuardTest {
    private static final String WORLD = "comfyscombat-golpebajo";
    private static final String[] MOBS = { "zombi", "zombi con espada", "arrastrandose", "bebe", "bebe con espada", "bebe en un bloque", "araña", "lobo", "slime pequeño", "tumbado" };
    private static final int PHASE = 34;
    private static int ticks = -1;

    private DevLowGuardTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null && new File(mc.gameDirectory, "comfyscombat-golpebajo.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks - 30;
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        if (t < 0) {
            return;
        }
        int phase = t / PHASE;
        int s = t % PHASE;
        // fase = pose (0 de pie, 1 agachado, 2 gateando) * 3 + defensa (0 guardia con espada, 1 escudo, 2 nada)
        if (phase >= 9) {
            mc.options.keyShift.setDown(false);
            mc.options.keyUse.setDown(false);
            mc.stop();
            return;
        }
        int pose = phase / 3;
        int defence = phase % 3;
        mc.options.keyShift.setDown(pose == 1);
        // El escudo, con la tecla de verdad (si no, el cliente lo suelta)
        mc.options.keyUse.setDown(defence == 1 && s >= 12);
        player.setYRot(0.0f);
        player.setXRot(0.0f);
        UUID id = player.getUUID();
        if (s == 0) {
            player.setForcedPose(pose == 2 ? Pose.SWIMMING : null);
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.setForcedPose(pose == 2 ? Pose.SWIMMING : null);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                p.stopUsingItem();
                Parry.devGuard(p, false);
                p.getCooldowns().removeCooldown(Items.SHIELD);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                p.setItemInHand(InteractionHand.OFF_HAND, defence == 1 ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
            });
        } else if (s == 12) {
            onServer(server, id, p -> {
                if (defence == 0) {
                    Parry.devGuard(p, true);
                }
            });
        } else if (s == 32) {
            onServer(server, id, p -> hitAll(p, pose, defence));
        }
    }

    private static void hitAll(ServerPlayer p, int pose, int defence) {
        StringBuilder out = new StringBuilder(defence == 1 ? "[escudo arriba: " + p.isBlocking() + "] " : "");
        for (int i = 0; i < MOBS.length; i++) {
            Mob mob = spawn(p, i);
            if (mob == null) {
                out.append(MOBS[i]).append("=? ");
                continue;
            }
            out.append(MOBS[i]).append("(").append(String.format("%.2f", mob.getBbHeight())).append(")=");
            if (defence == 2) {
                int stopped = 0;
                for (int n = 0; n < 40; n++) {
                    stopped += hit(p, mob) ? 0 : 1;
                }
                out.append(stopped).append("/40 ");
            } else {
                out.append(hit(p, mob) ? "ENTRA" : "para");
                if (defence == 0) {
                    // Y el parry: la guardia recién levantada
                    Parry.devGuard(p, false);
                    Parry.devGuard(p, true);
                    com.comfyghoster.comfyscombat.Parry.STATS[0] = 0;
                    out.append(hit(p, mob) ? "/ENTRA" : "/para").append(Parry.STATS[0] > 0 ? "(perfecto)" : "");
                }
                out.append(" ");
            }
            mob.discard();
        }
        ComfysCombat.LOGGER.info("[golpebajo] {} {}: {}", new String[] { "DE PIE", "AGACHADO", "GATEANDO" }[pose],
                new String[] { "guardia/parry", "escudo", "sin cubrirse" }[defence], out);
    }

    private static boolean hit(ServerPlayer p, Mob mob) {
        ParryCharges.devSet(p, 3.0f);
        p.getCooldowns().removeCooldown(Items.SHIELD);
        p.setHealth(20.0f);
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().mobAttack(mob), 3.0f);
        boolean entered = p.getHealth() < 20.0f;
        p.setHealth(20.0f);
        return entered;
    }

    private static Mob spawn(ServerPlayer p, int kind) {
        Mob mob = switch (kind) {
            case 6 -> EntityType.SPIDER.create(p.serverLevel());
            case 7 -> EntityType.WOLF.create(p.serverLevel());
            case 8 -> EntityType.SLIME.create(p.serverLevel());
            default -> EntityType.ZOMBIE.create(p.serverLevel());
        };
        mob.moveTo(0.5, p.getY() + (kind == 5 ? 1.0 : 0.0), 2.0, 180.0f, 0.0f);
        mob.setBaby(kind >= 3 && kind <= 5);
        mob.setNoAi(true);
        mob.setItemInHand(InteractionHand.MAIN_HAND, kind == 1 || kind == 4 ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
        if (mob instanceof net.minecraft.world.entity.monster.Slime slime) {
            slime.setSize(2, true);
        }
        p.serverLevel().addFreshEntity(mob);
        if (kind == 2) {
            // El de verdad: Comfy's Scary Monsters
            try {
                Class.forName("com.comfyghoster.comfysscarymonsters.crawl.CrawlLogic").getMethod("makeLegless", Mob.class).invoke(null, mob);
            } catch (ReflectiveOperationException e) {
                ComfysCombat.LOGGER.error("[golpebajo] sin Scary Monsters", e);
                mob.discard();
                return null;
            }
        } else if (kind == 9) {
            mob.setPose(Pose.SWIMMING);
        }
        return mob;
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(56L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
