package com.comfyghoster.comfystales;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

// El objeto de una prenda: un objeto normal del inventario (como una armadura: no se apila, cada prenda ocupa su hueco). Lo sueltan los
// zombis que la llevaban. Se pone en la barra de ropa del inventario (junto a tu personaje), con mayúsculas + clic en el inventario o con
// clic derecho teniéndola en la mano (lo que llevabas en ese hueco pasa a la mano)
public class GarmentItem extends Item {
    private final String garmentId;

    public GarmentItem(String garmentId) {
        super(new Properties().stacksTo(1));
        this.garmentId = garmentId;
    }

    public String garmentId() {
        return garmentId;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            return InteractionResultHolder.success(ServerWardrobe.wearFromHand(serverPlayer, stack));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Garments.Garment garment = Garments.byId(garmentId);
        if (garment != null) {
            tooltip.add(Component.translatable("item.comfystales.garment.slot", Component.translatable(garment.slot().nameKey()))
                    .withStyle(ChatFormatting.BLUE));
            // Cuánto te cubre: lo que abriga, lo que refresca y la sombra contra el sol (en los mismos grados que /clima de Comfy's Climate)
            int warmth = garment.warmth() * Garments.DEGREES_PER_POINT;
            int cooling = Garments.coolingOf(garment.id()) * Garments.DEGREES_PER_POINT;
            int shade = Math.round(Garments.shadeOf(garment.id()) * 100.0f);
            if (warmth > 0) {
                tooltip.add(Component.translatable("item.comfystales.garment.warmth", warmth).withStyle(ChatFormatting.AQUA));
            }
            if (cooling > 0) {
                tooltip.add(Component.translatable("item.comfystales.garment.cooling", cooling).withStyle(ChatFormatting.GOLD));
            }
            if (shade > 0) {
                tooltip.add(Component.translatable("item.comfystales.garment.shade", shade).withStyle(ChatFormatting.YELLOW));
            }
            if (warmth == 0 && cooling == 0 && shade == 0) {
                tooltip.add(Component.translatable("item.comfystales.garment.no_climate").withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        tooltip.add(Component.translatable("item.comfystales.garment.desc").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
