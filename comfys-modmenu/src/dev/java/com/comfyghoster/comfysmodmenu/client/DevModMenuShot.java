package com.comfyghoster.comfysmodmenu.client;

import java.io.File;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.comfyghoster.comfysmodmenu.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO al lanzar el juego desde el proyecto (runClient) y si existe run/comfysmodmenu-prueba.txt. En el menú
// principal abre la lista de mods de NeoForge (para comprobar que se sustituye) y saca capturas: la lista, un mod con su INFO, su PÁGINA
// y su GALERÍA de Modrinth, una foto en grande, el modo noche, una búsqueda y el filtro de desactivados. Capturas en run/screenshots/
public final class DevModMenuShot {
    private static int ticks = -1;
    private static boolean wasDark;

    private DevModMenuShot() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // (para distinguir un clic de verdad, de quien esté delante del PC, de los que hace la prueba)
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre.class,
                event -> ComfysModMenu.LOGGER.info("[DevModMenuShot] clic REAL en {}, {}", event.getMouseX(), event.getMouseY()));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && mc.getOverlay() == null && new File(mc.gameDirectory, "comfysmodmenu-prueba.txt").exists()) {
                ticks = 0;
                wasDark = Config.DARK_MODE.get();
                Config.DARK_MODE.set(false);
                // (la de NeoForge: debe abrirse la nuestra en su lugar)
                mc.setScreen(new net.neoforged.neoforge.client.gui.ModListScreen(mc.screen));
            }
            return;
        }
        int t = ++ticks;
        String mode = testTarget(mc);
        if (mode.startsWith("escalas")) {
            scaleTest(mc, t);
            return;
        }
        if (mode.startsWith("tienda")) {
            shopTest(mc, t);
            return;
        }
        ModMenuScreen screen = mc.screen instanceof ModMenuScreen s ? s : null;
        if (t == 2) {
            ComfysModMenu.LOGGER.info("[DevModMenuShot] pantalla abierta: {}", mc.screen == null ? "null" : mc.screen.getClass().getName());
        }
        if (screen == null && t > 2 && t < 331) {
            return;
        }
        String target = testTarget(mc);
        if (target.startsWith("filtros")) {
            filtersTest(mc, screen, t, target.length() > 8 ? target.substring(8).trim() : "jade");
            return;
        }
        if (target.startsWith("actualizaciones")) {
            updatesTest(mc, screen, t);
            return;
        }
        switch (t) {
            case 3 -> shot(mc, "abriendo");
            case 20 -> shot(mc, "lista");
            case 22 -> screen.devSelect(target);
            case 30 -> shot(mc, "info");
            case 31 -> screen.devTab(ModMenuScreen.Tab.PAGE);
            case 120 -> {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] {}", screen.devState());
                shot(mc, "pagina");
            }
            case 121 -> screen.devTab(ModMenuScreen.Tab.GALLERY);
            case 220 -> shot(mc, "galeria");
            case 221 -> screen.devViewer(0);
            case 300 -> shot(mc, "foto");
            case 301 -> {
                screen.devViewer(-1);
                screen.devTab(ModMenuScreen.Tab.INFO);
                Config.DARK_MODE.set(true);
            }
            case 312 -> shot(mc, "noche");
            case 313 -> screen.devSearch("comfy");
            case 320 -> shot(mc, "busqueda");
            case 321 -> {
                screen.devSearch("");
                screen.devFilter(ModMenuScreen.Filter.DISABLED);
            }
            case 328 -> shot(mc, "desactivados");
            case 330 -> {
                Config.DARK_MODE.set(false);
                mc.setScreen(new ConfigEditorScreen(screen, "neoforge", "NeoForge", null));
            }
            case 345 -> {
                logEditor(mc);
                shot(mc, "ajustes-cliente");
            }
            case 346 -> editor(mc).devSection(1);
            case 356 -> shot(mc, "ajustes-comun");
            case 357 -> editor(mc).devSearch("log");
            case 366 -> shot(mc, "ajustes-busqueda");
            case 367 -> {
                editor(mc).devSearch("");
                editor(mc).devSection(2);
            }
            case 376 -> shot(mc, "ajustes-servidor");
            case 377 -> {
                editor(mc).devSection(1);
                Config.DARK_MODE.set(true);
                editor(mc).devEditFirstField();
            }
            case 390 -> shot(mc, "ajustes-noche");
            case 391 -> mc.setScreen(new ConfigEditorScreen(null, "comfysmodmenu", "Comfy's Mod Menu", () -> null));
            case 402 -> shot(mc, "ajustes-propio");
            case 404 -> Config.DARK_MODE.set(wasDark);
            case 408 -> mc.stop();
            default -> {
            }
        }
    }

    // Prueba de la tienda ("tienda" en el archivo de la prueba): buscar, elegir, instalar un mod que necesita otro, deshacerlo y volver a ponerlo
    private static void shopTest(Minecraft mc, int t) {
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        if (t > 32 && t < 1202 && shop == null) {
            return;
        }
        switch (t) {
            case 30 -> shot(mc, "tienda-0-boton");
            case 31 -> mc.setScreen(new ShopScreen(mc.screen));
            case 34 -> shot(mc, "tienda-1-cargando");
            case 200 -> shopShot(mc, shop, "tienda-2-inicio");
            case 201 -> shop.devPress("category");
            case 210 -> shot(mc, "tienda-3-categorias");
            case 211 -> shop.devPress("cat:MAGIC");
            case 330 -> {
                shopShot(mc, shop, "tienda-4-magia");
                shop.devPress("cat:");
                shop.devSearch("jade");
            }
            case 450 -> shopShot(mc, shop, "tienda-5-ya-instalado");
            case 451 -> shop.devSearch("supplementaries");
            case 570 -> shopShot(mc, shop, "tienda-6-busqueda");
            case 571 -> shop.devPress("install");
            case 574 -> shot(mc, "tienda-7-preparando");
            case 700 -> shopShot(mc, shop, "tienda-8-confirmar");
            case 701 -> shop.devPress("confirm");
            case 704 -> shot(mc, "tienda-9-descargando");
            case 900 -> shopShot(mc, shop, "tienda-10-hecho");
            case 901 -> shop.devPress("dismiss");
            case 910 -> shopShot(mc, shop, "tienda-11-esperando");
            case 911 -> shop.devPress("undo");
            case 915 -> {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] tras deshacer: {} | {}", shop.devState(),
                        java.util.Arrays.toString(new File(mc.gameDirectory, "mods").list()));
                Config.DARK_MODE.set(true);
                shop.devSearch("zzzqqqxxx");
            }
            case 1010 -> shopShot(mc, shop, "tienda-12-nada-noche");
            case 1011 -> {
                Config.USE_MODRINTH.set(false);
                shop.devSearch("create");
            }
            case 1030 -> {
                shopShot(mc, shop, "tienda-13-sin-conexion");
                Config.USE_MODRINTH.set(true);
                shop.devPress("retry");
            }
            case 1150 -> {
                shopShot(mc, shop, "tienda-14-reintento");
                shop.devPress("photo:0");
            }
            case 1200 -> shot(mc, "tienda-15-foto");
            case 1201 -> {
                shop.devPress("viewer-close");
                shop.devPress("done");
            }
            case 1210 -> {
                shot(mc, "tienda-16-vuelta");
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
            default -> {
            }
        }
    }

    // Prueba de tamaños ("escalas" en el archivo de la prueba): la lista y la tienda, en tres tamaños de ventana y dos escalas de interfaz
    private static final int[][] SIZES = { { 1920, 1080, 3 }, { 1280, 720, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 640, 480, 1 } };

    private static void scaleTest(Minecraft mc, int t) {
        int i = (t - 20) / 160;
        if (t < 20 || i >= SIZES.length) {
            if (i >= SIZES.length) {
                mc.stop();
            }
            return;
        }
        String name = "escala-" + SIZES[i][0] + "x" + SIZES[i][1] + "-" + SIZES[i][2];
        switch ((t - 20) % 160) {
            case 0 -> {
                org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), SIZES[i][0], SIZES[i][1]);
                mc.options.guiScale().set(SIZES[i][2]);
                mc.resizeDisplay();
                mc.setScreen(new ModMenuScreen(null));
            }
            case 30 -> shot(mc, name + "-lista");
            case 31 -> mc.setScreen(new ShopScreen(mc.screen));
            case 150 -> shot(mc, name + "-tienda");
            default -> {
            }
        }
    }

    private static void shopShot(Minecraft mc, ShopScreen shop, String name) {
        ComfysModMenu.LOGGER.info("[DevModMenuShot] {}: {}", name, shop.devState());
        shot(mc, name);
    }

    // Prueba del panel de categorías ("filtros <mod>" en el archivo de la prueba)
    private static void filtersTest(Minecraft mc, ModMenuScreen screen, int t, String mod) {
        switch (t) {
            case 20 -> screen.devOpenFilters(true);
            case 30 -> shot(mc, "filtros-analizando");
            case 200 -> {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] categorias: {}", screen.devCategories());
                shot(mc, "filtros-panel");
            }
            case 201 -> screen.devPickCategory();
            case 212 -> shot(mc, "filtros-aplicado");
            case 213 -> {
                screen.devOpenFilters(false);
                screen.devSelect(mod);
            }
            case 226 -> shot(mc, "filtros-etiquetas");
            case 227 -> Config.DARK_MODE.set(true);
            case 228 -> screen.devOpenFilters(true);
            case 242 -> shot(mc, "filtros-noche");
            case 244 -> Config.DARK_MODE.set(wasDark);
            case 248 -> mc.stop();
            default -> {
            }
        }
    }

    // Prueba de las actualizaciones ("actualizaciones" en el archivo de la prueba): la lista con las flechas, la pestaña de actualizaciones,
    // la de un mod con su registro de cambios, el aviso en INFO y el modo noche
    private static void updatesTest(Minecraft mc, ModMenuScreen screen, int t) {
        switch (t) {
            case 20 -> shot(mc, "act-comprobando");
            case 200 -> {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] actualizaciones: {}", screen.devUpdates());
                shot(mc, "act-todos");
            }
            case 201 -> screen.devFilter(ModMenuScreen.Filter.UPDATES);
            case 202 -> screen.devSelectFirst();
            case 215 -> shot(mc, "act-lista");
            case 216 -> screen.devTab(ModMenuScreen.Tab.INFO);
            case 226 -> shot(mc, "act-info");
            case 227 -> {
                screen.devTab(ModMenuScreen.Tab.UPDATE);
                Config.DARK_MODE.set(true);
            }
            case 240 -> shot(mc, "act-noche");
            case 242 -> Config.DARK_MODE.set(wasDark);
            case 246 -> mc.stop();
            default -> {
            }
        }
    }

    // El mod a probar: lo que diga el archivo de la prueba (por defecto "clumps")
    private static String testTarget(Minecraft mc) {
        try {
            String text = java.nio.file.Files.readString(new File(mc.gameDirectory, "comfysmodmenu-prueba.txt").toPath()).trim();
            return text.isEmpty() ? "clumps" : text;
        } catch (java.io.IOException e) {
            return "clumps";
        }
    }

    private static ConfigEditorScreen editor(Minecraft mc) {
        return mc.screen instanceof ConfigEditorScreen e ? e : null;
    }

    private static void logEditor(Minecraft mc) {
        ComfysModMenu.LOGGER.info("[DevModMenuShot] editor: {}", editor(mc) == null ? "no abierto" : editor(mc).devState());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysmodmenu-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysModMenu.LOGGER.info("[DevModMenuShot] {}", message.getString()));
    }
}
