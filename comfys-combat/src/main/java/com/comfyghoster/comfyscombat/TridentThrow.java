package com.comfyghoster.comfyscombat;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

// EL TRIDENTE SE LANZA COMO EL MAZO: con el clic derecho mantenido se apunta y con el izquierdo se lanza (client.TridentThrowClient). Soltar el derecho
// solo lo baja: antes salía volando sin querer. También el impulso de Propulsión acuática sale con el clic izquierdo.
// Minecraft lo lanza al "soltar" el objeto: aquí eso se cancela, en el servidor y en la pantalla, salvo que se haya pedido lanzarlo
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class TridentThrow {
    // Lo que tarda Minecraft en dejar lanzarlo (ticks apuntando)
    public static final int READY_TICKS = 10;
    // El retraso que se le perdona al servidor
    private static final int LATE_TICKS = 6;

    // Quién ha pedido lanzarlo (el servidor y la pantalla, por separado: en un jugador van en el mismo programa)
    private static final Set<UUID> SERVER = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> CLIENT = ConcurrentHashMap.newKeySet();

    // El jugador en creativo que lo está lanzando en este instante (solo en el hilo del servidor), y si de verdad salió uno
    private static Player creativeThrower;
    private static boolean thrown;

    private TridentThrow() {
    }

    private static Set<UUID> side(Player player) {
        return player.level().isClientSide() ? CLIENT : SERVER;
    }

    // El siguiente "soltar" de este jugador sí lanza
    public static void allow(Player player) {
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof TridentItem) {
            side(player).add(player.getUUID());
        }
    }

    // EN CREATIVO también sale de la mano (Minecraft lanza una copia que solo se borra al recogerla): el lanzado pasa a ser el de verdad, y al recogerlo
    // vuelve al inventario
    @SubscribeEvent
    static void onThrown(EntityJoinLevelEvent event) {
        if (creativeThrower != null && event.getEntity() instanceof ThrownTrident trident && trident.getOwner() == creativeThrower) {
            trident.pickup = AbstractArrow.Pickup.ALLOWED;
            thrown = true;
        }
    }

    public static boolean riptide(Player player, ItemStack trident) {
        return EnchantmentHelper.getTridentSpinAttackStrength(trident, player) > 0.0f;
    }

    @SubscribeEvent
    static void onRelease(LivingEntityUseItemEvent.Stop event) {
        if (!(event.getEntity() instanceof Player player) || player.isFakePlayer() || !(event.getItem().getItem() instanceof TridentItem)) {
            return;
        }
        if (!side(player).remove(player.getUUID())) {
            event.setCanceled(true);
            return;
        }
        if (player instanceof ServerPlayer thrower && player.getUsedItemHand() == InteractionHand.MAIN_HAND && !riptide(player, event.getItem())) {
            // (los demás ven el mismo latigazo que con el mazo)
            MaceThrow.broadcast(thrower, MaceThrowPayload.THROW);
        }
        // (el servidor empieza a contar algo más tarde que la pantalla: con un tick de menos Minecraft no lo lanzaba. Se le da por listo)
        int used = player.getTicksUsingItem();
        if (!player.level().isClientSide() && used >= READY_TICKS - LATE_TICKS) {
            event.setCanceled(true);
            ItemStack trident = event.getItem();
            creativeThrower = player.hasInfiniteMaterials() ? player : null;
            thrown = false;
            try {
                trident.releaseUsing(player.level(), player, trident.getUseDuration(player) - Math.max(used, READY_TICKS));
            } finally {
                creativeThrower = null;
            }
            if (thrown) {
                player.setItemInHand(player.getUsedItemHand(), ItemStack.EMPTY);
            }
        }
    }

    // (si empieza a apuntar otra vez, un permiso viejo sin gastar no vale)
    @SubscribeEvent
    static void onStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && event.getItem().getItem() instanceof TridentItem) {
            side(player).remove(player.getUUID());
        }
    }
}
