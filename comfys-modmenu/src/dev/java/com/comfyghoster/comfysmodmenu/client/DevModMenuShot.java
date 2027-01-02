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
        if (mode.startsWith("cafeboton")) {
            // El botón del pie, en la lista de mods y en la tienda: baja hasta la sección y destella
            ModMenuScreen list = mc.screen instanceof ModMenuScreen m ? m : null;
            if (t == 20) {
                list.devSelect("jade");
            }
            if (t == 60) {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] boton en la lista: {}", list.devClick("coffee"));
            }
            if (t == 140) {
                mc.setScreen(new ShopScreen(mc.screen));
            }
            ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
            if (t == 150) {
                shop.devSearch("supplementaries");
            } else if (t == 215) {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] boton en la tienda: {}", shop.devClick("coffee"));
            }
            if (t == 58 || t >= 62 && t <= 102 && t % 4 == 2 || t >= 217 && t <= 257 && t % 4 == 1) {
                shot(mc, "cafeboton-" + t);
            }
            if (t == 262) {
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
            return;
        }
        if (mode.startsWith("cafe")) {
            coffeeTest(mc, t);
            return;
        }
        if (mode.startsWith("aldeano")) {
            // El tendero de la portada: sube, mira, y se tira al ir a ver una lista; y vuelve
            if (t == 2) {
                mc.setScreen(new ShopScreen(new TitleScreen()));
            }
            if (mc.screen instanceof ShopScreen shop) {
                switch (t) {
                    case 70 -> shop.devShopkeeper("TOSS");
                    case 105 -> shop.devShopkeeper("WIPE");
                    case 130 -> shop.devShopkeeper("WALK");
                    case 165 -> shop.devPress("tab:search");
                    case 180 -> {
                        Config.DARK_MODE.set(true);
                        shop.devPress("tab:explore");
                    }
                    default -> {
                    }
                }
            }
            if (t == 16 || t == 36 || t == 42 || t == 82 || t == 88 || t == 120 || t == 142 || t == 150 || t >= 166 && t <= 174 && t % 2 == 0 || t == 200) {
                shot(mc, "aldeano-" + t);
            }
            if (t == 205) {
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
            return;
        }
        if (mode.startsWith("secciones")) {
            sectionsTest(mc, t);
            return;
        }
        if (mode.startsWith("explorar")) {
            exploreTest(mc, t);
            return;
        }
        if (mode.startsWith("filtros")) {
            filterTest(mc, t, mode.contains("noche"));
            return;
        }
        if (mode.startsWith("escalas")) {
            scaleTest(mc, t);
            return;
        }
        if (mode.startsWith("junto")) {
            togetherTest(mc, t, mode.substring(5).trim());
            return;
        }
        if (mode.startsWith("favoritos")) {
            favoritesTest(mc, t);
            return;
        }
        if (mode.startsWith("cabecera")) {
            headerTest(mc, t);
            return;
        }
        if (mode.startsWith("tienda")) {
            shopTest(mc, t);
            return;
        }
        ModMenuScreen screen = mc.screen instanceof ModMenuScreen s ? s : null;
        if (mode.startsWith("romper")) {
            // (un fallo a propósito, para ver el aviso de CrashNotice)
            if (t == 20) {
                throw new IllegalStateException("fallo de prueba");
            }
            return;
        }
        if (mode.startsWith("bajar")) {
            switchTest(mc, screen, t, mode.substring(5).trim());
            return;
        }
        if (mode.startsWith("actualizar")) {
            installUpdateTest(mc, screen, t, mode.substring(10).trim());
            return;
        }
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

    // Prueba de los favoritos ("favoritos"), con clics de verdad: vacío, guardar uno desde su ficha, otro desde la lista y otro desde Explorar,
    // verlos, quitar uno y comprobar que siguen al volver a abrir la tienda
    private static void favoritesTest(Minecraft mc, int t) {
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        if (t > 20 && shop == null) {
            return;
        }
        switch (t) {
            case 20 -> mc.setScreen(new ShopScreen(mc.screen));
            case 40 -> say("pestaña", shop.devClick("tab:favorites"));
            case 50 -> shot(mc, "favoritos-0-vacio");
            case 51 -> shop.devSearch("create");
            case 110 -> say("corazón de la ficha", shop.devClick("fav:"));
            case 111 -> shop.devSearch("weavers paradise");
            case 165 -> say("ficha 2", shop.devClick("fav:"));
            case 170 -> shot(mc, "favoritos-1-buscar");
            case 171 -> say("explorar", shop.devClick("tab:explore"));
            case 230 -> shop.devPress("fav:" + Explore.rows().get(2).entries().get(0).id());
            case 240 -> shot(mc, "favoritos-2-explorar");
            case 241 -> say("pestaña", shop.devClick("tab:favorites"));
            case 290 -> shopShot(mc, shop, "favoritos-3-lista");
            case 291 -> {
                Config.DARK_MODE.set(true);
                say("quitar", shop.devClick("fav:"));
            }
            case 310 -> shopShot(mc, shop, "favoritos-4-quitado-noche");
            case 311 -> {
                shop.onClose();
                mc.setScreen(new ShopScreen(mc.screen));
            }
            case 330 -> say("pestaña", shop.devClick("tab:favorites"));
            case 370 -> shopShot(mc, shop, "favoritos-5-otra-vez");
            case 372 -> {
                Config.DARK_MODE.set(wasDark);
                ComfysModMenu.LOGGER.info("[DevModMenuShot] guardados: {}", Favorites.all().stream().map(Shop.Entry::title).toList());
                mc.stop();
            }
            default -> {
            }
        }
    }

    private static void say(String what, boolean ok) {
        ComfysModMenu.LOGGER.info("[DevModMenuShot] clic en {}: {}", what, ok ? "bien" : "NO ESTABA");
    }

    // Prueba del fondo difuminado de la cabecera ("cabecera"): varios iconos (con color, claros, con transparencia), de día y de noche
    private static final String[] HEADERS = { "weavers paradise", "sodium", "jade", "create", "supplementaries" };

    private static void headerTest(Minecraft mc, int t) {
        if (t == 20) {
            mc.setScreen(new ShopScreen(mc.screen));
        }
        int i = (t - 40) / 90;
        if (t >= 40 && i >= HEADERS.length) {
            listHeaderTest(mc, t - 40 - HEADERS.length * 90);
            return;
        }
        if (t < 40 || !(mc.screen instanceof ShopScreen shop)) {
            return;
        }
        String name = "cabecera-" + HEADERS[i].replace(' ', '-');
        switch ((t - 40) % 90) {
            case 0 -> shop.devSearch(HEADERS[i]);
            case 65 -> shopShot(mc, shop, name + "-dia");
            case 66 -> Config.DARK_MODE.set(true);
            case 80 -> {
                shopShot(mc, shop, name + "-noche");
                Config.DARK_MODE.set(false);
            }
            default -> {
            }
        }
    }

    // ...y lo mismo en la lista de mods instalados (minecraft no tiene icono: debe salir lisa)
    private static final String[] LIST_HEADERS = { "jade", "clumps", "comfysmodmenu", "minecraft" };

    private static void listHeaderTest(Minecraft mc, int t) {
        int i = t / 50;
        if (i >= LIST_HEADERS.length) {
            Config.DARK_MODE.set(wasDark);
            mc.stop();
            return;
        }
        if (t == 0) {
            mc.screen.onClose();
        }
        if (!(mc.screen instanceof ModMenuScreen list)) {
            return;
        }
        switch (t % 50) {
            case 2 -> list.devSelect(LIST_HEADERS[i]);
            case 28 -> shot(mc, "cabecera-lista-" + LIST_HEADERS[i] + "-dia");
            case 29 -> Config.DARK_MODE.set(true);
            case 44 -> {
                shot(mc, "cabecera-lista-" + LIST_HEADERS[i] + "-noche");
                Config.DARK_MODE.set(false);
            }
            default -> {
            }
        }
    }

    // Prueba de la tienda ("tienda" en el archivo de la prueba): buscar, elegir, instalar un mod que necesita otro, deshacerlo y volver a ponerlo
    // "cafe": la sección del creador en varias fichas, abrir un enlace (sale el aviso de Minecraft) e instalar algo para oír al aldeano
    // (con «cafecorto», solo la última)
    private static String[] COFFEE = { "create", "sodium", "farmers delight", "supplementaries", "waystones", "mouse tweaks" };
    private static boolean listening;

    private static void coffeeTest(Minecraft mc, int t) {
        if (!listening) {
            listening = true;
            if (new java.io.File(mc.gameDirectory, "comfysmodmenu-prueba.txt").length() > 6) {
                COFFEE = new String[] { "supplementaries" };
            }
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.sound.PlaySoundEvent.class, e -> {
                if (e.getName().startsWith("entity.villager")) {
                    ComfysModMenu.LOGGER.info("[DevModMenuShot] SUENA {} (instalacion: {})", e.getName(), Installer.job().phase());
                }
            });
        }
        if (t == 5) {
            mc.setScreen(new ShopScreen(new TitleScreen()));
            return;
        }
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        int i = (t - 20) / 90, in = (t - 20) % 90;
        if (t >= 20 && i < COFFEE.length && shop != null) {
            if (in == 0) {
                Config.DARK_MODE.set(i % 2 == 1);
                shop.devSearch(COFFEE[i]);
            } else if (in == 62 || in == 80) {
                String links = shop.devCreator();
                if (in == 80) {
                    ComfysModMenu.LOGGER.info("[DevModMenuShot] {}", links);
                    shot(mc, "cafe-" + i);
                }
            }
            return;
        }
        int end = t - 20 - COFFEE.length * 90;
        switch (end) {
            case 2 -> ComfysModMenu.LOGGER.info("[DevModMenuShot] clic en la primera red: {}", shop.devClick("social:0"));
            case 8 -> {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] pantalla tras el clic: {}", mc.screen == null ? null : mc.screen.getClass().getSimpleName());
                shot(mc, "cafe-enlace");
            }
            case 10 -> mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
            case 16 -> shop.devPress("install");
            case 90 -> shop.devPress("confirm");
            case 200 -> ComfysModMenu.LOGGER.info("[DevModMenuShot] instalacion: {}", Installer.job().phase());
            case 201 -> shot(mc, "cafe-instalado");
            case 203 -> shop.devPress("coffee");
            case 215 -> shot(mc, "cafe-llega-0");
            case 235 -> {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] tras el botón: {}", Installer.job().phase());
                shot(mc, "cafe-llega-1");
                Installer.dismiss();
                shop.devPress("undo");
            }
            case 245 -> {
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
            default -> {
            }
        }
    }

    private static void shopTest(Minecraft mc, int t) {
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        if (t > 32 && t < 1202 && shop == null) {
            return;
        }
        switch (t) {
            case 30 -> shot(mc, "tienda-0-boton");
            case 31 -> mc.setScreen(new ShopScreen(mc.screen));
            case 34 -> shot(mc, "tienda-1-cargando");
            case 100 -> shop.devPress("tab:search");
            case 200 -> shopShot(mc, shop, "tienda-2-inicio");
            case 201 -> shop.devPress("filters");
            case 210 -> shot(mc, "tienda-3-categorias");
            case 211 -> shop.devPress("f:category:magic");
            case 330 -> {
                shopShot(mc, shop, "tienda-4-magia");
                shop.devPress("filters-close");
                shop.devPress("filters-reset");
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

    // Prueba de los encabezados de las secciones ("secciones"): todas, de día y de noche, y una abierta en la lista
    private static void sectionsTest(Minecraft mc, int t) {
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        if (t > 21 && shop == null) {
            return;
        }
        switch (t) {
            case 20 -> mc.setScreen(new ShopScreen(null));
            case 110 -> shop.devHover("all:GEMS");
            case 124 -> shot(mc, "secciones-0");
            case 130 -> shot(mc, "secciones-1");
            case 131, 211 -> shop.devScrollExplore(215);
            case 150, 230 -> shot(mc, "secciones-" + (t == 150 ? "2" : "6-noche"));
            case 151, 231 -> shop.devScrollExplore(250);
            case 170, 250 -> shot(mc, "secciones-" + (t == 170 ? "3" : "7-noche"));
            case 171, 251 -> shop.devScrollExplore(9999);
            case 190, 270 -> shot(mc, "secciones-" + (t == 190 ? "4" : "8-noche"));
            case 191 -> {
                Config.DARK_MODE.set(true);
                shop.devScrollExplore(-9999);
            }
            case 210 -> shot(mc, "secciones-5-noche");
            case 271 -> say("clic en el encabezado de shaders", shop.devClick("all:SHADER"));
            case 290 -> shot(mc, "secciones-9-lista-noche");
            case 291 -> {
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
            default -> {
            }
        }
    }

    // Prueba de Explorar ("explorar" en el archivo de la prueba): la portada, bajar, abrir una tarjeta, volver, barajar, sorpresa y sin conexión
    private static void exploreTest(Minecraft mc, int t) {
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        if (t > 21 && shop == null) {
            return;
        }
        switch (t) {
            case 20 -> mc.setScreen(new ShopScreen(null));
            case 24 -> shot(mc, "explorar-1-cargando");
            case 300 -> exploreShot(mc, shop, "explorar-2-portada");
            case 301 -> shop.devScrollExplore(230);
            case 420 -> shot(mc, "explorar-3-medio");
            case 421 -> shop.devScrollExplore(9999);
            case 540 -> shot(mc, "explorar-4-final");
            case 541 -> shop.devPress("all:RISING");
            case 600 -> shopShot(mc, shop, "explorar-5-ver-todos");
            case 601 -> shop.devPress("tab:explore");
            case 602 -> shop.devPress("shuffle");
            case 604 -> Config.DARK_MODE.set(true);
            case 840 -> exploreShot(mc, shop, "explorar-6-barajado-noche");
            case 841 -> shop.devPress("surprise");
            case 900 -> shopShot(mc, shop, "explorar-7-sorpresa");
            case 901 -> shop.devPress("tab:search");
            case 960 -> shopShot(mc, shop, "explorar-8-buscar");
            case 961 -> {
                Config.USE_MODRINTH.set(false);
                shop.devPress("tab:explore");
                shop.devPress("shuffle");
            }
            case 1000 -> exploreShot(mc, shop, "explorar-9-sin-conexion");
            case 1001 -> {
                Config.USE_MODRINTH.set(true);
                Config.DARK_MODE.set(wasDark);
                shop.devPress("shuffle");
            }
            case 1200 -> {
                exploreShot(mc, shop, "explorar-10-reintento");
                mc.stop();
            }
            default -> {
            }
        }
    }

    private static void exploreShot(Minecraft mc, ShopScreen shop, String name) {
        ComfysModMenu.LOGGER.info("[DevModMenuShot] {}: {}", name, shop.devExplore());
        shot(mc, name);
    }

    // Prueba de los filtros ("filtros" en el archivo de la prueba): cada tipo, mods de otro cargador, y un paquete de recursos y uno de datos
    private static void filterTest(Minecraft mc, int t, boolean night) {
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        if (t > 21 && shop == null) {
            return;
        }
        switch (t) {
            case 20 -> mc.setScreen(new ShopScreen(null));
            case 90 -> Config.DARK_MODE.set(night);
            case 21 -> {
            }
            case 30 -> shop.devPress("tab:search");
            case 100 -> shop.devPress("filters");
            case 150 -> shopShot(mc, shop, "filtros-1-abiertos");
            case 151 -> shop.devScrollFilters(150);
            case 170 -> shot(mc, "filtros-2-bajando");
            case 171 -> {
                shop.devPress("f:loader:neoforge");
                shop.devPress("f:loader:forge");
                shop.devPress("f:version:" + Shop.gameVersion());
                shop.devPress("f:version:1.20.1");
                shop.devPress("f:category:magic");
                shop.devExclude("category:library");
                shop.devPress("f:side:server");
                shop.devPress("f:license:open_source");
            }
            case 260 -> shopShot(mc, shop, "filtros-3-forge");
            case 261 -> {
                shop.devPress("fold:version");
                shop.devPress("snapshots");
                shop.devScrollFilters(100);
            }
            case 280 -> shot(mc, "filtros-4-versiones");
            case 281 -> {
                shop.devPress("fold:version");
                shop.devPress("snapshots");
                shop.devPress("filters-reset");
                shop.devPress("kind:MODPACK");
            }
            case 370 -> shopShot(mc, shop, "filtros-5-modpacks");
            case 371 -> shop.devPress("kind:SHADER");
            case 460 -> shopShot(mc, shop, "filtros-6-shaders");
            case 461 -> shop.devPress("install");
            case 540 -> shop.devPress("confirm");
            case 640 -> {
                shopShot(mc, shop, "filtros-7-shader-hecho");
                shop.devPress("dismiss");
                shop.devPress("kind:RESOURCEPACK");
                shop.devPress("f:resolution:16x");
            }
            case 740 -> {
                shopShot(mc, shop, "filtros-8-recursos");
                shop.devPress("filters-close");
                shop.devPress("install");
            }
            case 820 -> {
                shopShot(mc, shop, "filtros-9-confirmar");
                shop.devPress("confirm");
            }
            case 960 -> {
                shopShot(mc, shop, "filtros-10-recursos-hecho");
                shop.devPress("dismiss");
                shop.devPress("kind:DATAPACK");
            }
            case 1060 -> {
                shopShot(mc, shop, "filtros-11-datos");
                shop.devPress("install");
            }
            case 1080 -> {
                shot(mc, "filtros-12-mundos");
                shop.devPress(new File(mc.gameDirectory, "saves").list() == null || new File(mc.gameDirectory, "saves").list().length == 0
                        ? "worlds-close" : "world:0");
            }
            case 1160 -> {
                shopShot(mc, shop, "filtros-13-datos-confirmar");
                shop.devPress("confirm");
            }
            case 1260 -> {
                shopShot(mc, shop, "filtros-14-datos-hecho");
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
                screen.devTab(ModMenuScreen.Tab.VERSIONS);
                Config.DARK_MODE.set(true);
            }
            case 240 -> shot(mc, "act-noche");
            case 242 -> Config.DARK_MODE.set(wasDark);
            case 246 -> mc.stop();
            default -> {
            }
        }
    }

    // Prueba de ACTUALIZAR un mod de verdad ("actualizar <mod>" en el archivo de la prueba): aviso, descarga, deshacer, otra vez, y cerrar el
    // juego. Después hay que mirar la carpeta de mods: el cambio se hace al cerrar
    // Avanza un paso en cuanto el instalador termina el anterior
    private static int step;
    private static int stepAt;

    private static void installUpdateTest(Minecraft mc, ModMenuScreen screen, int t, String mod) {
        if (screen == null || t < stepAt + 15 || Installer.busy() || Updates.state() != Updates.State.DONE) {
            return;
        }
        stepAt = t;
        step++;
        ComfysModMenu.LOGGER.info("[DevModMenuShot] actualizar, paso {}: {}", step, screen.devJob());
        boolean asking = Installer.job().phase() == Installer.Phase.CONFIRM;
        switch (step) {
            case 1 -> {
                ComfysModMenu.LOGGER.info("[DevModMenuShot] actualizaciones: {}", screen.devUpdates());
                screen.devSelect(mod);
            }
            case 2 -> {
                shot(mc, "actualizar-1-info");
                screen.devTab(ModMenuScreen.Tab.VERSIONS);
            }
            case 3 -> {
                shot(mc, "actualizar-2-pestana");
                screen.devUpdate("update-install");
            }
            case 4, 5, 11, 12 -> {
                // (si hay que actualizar otro a la vez, vuelve a preguntar)
                if (asking) {
                    shot(mc, "actualizar-3-confirmar-" + step);
                    screen.devUpdate("confirm");
                }
            }
            case 6 -> shot(mc, "actualizar-4-hecho");
            case 7 -> screen.devUpdate("dismiss");
            case 8 -> shot(mc, "actualizar-5-lista");
            case 9 -> screen.devUpdate("update-undo");
            case 10 -> {
                shot(mc, "actualizar-6-deshecho");
                screen.devUpdate("update-install");
            }
            case 13 -> {
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
            default -> {
            }
        }
    }

    // Prueba de instalar de la tienda un mod que pide otra versión de uno que ya tienes ("junto <búsqueda>")
    private static void togetherTest(Minecraft mc, int t, String query) {
        ShopScreen shop = mc.screen instanceof ShopScreen s ? s : null;
        switch (t) {
            case 31 -> mc.setScreen(new ShopScreen(mc.screen));
            case 80 -> shop.devPress("tab:search");
            case 100 -> shop.devSearch(query);
            case 200 -> shop.devPress("install");
            case 300 -> {
                shopShot(mc, shop, "junto-1-confirmar");
                ComfysModMenu.LOGGER.info("[DevModMenuShot] junto: {}", Installer.job());
                shop.devPress("confirm");
            }
            case 420 -> {
                shopShot(mc, shop, "junto-2-hecho");
                ComfysModMenu.LOGGER.info("[DevModMenuShot] junto: {}", Installer.job().phase());
            }
            case 430 -> {
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
            default -> {
            }
        }
    }

    // Prueba de BAJAR un mod a su versión anterior ("bajar <mod>")
    private static void switchTest(Minecraft mc, ModMenuScreen screen, int t, String mod) {
        if (screen == null || t < stepAt + 25 || Installer.busy() || Updates.state() != Updates.State.DONE) {
            return;
        }
        stepAt = t;
        ComfysModMenu.LOGGER.info("[DevModMenuShot] bajar, paso {}: {}", ++step, screen.devJob());
        switch (step) {
            case 1 -> screen.devSelect(mod.split(" ")[0]);
            case 4 -> screen.devTab(ModMenuScreen.Tab.VERSIONS);
            case 7 -> {
                shot(mc, "bajar-1-versiones");
                screen.devUpdate(mod.contains(" ") ? "number:" + mod.split(" ")[1] : "update-previous");
            }
            case 8 -> {
                shot(mc, "bajar-2-confirmar");
                screen.devUpdate("confirm");
            }
            case 9 -> shot(mc, "bajar-3-hecho");
            case 10 -> screen.devUpdate("dismiss");
            case 11 -> shot(mc, "bajar-4-lista");
            case 12 -> {
                Config.DARK_MODE.set(wasDark);
                mc.stop();
            }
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
