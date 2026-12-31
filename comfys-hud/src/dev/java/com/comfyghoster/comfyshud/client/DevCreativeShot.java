package com.comfyghoster.comfyshud.client;

import java.io.File;
import java.lang.reflect.Method;
import java.util.UUID;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfyshud-creativo.txt. Entra al mundo de pruebas en creativo, abre el
// inventario como la tecla (debe salir PackCreativeScreen) y saca capturas en run/screenshots/comfyshud-creativo-*.png: al abrir, la
// pestaña de bloques de construcción, una búsqueda, la pestaña de inventario con el muñeco, y coger y soltar un objeto
public final class DevCreativeShot {
    private static int ticks = -1;

    private DevCreativeShot() {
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
            boolean menu = mc.screen instanceof TitleScreen
                    || (mc.screen != null && mc.screen.getClass().getSimpleName().equals("StoryTitleScreen"));
            if (menu && mc.level == null && mc.getOverlay() == null && new File(mc.gameDirectory, "comfyshud-creativo.txt").exists()) {
                ticks = 0;
                DevEffectsShot.openWorld(mc);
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
                server.execute(() -> {
                    ServerPlayer p = server.getPlayerList().getPlayer(id);
                    if (p != null) {
                        p.setGameMode(GameType.CREATIVE);
                        p.removeAllEffects();
                        p.getInventory().clearContent();
                        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
                        p.getInventory().setItem(1, new ItemStack(Items.OAK_LOG, 32));
                        p.getInventory().setItem(10, new ItemStack(Items.APPLE, 12));
                        p.getInventory().armor.set(3, new ItemStack(Items.IRON_HELMET));
                        p.getInventory().armor.set(2, new ItemStack(Items.LEATHER_CHESTPLATE));
                    }
                });
            }
            // Como la tecla: Minecraft pide el inventario normal y InventoryReplacer lo cambia
            case 30 -> mc.setScreen(new InventoryScreen(mc.player));
            case 32 -> log(mc, "abierto");
            case 40 -> shot(mc, "abriendo");
            case 42 -> clickAllTabs(mc);
            case 46 -> clickTab(mc, ResourceLocation.withDefaultNamespace("building_blocks"));
            case 50 -> shot(mc, "bloques");
            case 52 -> clickTab(mc, ResourceLocation.withDefaultNamespace("search"));
            case 54 -> {
                if (mc.screen != null) {
                    for (char c : "oak".toCharArray()) {
                        mc.screen.charTyped(c, 0);
                    }
                }
            }
            case 62 -> shot(mc, "busqueda");
            case 64 -> clickTab(mc, ResourceLocation.withDefaultNamespace("natural_blocks"));
            case 66 -> {
                // Coger el primer objeto de la rejilla (clic izquierdo) y dejarlo en el tercer hueco de la barra rápida
                clickSlot(mc, 0);
            }
            case 70 -> shot(mc, "cogido");
            case 72 -> clickSlot(mc, 45 + 2);
            case 78 -> shot(mc, "soltado");
            case 74 -> clickSlot(mc, 45 + 2);
            case 76 -> clickTrash(mc);
            case 80 -> clickTab(mc, ResourceLocation.withDefaultNamespace("inventory"));
            case 90 -> shot(mc, "inventario");
            case 100 -> {
                ComfysHud.LOGGER.info("[DevCreativeShot] fin; barra rápida: {}", mc.player.getInventory().getItem(2));
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void select(Minecraft mc, ResourceLocation tabId) {
        if (!(mc.screen instanceof CreativeModeInventoryScreen screen)) {
            ComfysHud.LOGGER.warn("[DevCreativeShot] no está abierto el creativo: {}", mc.screen);
            return;
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(net.minecraft.resources.ResourceKey.create(Registries.CREATIVE_MODE_TAB, tabId));
        try {
            Method m = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
            m.setAccessible(true);
            m.invoke(screen, tab);
        } catch (ReflectiveOperationException e) {
            ComfysHud.LOGGER.warn("[DevCreativeShot] no se pudo cambiar de pestaña", e);
        }
        log(mc, "pestaña " + tabId);
    }

    // Clic de ratón DE VERDAD (por coordenadas) en el centro de la pestaña tal como se dibuja: registra cuál quedó elegida
    private static void clickTab(Minecraft mc, ResourceLocation tabId) {
        if (!(mc.screen instanceof PackCreativeScreen screen)) {
            ComfysHud.LOGGER.warn("[DevCreativeShot] no está abierto el creativo del pack: {}", mc.screen);
            return;
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(net.minecraft.resources.ResourceKey.create(Registries.CREATIVE_MODE_TAB, tabId));
        int[] c = screen.devTabCenter(tab);
        screen.mouseMoved(c[0], c[1]);
        screen.mouseClicked(c[0], c[1], 0);
        screen.mouseReleased(c[0], c[1], 0);
        CreativeModeTab now = screen.devSelected();
        ComfysHud.LOGGER.info("[DevCreativeShot] clic en pestaña {} ({}, {}): elegida {} -> {}", tabId, c[0], c[1],
                now == null ? "ninguna" : now.getDisplayName().getString(), now == tab ? "OK" : "FALLO");
    }

    // Clic en cada pestaña visible, una tras otra
    private static void clickAllTabs(Minecraft mc) {
        if (!(mc.screen instanceof PackCreativeScreen screen)) {
            return;
        }
        int ok = 0;
        java.util.List<CreativeModeTab> tabs = new java.util.ArrayList<>(screen.devVisibleTabs());
        for (CreativeModeTab tab : tabs) {
            int[] c = screen.devTabCenter(tab);
            screen.mouseClicked(c[0], c[1], 0);
            screen.mouseReleased(c[0], c[1], 0);
            boolean good = screen.devSelected() == tab;
            ok += good ? 1 : 0;
            ComfysHud.LOGGER.info("[DevCreativeShot] pestaña {} en ({}, {}): {}", tab.getDisplayName().getString(), c[0], c[1], good ? "OK" : "FALLO");
        }
        ComfysHud.LOGGER.info("[DevCreativeShot] pestañas: {}/{} bien", ok, tabs.size());
    }

    // Clic en la papelera (el hueco del creativo en 173,112 que no es del inventario)
    private static void clickTrash(Minecraft mc) {
        if (!(mc.screen instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        for (int i = 0; i < screen.getMenu().slots.size(); i++) {
            Slot s = screen.getMenu().slots.get(i);
            if (s.x == 173 && s.y == 112 && s.container != mc.player.getInventory()) {
                clickSlot(mc, i);
                return;
            }
        }
        ComfysHud.LOGGER.info("[DevCreativeShot] no hay papelera en esta pestaña");
    }

    // Clic izquierdo en el centro del hueco número "index" del menú (como el ratón de verdad)
    private static void clickSlot(Minecraft mc, int index) {
        if (!(mc.screen instanceof CreativeModeInventoryScreen screen) || index >= screen.getMenu().slots.size()) {
            return;
        }
        Slot slot = screen.getMenu().slots.get(index);
        double x = screen.getGuiLeft() + slot.x + 8;
        double y = screen.getGuiTop() + slot.y + 8;
        screen.mouseMoved(x, y);
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
        ComfysHud.LOGGER.info("[DevCreativeShot] clic en hueco {} ({}, {}): en el ratón {}", index, x, y, screen.getMenu().getCarried());
    }

    private static void log(Minecraft mc, String what) {
        ComfysHud.LOGGER.info("[DevCreativeShot] {}: pantalla={}", what, mc.screen == null ? "ninguna" : mc.screen.getClass().getName());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-creativo-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevCreativeShot] {}", message.getString()));
    }
}
