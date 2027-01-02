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
    // Cuánto avanza por tick: al empuñarlo, 1; con la tecla M, más deprisa. Al guardarlo, lo mismo hacia atrás (cambiando de objeto, con prisa)
    private static final float READ_SPEED = 2.0f;
    private static final float STOW_SPEED = 2.0f;
    private static final float SWITCH_SPEED = 4.0f;

    private static final class State {
        boolean holding;
        int since;
        float age;
        // Lo que avanza (o retrocede) en cada tick
        float speed = 1.0f;
        boolean stowing;
        // ¿Lo llevaba en la mano principal, de verdad? (el hueco de la barra)
        boolean inHand;
        // AGACHADO: el libro, contra el pecho (0 a 1)
        float hug;
        float hugO;
        // ACERCÁRSELO A LA CARA para leer (0 a 1)
        float near;
        float nearO;
        // CERRADO DE GOLPE para pegar con él (0 a 1): se cierra en un momento y, al acabar, se vuelve a abrir
        float shut;
        float shutO;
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
                state.age = DONE;
                STATES.put(player, state);
            }
            float before = state.age;
            // (mientras se lee en la pantalla grande no: ahí hace falta abierto)
            boolean hugging = holding && state.shut <= 0.0f && player.isCrouching() && !BookReading.taking(player);
            state.hugO = state.hug;
            // (abierto del todo y leyendo: a la cara; al dejar de leer, vuelve)
            boolean face = holding && state.age >= OPEN && BookReading.taking(player) && !BookReading.leaving(player);
            boolean striking = holding && CombatBridge.striking(player);
            state.shutO = state.shut;
            state.shut = Mth.clamp(state.shut + (striking ? 0.5f : -0.14f), 0.0f, 1.0f);
            if (holding && state.age >= OPEN && state.shutO <= 0.0f && state.shut > 0.0f) {
                mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 0.9f, 0.8f, false);
            } else if (holding && state.shutO > 0.5f && state.shut <= 0.5f) {
                mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1.0f, false);
            }
            state.nearO = state.near;
            state.near = Mth.clamp(state.near + (face ? 0.2f : -0.17f), 0.0f, 1.0f);
            state.hug = Mth.clamp(state.hug + (hugging ? 0.17f : -0.2f), 0.0f, 1.0f);
            state.stowing = holding && BookReading.leaving(player);
            if (state.stowing) {
                if (state.age > OPEN) {
                    state.age = OPEN;
                    mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 0.6f, 1.0f, false);
                }
                state.speed = -(BookReading.hurrying(player) ? SWITCH_SPEED : STOW_SPEED);
                state.age += state.speed;
                if (state.age <= 0) {
                    state.age = 0;
                    state.stowing = false;
                    BookReading.stowed(player);
                    holding = false;
                }
            } else if (holding && !state.holding) {
                state.age = 0;
                state.speed = 1.0f;
                if (player == mc.player) {
                    com.comfyghoster.comfysatlas.client.map.HandMap.refresh();
                }
            } else if (state.age < DONE) {
                state.speed = Math.max(1.0f, state.speed);
                state.age += state.speed;
            }
            state.holding = holding;
            if (state.stowing) {
                continue;
            }
            if (holding && before < POCKET && state.age >= POCKET) {
                mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.5f, 1.25f, false);
            } else if (holding && before < GRAB + 2 && state.age >= GRAB + 2) {
                mc.level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 0.9f, false);
            }
        }
    }

    // Cada fotograma, antes de dibujar: quien acaba de cambiar el libro por otra cosa lo guarda primero, sin que se llegue a ver lo nuevo
    static void checkSwitch(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            State state = STATES.get(player);
            if (state == null) {
                continue;
            }
            boolean inHand = HandBook.isAtlas(player.getInventory().getSelected());
            if (inHand) {
                BookReading.holdAgain(player);
            } else if (state.inHand && state.age > POCKET && !HandBook.isAtlas(player.getOffhandItem()) && player.isAlive()
                    // (si lo acaba de lanzar en un combo, tampoco)
                    && state.shut <= 0.0f
                    // (si lo ha tirado o lo ha dejado en un cofre, no hay nada que guardar; de los demás no se sabe)
                    && (player != mc.player || player.getInventory().contains(stack -> HandBook.isAtlas(stack)))) {
                BookReading.putAway(player);
            }
            state.inHand = inHand;
        }
    }

    // Empieza a sacarlo ya, sin esperar al próximo tick
    static void begin(Player player) {
        State state = STATES.get(player);
        if (state != null) {
            state.holding = true;
            state.stowing = false;
            state.age = 0;
            state.speed = READ_SPEED;
        }
    }

    // Cuántos ticks hace que lo empuñó (como mucho, DONE)
    public static float age(@Nullable Entity holder, float partialTick) {
        State state = holder instanceof Player player ? STATES.get(player) : null;
        float age = state == null || state.age >= DONE ? DONE : Mth.clamp(state.age + partialTick * state.speed, 0.0f, DONE);
        // (pegando: cerrado, como justo antes de abrirlo)
        return age <= GRAB ? age : Mth.lerp(shut(holder, partialTick), Math.min(age, OPEN), GRAB) + (age > OPEN ? (age - OPEN) * (1.0f - shut(holder, partialTick)) : 0.0f);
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

    // Cuánto tiene el libro contra el pecho (agachado): aparta el mapa y deja ver al frente
    public static float hugged(@Nullable Entity holder, float partialTick) {
        State state = holder instanceof Player player ? STATES.get(player) : null;
        float t = state == null ? 0.0f : Mth.lerp(partialTick, state.hugO, state.hug);
        return t * t * (3.0f - 2.0f * t);
    }

    // Cuánto está cerrado para pegar con él
    public static float shut(@Nullable Entity holder, float partialTick) {
        State state = holder instanceof Player player ? STATES.get(player) : null;
        float t = state == null ? 0.0f : Mth.lerp(partialTick, state.shutO, state.shut);
        return t * t * (3.0f - 2.0f * t);
    }

    // Cuánto se ha acercado el libro a la cara para leerlo en grande
    public static float near(@Nullable Entity holder, float partialTick) {
        State state = holder instanceof Player player ? STATES.get(player) : null;
        float t = state == null ? 0.0f : Mth.lerp(partialTick, state.nearO, state.near);
        return t * t * (3.0f - 2.0f * t);
    }

    // PARA COMFY'S FIRST PERSON (lo mira por su nombre: no cambiar): con el Atlas a dos manos, el libro y los brazos los dibuja el Atlas (HandBook)
    public static boolean ownHands() {
        return true;
    }

    // PARA COMFY'S FIRST PERSON (lo llama por su nombre: no cambiar) y Comfy's Animations. { cuánto está abierto el libro de ese jugador, lo que ha
    // llegado la mano que lo abre, lo que ha salido del bolsillo, cuánto lo tiene contra el pecho, cuánto se lo ha acercado a la cara y cuánto
    // está cerrado para pegar (los brazos son entonces de los golpes) }
    public static float[] opening(AbstractClientPlayer player, float partialTick) {
        float age = age(player, partialTick);
        return new float[] { open(age), reached(age), carried(age), hugged(player, partialTick), near(player, partialTick),
                shut(player, partialTick) };
    }
}
