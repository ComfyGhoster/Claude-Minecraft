package com.comfyghoster.comfyscombat;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;

// CON QUÉ ARMA se pelea en los combos "de arma" (Strike.Kind.SWORD): cada una tiene sus propios combos (Combo.weapon). La espada y el hacha
// de siempre, y ahora también el pico, la pala, la azada y el ESCUDO en la mano principal. Se reconoce por las etiquetas del juego
// (minecraft:pickaxes, shovels, hoes...) o por la clase del objeto: valen también las de otros mods. Lo usan el cliente (qué combo sale) y
// el servidor (que el combo que llega sea del arma que lleva)
public final class Weapons {
    public enum Weapon {
        // (el MAZO va al final: el orden de los de antes no cambia)
        SWORD, AXE, PICKAXE, SHOVEL, HOE, SHIELD, MACE, TRIDENT, BOOK;

        // ¿Es una herramienta (pico, pala, azada)?
        public boolean isTool() {
            return this == PICKAXE || this == SHOVEL || this == HOE;
        }
    }

    private Weapons() {
    }

    // El arma con la que se pelea con este objeto en la mano principal, o null (a puñetazos o con el ataque normal de Minecraft). Respeta
    // las opciones: con el combate de espada apagado no hay ninguna (salvo el escudo, que va aparte)
    public static Weapon of(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        boolean blades = Config.SWORD_COMBAT.get();
        if (blades && Swords.isSword(stack)) {
            return Weapon.SWORD;
        }
        if (blades && Config.AXE_COMBAT.get() && Swords.isAxe(stack)) {
            return Weapon.AXE;
        }
        // El MAZO de Minecraft (y los de otros mods de la misma clase): sus propios combos pesados, a dos manos (Combo.MACE_*)
        if (blades && Config.MACE_COMBAT.get() && Swords.isMace(stack)) {
            return Weapon.MACE;
        }
        // El TRIDENTE: el estilo Marea (Combo.TIDE_*, Tide)
        if (blades && Config.TRIDENT_COMBAT.get() && Swords.isTrident(stack)) {
            return Weapon.TRIDENT;
        }
        if (blades && Config.TOOL_COMBAT.get()) {
            if (isPickaxe(stack)) {
                return Weapon.PICKAXE;
            }
            if (isShovel(stack)) {
                return Weapon.SHOVEL;
            }
            if (isHoe(stack)) {
                return Weapon.HOE;
            }
        }
        if (Config.BOOK_COMBAT.get() && isBook(stack)) {
            return Weapon.BOOK;
        }
        if (Config.SHIELD_BASH_COMBOS.get() && isShield(stack)) {
            return Weapon.SHIELD;
        }
        return null;
    }

    // ¿Se pelea con una herramienta (pico, pala, azada) o con el escudo en la mano? (sin los gestos propios de la espada y el hacha: estocada
    // del salto, en picado, barrido al cielo)
    public static boolean isToolOrShield(ItemStack stack) {
        Weapon weapon = of(stack);
        // (el mazo tampoco: en el aire cayendo manda su golpe aplastante de Minecraft)
        return weapon != null && (weapon.isTool() || weapon == Weapon.SHIELD || weapon == Weapon.MACE || weapon == Weapon.TRIDENT || weapon == Weapon.BOOK);
    }

    // El ATLAS de Comfy's Atlas (por su nombre: no es obligatorio tenerlo): un libro gordo de tapas duras
    private static final net.minecraft.resources.ResourceLocation ATLAS = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas");

    public static boolean isBook(ItemStack stack) {
        return !stack.isEmpty() && ATLAS.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    // ¿Pelea con el mazo? (el mazo en la mano y su combate encendido)
    public static boolean isMaceWeapon(ItemStack stack) {
        return of(stack) == Weapon.MACE;
    }

    // ¿Pelea con el tridente? (en la mano y con su combate encendido)
    public static boolean isTridentWeapon(ItemStack stack) {
        return of(stack) == Weapon.TRIDENT;
    }

    public static boolean isPickaxe(ItemStack stack) {
        return stack.is(ItemTags.PICKAXES) || stack.getItem() instanceof PickaxeItem;
    }

    public static boolean isShovel(ItemStack stack) {
        return stack.is(ItemTags.SHOVELS) || stack.getItem() instanceof ShovelItem;
    }

    public static boolean isHoe(ItemStack stack) {
        return stack.is(ItemTags.HOES) || stack.getItem() instanceof HoeItem;
    }

    // Escudos de Minecraft y de otros mods (los que bloquean como un escudo)
    public static boolean isShield(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ShieldItem
                || stack.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK));
    }
}
