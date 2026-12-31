package com.comfyghoster.comfysvegetation;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Los objetos: la Hoja grande (el planeador, con durabilidad) y las dos plantas para colocarlas
public final class VegItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ComfysVegetation.MODID);

    public static final DeferredItem<GreatLeaf> GREAT_LEAF = ITEMS.register("great_leaf",
            () -> new GreatLeaf(new Item.Properties().durability(480).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<BlockItem> GREAT_LEAF_PLANT = ITEMS.registerSimpleBlockItem(VegBlocks.GREAT_LEAF_PLANT);
    public static final DeferredItem<BlockItem> LAUNCH_BLOSSOM = ITEMS.registerSimpleBlockItem(VegBlocks.LAUNCH_BLOSSOM);

    private VegItems() {
    }

    // La Hoja grande: en el aire, con la tecla Planear (G) se abre sobre la cabeza. Sirve desde su hueco propio o desde el inventario
    public static final class GreatLeaf extends Item {
        public GreatLeaf(Item.Properties props) {
            super(props);
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.comfysvegetation.great_leaf.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
