package com.comfyghoster.comfysatlas.client;

import java.util.Map;
import java.util.WeakHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

// SACAR EL ATLAS: desde que un jugador lo empuña, el libro sale CERRADO de su bolsillo, sube hasta delante del pecho, la otra mano llega a la tapa y lo
// abre (unas hojas van detrás, pasando). Se lleva la cuenta de cada jugador que se ve: así todos lo ven, también en un servidor, sin mandar nada.
// Las etapas, en ticks desde que lo empuña
public final class BookHold {
    // La mano está en el bolsillo (el libro aún no se ve)
    public static final float POCKET = 3.0f;
    // El libro ya está delante
    public static final float UP = 11.0f;
    // La otra mano empieza a ir hacia la tapa, y la agarra
    public static final float REACH = 7.0f;
    public static final float GRAB = 12.0f;
    // Abierto del todo
    public static final float OPEN = 23.0f;
    private static final float DONE = 30.0f;
    // Al guardarlo, lo mismo hacia atrás, al doble de velocidad
    private static final int STOW_SPEED = 2;

    private static final class State {
        boolean holding;
        int since;
        int age;
        boolean stowing;
    }

    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private BookHold() {
    }

    // Cada tick, para todos los jugadores que se ven
    static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            boolean holding = HandBook.isAtlas(player.getMainHandItem()) || HandBook.isAtlas(player.getOffhandItem());
            State state = STATES.get(player);
            if (state == null) {
                // (recién visto: si ya lo llevaba, ya lo tiene abierto)
                state = new State();
                state.holding = holding;
                state.age = (int) DONE;
                STATES.put(player, state);
            }
            state.stowing = holding && BookReading.leaving(player);
            if (state.stowing) {
                if (state.age > OPEN) {
                    state.age = (int) OPEN;
                    mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 0.6f, 1.0f, false);
                }
                state.age -= STOW_SPEED;
                if (state.age <= 0) {
                    state.age = 0;
                    state.stowing = false;
                    BookReading.stowed(player);
                    holding = false;
                }
            } else if (holding && !state.holding) {
                state.age = 0;
            } else if (state.age < DONE) {
                state.age++;
            }
            state.holding = holding;
            if (state.stowing) {
                continue;
            }
            if (holding && state.age == (int) POCKET) {
                mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.5f, 1.25f, false);
            } else if (holding && state.age == (int) GRAB + 2) {
                mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 0.9f, false);
            }
        }
    }

    // Empieza a sacarlo ya, sin esperar al próximo tick
    static void begin(Player player) {
        State state = STATES.get(player);
        if (state != null) {
            state.holding = true;
            state.stowing = false;
            state.age = 0;
        }
    }

    // Cuántos ticks hace que lo empuñó (como mucho, DONE)
    public static float age(@Nullable Entity holder, float partialTick) {
        State state = holder instanceof Player player ? STATES.get(player) : null;
        return state == null || state.age >= DONE ? DONE : Math.max(0.0f, state.age + partialTick * (state.stowing ? -STOW_SPEED : 1.0f));
    }

    // ¿De quién es este libro? (el dibujante de objetos no lo dice: se busca quién lleva justo ese)
    @Nullable
    static AbstractClientPlayer holder(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            for (AbstractClientPlayer player : mc.level.players()) {
                if (player.getMainHandItem() == stack || player.getOffhandItem() == stack) {
                    return player;
                }
            }
        }
        return null;
    }

    // Cuánto ha salido del bolsillo (0 a 1), frenando al llegar
    public static float carried(float age) {
        float t = Mth.clamp((age - POCKET) / (UP - POCKET), 0.0f, 1.0f);
        return 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
    }

    // La otra mano, camino de la tapa (0 a 1)
    public static float reached(float age) {
        float t = Mth.clamp((age - REACH) / (GRAB - REACH), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    // Cuánto está abierto: 0 = cerrado, 1 = abierto (al final se pasa un poco y vuelve, como al caer la tapa)
    public static float open(float age) {
        float t = Mth.clamp((age - GRAB) / (OPEN - GRAB), 0.0f, 1.0f);
        float eased = t * t * (3.0f - 2.0f * t);
        float settle = age > OPEN ? 0.0f : Mth.sin(Mth.clamp((t - 0.8f) / 0.2f, 0.0f, 1.0f) * Mth.PI) * 0.018f;
        return eased + settle;
    }

    // PARA COMFY'S FIRST PERSON (lo mira por su nombre: no cambiar): con el Atlas a dos manos, el libro y los brazos los dibuja el Atlas (HandBook)
    public static boolean ownHands() {
        return true;
    }

    // PARA COMFY'S FIRST PERSON (lo llama por su nombre: no cambiar). Cuánto está abierto el libro de ese jugador y lo que ha llegado la mano que lo abre
    public static float[] opening(AbstractClientPlayer player, float partialTick) {
        float age = age(player, partialTick);
        return new float[] { open(age), reached(age), carried(age) };
    }
}
