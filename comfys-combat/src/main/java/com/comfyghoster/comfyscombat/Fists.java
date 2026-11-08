package com.comfyghoster.comfyscombat;

import java.lang.reflect.Method;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.fml.ModList;

// ¿Con qué se pelea a puñetazos? Con la mano vacía y con cualquier objeto que NO sea un arma (bloques, comida, antorchas...),
// para no tener que dejar un hueco libre en la barra. Las armas siguen con Better Combat (y las espadas, con el giro).
// Qué es un arma lo decide Better Combat si está instalado (lo que tiene ataques suyos); si no, lo que tiene daño de ataque
// propio (espadas, hachas, picos...).
// Comfy's Voice llama a fightsWith por reflexión (para que suenen los puñetazos con algo en la mano): NO cambiar el nombre
// de la clase ni del método
public final class Fists {
    private static boolean resolved;
    private static Method weaponAttributes;

    private Fists() {
    }

    // Con qué combos pelea esta mano: los de espada (cualquier espada, también las de otros mods), los de puños o ninguno
    // (un arma que no es espada sigue con el ataque normal de Minecraft)
    public static Strike.Kind kindOf(ItemStack stack) {
        if (Config.SWORD_COMBAT.get() && Swords.isSword(stack)) {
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

    // true / false según Better Combat; null si no está instalado (o no se pudo preguntar)
    private static Boolean isBetterCombatWeapon(ItemStack stack) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("bettercombat")) {
                try {
                    weaponAttributes = Class.forName("net.bettercombat.logic.WeaponRegistry").getMethod("getAttributes", ItemStack.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysCombat.LOGGER.warn("Better Combat is installed but its weapon list could not be read; "
                            + "items with attack damage will count as weapons", e);
                }
            }
        }
        if (weaponAttributes == null) {
            return null;
        }
        try {
            return weaponAttributes.invoke(null, stack) != null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            weaponAttributes = null;
            return null;
        }
    }
}
