package com.comfyghoster.comfyshud.client;

import java.io.File;
import java.util.UUID;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfyshud-papelera.txt. En SUPERVIVENCIA abre el inventario del pack y,
// con clics de ratón por coordenadas: coge la tierra, la deja en la papelera (el servidor debe borrarla), coge la piedra y hace clic al
// lado del muñeco de papel (debe aparecer un objeto tirado en el mundo). Capturas en run/screenshots/comfyshud-papelera-*.png
public final class DevTrashTest {
    private static int ticks = -1;

    private DevTrashTest() {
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
            if (menu && mc.level == null && mc.getOverlay() == null && new File(mc.gameDirectory, "comfyshud-papelera.txt").exists()) {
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
            case 5 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null) {
                    p.setGameMode(GameType.SURVIVAL);
                    p.getInventory().clearContent();
                    p.getInventory().setItem(9, new ItemStack(Items.DIRT, 32));
                    p.getInventory().setItem(10, new ItemStack(Items.STONE, 10));
                    p.getInventory().setItem(11, new ItemStack(Items.COBBLESTONE, 5));
                    p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(20)).forEach(e -> e.discard());
                }
            });
            case 30 -> mc.setScreen(new InventoryScreen(mc.player));
            case 34 -> {
                if (mc.screen instanceof PackScreen s) {
                    ComfysHud.LOGGER.info("[DevTrashTest] papelera visible={}", s.devTrashShown());
                } else {
                    ComfysHud.LOGGER.warn("[DevTrashTest] no está el inventario del pack: {}", mc.screen);
                }
            }
            case 40 -> shot(mc, "abierto");
            // Menú de supervivencia: hueco 9 = inventario 9 (la tierra), 10 la piedra, 11 el empedrado
            case 42 -> click(mc, slot(mc, 9), 0);
            case 46 -> click(mc, trash(mc), 0);
            case 48 -> log(mc, server, id, "tierra guardada");
            case 50 -> shot(mc, "guardado");
            case 52 -> click(mc, trash(mc), 0);
            case 54 -> log(mc, server, id, "tierra recuperada");
            case 56 -> click(mc, trash(mc), 0);
            case 58 -> log(mc, server, id, "tierra guardada otra vez");
            case 60 -> click(mc, slot(mc, 10), 0);
            case 64 -> click(mc, trash(mc), 0);
            case 66 -> log(mc, server, id, "piedra encima (tierra destruida)");
            case 68 -> shot(mc, "piedra-guardada");
            case 70 -> click(mc, slot(mc, 11), 0);
            case 72 -> click(mc, trash(mc), 1);
            case 74 -> click(mc, trash(mc), 1);
            case 76 -> log(mc, server, id, "dos empedrados de uno en uno (piedra destruida)");
            case 78 -> click(mc, slot(mc, 11), 0);
            case 82 -> shot(mc, "empedrado");
            case 86 -> log(mc, server, id, "fin");
            case 90 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static double[] slot(Minecraft mc, int index) {
        return mc.screen instanceof PackScreen s ? s.devSlotCenter(index) : null;
    }

    private static double[] trash(Minecraft mc) {
        return mc.screen instanceof PackScreen s ? s.devTrashCenter() : null;
    }

    private static double[] doll(Minecraft mc) {
        return mc.screen instanceof PackScreen s ? s.devBesideDoll() : null;
    }

    private static void click(Minecraft mc, double[] at, int button) {
        if (at == null || mc.screen == null) {
            ComfysHud.LOGGER.warn("[DevTrashTest] sin sitio para el clic");
            return;
        }
        mc.screen.mouseMoved(at[0], at[1]);
        mc.screen.mouseClicked(at[0], at[1], button);
        mc.screen.mouseReleased(at[0], at[1], button);
        ComfysHud.LOGGER.info("[DevTrashTest] clic {} en {},{}: cursor={}", button, Math.round(at[0]), Math.round(at[1]),
                mc.player.containerMenu.getCarried());
    }

    private static void log(Minecraft mc, MinecraftServer server, UUID id, String what) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) {
                return;
            }
            int dirt = p.getInventory().countItem(Items.DIRT);
            int stone = p.getInventory().countItem(Items.STONE);
            int cobble = p.getInventory().countItem(Items.COBBLESTONE);
            long items = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(20)).size();
            ComfysHud.LOGGER.info("[DevTrashTest] {} (servidor): tierra={} piedra={} empedrado={} cursor={} papelera={} objetos tirados={}", what, dirt,
                    stone, cobble, p.containerMenu.getCarried(), com.comfyghoster.comfyshud.TrashPayload.stored(p), items);
        });
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-papelera-" + name + ".png", mc.getMainRenderTarget(),
                c -> ComfysHud.LOGGER.info("[DevTrashTest] captura {}", name));
    }
}
