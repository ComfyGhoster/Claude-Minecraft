package com.comfyghoster.comfysmelodies;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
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

// (vive en src/dev/java: no entra en el jar publicado; la carga ComfysMelodies por reflexión)
// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysmelodies-pelea.txt. En un mundo plano nuevo (supervivencia, de
// día) aparece un zombi a unos bloques, te persigue (empieza la música de pelea) y a los pocos segundos se le mata. El registro apunta
// cada medio segundo si hay pelea y qué suena ("[DevMusicTest]"), para ver cuánto tarda en volver la música del sitio
public final class DevMusicTest {
    private static final String WORLD = "comfysmelodies-pelea";
    private static int ticks = -1;
    private static int zombieId = -1;
    private static boolean epicMode;
    // PRUEBA DEL AVISO "Está sonando" (run/comfysmelodies-aviso.txt): suena una canción y se hace una captura con el aviso
    private static boolean toastMode;
    private static boolean pauseTest; // run/comfysmelodies-pausa.txt (con aviso.txt): la música debe seguir sonando en el menú de pausa

    private DevMusicTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysmelodies-aviso.txt").exists()) {
                ticks = 0;
                toastMode = true;
                pauseTest = new File(mc.gameDirectory, "comfysmelodies-pausa.txt").exists();
                openWorld(mc);
                return;
            }
            if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysmelodies-hora.txt").exists()) {
                ticks = 0;
                timeMode = true;
                openWorld(mc);
            } else if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysmelodies-cueva.txt").exists()) {
                ticks = 0;
                caveMode = true;
                openWorld(mc);
            } else if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysmelodies-bioma.txt").exists()) {
                ticks = 0;
                biomeMode = true;
                loopMode = new File(mc.gameDirectory, "comfysmelodies-bucle.txt").exists();
                openWorld(mc);
            } else if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysmelodies-pelea.txt").exists()) {
                ticks = 0;
                // (con run/comfysmelodies-epica.txt además: suena "Beyond the Horizon", que la pelea no debe cortar; a los 300 ticks se
                // salta y entonces sí debe entrar la música de combate)
                epicMode = new File(mc.gameDirectory, "comfysmelodies-epica.txt").exists();
                // (con run/comfysmelodies-silencio.txt además: antes de la pelea hay un SILENCIO; al acabar debe seguir el silencio)
                silenceMode = new File(mc.gameDirectory, "comfysmelodies-silencio.txt").exists();
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null && !(pauseTest && t > 80)) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = mc.player.getUUID();
        if (toastMode) {
            if (t == 20) {
                onServer(server, id, p -> p.serverLevel().setDayTime(6000L));
            } else if (t == 60) {
                MusicDirector.devPlay("day_beyond_the_horizon");
            } else if (t == 75) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "comfysmelodies-aviso.png", mc.getMainRenderTarget(),
                        m -> log(t, m.getString()));
            } else if (pauseTest && t == 70 && new File(mc.gameDirectory, "comfysmelodies-pausa-off.txt").exists()) {
                Config.MUSIC_IN_PAUSE.set(false); // comprobación: con la opción apagada la música debe congelarse
            } else if (pauseTest && t == 80) {
                mc.pauseGame(false); // abre el menú de pausa: Minecraft congela los sonidos
            } else if (pauseTest && (t == 120 || t == 160)) {
                log(t, "en pausa=" + mc.isPaused() + " pantalla=" + (mc.screen == null ? "-" : mc.screen.getClass().getSimpleName()));
                MusicDirector.devLogCurrent("En pausa t=" + t);
            } else if (t == (pauseTest ? 180 : 100) && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            return;
        }
        if (biomeMode) {
            biomeTick(mc, server, id, t);
            return;
        }
        if (timeMode) {
            timeTick(mc, server, id, t);
            return;
        }
        if (caveMode) {
            caveTick(mc, server, id, t);
            return;
        }
        switch (t) {
            case 20 -> onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.serverLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
                // (que el zombi no le mate durante la prueba)
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2000, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 2000, 4, false, false));
            });
            case 140 -> onServer(server, id, p -> {
                Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(p.getX() + 6, p.getY(), p.getZ(), 0.0f, 0.0f);
                    zombie.setTarget(p);
                    p.serverLevel().addFreshEntity(zombie);
                    zombieId = zombie.getId();
                }
                log(t, "aparece el zombi");
            });
            case 100 -> {
                if (epicMode) {
                    MusicDirector.devPlay("day_beyond_the_horizon");
                    log(t, "suena la canción épica");
                } else if (silenceMode) {
                    MusicDirector.devSilence(20);
                    log(t, "silencio de 20 s antes de la pelea: al acabarla NO debe empezar una canción");
                } else {
                    log(t, "antes de la pelea suena: " + MusicDirector.describe().replace('\n', '|') + " -> al acabar debe volver la MISMA");
                }
            }
            case 300 -> {
                if (epicMode) {
                    MusicDirector.skip();
                    log(t, "se salta la canción épica");
                }
            }
            case 400 -> onServer(server, id, p -> {
                if (p.serverLevel().getEntity(zombieId) instanceof Zombie zombie) {
                    zombie.kill();
                }
                log(t, "muere el zombi");
            });
            case 600 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        if (t >= 100 && t % 10 == 0) {
            log(t, MusicDirector.describe().replace('\n', '|'));
        }
    }

    // PRUEBA DE /time set (run/comfysmelodies-hora.txt): con un silencio en marcha, pasar a la noche NO debe arrancar música (el
    // silencio sigue); con música sonando, pasar al día cambia de canción con fundido. Después, una canción elegida a mano (un bucle)
    // debe sonar una sola vez
    private static boolean timeMode;
    private static boolean silenceMode;

    // PRUEBA DE LA CUEVA (run/comfysmelodies-cueva.txt): se pinta un bioma de cueva alrededor (dripstone_caves) y luego se quita.
    // 1) Suena una canción de día -> cueva (suena la de cueva) -> fuera: debe volver la MISMA canción de día, donde iba.
    // 2) Hay un silencio -> cueva (su música empieza enseguida) -> fuera: debe seguir el SILENCIO, no una canción nueva
    private static boolean caveMode;

    private static void caveTick(Minecraft mc, MinecraftServer server, UUID id, int t) {
        switch (t) {
            case 20 -> onServer(server, id, p -> {
                p.setGameMode(GameType.CREATIVE);
                p.serverLevel().setDayTime(6000L);
            });
            case 140 -> log(t, "antes de la cueva suena: " + MusicDirector.describe().replace((char) 10, '|') + " -> al salir debe volver la MISMA");
            case 160 -> {
                paint(server, id, "minecraft:dripstone_caves");
                log(t, "entra en la cueva");
            }
            case 400 -> {
                paint(server, id, "minecraft:plains");
                log(t, "sale de la cueva");
            }
            case 700 -> {
                MusicDirector.devSilence(30);
                log(t, "silencio de 30 s antes de la cueva");
            }
            case 760 -> {
                paint(server, id, "minecraft:dripstone_caves");
                log(t, "entra en la cueva durante el silencio (su música debe empezar)");
            }
            case 1000 -> {
                paint(server, id, "minecraft:plains");
                log(t, "sale de la cueva: debe seguir el SILENCIO");
            }
            case 1400 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
        if (t >= 100 && t % 20 == 0) {
            log(t, MusicDirector.describe().replace((char) 10, '|'));
        }
    }

    private static void timeTick(Minecraft mc, MinecraftServer server, UUID id, int t) {
        switch (t) {
            case 20 -> onServer(server, id, p -> {
                p.setGameMode(GameType.CREATIVE);
                p.serverLevel().setDayTime(6000L);
            });
            case 120 -> {
                MusicDirector.devSilence(60);
                log(t, "silencio de 60 s");
            }
            case 200 -> {
                onServer(server, id, p -> p.serverLevel().setDayTime(14000L));
                log(t, "/time set night durante el silencio: NO debe empezar música");
            }
            case 600 -> {
                MusicDirector.devSilence(0);
                log(t, "se acaba el silencio: debe sonar la noche");
            }
            case 760 -> {
                onServer(server, id, p -> p.serverLevel().setDayTime(6000L));
                log(t, "/time set day con música: debe cambiar a una de día");
            }
            case 960 -> {
                MusicDirector.playChosen("swamp_mischief_in_the_moss");
                log(t, "elegida a mano: pantano (bucle) -> debe sonar sin bucle");
            }
            case 1000 -> onServer(server, id, p -> p.serverLevel().setDayTime(14000L));
            case 1100 -> mc.stop();
            default -> {
            }
        }
        if (t >= 100 && t % 20 == 0) {
            log(t, MusicDirector.describe().replace((char) 10, '|') + " looping=" + MusicDirector.devLooping());
        }
    }

    // PRUEBA DE PAUSA Y REANUDACIÓN DE LA MÚSICA DE BIOMA (archivo run/comfysmelodies-bioma.txt): un bosque y un desierto pintados con
    // fillbiome en un mundo plano; bosque -> desierto (el tema del bosque se pausa) -> bosque (se reanuda) -> desierto -> esperar más de
    // biomeResumeMinutes (1 en la prueba: caduca) -> bosque (empieza de 0)
    private static boolean biomeMode;

    // PRUEBA DEL SILENCIO EN LOS BUCLES (run/comfysmelodies-bioma.txt + run/comfysmelodies-bucle.txt): en un bosque, el bucle dura
    // 15 s en vez de minutos, se apaga en 8 s, hay 8 s de silencio y vuelve a empezar
    private static boolean loopMode;

    private static void loopTick(Minecraft mc, MinecraftServer server, UUID id, int t) {
        switch (t) {
            case 20 -> {
                MusicDirector.devLoopSeconds = 15;
                Config.PAUSE_MIN_SECONDS.set(8);
                Config.PAUSE_MAX_SECONDS.set(8);
                onServer(server, id, p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), 16.5, -60.0, 16.5, 0.0f, 0.0f);
                });
            }
            case 40 -> paint(server, id, "minecraft:forest");
            case 900 -> {
                MusicDirector.devPlay("forest_wandering_the_ancient_wilds");
                log(t, "suena la canción tranquila de bosque");
            }
            case 4700 -> log(t, "la canción tranquila ya terminó sola: debe venir un silencio LARGO (150-360 s)");
            case 4900 -> {
                Config.PAUSE_MIN_SECONDS.set(45);
                Config.PAUSE_MAX_SECONDS.set(150);
                mc.stop();
            }
            default -> {
            }
        }
        if (t >= 40 && t % 20 == 0) {
            log(t, MusicDirector.describe().replace((char) 10, '|'));
        }
    }

    private static void biomeTick(Minecraft mc, MinecraftServer server, UUID id, int t) {
        if (loopMode) {
            loopTick(mc, server, id, t);
            return;
        }
        switch (t) {
            case 20 -> {
                Config.BIOME_RESUME_MINUTES.set(1);
                onServer(server, id, p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), 16.5, -60.0, 16.5, 0.0f, 0.0f);
                });
                log(t, "al bosque");
            }
            case 40 -> paint(server, id, "minecraft:forest");
            case 60 -> log(t, "bioma en el cliente: " + mc.level.getBiome(mc.player.blockPosition()).getRegisteredName() + " y=" + mc.player.getY());
            case 320 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 230.5, -60.0, 16.5, 0.0f, 0.0f));
                log(t, "al desierto");
            }
            case 340 -> paint(server, id, "minecraft:desert");
            case 700 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 16.5, -60.0, 16.5, 0.0f, 0.0f));
                log(t, "vuelta al bosque (debe reanudarse)");
            }
            case 1000 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 230.5, -60.0, 16.5, 0.0f, 0.0f));
                log(t, "al desierto otra vez (esperar a que caduque)");
            }
            case 2500 -> {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 16.5, -60.0, 16.5, 0.0f, 0.0f));
                log(t, "vuelta al bosque tras caducar (debe empezar de 0)");
            }
            case 2800 -> mc.stop();
            default -> {
            }
        }
        if (t >= 40 && t % 20 == 0) {
            log(t, MusicDirector.describe().replace((char) 10, '|'));
        }
    }

    // Pinta el bioma alrededor del jugador (con los chunks ya cargados)
    private static void paint(MinecraftServer server, UUID id, String biome) {
        onServer(server, id, p -> server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4),
                "fillbiome ~-24 -64 ~-24 ~24 -56 ~24 " + biome));
    }

    private static void log(int t, String text) {
        LogUtils.getLogger().info("[DevMusicTest] t={} ({}s) {}", t, String.format("%.1f", t / 20.0), text);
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
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(777L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
