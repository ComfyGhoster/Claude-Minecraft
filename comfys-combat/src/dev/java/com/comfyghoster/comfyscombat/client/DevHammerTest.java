package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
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
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-martillo.txt. Comprueba que el martillazo en el aire es UNO
// por salto: cae desde 8 bloques sobre un zombi mirando abajo, da el martillazo y sigue haciendo clic sin parar; el registro
// ("[DevHammerTest]") cuenta los golpes que recibe el zombi antes de tocar el suelo (debe ser 1) y saca capturas del parpadeo
public final class DevHammerTest {
    private static final String WORLD = "comfyscombat-martillo";
    private static int ticks = -1;
    private static int hitsInAir;
    private static int clicks;
    private static int blocked;
    private static boolean landed;
    private static int shots;

    private DevHammerTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
            if (ticks > 0 && event.getEntity() instanceof Zombie && event.getSource().getEntity() instanceof ServerPlayer player) {
                if (!player.onGround() && !landed) {
                    hitsInAir++;
                }
                ComfysCombat.LOGGER.info("[DevHammerTest] golpe al zombi (jugador en el suelo={})", player.onGround());
            }
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && mc.level == null && new File(mc.gameDirectory, "comfyscombat-martillo.txt").exists()) {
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
        if (t == 20) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(18000L);
                server.setDifficulty(Difficulty.NORMAL, true);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2000, 4, false, false));
                Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(p.getX() + 1.0, p.getY(), p.getZ(), 90.0f, 0.0f);
                    zombie.setNoAi(true);
                    zombie.setHealth(zombie.getMaxHealth());
                    p.serverLevel().addFreshEntity(zombie);
                }
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (t == 40) {
            // Arriba, mirando al zombi desde encima
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY() + 8.0, p.getZ(), -90.0f, 70.0f));
        }
        // Cayendo: un clic cada 3 ticks (el primero, el martillazo; los demás deberían bloquearse)
        if (t > 45 && !landed && !player.onGround() && (player.fallDistance >= 2.5f || clicks > 0) && t % 3 == 0) {
            boolean lockedBefore = FistController.isAirLocked(player);
            click(mc.options.keyAttack);
            clicks++;
            if (lockedBefore) {
                blocked++;
            }
            ComfysCombat.LOGGER.info("[DevHammerTest] t={} clic {} (bloqueado={}, parpadea={}, caída={})", t, clicks, lockedBefore,
                    FistController.isAirBlinking(player), String.format("%.1f", player.fallDistance));
        }
        if (t > 50 && FistController.isAirBlinking(player) && shots < 3) {
            shots++;
            Screenshot.grab(mc.gameDirectory, "comfyscombat-parpadeo-" + t + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
        if (t > 50 && player.onGround() && !landed && clicks > 0) {
            landed = true;
            ComfysCombat.LOGGER.info("[DevHammerTest] RESULTADO: golpes en el aire = {} (martillo + patada en diagonal = 2); clics = {}, bloqueados = {}; "
                    + "bloqueo tras aterrizar = {}", hitsInAir, clicks, blocked, FistController.isAirLocked(player));
        }
        if (t == 200 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    // Un clic (se cuenta en la tecla, como al pulsarla)
    private static void click(KeyMapping key) {
        try {
            java.lang.reflect.Field clicks = KeyMapping.class.getDeclaredField("clickCount");
            clicks.setAccessible(true);
            clicks.setInt(key, clicks.getInt(key) + 1);
        } catch (ReflectiveOperationException e) {
            ComfysCombat.LOGGER.warn("[DevHammerTest] no se pudo hacer clic", e);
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
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, false, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(31337L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
