package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Parry;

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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-aviso.txt. ¿Sirve el AVISO DEL PARRY PERFECTO? Enemigos con su
// IA de verdad atacan, y un jugador simulado levanta la guardia REACTION ticks después de VER cada destello (como una persona), sin mirar nada
// más. Por cada enemigo apunta: destellos, golpes que llegan, parries perfectos y buenos. Capturas: run/screenshots/comfyscombat-aviso-*.png
public final class DevCueTest {
    private static final String WORLD = "comfyscombat-aviso";
    // 0,25 s, lo que tarda una persona, y 1 tick de la guardia
    private static final int REACTION = 6;
    private static final int PHASE_TICKS = 220;
    private static final String[] PHASES = { "zombi a puño", "zombi con espada", "duelista a puño", "duelista con espada", "vindicador",
            "esqueleto con arco", "zombi en primera persona", "bebé (sin aviso)", "zombi, tú con pico (sin aviso ni parry)", "zombi, tú con hacha",
            "zombi, tú con pala", "piglin bruto", "zombi, reacción lenta (0,4 s)", "esqueleto a puñetazos (Scary Monsters)",
            "zombi, tú con TRIDENTE (tecla de verdad)", "zombi, tú APUNTANDO con el tridente (soltar y pulsar)",
            "zombi, tú con el tridente y el clic derecho MANTENIDO" };
    private static int ticks = -1;
    private static int seen;
    private static int guardAt = -1;
    private static int shotAt = -1;
    private static int shots;
    private static volatile int hits;
    private static int[] before = new int[5];
    private static UUID mobId;
    private static volatile int guardServer;
    private static volatile int seenServer;
    // Los enemigos que se prueban: los números de PHASES escritos en el archivo (vacío = todos)
    private static int[] order;

    private DevCueTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer && event.getSource().getEntity() instanceof Mob) {
                hits++;
                ServerPlayer p = (ServerPlayer) event.getEntity();
                int now = p.server.getTickCount();
                ComfysCombat.LOGGER.info("[DevCueTest]   golpe en {} | guardia hace {} | destello visto hace {} | ángulo {} | anulado {} daño {}", now, now - guardServer, now - seenServer,
                        event.getSource().getSourcePosition() == null ? "?" : Math.round(Math.toDegrees(Math.acos(net.minecraft.util.Mth.clamp(event.getSource().getSourcePosition().subtract(p.position()).multiply(1, 0, 1).normalize().dot(p.getViewVector(1.0f).multiply(1, 0, 1).normalize()), -1, 1)))), event.isCanceled(), event.getAmount());
            }
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-aviso.txt").exists()) {
                ticks = 0;
                order = java.util.stream.IntStream.range(0, PHASES.length).toArray();
                try {
                    String text = java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("comfyscombat-aviso.txt")).trim();
                    if (!text.isEmpty()) {
                        order = java.util.Arrays.stream(text.split(" ")).mapToInt(Integer::parseInt).toArray();
                    }
                } catch (java.io.IOException e) {
                    ComfysCombat.LOGGER.warn("[DevCueTest]", e);
                }
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null && ticks > 3) {
            mc.setScreen(null);
        }
        int t = ++ticks - 80;
        if (t < 0) {
            return;
        }
        UUID id = player.getUUID();
        int slot = t / PHASE_TICKS;
        int phase = slot < order.length ? order[slot] : -1;
        int in = t % PHASE_TICKS;
        if (in == 0) {
            if (slot > 0) {
                int[] s = Parry.STATS;
                ComfysCombat.LOGGER.info("[DevCueTest] {}: destellos={} golpes={} | perfectos={} buenos={} | flechas devueltas={} apartadas={}",
                        PHASES[order[slot - 1]], ClashFx.cuesShown - before[4], hits, s[0] - before[0], s[3] - before[3], s[1] - before[1], s[4] - before[2]);
            }
            if (phase < 0) {
                mc.stop();
                return;
            }
            before = new int[] { Parry.STATS[0], Parry.STATS[1], Parry.STATS[4], Parry.STATS[3], ClashFx.cuesShown };
            hits = 0;
            shots = 0;
            guardAt = -1;
            shotAt = -1;
            seen = ClashFx.cuesShown;
            mc.options.setCameraType(phase == 6 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> start(p, phase));
        }
        // (un toque para que sepa que estás ahí: con Scary Monsters, el que no te ha visto no ataca)
        if (in % 100 == 5) {
            onServer(server, id, p -> {
                if (p.serverLevel().getEntity(mobId) instanceof Mob mob) {
                    mob.hurt(p.damageSources().playerAttack(p), 1.0f);
                }
            });
        }
        // Mira siempre al enemigo (la guardia solo cubre lo de delante)
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (e.getUUID().equals(mobId)) {
                Vec3 to = e.getEyePosition().subtract(player.getEyePosition());
                player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - (phase == 6 ? 0.0f : 25.0f));
                player.setXRot(10.0f);
            }
        }
        if (ClashFx.cuesShown != seen) {
            seen = ClashFx.cuesShown;
            guardAt = t + (phase == 12 ? 8 : REACTION);
            seenServer = server.getTickCount();
            shotAt = t + 1;
        }
        if (t == shotAt && shots++ < 3) {
            Screenshot.grab(mc.gameDirectory, "comfyscombat-aviso-" + phase + "-" + shots + ".png", mc.getMainRenderTarget(), m -> { });
        }
        if (phase >= 14) {
            // Con la tecla: pulsada un rato al ver el destello. En la 15, mantenida desde el principio (apuntando): al verlo, soltar un tick y pulsar
            boolean pressed = t >= guardAt && t < guardAt + 7 && guardAt >= 0;
            boolean down = phase == 16 ? in > 2 : phase == 15 ? in > 2 && t != guardAt - 1 && t != guardAt + 7 : pressed;
            mc.options.keyUse.setDown(down);
            if (t == guardAt) {
                guardServer = server.getTickCount();
                double gap = 99.0;
                for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                    gap = e.getUUID().equals(mobId) ? e.distanceTo(player) : gap;
                }
                ComfysCombat.LOGGER.info("[DevCueTest]   pulso el clic derecho con el enemigo a {} bloques", String.format("%.1f", gap));
            } else if (t == guardAt + 3) {
                ComfysCombat.LOGGER.info("[DevCueTest]   -> cubierto={} apuntando={}", FistAnimator.isGuarding(player), player.isUsingItem());
            }
            return;
        }
        if (t == guardAt) {
            onServer(server, id, p -> {
                guardServer = p.server.getTickCount();
                Parry.devGuard(p, true);
            });
        } else if (t == guardAt + 7) {
            onServer(server, id, p -> Parry.devGuard(p, false));
        }
    }

    private static void start(ServerPlayer p, int phase) {
        MinecraftServer server = p.server;
        server.setDifficulty(Difficulty.NORMAL, true);
        p.setGameMode(GameType.SURVIVAL);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 600, 3, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 600, 4, false, false));
        p.serverLevel().setDayTime(18000L);
        Parry.devGuard(p, false);
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(phase == 8 ? Items.IRON_PICKAXE : phase == 9 ? Items.IRON_AXE : phase == 10 ? Items.IRON_SHOVEL : phase >= 14 ? Items.TRIDENT : Items.IRON_SWORD));
        for (net.minecraft.world.entity.Entity e : p.serverLevel().getAllEntities()) {
            if (e instanceof Mob || e instanceof net.minecraft.world.entity.projectile.Projectile) {
                e.discard();
            }
        }
        p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
        Config.FENCING_MOB_BLOCK_CHANCE.set(0.0);
        Config.FENCING_PLAYER_BLOCK_CHANCE.set(0.0);
        Config.MOB_DUEL_PERCENT.set(phase == 2 || phase == 3 ? 100 : 0);
        EntityType<? extends Mob> type = phase == 4 ? EntityType.VINDICATOR : phase == 11 ? EntityType.PIGLIN_BRUTE : phase == 5 || phase == 13 ? EntityType.SKELETON : EntityType.ZOMBIE;
        Mob mob = type.create(p.serverLevel());
        if (mob == null) {
            return;
        }
        mob.moveTo(0.5, p.getY(), phase == 5 ? 9.5 : phase == 13 ? 3.0 : 5.5, 180.0f, 0.0f);
        if (mob instanceof Zombie zombie) {
            zombie.setBaby(phase == 7);
        }
        if (phase == 1 || phase == 3) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        } else if (phase == 4 || phase == 11) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        } else if (phase == 5 || phase == 13) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        }
        mob.setPersistenceRequired();
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
        mob.setHealth(400.0f);
        mobId = mob.getUUID();
        p.serverLevel().addFreshEntity(mob);
        mob.setTarget(p);
        if (mob instanceof net.minecraft.world.entity.monster.piglin.PiglinBrute brute) {
            brute.setImmuneToZombification(true);
            brute.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ANGRY_AT, p.getUUID());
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
