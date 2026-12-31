package com.comfyghoster.comfyscombat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

// ¿Con qué se pelea a puñetazos? Con la mano vacía y con cualquier objeto que NO sea un arma (bloques, comida, antorchas...),
// para no tener que dejar un hueco libre en la barra. Es un arma lo que tiene daño de ataque propio (espadas, hachas, picos...): eso
// no pelea a puñetazos (las espadas y las hachas tienen sus propios combos).
// Comfy's Voice llama a fightsWith por reflexión (para que suenen los puñetazos con algo en la mano): NO cambiar el nombre
// de la clase ni del método
public final class Fists {
    private Fists() {
    }

    // Con qué combos pelea esta mano: los de espada (cualquier espada, también las de otros mods), los de puños o ninguno
    // (un arma que no es espada sigue con el ataque normal de Minecraft)
    public static Strike.Kind kindOf(ItemStack stack) {
        // La espada y las demás armas (hacha, pico, pala, azada y el escudo en la mano principal) pelean con la base de la espada
        // (guardia, alcance, daño...) pero cada una con sus propios combos (Weapons, Combo.weapon)
        if (Weapons.of(stack) != null) {
            return Strike.Kind.SWORD;
        }
        return fightsWith(stack) ? Strike.Kind.FIST : null;
    }

    public static boolean fightsWith(ItemStack stack) {
        if (!Config.FIST_COMBAT.get()) {
            return false;
        }
        if (stack.isEmpty()) {
            return true;
        }
        if (Swords.canSpin(stack)) {
            return false;
        }
        // (el escudo en la mano principal tiene sus propios golpes: Weapons.Weapon.SHIELD)
        if (Weapons.of(stack) == Weapons.Weapon.SHIELD) {
            return false;
        }
        // Es arma solo si el objeto tiene daño de ataque propio (espadas, hachas, picos, tridente, maza...). Ya NO se le pregunta
        // a Better Combat: tiene ataques genéricos para objetos cualquiera y entonces estos golpeaban "como con espada"
        // en vez de hacer los combos de la mano vacía
        return !hasAttackDamage(stack);
    }

    private static boolean hasAttackDamage(ItemStack stack) {
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
            if (entry.attribute().value() == Attributes.ATTACK_DAMAGE.value()) {
                return true;
            }
        }
        return false;
    }
}
