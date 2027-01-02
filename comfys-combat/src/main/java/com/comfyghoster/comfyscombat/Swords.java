package com.comfyghoster.comfyscombat;

import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;

// Qué cuenta como espada para el giro y para los combos de espada: CUALQUIER espada, de Minecraft o de otros mods. Vale lo que esté
// en la etiqueta minecraft:swords (que es lo que usan los mods bien hechos) y también todo lo que sea de la clase SwordItem, por si
// algún mod olvidó etiquetarla. (Antes el giro solo servía con las seis de Minecraft salvo que se activara "moddedSwords", opción
// que ya no existe.)
public final class Swords {
    // Velocidad de ataque de un jugador sin nada en la mano (golpes por segundo) y la de una espada normal (4 - 2,4)
    private static final double BASE_ATTACK_SPEED = 4.0;
    private static final double SWORD_ATTACK_SPEED = 1.6;
    // Lo más rápido y lo más lento que puede girar un arma, comparado con una espada normal (1 = igual; 2 = tarda el doble)
    private static final double MIN_SLOWNESS = 0.8;
    private static final double MAX_SLOWNESS = 2.0;

    private Swords() {
    }

    public static boolean isSword(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(ItemTags.SWORDS) || stack.getItem() instanceof SwordItem);
    }

    // Hachas: las de Minecraft y las de otros mods (etiqueta minecraft:axes o la clase AxeItem)
    public static boolean isAxe(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(ItemTags.AXES) || stack.getItem() instanceof net.minecraft.world.item.AxeItem);
    }

    // El MAZO de Minecraft (y los mazos de otros mods hechos con su clase)
    public static boolean isMace(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof net.minecraft.world.item.MaceItem || stack.is(net.minecraft.world.item.Items.MACE));
    }

    // El TRIDENTE de Minecraft (y los de otros mods de su clase)
    public static boolean isTrident(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof net.minecraft.world.item.TridentItem;
    }

    // (con un hacha también se carga, pero sale un hachazo hacia delante en vez del giro: ver ServerSpin.cleave)
    public static boolean canSpin(ItemStack stack) {
        return isSword(stack) || chargesCleave(stack) || Weapons.isTridentWeapon(stack);
    }

    // ¿Esta hacha carga el hachazo? (con el combate de hacha encendido). El MAZO se carga igual (la misma pose sobre la cabeza), pero al
    // soltar AZOTA EL SUELO (ServerSpin -> MaceSlam)
    public static boolean chargesCleave(ItemStack stack) {
        return (isAxe(stack) && !isSword(stack) && Config.AXE_COMBAT.get()) || chargesSlam(stack);
    }

    // ¿Este mazo carga el azote al suelo?
    public static boolean chargesSlam(ItemStack stack) {
        return isMace(stack) && !isSword(stack) && !isAxe(stack) && Config.SWORD_COMBAT.get() && Config.MACE_COMBAT.get()
                && Config.MACE_SLAM.get();
    }

    // El "peso" del arma en el giro: cuántas veces más tarda en girar que una espada normal. Sale de su velocidad de ataque, que
    // es lo que los mods usan para las armas pesadas: una espada (1,6 golpes por segundo) da 1; un espadón de otro mod a 1,0 da
    // 1,6 (gira un 60 % más despacio); una más ligera, algo menos de 1. Sin espada (la patada) o con la opción apagada, 1.
    // Sale solo del objeto, así que el servidor y todos los clientes calculan lo mismo sin mandarse nada
    public static double spinSlowness(ItemStack stack) {
        if (!isSword(stack) || !Config.WEAPON_WEIGHT.get()) {
            return 1.0;
        }
        return Mth.clamp(SWORD_ATTACK_SPEED / attackSpeed(stack), MIN_SLOWNESS, MAX_SLOWNESS);
    }

    // Golpes por segundo con ese objeto en la mano principal (los 4 de base más lo que le sume o reste el objeto)
    private static double attackSpeed(ItemStack stack) {
        double[] speed = {BASE_ATTACK_SPEED};
        stack.getAttributeModifiers().forEach(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.value() == Attributes.ATTACK_SPEED.value()
                    && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                speed[0] += modifier.amount();
            }
        });
        return Math.max(0.1, speed[0]);
    }
}
