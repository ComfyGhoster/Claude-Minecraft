package com.comfyghoster.comfysatlas.item;

import java.util.List;

import com.comfyghoster.comfysatlas.ComfysAtlas;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

// EL ATLAS (el objeto). Tenerlo en la mano ya muestra el mapa (lo dibuja el cliente, ver client/HandBook); con clic derecho se abre en
// grande, igual que con la tecla M
public class AtlasItem extends Item {
    public AtlasItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            ComfysAtlas.openAtlasHook.run();
        }
        // (sin el golpe de mano de siempre: lo que se mueve es el libro, hacia la cara)
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.comfysatlas.atlas.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
