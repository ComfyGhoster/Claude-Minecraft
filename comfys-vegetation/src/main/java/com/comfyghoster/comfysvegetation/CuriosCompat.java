package com.comfyghoster.comfysvegetation;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

// Solo se carga si Curios está instalado (lo comprueba Glide). El hueco propio "glider" (Planeador) lo crean los JSON de
// data/curios/curios/ (slots/glider.json y entities/comfysvegetation.json) y la etiqueta data/curios/tags/item/glider.json
final class CuriosCompat {
    private CuriosCompat() {
    }

    static ItemStack findGlider(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .flatMap(handler -> handler.findFirstCurio(stack -> stack.getItem() instanceof VegItems.GreatLeaf))
                .map(SlotResult::stack).orElse(ItemStack.EMPTY);
    }

    // Pone la hoja en el hueco Planeador (para la prueba automática). true si se pudo
    static boolean equip(Player player, ItemStack stack) {
        return CuriosApi.getCuriosInventory(player).map(handler -> {
            if (handler.getStacksHandler("glider").isEmpty()) {
                return false;
            }
            handler.setEquippedCurio("glider", 0, stack);
            return true;
        }).orElse(false);
    }
}
