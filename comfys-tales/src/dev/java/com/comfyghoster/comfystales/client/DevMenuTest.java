package com.comfyghoster.comfystales.client;

import java.io.File;
import java.util.List;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.intro.IntroRecorder;
import com.comfyghoster.comfystales.client.intro.IntroScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (solo con runClient y el archivo run/comfystales-menus.txt): recorre la intro de serie, el menú, los
// ajustes de cada categoría, la pausa y "Más opciones" (con dos botones de prueba "de otro mod", uno solo con icono), graba una
// intro corta en el mundo comfystales-panorama y mira el paso de esa intro al menú. Hace capturas en run/screenshots/menus-*.png
// y cierra el juego. En el jar del modpack no hace nada.
public final class DevMenuTest {
    private static int step = -1;
    private static int ticks;
    private static int category;

    private static final TalesOptionsScreen.Category[] CATEGORIES = {TalesOptionsScreen.Category.SOUND,
            TalesOptionsScreen.Category.VIDEO, TalesOptionsScreen.Category.KEYS, TalesOptionsScreen.Category.LANGUAGE,
            TalesOptionsScreen.Category.TALES, TalesOptionsScreen.Category.MORE};

    private DevMenuTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, event -> watchLoading());
        // Los botones de prueba "de otro mod" en la pausa (antes que Tales los recoja)
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, event -> {
            if (step >= 0 && event.getScreen() instanceof PauseScreen) {
                SpriteIconButton icon = SpriteIconButton.builder(Component.empty(),
                        b -> ComfysTales.LOGGER.info("[DevMenuTest] icon button pressed"), true)
                        .sprite(ResourceLocation.withDefaultNamespace("icon/accessibility"), 15, 15).size(20, 20).build();
                icon.setX(4);
                icon.setY(4);
                icon.setTooltip(Tooltip.create(Component.literal("Mapa del mundo")));
                event.addListener(icon);
                Button text = Button.builder(Component.literal("Capturas"), b -> ComfysTales.LOGGER.info("[DevMenuTest] text button pressed"))
                        .bounds(event.getScreen().width - 64, 4, 60, 20).build();
                event.addListener(text);
            }
        });
    }

    // (las pruebas se abren sin la intro: preparar-pruebas.ps1)
    private static boolean atMenu(Minecraft mc) {
        return mc.screen instanceof IntroScreen || mc.screen != null && mc.screen.getClass().getSimpleName().contains("Title");
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (step < 0) {
            if (atMenu(mc) && mc.getOverlay() == null && new File(mc.gameDirectory, "comfystales-entry.txt").exists()) {
                step = 10;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                ComfysTales.LOGGER.info("[DevMenuTest] entry test start");
                return;
            }
            if (atMenu(mc) && mc.getOverlay() == null && new File(mc.gameDirectory, "comfystales-musica.txt").exists()) {
                step = 40;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                ComfysTales.LOGGER.info("[DevMenuTest] music picker test start");
                return;
            }
            if (atMenu(mc) && mc.getOverlay() == null && new File(mc.gameDirectory, "comfystales-teclas.txt").exists()) {
                step = 30;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                return;
            }
            if (atMenu(mc) && mc.getOverlay() == null && new File(mc.gameDirectory, "comfystales-menus.txt").exists()) {
                step = 0;
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                ComfysTales.LOGGER.info("[DevMenuTest] start");
            }
            return;
        }
        ticks++;
        switch (step) {
            // Teclas: buscador, recuadro de "quién usa esta tecla" (con un choque a propósito) y restablecer todas, discreto
            case 30 -> {
                if (ticks == 1) {
                    mc.options.keySwapOffhand.setKey(mc.options.keyInventory.getKey());
                    net.minecraft.client.KeyMapping.resetMapping();
                    mc.setScreen(new TalesOptionsScreen(mc.screen, TalesOptionsScreen.Category.KEYS, List.of()));
                } else if (ticks == 30) {
                    shot(mc, "teclas-lista");
                } else if (ticks == 32 && mc.screen instanceof TalesOptionsScreen s) {
                    s.devSearch("inv");
                } else if (ticks == 50) {
                    shot(mc, "teclas-buscar");
                } else if (ticks == 52 && mc.screen instanceof TalesOptionsScreen s) {
                    s.devHover(mc.options.keyInventory);
                } else if (ticks == 62) {
                    shot(mc, "teclas-choque");
                } else if (ticks == 64 && mc.screen instanceof TalesOptionsScreen s) {
                    s.devHover(null);
                    s.devSearch("");
                } else if (ticks == 70 && mc.screen instanceof TalesOptionsScreen s) {
                    s.devArmResetAll();
                } else if (ticks == 74) {
                    // (se arma, pero NO se confirma: las teclas siguen igual)
                    shot(mc, "teclas-restablecer");
                } else if (ticks == 90) {
                    mc.options.keySwapOffhand.setToDefault();
                    net.minecraft.client.KeyMapping.resetMapping();
                    mc.stop();
                }
            }
            // La intro de serie y el menú que sigue
            case 0 -> {
                if (ticks == 18) {
                    shot(mc, "studio-1");
                } else if (ticks == 40) {
                    shot(mc, "studio-2");
                } else if (ticks == 68) {
                    shot(mc, "studio-3");
                } else if (ticks == 84 + 22) {
                    shot(mc, "intro-1");
                } else if (ticks == 84 + 55) {
                    shot(mc, "intro-2");
                } else if (ticks == 84 + 90) {
                    shot(mc, "intro-3");
                } else if (ticks == 84 + 135) {
                    shot(mc, "menu-1");
                } else if (ticks == 84 + 200) {
                    shot(mc, "menu-2");
                    next();
                }
            }
            // Los ajustes, categoría por categoría
            case 1 -> {
                if (ticks == 1) {
                    Screen title = mc.screen;
                    mc.setScreen(new TalesOptionsScreen(title, CATEGORIES[category], List.of()));
                } else if (ticks == 30) {
                    shot(mc, "opt-" + CATEGORIES[category].name().toLowerCase());
                    category++;
                    if (category < CATEGORIES.length) {
                        mc.setScreen(new StoryTitleScreen());
                        ticks = 0;
                    } else {
                        mc.setScreen(new StoryTitleScreen());
                        next();
                    }
                }
            }
            // A un mundo
            case 2 -> {
                if (ticks == 1) {
                    mc.createWorldOpenFlows().openWorld("comfystales-panorama", () -> mc.setScreen(new StoryTitleScreen()));
                } else if (mc.player != null && mc.level != null && mc.screen == null && ticks > 40) {
                    next();
                }
            }
            // La pausa y "Más opciones"
            case 3 -> {
                if (ticks == 80) {
                    mc.pauseGame(false);
                } else if (ticks == 110) {
                    shot(mc, "pause");
                } else if (ticks == 115 && mc.screen instanceof PauseScreen pause) {
                    mc.setScreen(new TalesOptionsScreen(pause, TalesOptionsScreen.Category.MORE, TalesPause.modWidgetsForDev()));
                } else if (ticks == 140) {
                    shot(mc, "pause-more");
                } else if (ticks == 145) {
                    // Si está Essential: pulsa su "Vestuario" desde "Más opciones" (comprueba que su acción se puede llamar)
                    for (var widget : TalesPause.modWidgetsForDev()) {
                        if (EssentialCompat.isProxy(widget) && EssentialCompat.labelId(widget).equals("wardrobe")) {
                            ComfysTales.LOGGER.info("[DevMenuTest] pressing Essential {}: {}", EssentialCompat.id(widget),
                                    EssentialCompat.press(widget));
                        }
                    }
                } else if (ticks == 185) {
                    shot(mc, "pause-essential");
                    ComfysTales.LOGGER.info("[DevMenuTest] screen after Essential press: {}", mc.screen);
                } else if (ticks == 190) {
                    mc.setScreen(null);
                } else if (ticks == 200) {
                    mc.setScreen(null);
                    next();
                }
            }
            // Grabar una intro corta: tres puntos subiendo y girando desde donde está el jugador
            case 4 -> {
                if (ticks == 20) {
                    Vec3 eye = mc.player.getEyePosition();
                    float yaw = mc.player.getYRot();
                    double fx = -Math.sin(Math.toRadians(yaw));
                    double fz = Math.cos(Math.toRadians(yaw));
                    IntroRecorder.devSetPoints(List.of(
                            new double[] {eye.x, eye.y + 1, eye.z, yaw, 20},
                            new double[] {eye.x + fx * 10, eye.y + 5, eye.z + fz * 10, yaw + 25, 10},
                            new double[] {eye.x + fx * 20, eye.y + 9, eye.z + fz * 20, yaw + 50, 0}));
                    IntroRecorder.devRecord(2);
                } else if (ticks > 40 && IntroRecorder.idle()) {
                    ComfysTales.LOGGER.info("[DevMenuTest] recording finished after {} ticks", ticks);
                    mc.level.disconnect();
                    mc.disconnect();
                    next();
                } else if (ticks > 20 * 120) {
                    ComfysTales.LOGGER.warn("[DevMenuTest] recording took too long");
                    mc.stop();
                }
            }
            // La intro grabada y su paso al menú
            case 5 -> {
                if (ticks == 60 && mc.level == null) {
                    mc.setScreen(new IntroScreen(true));
                } else if (ticks == 60 + 84 + 25) {
                    shot(mc, "recorded-1");
                } else if (ticks == 60 + 84 + 48) {
                    shot(mc, "recorded-2");
                } else if (ticks == 60 + 84 + 62) {
                    shot(mc, "handoff-1");
                } else if (ticks == 60 + 84 + 85) {
                    shot(mc, "handoff-2");
                } else if (ticks == 60 + 84 + 120) {
                    ComfysTales.LOGGER.info("[DevMenuTest] done");
                    mc.stop();
                }
            }
            // Solo la entrada al mundo (con Comfy's Cinematics): capturas seguidas desde que existe el mundo
            case 10 -> {
                if (ticks == 1) {
                    mc.createWorldOpenFlows().openWorld("comfystales-panorama", () -> mc.setScreen(new StoryTitleScreen()));
                } else if (mc.level != null) {
                    worldTicks++;
                    // (el relevo bajo el destello: seguidas, desde que lo tapa todo)
                    if (flashTicks > 0 || mc.screen instanceof com.comfyghoster.comfystales.client.loading.WorldEntryScreen entry && entry.covered()) {
                        flashTicks++;
                        if (flashTicks <= 60 && flashTicks % 2 == 0) {
                            shot(mc, String.format("flash-%02d", flashTicks));
                            ComfysTales.LOGGER.info("[DevMenuTest] flash {} vista={} pantalla={} overlay={} camara propia={}", flashTicks,
                                    mc.options.getCameraType(), mc.screen == null ? "-" : mc.screen.getClass().getSimpleName(), mc.getOverlay() != null,
                                    mc.getCameraEntity() == mc.player);
                        }
                    }
                    if (worldTicks % 6 == 0 && worldTicks <= 360) {
                        shot(mc, "entry-" + (worldTicks / 6));
                    } else if (worldTicks > 380) {
                        ComfysTales.LOGGER.info("[DevMenuTest] entry test done");
                        mc.stop();
                    }
                }
            }
            // El "Está sonando" de la pausa y la lista de canciones de Comfy's Melodies (run/comfystales-musica.txt; necesita el jar de
            // Melodies en run/mods)
            case 40 -> {
                if (ticks == 1) {
                    mc.createWorldOpenFlows().openWorld("comfystales-panorama", () -> mc.setScreen(new StoryTitleScreen()));
                } else if (mc.player != null && mc.level != null && mc.screen == null && ticks > 40) {
                    next();
                }
            }
            case 41 -> {
                if (ticks == 200) {
                    ComfysTales.LOGGER.info("[DevMenuTest] melodies bridge={} playing={}", MelodiesBridge.available(), MelodiesBridge.currentId());
                    mc.pauseGame(false);
                } else if (ticks == 240) {
                    shot(mc, "musica-pausa");
                } else if (ticks == 245 && mc.screen instanceof PauseScreen pause) {
                    mc.setScreen(new TalesMusicScreen(pause));
                } else if (ticks == 275) {
                    shot(mc, "musica-lista");
                } else if (ticks == 280) {
                    ComfysTales.LOGGER.info("[DevMenuTest] canChoose={} choose={}", MelodiesBridge.canChoose(),
                            MelodiesBridge.choose("desert_dunes_of_the_ancients"));
                    mc.setScreen(null);
                } else if (ticks == 400) {
                    ComfysTales.LOGGER.info("[DevMenuTest] after choosing, playing={}", MelodiesBridge.currentId());
                    mc.pauseGame(false);
                } else if (ticks == 440) {
                    shot(mc, "musica-pausa-elegida");
                } else if (ticks == 445 && mc.screen instanceof PauseScreen pause) {
                    mc.setScreen(new TalesMusicScreen(pause));
                } else if (ticks == 475) {
                    shot(mc, "musica-lista-elegida");
                } else if (ticks == 480) {
                    ComfysTales.LOGGER.info("[DevMenuTest] music picker test done");
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static int flashTicks;
    private static int worldTicks;

    private static void next() {
        step++;
        ticks = 0;
    }

    // Capturas de las pantallas de carga mientras se dibujan (durante la carga no hay ticks normales). kind = qué pantalla
    private static final java.util.Map<String, Long> LOADING_SEEN = new java.util.HashMap<>();
    private static final java.util.Set<String> LOADING_SHOT = new java.util.HashSet<>();

    // Al acabar cada fotograma se mira qué pantalla de carga hay (así el código del mod no sabe nada de las pruebas)
    private static void watchLoading() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() instanceof com.comfyghoster.comfystales.client.loading.TalesLoadingOverlay overlay) {
            loadingFrame(Boolean.TRUE.equals(read(overlay, "fadeIn")) ? "reload" : "game", 350L, 500L, 650L, 900L, 1300L, 2200L);
        } else if (mc.screen instanceof com.comfyghoster.comfystales.client.loading.WorldEntryScreen entry) {
            if (read(entry, "warpStart") instanceof Long start && start >= 0L) {
                loadingFrame("entry-warp", 250L, 550L, 800L, 1150L, 1600L);
            } else {
                loadingFrame("entry-wait", 300L);
            }
        } else if (mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen || mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen
                || mc.screen instanceof net.minecraft.client.gui.screens.GenericMessageScreen || mc.screen instanceof net.minecraft.client.gui.screens.ProgressScreen) {
            loadingFrame(mc.screen.getClass().getSimpleName());
        }
    }

    private static Object read(Object from, String name) {
        try {
            var field = from.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(from);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void loadingFrame(String kind) {
        loadingFrame(kind, 700L, 2200L);
    }

    public static void loadingFrame(String kind, long... times) {
        Minecraft mc = Minecraft.getInstance();
        if (!new File(mc.gameDirectory, "comfystales-menus.txt").exists()) {
            return;
        }
        long now = net.minecraft.Util.getMillis();
        long first = LOADING_SEEN.computeIfAbsent(kind, k -> now);
        for (int i = 0; i < times.length; i++) {
            long at = times[i];
            String name = "load-" + kind + "-" + (i + 1);
            if (now - first >= at && LOADING_SHOT.add(name)) {
                shot(mc, name);
            }
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "menus-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
        ComfysTales.LOGGER.info("[DevMenuTest] shot {}", name);
    }
}
