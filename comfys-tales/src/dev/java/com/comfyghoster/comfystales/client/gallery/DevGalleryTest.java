package com.comfyghoster.comfystales.client.gallery;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.TalesClientConfig;
import com.comfyghoster.comfystales.client.TalesOptionsScreen;
import com.comfyghoster.comfystales.client.intro.IntroScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (solo con runClient y el archivo run/comfystales-galeria.txt): recorre la galería de capturas con
// clics de verdad y la fotografía (run/screenshots/galeria-*.png). Usa las carpetas run/screenshots/galeria-prueba y
// galeria-vacia. En el archivo: "vistas", "memoria", "nombre", "papelera1", "papelera2" (después de la 1) o "copiar" (cambia lo que haya en
// el portapapeles). En el jar del modpack no hace nada.
public final class DevGalleryTest {
    private record Step(int after, Runnable run) {
    }

    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();
    private static boolean started;
    private static int ticks;

    private DevGalleryTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            Path marker = mc.gameDirectory.toPath().resolve("comfystales-galeria.txt");
            if (mc.screen instanceof IntroScreen && mc.getOverlay() == null && Files.exists(marker)) {
                started = true;
                mc.options.pauseOnLostFocus = false;
                try {
                    plan(mc, Files.readString(marker).trim());
                } catch (IOException e) {
                    mc.stop();
                }
            }
            return;
        }
        ticks++;
        while (!STEPS.isEmpty() && ticks >= STEPS.peek().after()) {
            ticks = 0;
            STEPS.poll().run().run();
        }
    }

    private static void plan(Minecraft mc, String what) {
        Path shots = mc.gameDirectory.toPath().toAbsolutePath().normalize().resolve("screenshots");
        Path many = shots.resolve("galeria-prueba");
        if (what.contains("vistas")) {
            size(mc, 1600, 900, 0);
            then(5, () -> mc.setScreen(new TalesOptionsScreen(null, TalesOptionsScreen.Category.TALES, List.of())));
            shot(mc, 25, "ajustes");
            // Desde los ajustes, con un clic de verdad (la carpeta de capturas real)
            then(1, () -> ((TalesOptionsScreen) mc.screen).devClickMenu(TalesOptionsScreen.Category.GALLERY));
            log(30, "desde ajustes");
            shot(mc, 1, "desde-ajustes");
            then(2, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            then(3, () -> ComfysTales.LOGGER.info("[DevGalleryTest] tras Esc: {}", mc.screen.getClass().getSimpleName()));
            theme(false);
            open(mc, many);
            shot(mc, 40, "claro");
            click("theme");
            shot(mc, 15, "noche");
            click("card:2");
            shot(mc, 4, "grande-entrando");
            shot(mc, 25, "grande-noche");
            log(1, "grande");
            then(1, () -> key(mc, GLFW.GLFW_KEY_RIGHT));
            log(20, "flecha derecha");
            then(1, () -> mc.screen.mouseScrolled(100, 100, 0, -1));
            log(20, "rueda abajo");
            then(1, () -> mc.screen.mouseScrolled(100, 100, 0, 1));
            log(20, "rueda arriba");
            click("theme");
            shot(mc, 15, "grande-claro");
            then(1, () -> key(mc, GLFW.GLFW_KEY_DELETE));
            shot(mc, 12, "borrar-claro");
            log(1, "pregunta");
            click("theme");
            log(2, "clic fuera de la pregunta");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            log(3, "Esc en la pregunta");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            log(3, "Esc en la grande");
            // Las rotas y las de forma rara: son las primeras
            click("card:0");
            shot(mc, 20, "rota-grande");
            log(1, "rota");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            open(mc, shots.resolve("galeria-vacia"));
            shot(mc, 25, "vacia-claro");
            theme(true);
            shot(mc, 15, "vacia-noche");
            // Ventanas pequeñas y escalas
            int[][] sizes = { { 640, 480, 0 }, { 854, 480, 2 }, { 1280, 720, 1 }, { 960, 540, 3 }, { 400, 300, 0 } };
            for (int[] s : sizes) {
                String name = s[0] + "x" + s[1] + "-e" + s[2];
                size(mc, s[0], s[1], s[2]);
                open(mc, many);
                shot(mc, 35, name);
                click("card:2");
                shot(mc, 25, name + "-grande");
                then(1, () -> key(mc, GLFW.GLFW_KEY_DELETE));
                shot(mc, 12, name + "-borrar");
            }
            then(2, () -> mc.setScreen(new TalesOptionsScreen(null, TalesOptionsScreen.Category.TALES, List.of())));
            shot(mc, 25, "ajustes-pequena");
        }
        if (what.contains("memoria")) {
            size(mc, 1600, 900, 0);
            then(5, () -> mc.setScreen(new TalesOptionsScreen(null)));
            memory(30, "antes");
            for (int round = 0; round < 3; round++) {
                open(mc, many);
                memory(40, "abierta");
                for (int i = 1; i <= 16; i++) {
                    double to = i * 260.0;
                    then(12, () -> gallery().devScroll(to));
                }
                memory(25, "abajo del todo");
                then(1, () -> gallery().devScroll(0));
                memory(30, "arriba otra vez");
                click("card:2");
                for (int i = 0; i < 25; i++) {
                    then(5, () -> key(mc, GLFW.GLFW_KEY_RIGHT));
                }
                memory(20, "25 en grande");
                then(1, () -> mc.setScreen(null));
                memory(30, "cerrada");
            }
        }
        if (what.contains("nombre")) {
            size(mc, 1600, 900, 0);
            theme(false);
            open(mc, many);
            log(30, "abierta");
            click("card:2");
            then(25, () -> before = facts(gallery().devViewing().file()));
            // Los que no valen: ni Enter ni el botón hacen nada
            String[] bad = { "", "   ", "a/b", "a\\b", "..", "..\\fuera", "que?", "a:b", "a*b", "a\"b", "<a>", "a|b", "punto.", "CON", "nul", "Com1.foto", "lpt9",
                    "x".repeat(104), "BASURA", "basura.png" };
            click("rename");
            shot(mc, 12, "nombre-claro");
            for (String name : bad) {
                type(mc, name);
                log(2, "no vale");
                then(1, () -> key(mc, GLFW.GLFW_KEY_ENTER));
                then(3, () -> ComfysTales.LOGGER.info("[DevGalleryTest]   sigue abierta: {}, clic en Aceptar: {}", gallery().devState().contains("renombrando"),
                        gallery().devClick("rename-yes")));
            }
            type(mc, "que?");
            shot(mc, 8, "nombre-malo-claro");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            log(3, "Esc cancela solo la pregunta");
            // Los que valen, escritos letra a letra: con espacios a los lados, tildes, ñ y .png puesto a mano
            for (String name : new String[] { "  El niño y la montaña, ¡qué día!  ", "Ágil pingüino.png", "ágil PINGÜINO" }) {
                click("rename");
                type(mc, name);
                then(2, () -> key(mc, GLFW.GLFW_KEY_ENTER));
                log(6, "renombrada");
                then(1, () -> ComfysTales.LOGGER.info("[DevGalleryTest]   archivo antes {} / ahora {}, grande ya lista: {}, posición {}", before,
                        facts(gallery().devViewing().file()), gallery().devStore().get(gallery().devViewing(), true) != null,
                        gallery().devStore().shots().indexOf(gallery().devViewing())));
            }
            shot(mc, 1, "nombre-cambiado-claro");
            // Uno que no está en la lista, pero sí en el disco (una carpeta): lo descubre el disco
            click("rename");
            type(mc, "carpeta");
            then(2, () -> key(mc, GLFW.GLFW_KEY_ENTER));
            log(6, "ya existe en el disco");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            // En uso por otro programa (abierto sin permiso para cambiarle el nombre)
            click("rename");
            type(mc, "en uso");
            then(2, () -> {
                lock(gallery().devViewing().file());
                key(mc, GLFW.GLFW_KEY_ENTER);
            });
            log(6, "en uso");
            shot(mc, 1, "nombre-en-uso");
            then(1, () -> {
                unlock();
                key(mc, GLFW.GLFW_KEY_ESCAPE);
            });
            theme(true);
            click("rename");
            shot(mc, 15, "nombre-noche");
            type(mc, "carpeta.");
            shot(mc, 8, "nombre-malo-noche");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            shot(mc, 60, "nombre-cuadricula-noche");
            log(1, "tras volver a mirar la carpeta");
            // Desaparece mientras se escribe el nombre
            click("card:3");
            click("rename");
            type(mc, "nunca");
            then(2, () -> {
                try {
                    Files.move(gallery().devViewing().file(), many.resolve("apartada.tmp"));
                } catch (IOException e) {
                    ComfysTales.LOGGER.warn("[DevGalleryTest]", e);
                }
                key(mc, GLFW.GLFW_KEY_ENTER);
            });
            log(4, "ya no existe");
            size(mc, 640, 480, 0);
            then(1, () -> mc.setScreen(null));
            open(mc, many);
            click("card:2");
            shot(mc, 25, "nombre-pequena-grande");
            click("rename");
            shot(mc, 12, "nombre-pequena");
        }
        if (what.contains("papelera1")) {
            // (run/screenshots/galeria-papelera: a.png la más nueva, b.png, c.png, d.png y e.png)
            Path few = shots.resolve("galeria-papelera");
            size(mc, 1600, 900, 0);
            theme(false);
            open(mc, few);
            files(25, few, "al empezar");
            shot(mc, 1, "papelera-antes");
            click("bin");
            shot(mc, 25, "papelera-vacia-claro");
            theme(true);
            shot(mc, 15, "papelera-vacia-noche");
            theme(false);
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            // Eliminar y deshacer
            click("card:0");
            then(15, () -> key(mc, GLFW.GLFW_KEY_DELETE));
            shot(mc, 12, "papelera-pregunta-claro");
            click("confirm-yes");
            log(8, "eliminada a");
            files(1, few, "eliminada a");
            shot(mc, 1, "papelera-deshacer-claro");
            theme(true);
            shot(mc, 14, "papelera-deshacer-noche");
            theme(false);
            click("undo");
            log(8, "deshecho");
            files(1, few, "deshecho");
            // Eliminar a; poner otra con su mismo nombre; restaurarla
            click("delete");
            click("confirm-yes");
            then(10, () -> {
                try {
                    Files.copy(few.resolve("b.png"), few.resolve("a.png"));
                } catch (IOException e) {
                    ComfysTales.LOGGER.warn("[DevGalleryTest]", e);
                }
            });
            // Renombrar b y eliminarla
            then(2, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            then(40, () -> gallery().devView("b"));
            click("rename");
            type(mc, "Mi casa y el año nuevo");
            then(2, () -> key(mc, GLFW.GLFW_KEY_ENTER));
            then(6, () -> ComfysTales.LOGGER.info("[DevGalleryTest] clic en delete: {}", gallery().devClick("delete")));
            click("confirm-yes");
            log(8, "renombrada y eliminada b");
            for (String name : new String[] { "c", "d", "e" }) {
                then(2, () -> gallery().devView(name));
                click("delete");
                click("confirm-yes");
                log(6, "eliminada " + name);
            }
            files(1, few, "eliminadas a, b, c, d y e");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            shot(mc, 10, "papelera-contador-claro");
            click("bin");
            shot(mc, 25, "papelera-claro");
            theme(true);
            shot(mc, 15, "papelera-noche");
            log(1, "papelera");
            then(1, () -> gallery().devView("a"));
            shot(mc, 20, "papelera-grande-noche");
            click("restore");
            log(8, "restaurada a (el nombre está ocupado)");
            shot(mc, 1, "papelera-restaurada-noche");
            then(1, () -> gallery().devView("Mi casa y el año nuevo"));
            click("restore");
            log(8, "restaurada b");
            files(1, few, "restauradas a y b");
            theme(false);
            then(1, () -> gallery().devView("c"));
            shot(mc, 20, "papelera-grande-claro");
            click("delete");
            shot(mc, 12, "papelera-siempre-claro");
            log(1, "pregunta");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            files(3, few, "Esc: no se borra nada");
            click("delete");
            click("confirm-yes");
            log(8, "eliminada c para siempre");
            files(1, few, "eliminada c para siempre");
        }
        if (what.contains("papelera2")) {
            // En otra partida: d y e siguen en la papelera
            Path few = shots.resolve("galeria-papelera");
            size(mc, 1600, 900, 0);
            theme(true);
            open(mc, few);
            log(25, "tras reiniciar el juego");
            files(1, few, "tras reiniciar el juego");
            click("bin");
            shot(mc, 25, "papelera-reinicio");
            log(1, "papelera");
            // Una en uso: se avisa, y sigue ahí
            then(1, () -> gallery().devView("d"));
            then(2, () -> lock(gallery().devViewing().file()));
            click("restore");
            log(8, "restaurar en uso");
            click("delete");
            click("confirm-yes");
            log(8, "eliminar en uso");
            files(1, few, "en uso");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            click("empty");
            shot(mc, 12, "papelera-vaciar-noche");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            files(3, few, "Esc: no se vacía");
            click("empty");
            click("confirm-yes");
            log(8, "vaciar con una en uso");
            files(1, few, "vaciar con una en uso");
            then(1, () -> unlock());
            click("empty");
            click("confirm-yes");
            log(8, "vaciada");
            files(1, few, "vaciada");
            shot(mc, 1, "papelera-vaciada");
            size(mc, 640, 480, 0);
            click("back");
            shot(mc, 25, "papelera-pequena");
            then(1, () -> gallery().devView("a"));
            click("delete");
            click("confirm-yes");
            shot(mc, 14, "papelera-pequena-deshacer");
            then(1, () -> key(mc, GLFW.GLFW_KEY_ESCAPE));
            shot(mc, 14, "papelera-pequena-contador");
            click("bin");
            shot(mc, 25, "papelera-pequena-dentro");
            then(1, () -> gallery().devView("a"));
            shot(mc, 25, "papelera-pequena-grande");
        }
        if (what.contains("copiar")) {
            open(mc, many);
            log(30, "abierta");
            click("card:3");
            log(25, "grande");
            click("copy");
            shot(mc, 15, "copiada");
            log(1, "copiada");
        }
        then(20, () -> {
            ComfysTales.LOGGER.info("[DevGalleryTest] FIN");
            mc.stop();
        });
    }

    // ---- Los pasos

    private static String before;
    private static java.io.RandomAccessFile locked;

    // Abre un archivo sin dejar que nadie lo mueva ni lo borre, como haría otro programa
    private static void lock(Path file) {
        try {
            locked = new java.io.RandomAccessFile(file.toFile(), "r");
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("[DevGalleryTest]", e);
        }
    }

    private static void unlock() {
        try {
            locked.close();
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("[DevGalleryTest]", e);
        }
    }

    // Lo que hay de verdad en el disco, con la fecha de cada archivo (en segundos, las cuatro últimas cifras)
    private static void files(int after, Path folder, String what) {
        then(after, () -> {
            StringBuilder out = new StringBuilder();
            try (java.util.stream.Stream<Path> all = Files.walk(folder)) {
                for (Path file : (Iterable<Path>) all.filter(Files::isRegularFile).sorted()::iterator) {
                    out.append("  ").append(folder.relativize(file)).append(" [").append(Files.getLastModifiedTime(file).toMillis() / 1000 % 10000).append(']');
                }
            } catch (IOException e) {
                out.append(e);
            }
            ComfysTales.LOGGER.info("[DevGalleryTest]   disco, {}:{}", what, out);
        });
    }

    // Fecha, tamaño y nombre tal como están en el disco
    private static String facts(Path file) {
        try {
            return file.toRealPath().getFileName() + " " + Files.getLastModifiedTime(file).toMillis() + " " + Files.size(file);
        } catch (IOException e) {
            return e.toString();
        }
    }

    // Escribe letra a letra en la caja (al abrirse, el nombre está elegido entero; aquí se elige otra vez por si acaso)
    private static void type(Minecraft mc, String text) {
        then(2, () -> {
            net.minecraft.client.gui.components.EditBox box = (net.minecraft.client.gui.components.EditBox) mc.screen.getFocused();
            box.moveCursorToEnd(false);
            box.setHighlightPos(0);
            key(mc, GLFW.GLFW_KEY_BACKSPACE);
            for (char c : text.toCharArray()) {
                mc.screen.charTyped(c, 0);
            }
        });
    }

    private static void then(int after, Runnable run) {
        STEPS.add(new Step(after, run));
    }

    private static GalleryScreen gallery() {
        return (GalleryScreen) Minecraft.getInstance().screen;
    }

    private static void open(Minecraft mc, Path folder) {
        then(3, () -> {
            Screen back = new TalesOptionsScreen(null);
            mc.setScreen(new GalleryScreen(back, folder));
        });
    }

    private static void click(String key) {
        then(2, () -> ComfysTales.LOGGER.info("[DevGalleryTest] clic en {}: {}", key, gallery().devClick(key)));
    }

    private static void key(Minecraft mc, int code) {
        mc.screen.keyPressed(code, 0, 0);
    }

    private static void theme(boolean dark) {
        then(1, () -> TalesClientConfig.GALLERY_DARK.set(dark));
    }

    private static void size(Minecraft mc, int w, int h, int scale) {
        then(2, () -> {
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), w, h);
            mc.options.guiScale().set(scale);
        });
        then(6, mc::resizeDisplay);
    }

    private static void log(int after, String what) {
        then(after, () -> ComfysTales.LOGGER.info("[DevGalleryTest] {}: {}", what,
                Minecraft.getInstance().screen instanceof GalleryScreen g ? g.devState() : String.valueOf(Minecraft.getInstance().screen)));
    }

    private static void memory(int after, String what) {
        then(after, () -> {
            System.gc();
            ScreenshotStore store = Minecraft.getInstance().screen instanceof GalleryScreen g ? g.devStore() : null;
            long process = ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getCommittedVirtualMemorySize();
            Runtime rt = Runtime.getRuntime();
            ComfysTales.LOGGER.info("[DevGalleryTest] memoria {}: proceso {} MB, java {} MB, miniaturas {}, grandes {}, texturas {} MB", what,
                    process >> 20, rt.totalMemory() - rt.freeMemory() >> 20, store == null ? 0 : store.thumbCount(), store == null ? 0 : store.bigCount(),
                    store == null ? 0 : store.textureBytes() >> 20);
        });
    }

    private static void shot(Minecraft mc, int after, String name) {
        then(after, () -> Screenshot.grab(mc.gameDirectory, "galeria-" + name + ".png", mc.getMainRenderTarget(), message -> {
        }));
    }
}
