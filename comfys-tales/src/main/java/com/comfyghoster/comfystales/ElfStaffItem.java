package com.comfyghoster.comfystales;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

// El Bastón élfico: el arma principal del elfo. Por ahora golpea con el ataque normal de Minecraft, con el daño y la velocidad
// de una espada de madera (4 de daño, 1,6 golpes por segundo). Sus combos y habilidades (en Comfy's Combat) vendrán después.
// En el inventario se ve su icono 2D (textures/item/elf_staff.png) y en la mano, en el suelo y en los marcos, su modelo 3D
// (models/item/elf_staff_3d.json): lo decide models/item/elf_staff.json
public class ElfStaffItem extends Item {
    // Más que la espada de madera (59): es el arma del elfo y no tiene que romperse enseguida
    public static final int DURABILITY = 300;

    public ElfStaffItem(Properties properties) {
        super(properties);
    }

    // Daño y velocidad de una espada de madera: 3 de daño propio (+1 del puño = 4) y -2,4 de velocidad (= 1,6 por segundo)
    public static Properties properties() {
        return new Properties().durability(DURABILITY).rarity(net.minecraft.world.item.Rarity.UNCOMMON)
                .attributes(SwordItem.createAttributes(Tiers.WOOD, 3, -2.4f));
    }

    // Como una espada: gasta 1 de durabilidad por golpe a un ser vivo...
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return true;
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
    }

    // ...y en creativo no rompe bloques al golpear con él
    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    // Se repara en el yunque con tablones de madera
    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return repairCandidate.is(ItemTags.PLANKS);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.comfystales.elf_staff.desc").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
