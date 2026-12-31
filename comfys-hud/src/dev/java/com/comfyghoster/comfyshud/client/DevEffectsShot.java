package com.comfyghoster.comfyshud.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
// run/comfyshud-efectos.txt. En el jar del modpack no hace nada. Abre el mundo de pruebas comfyshud-test (o lo crea), le pone al
// jugador 7 efectos (velocidad, regeneración, fuerza, veneno, lentitud, debilidad y visión nocturna sin fin), abre el inventario y saca
// capturas del panel de efectos: abriéndose, con los 7, con el ratón sobre uno bueno y sobre uno malo, con muchos más (y desplazado con
// la rueda), en modo compacto, cuando se acaban todos y con la ventana de otros tamaños. Capturas en
// run/screenshots/comfyshud-efectos-*.png; lo que pasa, en el log con [DevEffectsShot]
public final class DevEffectsShot {
    private static final String WORLD = "comfyshud-test";
    private static int ticks = -1;

    private DevEffectsShot() {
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
            // (con Comfy's Tales el menú principal es el suyo, StoryTitleScreen; se espera a que acabe la pantalla de carga)
            boolean menu = mc.screen instanceof TitleScreen
                    || (mc.screen != null && mc.screen.getClass().getSimpleName().equals("StoryTitleScreen"));
            if (menu && mc.level == null && mc.getOverlay() == null && new File(mc.gameDirectory, "comfyshud-efectos.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 30 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = mc.player.getUUID();
        switch (t) {
            case 5 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    p.setHealth(p.getMaxHealth());
                    p.removeAllEffects();
                    // Buenos: velocidad II (1:00), regeneración (0:45), fuerza III (2:00) y visión nocturna sin fin.
                    // Malos: veneno (0:12, para ver el aviso de los últimos segundos), lentitud II (0:30) y debilidad (1:30)
                    give(p, MobEffects.MOVEMENT_SPEED, 1200, 1);
                    give(p, MobEffects.REGENERATION, 900, 0);
                    give(p, MobEffects.DAMAGE_BOOST, 2400, 2);
                    give(p, MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0);
                    give(p, MobEffects.POISON, 260, 0);
                    give(p, MobEffects.MOVEMENT_SLOWDOWN, 600, 1);
                    give(p, MobEffects.WEAKNESS, 1800, 0);
                });
            }
            // El inventario se abre como lo abre la tecla: Minecraft pide el suyo y InventoryReplacer lo cambia por la mochila
            case 30 -> mc.setScreen(new InventoryScreen(mc.player));
            case 32 -> shot(mc, "abriendo");
            case 50 -> {
                log(mc, "con 7 efectos");
                shot(mc, "siete");
            }
            case 52 -> hover(mc, 0);
            case 58 -> {
                log(mc, "ratón sobre el primer efecto bueno");
                shot(mc, "raton-bueno");
            }
            case 60 -> hover(mc, 4);
            case 66 -> {
                log(mc, "ratón sobre un efecto malo");
                shot(mc, "raton-malo");
            }
            case 68 -> {
                hover(mc, -1);
                // Muchos más (con el inventario abierto: entran con su animación), incluidos dos neutrales (brillo y mal presagio)
                onServer(server, id, p -> {
                    give(p, MobEffects.DIG_SPEED, 3600, 1);
                    give(p, MobEffects.FIRE_RESISTANCE, 4800, 0);
                    give(p, MobEffects.GLOWING, 1500, 0);
                    give(p, MobEffects.BAD_OMEN, 72000, 2);
                    give(p, MobEffects.HUNGER, 700, 0);
                    give(p, MobEffects.DIG_SLOWDOWN, 800, 2);
                    give(p, MobEffects.JUMP, 2000, 1);
                    give(p, MobEffects.WATER_BREATHING, 3000, 0);
                    give(p, MobEffects.LUCK, 6000, 0);
                });
            }
            case 72 -> shot(mc, "llegando");
            case 85 -> {
                log(mc, "con muchos efectos");
                shot(mc, "muchos");
            }
            case 86 -> {
                // La rueda del ratón sobre el panel: hacia abajo
                if (mc.screen instanceof PackScreen pack) {
                    float[] row = pack.devEffects().devRowCenter(0);
                    if (row != null) {
                        boolean used = pack.mouseScrolled(row[0], row[1], 0.0, -4.0);
                        ComfysHud.LOGGER.info("[DevEffectsShot] rueda sobre el panel: {}", used ? "la usa el panel" : "NO la usa");
                    }
                }
            }
            case 96 -> {
                log(mc, "desplazado hacia abajo");
                shot(mc, "desplazado");
            }
            case 98 -> EffectsPanel.devCompact = true;
            case 106 -> {
                log(mc, "modo compacto");
                shot(mc, "compacto");
            }
            case 108 -> hover(mc, 3);
            case 114 -> shot(mc, "compacto-raton");
            case 116 -> {
                hover(mc, -1);
                EffectsPanel.devCompact = false;
                onServer(server, id, p -> p.removeAllEffects());
            }
            case 120 -> shot(mc, "acabandose");
            case 130 -> {
                log(mc, "sin efectos");
                shot(mc, "sin-efectos");
            }
            // Otras pantallas: con los 7 efectos otra vez, se cambia el tamaño de la ventana (1920x1080, 1600x900 y 1280x720) para ver
            // cómo se reparte el sitio (en algunas el personaje se encoge un poco o los nombres largos se recortan). Al final, como estaba
            case 132 -> {
                onServer(server, id, p -> {
                    give(p, MobEffects.MOVEMENT_SPEED, 1200, 1);
                    give(p, MobEffects.REGENERATION, 900, 0);
                    give(p, MobEffects.DAMAGE_BOOST, 2400, 2);
                    give(p, MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0);
                    give(p, MobEffects.POISON, 260, 0);
                    give(p, MobEffects.MOVEMENT_SLOWDOWN, 600, 1);
                    give(p, MobEffects.FIRE_RESISTANCE, 1800, 0);
                });
                mc.setScreen(null);
            }
            case 134 -> resize(mc, 1920, 1080);
            case 144 -> mc.setScreen(new InventoryScreen(mc.player));
            case 162 -> {
                log(mc, "ventana 1920x1080");
                shot(mc, "1920x1080");
            }
            case 164 -> resize(mc, 1600, 900);
            case 178 -> {
                log(mc, "ventana 1600x900");
                shot(mc, "1600x900");
            }
            case 180 -> resize(mc, 1280, 720);
            case 194 -> {
                log(mc, "ventana 1280x720");
                shot(mc, "1280x720");
            }
            case 196 -> {
                // En español (los nombres son más largos), a 1920x1080. El idioma se cambia solo en esta partida de prueba: no se guarda
                // en las opciones
                resize(mc, 1920, 1080);
                language(mc, "es_es");
            }
            default -> {
            }
        }
        if (t > 196) {
            spanishPhase(mc);
        }
    }

    // Lo que pasa después de cambiar el idioma (cuenta los ticks desde que acaba la recarga de recursos, que tarda un rato)
    private static int phase;
    private static int phaseTicks;

    private static void spanishPhase(Minecraft mc) {
        if (mc.getOverlay() != null) {
            phaseTicks = 0;
            return;
        }
        phaseTicks++;
        if (phase == 0 && phaseTicks == 20) {
            log(mc, "en español a 1920x1080");
            shot(mc, "1920x1080-es");
            hover(mc, 2);
            phase = 1;
            phaseTicks = 0;
        } else if (phase == 1 && phaseTicks == 6) {
            shot(mc, "1920x1080-es-raton");
            hover(mc, -1);
            language(mc, "en_us");
            phase = 2;
            phaseTicks = 0;
        } else if (phase == 2 && phaseTicks == 10) {
            restoreWindow(mc);
            phase = 3;
            phaseTicks = 0;
        } else if (phase == 3 && phaseTicks == 10) {
            phase = 4;
            ComfysHud.LOGGER.info("[DevEffectsShot] fin de la prueba");
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    private static void language(Minecraft mc, String code) {
        mc.getLanguageManager().setSelected(code);
        mc.reloadResourcePacks();
    }

    // El tamaño y el estado de la ventana antes de las pruebas de tamaño (para dejarla como estaba)
    private static int[] savedWindow;

    // Cambia el tamaño de la ventana del juego (Minecraft recoloca la pantalla abierta él solo, como cuando la estiras con el ratón)
    private static void resize(Minecraft mc, int w, int h) {
        long handle = mc.getWindow().getWindow();
        if (savedWindow == null) {
            int[] ww = new int[1];
            int[] wh = new int[1];
            org.lwjgl.glfw.GLFW.glfwGetWindowSize(handle, ww, wh);
            savedWindow = new int[] { ww[0], wh[0], org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(handle, org.lwjgl.glfw.GLFW.GLFW_MAXIMIZED) };
        }
        org.lwjgl.glfw.GLFW.glfwRestoreWindow(handle);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(handle, w, h);
    }

    private static void restoreWindow(Minecraft mc) {
        if (savedWindow == null) {
            return;
        }
        long handle = mc.getWindow().getWindow();
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(handle, savedWindow[0], savedWindow[1]);
        if (savedWindow[2] != 0) {
            org.lwjgl.glfw.GLFW.glfwMaximizeWindow(handle);
        }
    }

    private static void give(ServerPlayer player, Holder<MobEffect> effect, int duration, int amplifier) {
        player.addEffect(new MobEffectInstance(effect, duration, amplifier));
    }

    // Pone el "ratón de mentira" de la mochila sobre la fila del efecto número "index" (-1 = devolver el ratón de verdad)
    private static void hover(Minecraft mc, int index) {
        if (!(mc.screen instanceof PackScreen pack)) {
            ComfysHud.LOGGER.warn("[DevEffectsShot] la pantalla abierta no es la mochila: {}", mc.screen);
            return;
        }
        float[] row = index < 0 ? null : pack.devEffects().devRowCenter(index);
        if (row == null) {
            pack.devMouse(-1, -1);
            return;
        }
        pack.devMouse(Math.round(row[0]), Math.round(row[1]));
    }

    private static void log(Minecraft mc, String what) {
        String screen = mc.screen == null ? "ninguna" : mc.screen.getClass().getSimpleName();
        String panel = mc.screen instanceof PackScreen pack ? pack.devEffects().devDescribe() : "-";
        int count = mc.player == null ? 0 : mc.player.getActiveEffects().size();
        ComfysHud.LOGGER.info("[DevEffectsShot] {}: pantalla={} efectos={} panel: {} | ventana={}x{} interfaz={}x{} escala={}", what, screen,
                count, panel, mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight(), mc.getWindow().getGuiScale());
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    // El mundo de pruebas de siempre; si no existe, uno plano nuevo en supervivencia (como el de DevHudShot)
    static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-efectos-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevEffectsShot] {}", message.getString()));
    }
}
