package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El LANZAMIENTO LIBRE del mazo en el servidor: con el botón derecho mantenido el jugador alza el mazo (los demás ven la postura) y con el
// clic izquierdo lo lanza. El mazo de verdad SALE DE LA MANO y vuela dentro de un ThrownMace (que lo devuelve al inventario al recogerlo).
// En creativo no sale de la mano: vuela una copia
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class MaceThrow {
    private MaceThrow() {
    }

    // Lo mínimo que tiene que estar alzado antes de poder lanzarlo, y la espera entre lanzamientos (ticks)
    private static final int MIN_RAISED_TICKS = 3;
    private static final int COOLDOWN_TICKS = 10;

    private static final Map<ServerPlayer, Integer> RAISED_SINCE = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> LAST_THROW = new WeakHashMap<>();

    static void forget(ServerPlayer player) {
        RAISED_SINCE.remove(player);
        LAST_THROW.remove(player);
    }

    public static boolean enabled() {
        return Config.MACE_THROW.get() && Config.MACE_COMBAT.get() && Config.SWORD_COMBAT.get();
    }

    static void handle(ServerPlayer player, int action) {
        int now = player.server.getTickCount();
        switch (action) {
            case MaceThrowPayload.RAISE -> {
                if (enabled() && canAct(player) && Swords.isMace(player.getMainHandItem()) && !RAISED_SINCE.containsKey(player)) {
                    RAISED_SINCE.put(player, now);
                    broadcast(player, MaceThrowPayload.RAISE);
                }
            }
            case MaceThrowPayload.LOWER -> lower(player);
            case MaceThrowPayload.TRIDENT -> TridentThrow.allow(player);
            case MaceThrowPayload.THROW -> {
                Integer since = RAISED_SINCE.get(player);
                Integer last = LAST_THROW.get(player);
                if (since == null || Tumble.isTumbling(player) || now - since < MIN_RAISED_TICKS || last != null && now - last < COOLDOWN_TICKS) {
                    return;
                }
                if (throwMace(player)) {
                    LAST_THROW.put(player, now);
                    RAISED_SINCE.remove(player);
                    broadcast(player, MaceThrowPayload.THROW);
                }
            }
            default -> {
            }
        }
    }

    private static boolean canAct(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !Downed.isDowned(player) && !player.isSleeping();
    }

    private static void lower(ServerPlayer player) {
        if (RAISED_SINCE.remove(player) != null) {
            broadcast(player, MaceThrowPayload.LOWER);
        }
    }

    // Lanza el mazo de la mano. false = no se lanzó (no lo lleva, se rompería...): el mazo sigue en la mano
    public static boolean throwMace(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!enabled() || !canAct(player) || !Swords.isMace(stack)) {
            return false;
        }
        boolean creative = player.getAbilities().instabuild;
        if (!creative) {
            int cost = Config.MACE_THROW_DURABILITY.get();
            if (cost > 0 && stack.isDamageableItem()) {
                // (un mazo que se rompería al lanzarlo no se lanza)
                if (stack.getDamageValue() + cost >= stack.getMaxDamage()) {
                    player.displayClientMessage(Component.translatable("comfyscombat.mace.too_damaged"), true);
                    return false;
                }
                stack.hurtAndBreak(cost, player.serverLevel(), player, item -> {
                });
                if (stack.isEmpty()) {
                    return false;
                }
            }
        }
        int slot = player.getInventory().selected;
        ItemStack thrown = creative ? stack.copy() : stack;
        if (!creative) {
            // (sale de la mano ANTES de que exista el mazo lanzado: nunca está en los dos sitios a la vez)
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        ThrownMace mace = ThrownMace.shoot(player, thrown, slot, creative);
        if (!player.serverLevel().addFreshEntity(mace)) {
            // (no se pudo crear: el mazo vuelve a la mano)
            if (!creative) {
                player.setItemInHand(InteractionHand.MAIN_HAND, thrown);
            }
            return false;
        }
        player.swing(InteractionHand.MAIN_HAND, true);
        player.causeFoodExhaustion(0.3f);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS,
                1.0f, 0.55f);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                0.7f, 0.5f);
        return true;
    }

    // EL LIBRO del Atlas, en el remate raro de sus combos (Strike.BOOK_TOSS): vuela, rebota y se queda en el suelo igual que el mazo. También en creativo sale
    // del inventario: la gracia es ir a por él
    static void throwBook(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!Weapons.isBook(stack) || !canAct(player)) {
            return;
        }
        net.minecraft.world.entity.LivingEntity target = MaceToss.findTarget(player);
        int slot = player.getInventory().selected;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ThrownMace book = ThrownMace.shoot(player, stack, slot, false);
        if (target != null) {
            book.aimAt(target);
        }
        if (!player.serverLevel().addFreshEntity(book)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            return;
        }
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1.0f, 0.5f);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.7f);
    }

    static void broadcast(ServerPlayer player, int action) {
        PacketDistributor.sendToPlayersTrackingEntity(player, new MaceThrowPayload(player.getId(), action));
    }

    // Si deja de llevar el mazo en la mano (o se cae, muere...), baja la postura
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && RAISED_SINCE.containsKey(player)
                && (!Swords.isMace(player.getMainHandItem()) || !canAct(player))) {
            lower(player);
        }
    }

    // Pruebas (DevMaceTest)
    public static void devRaise(ServerPlayer player) {
        RAISED_SINCE.put(player, player.server.getTickCount() - MIN_RAISED_TICKS - 1);
        LAST_THROW.remove(player);
    }
}
