package com.comfyghoster.comfysworkshop;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// Impide abrir la mesa de trabajo normal de Minecraft (solo ese bloque exacto: las mesas de otros mods no se tocan).
// Prioridad ALTA: otros mods que también reaccionan a esa mesa (como Cinematic Interactions, que la convierte en una escena)
// miran después si el uso del bloque está denegado, y así respetan este bloqueo
public final class VanillaTableBlocker {
    private VanillaTableBlocker() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!Config.DISABLE_VANILLA_TABLE.get()) {
            return;
        }
        if (!event.getLevel().getBlockState(event.getPos()).is(Blocks.CRAFTING_TABLE)) {
            return;
        }
        // Solo se bloquea "usar el bloque": así sigue pudiendo colocar bloques o usar objetos apuntando a la mesa
        event.setUseBlock(TriState.FALSE);
        if (event.getHand() == InteractionHand.MAIN_HAND && !event.getLevel().isClientSide()) {
            event.getEntity().displayClientMessage(Component.translatable("message.comfysworkshop.vanilla_table_disabled"), true);
        }
    }
}
