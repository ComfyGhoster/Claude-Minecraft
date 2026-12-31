package com.comfyghoster.comfystales;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

// El elfo y su bastón (lo decide el servidor):
// - al elegir ser elfo recibe el Bastón élfico (en la mano si la tiene libre; si no, en el inventario)
// - si muere, no lo pierde: no cae al suelo con lo demás y reaparece con él
public final class ElfStaff {
    // Bastones que se quedan guardados entre la muerte y la reaparición de cada jugador
    private static final Map<UUID, List<ItemStack>> KEPT = new HashMap<>();

    private ElfStaff() {
    }

    // Se lo da si no tiene ya uno
    public static void giveIfMissing(ServerPlayer player) {
        if (player.getInventory().contains(stack -> stack.is(ModItems.ELF_STAFF.get()))) {
            return;
        }
        ItemStack staff = new ItemStack(ModItems.ELF_STAFF.get());
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        } else if (!player.getInventory().add(staff)) {
            // Inventario lleno: a sus pies
            player.drop(staff, false);
        }
    }

    private static boolean isElf(ServerPlayer player) {
        return Races.ELF.id().equals(ServerRaces.raceOf(player));
    }

    // Al morir un elfo, sus bastones no caen: se guardan para devolvérselos al reaparecer
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isElf(player)) {
            return;
        }
        List<ItemStack> kept = new ArrayList<>();
        for (Iterator<ItemEntity> it = event.getDrops().iterator(); it.hasNext();) {
            ItemStack stack = it.next().getItem();
            if (stack.is(ModItems.ELF_STAFF.get())) {
                kept.add(stack.copy());
                it.remove();
            }
        }
        if (!kept.isEmpty()) {
            KEPT.put(player.getUUID(), kept);
        }
    }

    // Reaparece con ellos
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        List<ItemStack> kept = KEPT.remove(player.getUUID());
        if (kept == null) {
            return;
        }
        for (ItemStack stack : kept) {
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }
}
