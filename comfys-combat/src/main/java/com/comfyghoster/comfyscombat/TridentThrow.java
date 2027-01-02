package com.comfyghoster.comfyscombat;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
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

    @SubscribeEvent
    static void onRelease(LivingEntityUseItemEvent.Stop event) {
        if (!(event.getEntity() instanceof Player player) || player.isFakePlayer() || !(event.getItem().getItem() instanceof TridentItem)) {
            return;
        }
        if (!side(player).remove(player.getUUID())) {
            event.setCanceled(true);
            return;
        }
        // (el servidor empieza a contar algo más tarde que la pantalla: con un tick de menos Minecraft no lo lanzaba. Se le da por listo)
        int used = player.getTicksUsingItem();
        if (!player.level().isClientSide() && used < READY_TICKS && used >= READY_TICKS - LATE_TICKS) {
            event.setCanceled(true);
            ItemStack trident = event.getItem();
            trident.releaseUsing(player.level(), player, trident.getUseDuration(player) - READY_TICKS);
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
