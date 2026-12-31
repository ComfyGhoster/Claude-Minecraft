package com.comfyghoster.comfyshud.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.PouchBag;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfyshud-mochila.txt. Prueba la mochila de la cadera (PouchBag) con clics de
// verdad: guardar, sacar, mayúsculas + clic, morir sin y con keepInventory, cambiar de dimensión, creativo, y salir del mundo y volver a entrar.
// Cada línea del registro ([DevPouchTest]) dice OK o MAL; capturas en run/screenshots/comfyshud-mochila-*.png
public final class DevPouchTest {
    private static int ticks = -1;
    private static boolean again;
    private static boolean quickRun;
    private static int bad;

    private DevPouchTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && mc.level == null && mc.getOverlay() == null
                    && new File(mc.gameDirectory, "comfyshud-mochila.txt").exists()) {
                ticks = 0;
                DevEffectsShot.openWorld(mc);
            }
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 30 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (again) {
            if (t == 30) {
                check(mc, "al volver a entrar", "5 diamond");
            } else if (t == 36) {
                finish(mc);
            }
            return;
        }
        // (con la palabra "salir" en el archivo: solo guardar algo, salir y volver a entrar)
        if (t == 1) {
            quickRun = word(mc).contains("salir");
        }
        if (quickRun) {
            if (t == 10) {
                on(mc, p -> {
                    PouchBag.of(p).clearContent();
                    PouchBag.of(p).setItem(4, new ItemStack(Items.DIAMOND, 5));
                });
            } else if (t == 40) {
                leave(mc);
            }
            return;
        }
        switch (t) {
            case 5 -> on(mc, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.level().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, p.server);
                p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(40)).forEach(ItemEntity::discard);
                p.getInventory().clearContent();
                PouchBag.of(p).clearContent();
                p.getInventory().setItem(9, new ItemStack(Items.DIRT, 32));
                p.getInventory().setItem(10, new ItemStack(Items.STONE, 10));
                p.getInventory().setItem(11, new ItemStack(Items.IRON_HELMET));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000));
                p.addEffect(new MobEffectInstance(MobEffects.POISON, 6000));
                p.addEffect(new MobEffectInstance(MobEffects.LUCK, 6000));
            });
            case 28 -> {
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
            }
            case 30 -> mc.setScreen(new InventoryScreen(mc.player));
            case 34 -> shot(mc, "abriendo");
            case 45 -> check(mc, "vacía", "");
            case 46 -> click(mc, 9, 0);
            case 48 -> click(mc, pouch(mc), 0);
            case 51 -> check(mc, "guardar 32 de tierra", "32 dirt");
            case 52 -> click(mc, pouch(mc), 1);
            case 54 -> click(mc, pouch(mc) + 4, 1);
            case 56 -> click(mc, pouch(mc) + 8, 0);
            case 59 -> check(mc, "coger la mitad y repartir", "16 dirt,1 dirt,15 dirt");
            case 60 -> shot(mc, "con-efectos");
            case 62 -> quick(mc, pouch(mc));
            case 65 -> check(mc, "mayúsculas + clic: sale de la mochila", "1 dirt,15 dirt");
            // Sin sitio en la barra rápida, mayúsculas + clic mete la piedra en la mochila
            case 66 -> on(mc, p -> {
                Item[] fill = { Items.APPLE, Items.BREAD, Items.STICK, Items.COAL, Items.FLINT, Items.BONE, Items.STRING, Items.PAPER, Items.BOOK };
                for (int i = 0; i < 9; i++) {
                    p.getInventory().setItem(i, new ItemStack(fill[i], 3));
                }
            });
            case 70 -> quick(mc, 10);
            case 73 -> check(mc, "con la barra rápida llena, la piedra va a la mochila", "10 stone,1 dirt,15 dirt");
            // Tecla 1 con el ratón encima: cambia la manzana de la barra rápida por la piedra
            case 74 -> mc.gameMode.handleInventoryMouseClick(0, pouch(mc), 0, ClickType.SWAP, mc.player);
            case 77 -> check(mc, "tecla 1", "3 apple,1 dirt,15 dirt");
            case 78 -> mc.player.closeContainer();
            // Morir sin keepInventory: todo cae al suelo
            case 82 -> on(mc, p -> p.kill());
            case 90 -> mc.player.respawn();
            case 100 -> {
                mc.setScreen(null);
                check(mc, "tras morir, vacía", "");
                on(mc, p -> {
                    int dirt = 0;
                    int apples = 0;
                    for (ItemEntity e : p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(300))) {
                        dirt += e.getItem().is(Items.DIRT) ? e.getItem().getCount() : 0;
                        apples += e.getItem().is(Items.APPLE) ? e.getItem().getCount() : 0;
                    }
                    dirt += p.getInventory().countItem(Items.DIRT);
                    apples += p.getInventory().countItem(Items.APPLE);
                    report(dirt == 32 && apples == 3, "lo que cayó al morir", "tierra=" + dirt + "/32 manzanas=" + apples + "/3");
                    p.level().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true, p.server);
                    PouchBag.of(p).setItem(4, new ItemStack(Items.DIAMOND, 5));
                });
            }
            case 104 -> check(mc, "un cambio del servidor llega al juego", "5 diamond");
            case 106 -> on(mc, p -> p.kill());
            case 114 -> mc.player.respawn();
            case 124 -> {
                mc.setScreen(null);
                check(mc, "morir con keepInventory la conserva", "5 diamond");
            }
            case 126 -> on(mc, p -> move(p, Level.END));
            case 150 -> check(mc, "en otra dimensión", "5 diamond");
            case 152 -> on(mc, p -> move(p, Level.OVERWORLD));
            case 176 -> {
                check(mc, "al volver", "5 diamond");
                on(mc, p -> p.setGameMode(GameType.CREATIVE));
            }
            case 180 -> mc.setScreen(new InventoryScreen(mc.player));
            case 184 -> {
                if (mc.screen instanceof PackCreativeScreen s) {
                    for (CreativeModeTab tab : s.devVisibleTabs()) {
                        if (tab.getType() == CreativeModeTab.Type.INVENTORY) {
                            int[] at = s.devTabCenter(tab);
                            clickAt(mc, at[0], at[1], 0);
                        }
                    }
                }
            }
            case 188 -> creative(mc, 4);
            case 192 -> creative(mc, 0);
            case 196 -> check(mc, "creativo: moverlo de casilla", "5 diamond");
            case 198 -> shot(mc, "creativo");
            case 200 -> mc.setScreen(new PackScreen(mc.player));
            case 214 -> shot(mc, "mochila-en-creativo");
            case 216 -> {
                mc.setScreen(null);
                on(mc, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.removeAllEffects();
                });
                mc.options.guiScale().set(4);
                mc.resizeDisplay();
            }
            case 220 -> mc.setScreen(new InventoryScreen(mc.player));
            case 236 -> shot(mc, "escala4-sin-efectos");
            case 238 -> {
                // El inventario clásico: los huecos de la mochila no deben verse ni responder
                InventoryReplacer.skipNext();
                mc.setScreen(new InventoryScreen(mc.player));
                report(!PouchBag.shown, "en el inventario clásico no sale", "shown=" + PouchBag.shown);
            }
            case 242 -> {
                shot(mc, "clasico");
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
            }
            case 246 -> leave(mc);
            default -> {
            }
        }
    }

    // Al menú principal; en cuanto salga, tick() abre el mundo otra vez
    private static void leave(Minecraft mc) {
        again = true;
        ticks = -1;
        mc.level.disconnect();
        mc.disconnect(new TitleScreen());
    }

    private static String word(Minecraft mc) {
        try {
            return java.nio.file.Files.readString(new File(mc.gameDirectory, "comfyshud-mochila.txt").toPath());
        } catch (java.io.IOException e) {
            return "";
        }
    }

    private static void finish(Minecraft mc) {
        ComfysHud.LOGGER.info("[DevPouchTest] FIN: {} fallos", bad);
        mc.stop();
    }

    private static void move(ServerPlayer p, net.minecraft.resources.ResourceKey<Level> to) {
        ServerLevel level = p.server.getLevel(to);
        Vec3 at = to == Level.END ? new Vec3(100.5, 80, 0.5) : Vec3.atBottomCenterOf(level.getSharedSpawnPos());
        p.changeDimension(new DimensionTransition(level, at, Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING));
        p.setNoGravity(to == Level.END);
    }

    private static int pouch(Minecraft mc) {
        return PouchBag.firstSlot(mc.player.inventoryMenu);
    }

    private static void quick(Minecraft mc, int slot) {
        mc.gameMode.handleInventoryMouseClick(0, slot, 0, ClickType.QUICK_MOVE, mc.player);
    }

    private static void click(Minecraft mc, int slot, int button) {
        double[] at = mc.screen instanceof PackScreen s ? s.devSlotCenter(slot) : null;
        if (at == null) {
            report(false, "sin sitio para el clic", String.valueOf(mc.screen));
            return;
        }
        clickAt(mc, at[0], at[1], button);
    }

    private static void creative(Minecraft mc, int cell) {
        if (mc.screen instanceof PackCreativeScreen s) {
            clickAt(mc, s.getGuiLeft() + PackCreativeScreen.pouchSlotX(cell) + 8, s.getGuiTop() + PackCreativeScreen.pouchSlotY(cell) + 8, 0);
        } else {
            report(false, "no está el creativo de Pack", String.valueOf(mc.screen));
        }
    }

    // (cada clic, en un sitio distinto o con pausa: dos seguidos en el mismo hueco serían un doble clic)
    private static void clickAt(Minecraft mc, double x, double y, int button) {
        mc.screen.mouseMoved(x, y);
        mc.screen.mouseClicked(x, y, button);
        mc.screen.mouseReleased(x, y, button);
    }

    // Compara la mochila del servidor y la del juego con lo esperado ("cantidad objeto", en orden, sin las casillas vacías)
    private static void check(Minecraft mc, String what, String expected) {
        String client = contents(PouchBag.of(mc.player));
        int slots = mc.player.inventoryMenu.slots.size();
        on(mc, p -> {
            String real = contents(PouchBag.of(p));
            int serverSlots = p.inventoryMenu.slots.size();
            report(real.equals(expected) && client.equals(expected) && slots == serverSlots && slots >= 55, what,
                    "servidor=[" + real + "] juego=[" + client + "] huecos=" + serverSlots + "/" + slots + " cursor=" + p.containerMenu.getCarried());
        });
    }

    private static String contents(PouchBag bag) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < PouchBag.SIZE; i++) {
            ItemStack stack = bag.getItem(i);
            if (!stack.isEmpty()) {
                text.append(text.isEmpty() ? "" : ",").append(stack.getCount()).append(' ').append(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
            }
        }
        return text.toString();
    }

    private static void report(boolean ok, String what, String detail) {
        if (!ok) {
            bad++;
        }
        ComfysHud.LOGGER.info("[DevPouchTest] {} {}: {}", ok ? "OK " : "MAL", what, detail);
    }

    private static void on(Minecraft mc, Consumer<ServerPlayer> action) {
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-mochila-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevPouchTest] {}", message.getString()));
    }
}
