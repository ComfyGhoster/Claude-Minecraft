package com.comfyghoster.comfyscombat;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;

// Qué cuenta como espada para el giro y para los combos de espada: CUALQUIER espada, de Minecraft o de otros mods. Vale lo que esté
// en la etiqueta minecraft:swords (que es lo que usan los mods bien hechos) y también todo lo que sea de la clase SwordItem, por si
// algún mod olvidó etiquetarla. (Antes el giro solo servía con las seis de Minecraft salvo que se activara "moddedSwords", opción
// que ya no existe.)
public final class Swords {
    private Swords() {
    }

    public static boolean isSword(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(ItemTags.SWORDS) || stack.getItem() instanceof SwordItem);
    }

    public static boolean canSpin(ItemStack stack) {
        return isSword(stack);
    }
}
