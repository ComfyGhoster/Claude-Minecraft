package com.comfyghoster.comfystales.client;

import java.io.File;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Races;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO al lanzar el juego desde el proyecto (runClient) y si existe run/comfystales-creador.txt. Crea un
// mundo plano nuevo, espera a que se abra la pantalla de creación de personaje, prueba varias combinaciones (con capturas en
// run/screenshots/comfystales-creador-*.png), crea el personaje y lo fotografía ya en el mundo, de frente. Luego cierra el juego
public final class DevCreatorTest {
    private static final String WORLD = "comfystales-creador";
    private static int ticks = -1;
    private static int screenAt = -1;

    private record Look(String name, Appearance appearance, String race, String tab, int armor, float yaw) {
    }

    private static final Look[] LOOKS = {
            new Look("hombre", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 0, 2, 4), "human", "RACE", 0, 200.0f),
            new Look("mujer", new Appearance(true, true, true, 0.95f, 0.3f, -1, 0, 8, 5, 0), "human", "BODY", 0, 165.0f),
            new Look("cresta", new Appearance(true, false, false, 1.08f, 1.0f, 5, 0, 11, 7, 5), "human", "HAIR", 0, 215.0f),
            new Look("armadura", new Appearance(true, true, false, 1.0f, 0.6f, -1, 0, 9, 1, 0), "human", "GEAR", 3, 150.0f),
            new Look("elfo", new Appearance(true, false, false, 1.02f, 0.5f, -1, 0, 13, 6, 0), "elf", "RACE", 0, 200.0f),
            new Look("pintado", new Appearance(true, false, false, 0.92f, 0.0f, -1, 0, 3, 0, 1), "human", "BODY", 0, 180.0f),
            new Look("espalda", new Appearance(true, true, true, 1.0f, 0.4f, -1, 0, 12, 13, 0), "human", "HAIR", 0, 20.0f),
            new Look("calvo", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 1, 8, 6), "human", "BEARD", 0, 200.0f) };

    private DevCreatorTest() {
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
            // (Tales cambia la pantalla de título por la suya, StoryTitleScreen)
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen)
                    && new File(mc.gameDirectory, "comfystales-creador.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (screenAt < 0) {
            if (mc.screen instanceof CharacterScreen) {
                screenAt = ticks;
            } else if (ticks > 400) {
                mc.stop();
            }
            return;
        }
        int t = ticks - screenAt;
        // run/comfystales-cerrar.txt: cerrar el juego con el creador abierto (se quedaba colgado, ver IntegratedServerMixin)
        if (new File(mc.gameDirectory, "comfystales-cerrar.txt").exists()) {
            if (t == 40) {
                com.comfyghoster.comfystales.ComfysTales.LOGGER.info("[DevCreatorTest] cerrando con el creador abierto, en espera={}", CreatorHold.holding());
                mc.stop();
            }
            return;
        }
        int index = t / 16;
        if (index < LOOKS.length && mc.screen instanceof CharacterScreen screen) {
            Look look = LOOKS[index];
            if (t % 16 == 2) {
                screen.devSet(look.appearance(), Races.byId(look.race()), look.tab(), look.armor(), look.yaw());
            } else if (t % 16 == 12) {
                shot(mc, look.name());
            }
            return;
        }
        int after = t - LOOKS.length * 16;
        if (after == 2 && mc.screen instanceof CharacterScreen screen) {
            screen.devSet(LOOKS[1].appearance(), Races.byId("human"), "BODY", 0, 180.0f);
            screen.devConfirm();
        } else if (after == 45 || after == 110 || after == 149 || after == 160 || after == 175 || after == 191 || after == 206 || after == 227 || after == 270) {
            // La introducción (el título y la raza) y luego, si está Comfy's Cinematics, su cinemática
            shot(mc, "tras-crear-" + after);
        } else if (after == 600) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.hideGui = true;
            mc.player.setXRot(10.0f);
        } else if (after == 615) {
            shot(mc, "mundo");
        } else if (after == 620) {
            // Con Comfy's Atmosphere en run/mods: un techo encima (a mediodía) para ver si la cabeza del personaje recibe la sombra como
            // el resto del cuerpo, y luego al sol para comparar
            roof(mc, true);
        } else if (after == 680) {
            shot(mc, "sombra");
        } else if (after == 685) {
            roof(mc, false);
        } else if (after == 730) {
            shot(mc, "sol");
        } else if (after == 740) {
            mc.stop();
        }
    }

    private static void roof(Minecraft mc, boolean on) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) {
            return;
        }
        var id = mc.player.getUUID();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            if (p == null) {
                return;
            }
            p.serverLevel().setDayTime(6000L);
            var center = p.blockPosition().above(4);
            for (var pos : net.minecraft.core.BlockPos.betweenClosed(center.offset(-4, 0, -4), center.offset(4, 0, 4))) {
                p.serverLevel().setBlock(pos, on ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                        : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            }
        });
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-creador-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }

    static void openWorld(Minecraft mc) {
        // Siempre un mundo nuevo (sin borrar los de antes): si ya existe, con otro número
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(4242L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
