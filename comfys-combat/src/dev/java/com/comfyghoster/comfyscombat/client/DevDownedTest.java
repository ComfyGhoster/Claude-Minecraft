package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Downed;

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

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfyscombat-derribo.txt. En el jar del modpack no hace nada. Prueba el derribado con un solo jugador (hace como si
// hubiera otro que pudiera ayudar): le derriba, fotografía el HUD y el gateo, prueba el empujón, pone un zombi al lado
// (tiene que ignorarle), le levanta, enseña la pose de reanimar y, al final, le deja desangrarse. Capturas en
// run/screenshots/ y datos en logs/latest.log ("[DevDownedTest]")
public final class DevDownedTest {
    private static final String WORLD = "comfyscombat-derribo";
    private static int ticks = -1;
    private static boolean sideView;
    private static double shoveFromZ;

    private DevDownedTest() {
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
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && new File(mc.gameDirectory, "comfyscombat-derribo.txt").exists()) {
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
        // Más lento para poder mirarlo: 10 ticks por segundo en vez de 20
        if (t == 2 && mc.getSingleplayerServer() != null) {
            net.minecraft.server.MinecraftServer slowServer = mc.getSingleplayerServer();
            slowServer.execute(() -> slowServer.tickRateManager().setTickRate(10.0f));
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 210 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        java.util.UUID id = player.getUUID();
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        if (t == 5) {
            Downed.devAlwaysHelper = true;
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.server.setDifficulty(Difficulty.NORMAL, true);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 15.0f);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            player.setYRot(0.0f);
            player.setXRot(15.0f);
        }
        // Todo lo demás, 3 s más tarde: al entrar al mundo Minecraft da 3 s de invulnerabilidad
        switch (t - 60) {
            case 15 -> shot(mc, "antes");
            // Un golpe que le mataría: tiene que quedar derribado
            case 20 -> onServer(server, id, p -> p.hurt(p.damageSources().generic(), 1000.0f));
            case 21, 22, 23 -> log(mc, server, id, "justo tras el golpe");
            case 30 -> log(mc, server, id, "tras el golpe");
            case 31 -> shot(mc, "derribado-hud");
            // Un zombi a 3 bloques: no tiene que perseguirle ni hacerle daño
            case 32 -> onServer(server, id, p -> {
                Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(p.getX(), p.getY(), p.getZ() + 3.0, 180.0f, 0.0f);
                    zombie.finalizeSpawn(p.serverLevel(), p.serverLevel().getCurrentDifficultyAt(zombie.blockPosition()),
                            MobSpawnType.COMMAND, null);
                    zombie.setTarget(p);
                    p.serverLevel().addFreshEntity(zombie);
                }
            });
            case 70 -> {
                log(mc, server, id, "con el zombi al lado 2 s");
                onServer(server, id, p -> {
                    for (Zombie zombie : p.serverLevel().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(10))) {
                        ComfysCombat.LOGGER.info("[DevDownedTest] zombi: objetivo={} distancia={}", zombie.getTarget(),
                                String.format("%.2f", zombie.distanceTo(p)));
                    }
                });
                shot(mc, "zombi");
            }
            // El empujón (Espacio): una voltereta. De perfil, tick a tick
            case 71 -> {
                sideView = true;
                mc.options.hideGui = true;
                // Fuera el zombi, que está justo delante y frenaría la voltereta
                onServer(server, id, p -> p.serverLevel().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(20))
                        .forEach(Zombie::discard));
            }
            case 72 -> {
                shoveFromZ = player.getZ();
                mc.options.keyJump.setDown(true);
            }
            case 73 -> mc.options.keyJump.setDown(false);
            case 74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85, 86, 87 -> shot(mc, "voltereta-" + (t - 60 - 73));
            case 88 -> {
                mc.options.hideGui = false;
                ComfysCombat.LOGGER.info("[DevDownedTest] empujón: avanzó {} bloques",
                        String.format("%.2f", player.getZ() - shoveFromZ));
            }
            // Gatear de perfil
            case 89 -> mc.options.keyLeft.setDown(true);
            case 96 -> shot(mc, "gateando-perfil");
            case 100 -> {
                mc.options.keyLeft.setDown(false);
                sideView = false;
                onServer(server, id, p -> {
                    p.serverLevel().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(20)).forEach(z -> z.discard());
                    Downed.devRevive(p);
                });
            }
            case 106 -> log(mc, server, id, "tras reanimarle");
            // La pose de quien reanima, en tu propio personaje: de perfil y de frente
            case 108 -> {
                DownedClient.devForceRevive = true;
                sideView = true;
                player.setXRot(35.0f);
            }
            case 116 -> shot(mc, "reanimando-perfil");
            case 119 -> shot(mc, "reanimando-perfil-2");
            case 121 -> {
                sideView = false;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                player.setXRot(-10.0f);
            }
            case 126 -> shot(mc, "reanimando-frente");
            case 128 -> {
                DownedClient.devForceRevive = false;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setXRot(15.0f);
            }
            // Otra vez al suelo, y casi sin vida: tiene que desangrarse y morir de verdad
            case 132 -> onServer(server, id, p -> p.hurt(p.damageSources().generic(), 1000.0f));
            case 140 -> onServer(server, id, Downed::devBleedSoon);
            case 150 -> log(mc, server, id, "tras desangrarse");
            case 152 -> shot(mc, "muerte");
            case 160 -> {
                Downed.devAlwaysHelper = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            }
            default -> {
            }
        }
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void log(Minecraft mc, MinecraftServer server, java.util.UUID id, String when) {
        LocalPlayer player = mc.player;
        ComfysCombat.LOGGER.info("[DevDownedTest] {} | cliente: derribado={} pose={} vida={} muerto={} deathTime={} hurtTime={}",
                when, player != null && Downed.isDowned(player), player != null ? player.getPose() : "?",
                player != null ? player.getHealth() : -1.0f, player == null || !player.isAlive(),
                player != null ? player.deathTime : -1, player != null ? player.hurtTime : -1);
        onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevDownedTest] {} | servidor: derribado={} pose={} vida={} vivo={}",
                when, Downed.isDowned(p), p.getPose(), p.getHealth(), p.isAlive()));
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevDownedTest] {}", message.getString()));
    }
}
