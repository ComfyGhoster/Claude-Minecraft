package com.comfyghoster.comfysatlas.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.client.screen.AtlasScreen;
import com.comfyghoster.comfysatlas.network.ReadingPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LEER EL ATLAS CON LA TECLA M: lleve lo que lleve en las manos, el jugador saca el libro del bolsillo, lo abre (entonces sale la pantalla) y lo sostiene
// hasta cerrarla; luego lo cierra, lo guarda y vuelve a tener lo suyo. Es solo lo que se VE (ReaderHandMixin): el inventario no cambia. La animación es la de
// empuñar el libro (BookHold)
public final class BookReading {
    private static final class Reader {
        final ItemStack book = new ItemStack(ComfysAtlas.ATLAS.get());
        // Guardándolo: la animación va hacia atrás
        boolean leaving;
        // Con prisa: ha cambiado de objeto
        boolean hurry;
    }

    private static final Map<UUID, Reader> READERS = new HashMap<>();
    // Mi libro está saliendo: la pantalla se abre cuando la mano abre la tapa
    private static boolean opening;
    // Ya lo tenía abierto en las manos: se lo acerca a la cara y la pantalla aparece encima con un fundido, sin repetir la apertura
    private static boolean fromHands;

    private BookReading() {
    }

    // Lo que se ve en esa mano, o null si no está leyendo
    @Nullable
    public static ItemStack shown(Player player, EquipmentSlot slot) {
        if (READERS.isEmpty()) {
            return null;
        }
        Reader reader = READERS.get(player.getUUID());
        if (reader == null) {
            return null;
        }
        if (slot == EquipmentSlot.OFFHAND) {
            return ItemStack.EMPTY;
        }
        // (con el Atlas de verdad en la mano, ese mismo)
        return HandBook.isAtlas(player.getInventory().getSelected()) ? null : reader.book;
    }

    // ¿Lleva el Atlas de verdad en alguna mano?
    private static boolean holdsReal(Player player) {
        return HandBook.isAtlas(player.getInventory().getSelected()) || HandBook.isAtlas(player.getInventory().offhand.get(0));
    }

    static boolean leaving(Player player) {
        Reader reader = READERS.get(player.getUUID());
        return reader != null && reader.leaving;
    }

    // ¿Se le ve un libro que ha sacado con la M?
    static boolean taking(Player player) {
        return READERS.containsKey(player.getUUID());
    }

    static boolean hurrying(Player player) {
        Reader reader = READERS.get(player.getUUID());
        return reader != null && reader.hurry;
    }

    // Llevaba el libro y ha elegido otro objeto: lo guarda deprisa, y entonces aparece lo nuevo. (Cada cliente lo ve por su cuenta: no hace falta avisar)
    static void putAway(Player player) {
        Reader reader = READERS.computeIfAbsent(player.getUUID(), id -> new Reader());
        reader.leaving = true;
        reader.hurry = true;
    }

    // Ha vuelto al libro antes de terminar de guardarlo: se abre otra vez desde donde iba
    static void holdAgain(Player player) {
        if (leaving(player)) {
            READERS.remove(player.getUUID());
        }
    }

    // La tecla M (o usar el libro)
    public static void open(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive() || player.isSpectator()) {
            mc.setScreen(new AtlasScreen());
            return;
        }
        if (opening) {
            // (otra vez M mientras lo saca: se arrepiente)
            opening = false;
            leave(player);
            return;
        }
        // (abrir la pantalla suelta las teclas; aquí aún tarda un poco: se deja ya de golpear y de usar lo que llevaba)
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        if (player.isUsingItem() && mc.gameMode != null) {
            mc.gameMode.releaseUsingItem(player);
        }
        opening = true;
        fromHands = holdsReal(player) && BookHold.age(player, 0.0f) >= BookHold.OPEN;
        start(player);
        tell(player, true);
        tickMine(mc, player);
    }

    private static void start(Player player) {
        boolean held = HandBook.isAtlas(player.getMainHandItem()) || holdsReal(player);
        Reader reader = READERS.computeIfAbsent(player.getUUID(), id -> new Reader());
        reader.leaving = false;
        reader.hurry = false;
        if (!held) {
            BookHold.begin(player);
        }
    }

    private static void leave(Player player) {
        Reader reader = READERS.get(player.getUUID());
        if (reader == null || reader.leaving) {
            return;
        }
        if (holdsReal(player)) {
            // (es lo que lleva en la mano: lo sigue sosteniendo abierto)
            READERS.remove(player.getUUID());
        } else {
            reader.leaving = true;
        }
        if (player == Minecraft.getInstance().player) {
            tell((LocalPlayer) player, false);
        }
    }

    // Ya está en el bolsillo
    static void stowed(Player player) {
        READERS.remove(player.getUUID());
    }

    // Lo que cuenta el servidor de los demás
    public static void onPayload(ReadingPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || payload.who().equals(mc.player.getUUID())) {
            return;
        }
        Player player = mc.level.getPlayerByUUID(payload.who());
        if (player == null) {
            // (aún no ha llegado, o ya se fue)
            if (payload.reading()) {
                READERS.computeIfAbsent(payload.who(), id -> new Reader()).leaving = false;
            } else {
                READERS.remove(payload.who());
            }
        } else if (payload.reading()) {
            start(player);
        } else {
            leave(player);
        }
    }

    // Cada tick, después de BookHold
    static void tickMine(Minecraft mc, LocalPlayer player) {
        Reader reader = READERS.get(player.getUUID());
        if (reader == null) {
            opening = false;
            return;
        }
        if (!player.isAlive()) {
            opening = false;
            leave(player);
            stowed(player);
        } else if (opening) {
            if (mc.screen != null) {
                opening = false;
                leave(player);
            } else if (fromHands ? BookHold.near(player, 0.0f) >= 0.85f : BookHold.age(player, 0.0f) >= BookHold.GRAB) {
                opening = false;
                mc.setScreen(fromHands ? new AtlasScreen().fromHands() : new AtlasScreen());
            }
        } else if (!reader.leaving && !(mc.screen instanceof AtlasScreen screen && !screen.isClosing())) {
            leave(player);
        }
    }

    // Un clic mientras lo saca o lo guarda: lo primero es defenderse, el libro desaparece y vuelve lo que llevaba
    static void onMouse(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (READERS.isEmpty() || mc.screen != null || mc.player == null || event.getAction() == 0 || !READERS.containsKey(mc.player.getUUID())) {
            return;
        }
        if (mc.options.keyAttack.matchesMouse(event.getButton()) || mc.options.keyUse.matchesMouse(event.getButton())) {
            opening = false;
            leave(mc.player);
            stowed(mc.player);
        }
    }

    static void clear() {
        READERS.clear();
        opening = false;
    }

    private static void tell(LocalPlayer player, boolean reading) {
        if (player.connection.hasChannel(ReadingPayload.TYPE)) {
            PacketDistributor.sendToServer(new ReadingPayload(player.getUUID(), reading));
        }
    }
}
